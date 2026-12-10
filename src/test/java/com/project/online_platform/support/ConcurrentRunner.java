package com.project.online_platform.support;

import java.time.Duration;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.ThreadFactory;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Runs several tasks at the same moment so a test can provoke a race (two requests for the same row, a retry that
 * overlaps its original) and then inspect what each task returned or threw.
 * <p>
 * Go equivalent: start N goroutines that all block on one closed channel (or a {@code sync.WaitGroup} used as a
 * start gate), then collect each goroutine's result or error.
 * <p>
 * How it works: every task gets its own thread; each thread first reports that it is ready and then waits on a
 * start gate; the caller opens the gate only after all threads are ready, so the tasks begin together instead of
 * one at a time as the pool happens to schedule them. No sleeping is involved, only latches, and the whole run has
 * one deadline: if it is exceeded the threads are interrupted and the call fails instead of hanging the build.
 * <p>
 * A task that throws does not stop the others; its exception is returned in its {@link Outcome}.
 */
public final class ConcurrentRunner {

    private static final AtomicInteger RUN_COUNTER = new AtomicInteger();

    private ConcurrentRunner() {
    }

    /** Result of one task: exactly one of {@code value} (success, possibly {@code null}) and {@code error}. */
    public record Outcome<T>(T value, Throwable error) {

        public static <T> Outcome<T> success(T value) {
            return new Outcome<>(value, null);
        }

        public static <T> Outcome<T> failure(Throwable error) {
            return new Outcome<>(null, Objects.requireNonNull(error, "error"));
        }

        public boolean succeeded() {
            return error == null;
        }
    }

    /**
     * Runs every task on its own thread, all released together.
     *
     * @param tasks   at least one task; the i-th outcome belongs to the i-th task
     * @param timeout deadline for the whole run (threads becoming ready plus all tasks finishing)
     * @return one outcome per task, in the order of {@code tasks}
     * @throws IllegalStateException if the deadline passes or the calling thread is interrupted; unfinished tasks
     *                               are interrupted
     */
    public static <T> List<Outcome<T>> run(List<? extends Callable<T>> tasks, Duration timeout) {
        Objects.requireNonNull(tasks, "tasks");
        Objects.requireNonNull(timeout, "timeout");
        if (tasks.isEmpty()) {
            throw new IllegalArgumentException("at least one task is required");
        }
        int count = tasks.size();
        long deadline = System.nanoTime() + timeout.toNanos();

        CountDownLatch ready = new CountDownLatch(count);
        CountDownLatch startGate = new CountDownLatch(1);
        // One thread per task: a smaller pool would queue tasks and they could not all overlap.
        ExecutorService pool = Executors.newFixedThreadPool(count, threadFactory());
        try {
            List<Future<T>> futures = new ArrayList<>(count);
            for (Callable<T> task : tasks) {
                futures.add(pool.submit(() -> {
                    ready.countDown();
                    startGate.await();
                    return task.call();
                }));
            }

            if (!ready.await(remainingNanos(deadline), TimeUnit.NANOSECONDS)) {
                throw timedOut(timeout, "the task threads to start", null);
            }
            startGate.countDown();

            List<Outcome<T>> outcomes = new ArrayList<>(count);
            for (Future<T> future : futures) {
                try {
                    outcomes.add(Outcome.success(future.get(remainingNanos(deadline), TimeUnit.NANOSECONDS)));
                } catch (ExecutionException e) {
                    // The task's own exception, not the wrapper the Future adds around it.
                    outcomes.add(Outcome.failure(e.getCause()));
                } catch (TimeoutException e) {
                    throw timedOut(timeout, "all tasks to finish", e);
                }
            }
            return Collections.unmodifiableList(outcomes);
        } catch (InterruptedException e) {
            // Keep the interrupt visible to the test framework, and report that the run was cut short.
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Interrupted while waiting for the concurrent tasks", e);
        } finally {
            // Interrupts any task that is still running (after a timeout) so no thread outlives the test.
            pool.shutdownNow();
        }
    }

    /** Runs the same task {@code times} times at once. */
    public static <T> List<Outcome<T>> repeat(int times, Callable<T> task, Duration timeout) {
        Objects.requireNonNull(task, "task");
        if (times < 1) {
            throw new IllegalArgumentException("times must be at least 1, was " + times);
        }
        return run(Collections.nCopies(times, task), timeout);
    }

    /** Time left until the deadline; negative once it has passed, which makes the next wait fail at once. */
    private static long remainingNanos(long deadline) {
        return deadline - System.nanoTime();
    }

    private static IllegalStateException timedOut(Duration timeout, String waitingFor, Throwable cause) {
        return new IllegalStateException("Timed out after " + timeout + " waiting for " + waitingFor, cause);
    }

    private static ThreadFactory threadFactory() {
        int run = RUN_COUNTER.incrementAndGet();
        AtomicInteger thread = new AtomicInteger();
        return runnable -> {
            Thread t = new Thread(runnable, "concurrent-runner-" + run + "-" + thread.incrementAndGet());
            // A stuck task must not keep the test JVM alive.
            t.setDaemon(true);
            return t;
        };
    }
}
