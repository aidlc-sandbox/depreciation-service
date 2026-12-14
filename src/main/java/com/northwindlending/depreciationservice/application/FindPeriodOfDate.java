package com.northwindlending.depreciationservice.application;

import com.northwindlending.depreciationservice.domain.FiscalPeriod;
import com.northwindlending.depreciationservice.domain.FiscalYearRepository;
import com.northwindlending.depreciationservice.domain.PeriodRef;
import jakarta.enterprise.context.ApplicationScoped;
import java.time.LocalDate;
import java.util.Optional;

/** The query that resolves the period that contains a calendar date, from the read model (DEP-BR-037, DEP-AD-004). */
@ApplicationScoped
public class FindPeriodOfDate {

    private final FiscalYearRepository repository;
    private final FiscalYears fiscalYears;

    /** Creates the query over the repository of the read model, and the read model that loads a missing year. */
    public FindPeriodOfDate(FiscalYearRepository repository, FiscalYears fiscalYears) {
        this.repository = repository;
        this.fiscalYears = fiscalYears;
    }

    /** Returns the period 1 to 12 of the legal entity that contains the date, or nothing when none is known. */
    public Optional<FiscalPeriod> find(String legalEntityId, LocalDate date) {
        return repository.findPeriodContaining(legalEntityId, date);
    }

    /**
     * Returns the period that contains the date, asking the Fiscal Calendar for the fiscal year once when the read model
     * has no period for it (DEP-AD-004); nothing when the calendar has none either.
     *
     * <p>Assumption Q6 of DEP-E02-S01: a fiscal year is named by the calendar year in which it starts, so the year of a
     * date is that of the date or the one before; the calendar is asked for those two, in that order.
     */
    public Optional<PeriodRef> resolve(String legalEntityId, LocalDate date, String correlationId) {
        Optional<FiscalPeriod> known = find(legalEntityId, date);
        for (int year = date.getYear(); known.isEmpty() && year >= date.getYear() - 1; year--) {
            fiscalYears.get(legalEntityId, year, correlationId);
            known = find(legalEntityId, date);
        }
        return known.map(period -> new PeriodRef(period.fiscalYear(), period.number()));
    }
}
