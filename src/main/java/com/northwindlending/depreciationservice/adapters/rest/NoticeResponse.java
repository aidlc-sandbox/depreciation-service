package com.northwindlending.depreciationservice.adapters.rest;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.northwindlending.depreciationservice.domain.ProfileNotice;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

/**
 * A notice as the Contract's {@code Notice} schema has it: the notices received for a profile and what became of each
 * (DEP-3.2). The time of receipt is an instant in UTC, which the application shows in the local time of the user
 * (DEP-BR-123).
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record NoticeResponse(
        UUID noticeId, String type, LocalDate effectiveDate, Instant receivedAt, String outcome, String reason) {

    /** A page of notices as the Contract's {@code NoticePage} has it. */
    public record Page(java.util.List<NoticeResponse> items, int page, int size, long totalItems) {}

    static NoticeResponse of(ProfileNotice notice) {
        return new NoticeResponse(
                notice.noticeId(),
                notice.type().name(),
                notice.effectiveDate(),
                notice.receivedAt(),
                notice.outcome().name(),
                notice.reason() == null ? null : notice.reason().name());
    }
}
