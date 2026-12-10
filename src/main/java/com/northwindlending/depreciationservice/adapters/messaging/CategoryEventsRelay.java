package com.northwindlending.depreciationservice.adapters.messaging;

import com.northwindlending.depreciationservice.adapters.persistence.OutboxCategoryEvents;
import io.quarkus.scheduler.Scheduled;
import io.smallrye.reactive.messaging.MutinyEmitter;
import io.smallrye.reactive.messaging.kafka.Record;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.persistence.EntityManager;
import jakarta.transaction.Transactional;
import java.time.Clock;
import java.util.List;
import org.eclipse.microprofile.reactive.messaging.Channel;
import org.jboss.logging.Logger;

/**
 * The relay of the outbox for the topic of the category events (DEP-AD-006): publishes the rows written by the changes,
 * in the order they were written, and marks each one published once Kafka has acknowledged it. A relay that stops
 * between the acknowledgement and the mark publishes the row again with the same {@code eventId}, and consumers are
 * idempotent on it (INT-014). Only one instance relays at a time, so the order holds with several replicas.
 */
@ApplicationScoped
public class CategoryEventsRelay {

    private static final Logger LOG = Logger.getLogger(CategoryEventsRelay.class);
    private static final long RELAY_LOCK = 7_301_001L;
    private static final int BATCH = 100;

    private final MutinyEmitter<Record<String, String>> emitter;
    private final EntityManager entityManager;
    private final Clock clock;

    CategoryEventsRelay(
            @Channel("category-events") MutinyEmitter<Record<String, String>> emitter,
            EntityManager entityManager,
            Clock clock) {
        this.emitter = emitter;
        this.entityManager = entityManager;
        this.clock = clock;
    }

    /** Publishes the events that wait in the outbox. */
    @Scheduled(
            every = "{depreciation.outbox.relay-interval:1s}",
            concurrentExecution = Scheduled.ConcurrentExecution.SKIP)
    @Transactional
    void relay() {
        Boolean relaying = (Boolean) entityManager
                .createNativeQuery("SELECT pg_try_advisory_xact_lock(?1)")
                .setParameter(1, RELAY_LOCK)
                .getSingleResult();
        if (!Boolean.TRUE.equals(relaying)) {
            return;
        }
        @SuppressWarnings("unchecked")
        List<Object[]> pending = entityManager
                .createNativeQuery("SELECT id, message_key, message FROM outbox_event"
                        + " WHERE published_at IS NULL AND topic = ?1 ORDER BY id LIMIT " + BATCH)
                .setParameter(1, OutboxCategoryEvents.TOPIC)
                .getResultList();
        for (Object[] row : pending) {
            emitter.sendAndAwait(Record.of((String) row[1], (String) row[2]));
            entityManager
                    .createNativeQuery("UPDATE outbox_event SET published_at = ?1 WHERE id = ?2")
                    .setParameter(1, clock.instant())
                    .setParameter(2, ((Number) row[0]).longValue())
                    .executeUpdate();
        }
        if (!pending.isEmpty()) {
            LOG.debugf("Published %s event(s) of the outbox", pending.size());
        }
    }
}
