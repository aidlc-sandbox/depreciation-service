package com.northwindlending.depreciationservice.adapters.persistence;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.northwindlending.depreciationservice.domain.AuditEntry;
import com.northwindlending.depreciationservice.domain.AuditTrail;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.persistence.EntityManager;
import java.util.Map;
import java.util.UUID;

/**
 * Appends to the audit table in the transaction of the change (SEC-013). The table refuses an update or a delete of a
 * record, whoever asks, and the service offers no operation that tries.
 */
@ApplicationScoped
public class JpaAuditTrail implements AuditTrail {

    private final EntityManager entityManager;
    private final ObjectMapper json;

    JpaAuditTrail(EntityManager entityManager, ObjectMapper json) {
        this.entityManager = entityManager;
        this.json = json;
    }

    @Override
    public void append(AuditEntry entry) {
        entityManager
                .createNativeQuery("INSERT INTO audit_record (record_id, recorded_at, user_id, notice_id, function,"
                        + " object_type, object_id, legal_entity_id, before_values, after_values, correlation_id)"
                        + " VALUES (?1, ?2, ?3, ?11, ?4, ?5, ?6, ?7, CAST(?8 AS jsonb), CAST(?9 AS jsonb), ?10)")
                .setParameter(1, UUID.randomUUID())
                .setParameter(2, entry.recordedAt())
                .setParameter(3, entry.userId())
                .setParameter(4, entry.function())
                .setParameter(5, entry.objectType())
                .setParameter(6, entry.objectId())
                .setParameter(7, entry.legalEntityId())
                .setParameter(8, entry.beforeValues().map(this::toJson).orElse(null))
                .setParameter(9, toJson(entry.after()))
                .setParameter(10, entry.correlationId())
                .setParameter(11, entry.noticeId())
                .executeUpdate();
    }

    private String toJson(Map<String, Object> values) {
        try {
            return json.writeValueAsString(values);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("The audit values cannot be written as JSON", e);
        }
    }
}
