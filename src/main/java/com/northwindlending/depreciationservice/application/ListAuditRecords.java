package com.northwindlending.depreciationservice.application;

import com.northwindlending.depreciationservice.domain.AuditRecords;
import com.northwindlending.depreciationservice.domain.AuditRecords.Filter;
import com.northwindlending.depreciationservice.domain.AuditRecords.RecordPage;
import com.northwindlending.depreciationservice.domain.InvalidAuditFilterException;
import com.northwindlending.depreciationservice.domain.LegalEntityNotAuthorisedException;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.transaction.Transactional;

/**
 * The query behind the Audit trail screen (DEP-3.2, DEP-UF-12): the audit records of a legal entity, latest first,
 * filtered by object, user, function and time (DEP-BR-118). Every role reads it, for its legal entities only
 * (DEP-BR-001, DEP-BR-002, DEP-BR-004).
 */
@ApplicationScoped
public class ListAuditRecords {

    private final AuditRecords records;

    /** Creates the query over the audit records. */
    public ListAuditRecords(AuditRecords records) {
        this.records = records;
    }

    /**
     * Lists the records of the legal entity.
     *
     * @throws LegalEntityNotAuthorisedException when the user is not authorised for the legal entity (DEP-BR-002)
     * @throws InvalidAuditFilterException when the time range ends before it starts
     */
    @Transactional
    public RecordPage list(Caller caller, String legalEntityId, Filter filter, int page, int size) {
        caller.requireLegalEntity(legalEntityId);
        if (filter.from().isPresent()
                && filter.to().isPresent()
                && filter.to().get().isBefore(filter.from().get())) {
            throw new InvalidAuditFilterException("to", "The end of the time range is before its start");
        }
        return records.page(legalEntityId, filter, page, size);
    }
}
