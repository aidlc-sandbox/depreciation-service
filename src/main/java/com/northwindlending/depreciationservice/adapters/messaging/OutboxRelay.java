package com.northwindlending.depreciationservice.adapters.messaging;

import io.smallrye.reactive.messaging.MutinyEmitter;
import io.smallrye.reactive.messaging.kafka.Record;
import jakarta.persistence.EntityManager;
import java.time.Clock;
import java.util.List;
import org.jboss.logging.Logger;

/**
 * What the relays of the outbox share (DEP-AD-006): publishes the rows of one topic in the order they were written, and
 * marks each one published once Kafka has acknowledged it. A relay that stops between the acknowledgement and the mark
 * publishes the row again with the same {@code eventId}, and consumers are idempotent on it (INT-014). Only one instance
 * relays a topic at a time, so the order holds with several replicas. Call it inside a transaction.
 */
final class OutboxRelay {

    private static final Logger LOG = Logger.getLogger(OutboxRelay.class);
    private static final int BATCH = 100;

    private final MutinyEmitter<Record<String, String>> emitter;
    private final EntityManager entityManager;
    private final Clock clock;
    private final String topic;
    private final long lock;

    OutboxRelay(
            MutinyEmitter<Record<String, String>> emitter,
            EntityManager entityManager,
            Clock clock,
            String topic,
            long lock) {
        this.emitter = emitter;
        this.entityManager = entityManager;
        this.clock = clock;
        this.topic = topic;
        this.lock = lock;
    }

    /** Publishes the events of the topic that wait in the outbox. */
    void relay() {
        Boolean relaying = (Boolean) entityManager
                .createNativeQuery("SELECT pg_try_advisory_xact_lock(?1)")
                .setParameter(1, lock)
                .getSingleResult();
        if (!Boolean.TRUE.equals(relaying)) {
            return;
        }
        @SuppressWarnings("unchecked")
        List<Object[]> pending = entityManager
                .createNativeQuery("SELECT id, message_key, message FROM outbox_event"
                        + " WHERE published_at IS NULL AND topic = ?1 ORDER BY id LIMIT " + BATCH)
                .setParameter(1, topic)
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
            LOG.debugf("Published %s event(s) of the outbox to %s", pending.size(), topic);
        }
    }
}
