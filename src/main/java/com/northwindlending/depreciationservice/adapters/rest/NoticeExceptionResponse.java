package com.northwindlending.depreciationservice.adapters.rest;

import com.northwindlending.depreciationservice.domain.ProfileNotice;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/** A notice held or reported to the accountant, as the Contract's {@code NoticeException} schema has it. */
public record NoticeExceptionResponse(
        UUID noticeId,
        String assetId,
        String legalEntityId,
        String type,
        Instant receivedAt,
        String reason,
        String status) {

    /** A page of exceptions as the Contract's {@code NoticeExceptionPage} has it. */
    public record Page(List<NoticeExceptionResponse> items, int page, int size, long totalItems) {}

    static NoticeExceptionResponse of(ProfileNotice notice) {
        return new NoticeExceptionResponse(
                notice.noticeId(),
                notice.assetId(),
                notice.legalEntityId(),
                notice.type().name(),
                notice.receivedAt(),
                notice.reason().name(),
                notice.exceptionStatus().name());
    }
}
