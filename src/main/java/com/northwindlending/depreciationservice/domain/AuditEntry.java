package com.northwindlending.depreciationservice.domain;

import java.time.Instant;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

/**
 * One change to record in the audit trail: what changed with its values before and after, who or what caused it, the
 * function used and the time (DEP-BR-118, SEC-013).
 *
 * @param userId the identifier of the user from the token; null when a notice caused the change
 * @param noticeId the {@code eventId} of the notice that caused the change; null when a user did
 * @param function the function used, as the identifier of the operation
 * @param objectType the kind of object, as in the Contract
 * @param objectId the identifier of the object
 * @param legalEntityId the legal entity of the object
 * @param before the values before the change; null when the object is new
 * @param after the values after the change
 * @param correlationId the identifier of the business operation (INT-007)
 * @param recordedAt the time of the change, in UTC
 */
public record AuditEntry(
        String userId,
        UUID noticeId,
        String function,
        String objectType,
        String objectId,
        String legalEntityId,
        Map<String, Object> before,
        Map<String, Object> after,
        String correlationId,
        Instant recordedAt) {

    /** The record of a change a user made. */
    public AuditEntry(
            String userId,
            String function,
            String objectType,
            String objectId,
            String legalEntityId,
            Map<String, Object> before,
            Map<String, Object> after,
            String correlationId,
            Instant recordedAt) {
        this(
                Objects.requireNonNull(userId, "userId"),
                null,
                function,
                objectType,
                objectId,
                legalEntityId,
                before,
                after,
                correlationId,
                recordedAt);
    }

    /** The record of a change a notice caused (DEP-BR-118). */
    public static AuditEntry ofNotice(
            UUID noticeId,
            String function,
            String objectType,
            String objectId,
            String legalEntityId,
            Map<String, Object> before,
            Map<String, Object> after,
            String correlationId,
            Instant recordedAt) {
        return new AuditEntry(
                null,
                Objects.requireNonNull(noticeId, "noticeId"),
                function,
                objectType,
                objectId,
                legalEntityId,
                before,
                after,
                correlationId,
                recordedAt);
    }

    /** Checks that the mandatory members are there and keeps unmodifiable copies of the values. */
    public AuditEntry {
        if ((userId == null) == (noticeId == null)) {
            throw new IllegalArgumentException("A change is caused by a user or by a notice, never both or neither");
        }
        Objects.requireNonNull(function, "function");
        Objects.requireNonNull(objectType, "objectType");
        Objects.requireNonNull(objectId, "objectId");
        Objects.requireNonNull(legalEntityId, "legalEntityId");
        Objects.requireNonNull(correlationId, "correlationId");
        Objects.requireNonNull(recordedAt, "recordedAt");
        before = before == null ? null : java.util.Collections.unmodifiableMap(new java.util.LinkedHashMap<>(before));
        after = java.util.Collections.unmodifiableMap(new java.util.LinkedHashMap<>(Objects.requireNonNull(after)));
    }

    /** The values before the change; empty when the object is new. */
    public Optional<Map<String, Object>> beforeValues() {
        return Optional.ofNullable(before);
    }
}
