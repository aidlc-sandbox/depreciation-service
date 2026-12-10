package com.northwindlending.depreciationservice.application;

import com.northwindlending.depreciationservice.domain.FiscalPeriod;
import com.northwindlending.depreciationservice.domain.FiscalYearRepository;
import jakarta.enterprise.context.ApplicationScoped;
import java.time.LocalDate;
import java.util.Optional;

/** The query that resolves the period that contains a calendar date, from the read model (DEP-BR-037, DEP-AD-004). */
@ApplicationScoped
public class FindPeriodOfDate {

    private final FiscalYearRepository repository;

    /** Creates the query over the repository of the read model. */
    public FindPeriodOfDate(FiscalYearRepository repository) {
        this.repository = repository;
    }

    /** Returns the period 1 to 12 of the legal entity that contains the date, or nothing when none is known. */
    public Optional<FiscalPeriod> find(String legalEntityId, LocalDate date) {
        return repository.findPeriodContaining(legalEntityId, date);
    }
}
