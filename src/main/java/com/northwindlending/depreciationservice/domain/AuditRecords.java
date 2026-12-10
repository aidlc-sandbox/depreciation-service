package com.northwindlending.depreciationservice.domain;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

/**
 * The read side of the audit trail (DEP-BR-118). It offers no way to add, change or delete a record: records are added
 * by {@link AuditTrail} in the transaction of the change they describe.
 */
public interface AuditRecords {

    /** What the user filters by; an empty member does not filter. */
    record Filter(
            Optional<String> objectType,
            Optional<String> objectId,
            Optional<String> userId,
            Optional<String> function,
            Optional<Instant> from,
            Optional<Instant> to) {}

    /** One page of records and the number of records that match, whatever the page. */
    record RecordPage(List<AuditRecord> items, long totalItems) {}

    /** The records of the legal entity that match the filter, latest first. */
    RecordPage page(String legalEntityId, Filter filter, int page, int size);
}
