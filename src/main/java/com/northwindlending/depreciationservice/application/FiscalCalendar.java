package com.northwindlending.depreciationservice.application;

import com.northwindlending.depreciationservice.domain.FiscalYear;
import java.util.Optional;

/** The port to the Fiscal Calendar, the source of truth of the periods (DEP-AD-004); queries only (INT-002). */
public interface FiscalCalendar {

    /**
     * Returns the fiscal year of a legal entity with its periods, or nothing when the calendar has not generated it.
     *
     * @param correlationId the identifier of the business operation, passed on to the calendar (INT-007)
     */
    Optional<FiscalYear> fiscalYear(String legalEntityId, int year, String correlationId);
}
