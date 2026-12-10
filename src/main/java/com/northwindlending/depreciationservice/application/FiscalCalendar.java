package com.northwindlending.depreciationservice.application;

import com.northwindlending.depreciationservice.domain.FiscalYear;
import com.northwindlending.depreciationservice.domain.PeriodRef;
import java.time.LocalDate;
import java.util.Optional;

/** The port to the Fiscal Calendar, the source of truth of the periods (DEP-AD-004); queries only (INT-002). */
public interface FiscalCalendar {

    /**
     * Returns the fiscal year of a legal entity with its periods, or nothing when the calendar has not generated it.
     *
     * @param correlationId the identifier of the business operation, passed on to the calendar (INT-007)
     */
    Optional<FiscalYear> fiscalYear(String legalEntityId, int year, String correlationId);

    /**
     * The first day of the earliest regular period (1 to 12) of the legal entity that still accepts postings, open or in
     * closing (DEP-BR-038), over every fiscal year the calendar has generated; nothing when there is none.
     *
     * @param correlationId the identifier of the business operation, passed on to the calendar (INT-007)
     */
    Optional<LocalDate> earliestOpenPeriodStart(String legalEntityId, String correlationId);

    /**
     * The earliest period of the legal entity that still accepts postings, open or in closing (DEP-BR-038), over every
     * fiscal year the calendar has generated, period 13 included; nothing when there is none.
     *
     * @param correlationId the identifier of the business operation, passed on to the calendar (INT-007)
     */
    Optional<PeriodRef> earliestOpenPeriod(String legalEntityId, String correlationId);
}
