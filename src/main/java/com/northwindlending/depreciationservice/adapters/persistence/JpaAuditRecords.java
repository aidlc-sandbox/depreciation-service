package com.northwindlending.depreciationservice.adapters.persistence;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.northwindlending.depreciationservice.domain.AuditRecord;
import com.northwindlending.depreciationservice.domain.AuditRecords;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.persistence.EntityManager;
import jakarta.persistence.Query;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Reads the audit table, never writes it (SEC-013): the records of a legal entity, latest first. */
@ApplicationScoped
public class JpaAuditRecords implements AuditRecords {

    private static final TypeReference<Map<String, Object>> VALUES = new TypeReference<>() {};

    private final EntityManager entityManager;
    private final ObjectMapper json;

    JpaAuditRecords(EntityManager entityManager, ObjectMapper json) {
        this.entityManager = entityManager;
        this.json = json;
    }

    @Override
    public RecordPage page(String legalEntityId, Filter filter, int page, int size) {
        List<Object> parameters = new ArrayList<>();
        StringBuilder where = new StringBuilder(" WHERE legal_entity_id = ?1");
        parameters.add(legalEntityId);
        filter.objectType().ifPresent(value -> and(where, parameters, "object_type = ", value));
        filter.objectId().ifPresent(value -> and(where, parameters, "object_id = ", value));
        filter.userId().ifPresent(value -> and(where, parameters, "user_id = ", value));
        filter.function().ifPresent(value -> and(where, parameters, "function = ", value));
        // Assumption Q2: both ends of the time range are inclusive, so a range up to 2024-05-31T23:59Z keeps a record
        // made at exactly that minute; the Contract does not say.
        filter.from().ifPresent(value -> and(where, parameters, "recorded_at >= ", value));
        filter.to().ifPresent(value -> and(where, parameters, "recorded_at <= ", value));

        Query count = entityManager.createNativeQuery("SELECT count(*) FROM audit_record" + where);
        bind(count, parameters);
        long total = ((Number) count.getSingleResult()).longValue();

        int limit = parameters.size() + 1;
        Query select = entityManager.createNativeQuery(
                "SELECT record_id, recorded_at, user_id, notice_id, function, object_type, object_id, legal_entity_id,"
                        + " CAST(before_values AS text), CAST(after_values AS text), correlation_id"
                        + " FROM audit_record" + where + " ORDER BY recorded_at DESC, id DESC LIMIT ?" + limit
                        + " OFFSET ?" + (limit + 1));
        bind(select, parameters);
        select.setParameter(limit, size);
        select.setParameter(limit + 1, (long) page * size);
        List<AuditRecord> items = new ArrayList<>();
        for (Object row : select.getResultList()) {
            items.add(toRecord((Object[]) row));
        }
        return new RecordPage(items, total);
    }

    private static void and(StringBuilder where, List<Object> parameters, String condition, Object value) {
        parameters.add(value);
        where.append(" AND ").append(condition).append('?').append(parameters.size());
    }

    private static void bind(Query query, List<Object> parameters) {
        for (int index = 0; index < parameters.size(); index++) {
            query.setParameter(index + 1, parameters.get(index));
        }
    }

    private AuditRecord toRecord(Object[] row) {
        return new AuditRecord(
                (UUID) row[0],
                instantOf(row[1]),
                (String) row[2],
                (UUID) row[3],
                (String) row[4],
                (String) row[5],
                (String) row[6],
                (String) row[7],
                values((String) row[8]),
                values((String) row[9]),
                (String) row[10]);
    }

    private static Instant instantOf(Object value) {
        if (value instanceof Instant instant) {
            return instant;
        }
        if (value instanceof OffsetDateTime offset) {
            return offset.toInstant();
        }
        return ((Timestamp) value).toInstant();
    }

    private Map<String, Object> values(String text) {
        if (text == null) {
            return null;
        }
        try {
            return json.readValue(text, VALUES);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("The audit values are not JSON", e);
        }
    }
}
