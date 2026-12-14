package com.northwindlending.depreciationservice.adapters.messaging;

import com.northwindlending.depreciationservice.adapters.persistence.OutboxProfileEvents;
import io.quarkus.scheduler.Scheduled;
import io.smallrye.reactive.messaging.MutinyEmitter;
import io.smallrye.reactive.messaging.kafka.Record;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.persistence.EntityManager;
import jakarta.transaction.Transactional;
import java.time.Clock;
import org.eclipse.microprofile.reactive.messaging.Channel;

/** The relay of the outbox for the topic of the profile events, keyed by asset (DEP-AD-006); see {@link OutboxRelay}. */
@ApplicationScoped
public class ProfileEventsRelay {

    private static final long RELAY_LOCK = 7_301_002L;

    private final OutboxRelay relay;

    ProfileEventsRelay(
            @Channel("profile-events") MutinyEmitter<Record<String, String>> emitter,
            EntityManager entityManager,
            Clock clock) {
        this.relay = new OutboxRelay(emitter, entityManager, clock, OutboxProfileEvents.TOPIC, RELAY_LOCK);
    }

    /** Publishes the events that wait in the outbox. */
    @Scheduled(
            every = "{depreciation.outbox.relay-interval:1s}",
            concurrentExecution = Scheduled.ConcurrentExecution.SKIP)
    @Transactional
    void relay() {
        relay.relay();
    }
}
