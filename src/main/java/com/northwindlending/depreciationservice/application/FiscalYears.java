package com.northwindlending.depreciationservice.application;

import com.northwindlending.depreciationservice.domain.FiscalYear;
import com.northwindlending.depreciationservice.domain.FiscalYearRepository;
import jakarta.enterprise.context.ApplicationScoped;
import java.util.Optional;

/**
 * The read model of the fiscal calendar: the fiscal years held in the service's own schema, loaded from the Fiscal
 * Calendar when one is missing (DEP-AD-004).
 */
@ApplicationScoped
public class FiscalYears {

    private final FiscalYearRepository repository;
    private final FiscalCalendar calendar;

    /** Creates the read model over its repository and the calendar. */
    public FiscalYears(FiscalYearRepository repository, FiscalCalendar calendar) {
        this.repository = repository;
        this.calendar = calendar;
    }

    /** Returns the fiscal year from the read model, or from the calendar, which stores it; none if neither has it. */
    public Optional<FiscalYear> get(String legalEntityId, int year, String correlationId) {
        Optional<FiscalYear> held = repository.find(legalEntityId, year);
        if (held.isPresent()) {
            return held;
        }
        // Assumption Q2: the notice carries no dates, so a fiscal year is loaded from the calendar when it is first
        // needed (a view, a notice or a date lookup), not at start-up and by the daily refresh of DEP-AD-004, which no
        // story needs yet.
        Optional<FiscalYear> loaded = calendar.fiscalYear(legalEntityId, year, correlationId);
        loaded.ifPresent(repository::save);
        return loaded;
    }
}
