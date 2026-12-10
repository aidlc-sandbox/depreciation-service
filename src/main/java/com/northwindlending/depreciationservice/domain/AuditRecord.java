package com.northwindlending.depreciationservice.domain;

import java.time.Instant;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;

/**
 * One record of the audit trail as it was written (DEP-BR-118): what changed with its values before and after, the user
 * or the notice that caused it, the function used and the time in UTC (DEP-BR-123). Records are never changed.
 *
 * @param recordId the identifier of the record
 * @param recordedAt the time of the change, in UTC
 * @param userId the user who caused the change; null when a notice did
 * @param noticeId the notice that caused the change; null when a user did
 * @param function the function used, as the identifier of the operation
 * @param objectType the kind of object, as in the Contract
 * @param objectId the identifier of the object
 * @param legalEntityId the legal entity of the object
 * @param before the values before the change; null when the object is new
 * @param after the values after the change
 * @param correlationId the identifier of the business operation
 */
public record AuditRecord(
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

    /** Checks that the mandatory members are there. */
    public AuditRecord {
        Objects.requireNonNull(recordId, "recordId");
        Objects.requireNonNull(recordedAt, "recordedAt");
        Objects.requireNonNull(function, "function");
        Objects.requireNonNull(objectType, "objectType");
        Objects.requireNonNull(objectId, "objectId");
        Objects.requireNonNull(legalEntityId, "legalEntityId");
        Objects.requireNonNull(after, "after");
        Objects.requireNonNull(correlationId, "correlationId");
    }
}
