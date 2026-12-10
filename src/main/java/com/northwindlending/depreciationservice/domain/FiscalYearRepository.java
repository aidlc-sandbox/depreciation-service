package com.northwindlending.depreciationservice.domain;

import java.time.LocalDate;
import java.util.Optional;

/** Where the read model of the fiscal calendar is kept; the persistence adapter implements it (COD-002, COD-005). */
public interface FiscalYearRepository {

    /** Returns the fiscal year of a legal entity, if the read model has it. */
    Optional<FiscalYear> find(String legalEntityId, int year);

    /** Stores the fiscal year, replacing the periods the read model held for it. */
    void save(FiscalYear fiscalYear);

    /** Returns the period 1 to 12 of the legal entity that contains the date, if the read model has one. */
    Optional<FiscalPeriod> findPeriodContaining(String legalEntityId, LocalDate date);
}
