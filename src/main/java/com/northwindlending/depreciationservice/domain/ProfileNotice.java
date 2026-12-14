package com.northwindlending.depreciationservice.domain;

import java.time.Instant;
import java.time.LocalDate;
import java.util.Objects;
import java.util.UUID;

/**
 * A notice of the Asset Register as the profile of its asset and the accountant see it (DEP-3.2, DEP-BR-114).
 *
 * @param noticeId the {@code eventId} of the notice
 * @param assetId the asset it concerns
 * @param legalEntityId the legal entity of the asset
 * @param type the kind of notice
 * @param effectiveDate the date the notice takes effect, such as the in-service date; null when it has none
 * @param receivedAt when it was received, in UTC (DEP-BR-123)
 * @param outcome what became of it
 * @param reason why it is an exception; null when it is not one
 * @param exceptionStatus its status in the exception list; null when it is not an exception
 */
public record ProfileNotice(
        UUID noticeId,
        String assetId,
        String legalEntityId,
        NoticeType type,
        LocalDate effectiveDate,
        Instant receivedAt,
        NoticeOutcome outcome,
        NoticeReason reason,
        ExceptionStatus exceptionStatus) {

    /** Checks the mandatory members. */
    public ProfileNotice {
        Objects.requireNonNull(noticeId, "noticeId");
        Objects.requireNonNull(assetId, "assetId");
        Objects.requireNonNull(legalEntityId, "legalEntityId");
        Objects.requireNonNull(type, "type");
        Objects.requireNonNull(receivedAt, "receivedAt");
        Objects.requireNonNull(outcome, "outcome");
    }
}
