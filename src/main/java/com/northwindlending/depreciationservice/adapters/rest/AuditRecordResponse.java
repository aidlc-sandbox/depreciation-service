package com.northwindlending.depreciationservice.adapters.rest;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.northwindlending.depreciationservice.domain.AuditRecord;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;

/**
 * An audit record as the Contract's AuditRecord has it. Users are identifiers, never names (SEC-009), and the time is
 * an instant in UTC, which the user's screen shows in local time (DEP-BR-123).
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record AuditRecordResponse(
        UUID recordId,
        Instant recordedAt,
        String userId,
        UUID noticeId,
        String function,
        String objectType,
        String objectId,
        String legalEntityId,
        Map<String, Object> before,
        Map<String, Object> after,
        String correlationId) {

    static AuditRecordResponse of(AuditRecord record) {
        return new AuditRecordResponse(
                record.recordId(),
                record.recordedAt(),
                record.userId(),
                record.noticeId(),
                record.function(),
                record.objectType(),
                record.objectId(),
                record.legalEntityId(),
                record.before(),
                record.after(),
                record.correlationId());
    }
}
