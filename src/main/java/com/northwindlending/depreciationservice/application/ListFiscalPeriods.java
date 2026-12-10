package com.northwindlending.depreciationservice.application;

import com.northwindlending.depreciationservice.domain.FiscalPeriod;
import com.northwindlending.depreciationservice.domain.FiscalYear;
import com.northwindlending.depreciationservice.domain.LegalEntityNotAuthorisedException;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.transaction.Transactional;
import java.util.List;
import java.util.Objects;
import java.util.Set;

/** The query that lists the periods of a legal entity and fiscal year with their dates and status (DEP-BR-036). */
@ApplicationScoped
public class ListFiscalPeriods {

    private final FiscalYears fiscalYears;

    /** Creates the query over the read model of the fiscal calendar. */
    public ListFiscalPeriods(FiscalYears fiscalYears) {
        this.fiscalYears = fiscalYears;
    }

    /**
     * Returns the periods of the fiscal year, empty when the year is unknown.
     *
     * @param authorisedLegalEntities the legal entities of the user, from the token (DEP-BR-002)
     * @throws LegalEntityNotAuthorisedException when the user is not authorised for the legal entity
     */
    @Transactional
    public List<FiscalPeriod> list(
            String legalEntityId, int fiscalYear, Set<String> authorisedLegalEntities, String correlationId) {
        Objects.requireNonNull(legalEntityId, "legalEntityId");
        Objects.requireNonNull(authorisedLegalEntities, "authorisedLegalEntities");
        if (!authorisedLegalEntities.contains(legalEntityId)) {
            throw new LegalEntityNotAuthorisedException(legalEntityId);
        }
        // Assumption Q6: a fiscal year that the calendar has not generated is answered with an empty list and 200,
        // because the Contract of listFiscalPeriods has no 404.
        return fiscalYears
                .get(legalEntityId, fiscalYear, correlationId)
                .map(FiscalYear::periods)
                .orElse(List.of());
    }
}
