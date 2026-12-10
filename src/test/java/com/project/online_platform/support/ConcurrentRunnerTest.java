package com.project.online_platform.support;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import org.junit.jupiter.api.Test;

import com.project.online_platform.support.ConcurrentRunner.Outcome;

/** Plain unit test: no Spring context and no database. */
class ConcurrentRunnerTest {

    private static final Duration TIMEOUT = Duration.ofSeconds(10);

    @Test
    void allTasksAreInsideTheirCallAtTheSameTime() {
        int count = 6;
        // Every task waits here until all of them have arrived. If the runner started them one by one, the first
        // task would wait for tasks that never start and the answer below would be false.
        CountDownLatch allInside = new CountDownLatch(count);
        Callable<Boolean> task = () -> {
            allInside.countDown();
            return allInside.await(5, TimeUnit.SECONDS);
        };

        List<Outcome<Boolean>> outcomes = ConcurrentRunner.repeat(count, task, TIMEOUT);

        assertThat(outcomes).hasSize(count).allSatisfy(outcome -> {
            assertThat(outcome.succeeded()).isTrue();
            assertThat(outcome.value()).as("all tasks overlapped").isTrue();
        });
    }

    @Test
    void outcomesFollowTheOrderOfTheTasksNotTheOrderOfCompletion() {
        List<Callable<Integer>> tasks = new ArrayList<>();
        for (int i = 0; i < 5; i++) {
            int index = i;
            tasks.add(() -> index);
        }

        List<Outcome<Integer>> outcomes = ConcurrentRunner.run(tasks, TIMEOUT);

        assertThat(outcomes).extracting(Outcome::value).containsExactly(0, 1, 2, 3, 4);
    }

    @Test
    void aFailingTaskIsReportedAndDoesNotStopTheOthers() {
        IllegalStateException failure = new IllegalStateException("second task failed");
        List<Callable<String>> tasks = List.of(
                () -> "first",
                () -> {
                    throw failure;
                },
                () -> "third");

        List<Outcome<String>> outcomes = ConcurrentRunner.run(tasks, TIMEOUT);

        assertThat(outcomes.get(0).succeeded()).isTrue();
        assertThat(outcomes.get(0).value()).isEqualTo("first");
        // The task's own exception is returned, not an ExecutionException wrapper.
        assertThat(outcomes.get(1).succeeded()).isFalse();
        assertThat(outcomes.get(1).error()).isSameAs(failure);
        assertThat(outcomes.get(2).value()).isEqualTo("third");
    }

    @Test
    void anAssertionErrorInsideATaskIsReturnedToo() {
        List<Outcome<Object>> outcomes = ConcurrentRunner.repeat(2, () -> {
            throw new AssertionError("expected failure inside a task");
        }, TIMEOUT);

        assertThat(outcomes).allSatisfy(outcome -> assertThat(outcome.error()).isInstanceOf(AssertionError.class));
    }

    @Test
    void everyTaskRunsExactlyOnce() {
        AtomicInteger calls = new AtomicInteger();

        ConcurrentRunner.repeat(8, calls::incrementAndGet, TIMEOUT);

        assertThat(calls).hasValue(8);
    }

    @Test
    void aTaskThatNeverFinishesFailsTheRunAndIsInterrupted() throws InterruptedException {
        CountDownLatch neverReleased = new CountDownLatch(1);
        CountDownLatch interrupted = new CountDownLatch(1);
        Callable<Void> stuck = () -> {
            try {
                neverReleased.await();
            } catch (InterruptedException e) {
                // The runner cut the task off after the deadline.
                interrupted.countDown();
                throw e;
            }
            return null;
        };

        assertThatThrownBy(() -> ConcurrentRunner.repeat(2, stuck, Duration.ofMillis(300)))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("Timed out");

        // The thread did not outlive the run.
        assertThat(interrupted.await(5, TimeUnit.SECONDS)).isTrue();
    }

    @Test
    void invalidArgumentsAreRejected() {
        assertThatThrownBy(() -> ConcurrentRunner.run(List.<Callable<String>>of(), TIMEOUT))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> ConcurrentRunner.repeat(0, () -> "x", TIMEOUT))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> ConcurrentRunner.repeat(1, null, TIMEOUT))
                .isInstanceOf(NullPointerException.class);
    }
}
