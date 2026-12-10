package com.northwindlending.depreciationservice.adapters.persistence;

import com.northwindlending.depreciationservice.domain.ProcessedNotices;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.persistence.EntityManager;
import java.util.UUID;

/** Keeps the identifiers of the processed notices in the service's schema, in the transaction of their effect. */
@ApplicationScoped
public class JpaProcessedNotices implements ProcessedNotices {

    private final EntityManager entityManager;

    JpaProcessedNotices(EntityManager entityManager) {
        this.entityManager = entityManager;
    }

    @Override
    public boolean markProcessed(UUID eventId) {
        int inserted = entityManager
                .createNativeQuery("INSERT INTO processed_notice (event_id) VALUES (?1) ON CONFLICT DO NOTHING")
                .setParameter(1, eventId)
                .executeUpdate();
        return inserted == 1;
    }
}
