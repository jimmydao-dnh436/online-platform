package com.project.online_platform.shared;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.awaitility.Awaitility.await;

import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.context.annotation.Bean;
import org.springframework.modulith.events.ApplicationModuleListener;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import com.project.online_platform.support.PostgresIntegrationTest;

/**
 * Spring Modulith keeps every event addressed to an {@code @ApplicationModuleListener} in an
 * {@code event_publication} table until the listener succeeds. The schema comes from Flyway only
 * ({@code ddl-auto: none}), so this test fails on a database that has no such table, which is how the
 * admin audit listener and the interaction notification listeners would break in production.
 * <p>
 * It uses a test-only event and listener so that it checks the registry itself and does not depend on any
 * module's data (users, courses, ...).
 */
class EventPublicationRegistryIntegrationTest extends PostgresIntegrationTest {

    private static final Duration TIMEOUT = Duration.ofSeconds(20);

    @Autowired
    private ApplicationEventPublisher events;
    @Autowired
    private PlatformTransactionManager transactionManager;
    @Autowired
    private ProbeListener listener;

    @AfterEach
    void removeProbeRows() {
        // Guarded by to_regclass so a missing table fails the test body with the real cause, not this clean-up.
        Boolean tableExists = jdbc.queryForObject("SELECT to_regclass('event_publication') IS NOT NULL", Boolean.class);
        if (Boolean.TRUE.equals(tableExists)) {
            jdbc.update("DELETE FROM event_publication WHERE event_type = ?", ProbeEvent.class.getName());
        }
    }

    @Test
    void committedEventIsRegisteredThenCompletedWhenTheListenerSucceeds() throws Exception {
        UUID probeId = UUID.randomUUID();
        listener.holdNextCall();

        // Publish inside a transaction, as the services do: the listener must only run after the commit.
        new TransactionTemplate(transactionManager).executeWithoutResult(status -> events.publishEvent(new ProbeEvent(probeId)));

        // The listener is now running but blocked, so the publication must still be registered as incomplete.
        assertThat(listener.awaitStarted()).as("listener was invoked after the commit").isTrue();
        Map<String, Object> row = publicationOf(probeId);
        assertThat(row.get("completion_date")).as("not completed while the listener is running").isNull();
        assertThat(row.get("status")).isEqualTo("PROCESSING");
        assertThat(row.get("listener_id").toString()).contains("ProbeListener");
        assertThat(row.get("event_type")).isEqualTo(ProbeEvent.class.getName());
        assertThat(row.get("publication_date")).isNotNull();

        // Let the listener return: the registry must mark the same row completed.
        listener.releaseHeldCall();
        await().atMost(TIMEOUT).untilAsserted(() -> {
            Map<String, Object> done = publicationOf(probeId);
            assertThat(done.get("completion_date")).isNotNull();
            assertThat(done.get("status")).isEqualTo("COMPLETED");
        });
    }

    @Test
    void eventPublishedInARolledBackTransactionIsNotRegistered() {
        UUID probeId = UUID.randomUUID();

        assertThatThrownBy(() -> new TransactionTemplate(transactionManager).executeWithoutResult(status -> {
            events.publishEvent(new ProbeEvent(probeId));
            throw new IllegalStateException("business failure after publishing");
        })).isInstanceOf(IllegalStateException.class);

        // Nothing was committed, so there is nothing to deliver and nothing to retry.
        assertThat(rowsOf(probeId)).isEmpty();
    }

    private Map<String, Object> publicationOf(UUID probeId) {
        List<Map<String, Object>> rows = rowsOf(probeId);
        assertThat(rows).as("one publication row for the probe event").hasSize(1);
        return rows.get(0);
    }

    private List<Map<String, Object>> rowsOf(UUID probeId) {
        // The event is stored as JSON, so the probe id is looked up inside the serialized text.
        return jdbc.queryForList(
                "SELECT status, completion_date, listener_id, event_type, publication_date FROM event_publication "
                        + "WHERE event_type = ? AND serialized_event LIKE ?",
                ProbeEvent.class.getName(), "%" + probeId + "%");
    }

    /** Test-only event, serialized to JSON by Spring Modulith when it is registered. */
    public record ProbeEvent(UUID probeId) {
    }

    /** Test-only listener that can be held inside its call so the test can look at the registry meanwhile. */
    static class ProbeListener {

        volatile CountDownLatch started = new CountDownLatch(1);
        volatile CountDownLatch release = new CountDownLatch(1);

        // The bean is wrapped in a transactional proxy, so the test must go through methods, not fields.
        void holdNextCall() {
            started = new CountDownLatch(1);
            release = new CountDownLatch(1);
        }

        boolean awaitStarted() throws InterruptedException {
            return started.await(TIMEOUT.toSeconds(), TimeUnit.SECONDS);
        }

        void releaseHeldCall() {
            release.countDown();
        }

        @ApplicationModuleListener
        void on(ProbeEvent event) throws InterruptedException {
            started.countDown();
            // Bounded wait: if the test dies, the listener thread is not left blocked forever.
            release.await(TIMEOUT.toSeconds(), TimeUnit.SECONDS);
        }
    }

    /** Registers the listener for this test class only; it is not part of the application's component scan. */
    @TestConfiguration
    static class ProbeConfig {

        @Bean
        ProbeListener probeListener() {
            return new ProbeListener();
        }
    }
}
