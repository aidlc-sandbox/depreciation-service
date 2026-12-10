package com.northwindlending.depreciationservice.adapters.client;

import com.northwindlending.depreciationservice.application.FiscalCalendar;
import com.northwindlending.depreciationservice.domain.FiscalPeriod;
import com.northwindlending.depreciationservice.domain.FiscalYear;
import com.northwindlending.depreciationservice.domain.PeriodRef;
import com.northwindlending.depreciationservice.domain.PeriodStatus;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.ws.rs.ProcessingException;
import jakarta.ws.rs.WebApplicationException;
import java.time.LocalDate;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import org.eclipse.microprofile.faulttolerance.CircuitBreaker;
import org.eclipse.microprofile.faulttolerance.Retry;
import org.eclipse.microprofile.faulttolerance.Timeout;
import org.eclipse.microprofile.rest.client.inject.RestClient;

/**
 * Reads the fiscal years of the Fiscal Calendar over its REST interface, with timeout, retry and circuit breaker
 * (INT-008). It makes queries only (INT-002).
 */
@ApplicationScoped
public class RestFiscalCalendar implements FiscalCalendar {

    private static final int NOT_FOUND = 404;

    private final FiscalCalendarApi api;

    RestFiscalCalendar(@RestClient FiscalCalendarApi api) {
        this.api = api;
    }

    @Override
    @Timeout(2000)
    @Retry(maxRetries = 2, delay = 200, jitter = 100, retryOn = FiscalCalendarUnavailableException.class)
    @CircuitBreaker
    public Optional<FiscalYear> fiscalYear(String legalEntityId, int year, String correlationId) {
        try {
            return Optional.of(toDomain(api.fiscalYear(legalEntityId, year, correlationId)));
        } catch (WebApplicationException e) {
            if (e.getResponse().getStatus() == NOT_FOUND) {
                return Optional.empty();
            }
            throw new FiscalCalendarUnavailableException("The Fiscal Calendar answered an error", e);
        } catch (ProcessingException e) {
            throw new FiscalCalendarUnavailableException("The Fiscal Calendar could not be reached", e);
        }
    }

    @Override
    @Timeout(2000)
    @Retry(maxRetries = 2, delay = 200, jitter = 100, retryOn = FiscalCalendarUnavailableException.class)
    @CircuitBreaker
    public Optional<LocalDate> earliestOpenPeriodStart(String legalEntityId, String correlationId) {
        try {
            // Assumption Q1: "open" in DEP-BR-033 is a period that still accepts postings, so a period in closing
            // counts
            // (DEP-BR-038); the calendar is asked, since the read model holds only the years loaded so far.
            return api.periodsByStatus(legalEntityId, List.of("OPEN", "CLOSING"), correlationId).items().stream()
                    .filter(period -> period.periodNumber() != FiscalPeriod.ADJUSTMENT_PERIOD)
                    .map(FiscalCalendarApi.PeriodByStatus::startDate)
                    .min(Comparator.naturalOrder());
        } catch (WebApplicationException e) {
            if (e.getResponse().getStatus() == NOT_FOUND) {
                return Optional.empty();
            }
            throw new FiscalCalendarUnavailableException("The Fiscal Calendar answered an error", e);
        } catch (ProcessingException e) {
            throw new FiscalCalendarUnavailableException("The Fiscal Calendar could not be reached", e);
        }
    }

    @Override
    @Timeout(2000)
    @Retry(maxRetries = 2, delay = 200, jitter = 100, retryOn = FiscalCalendarUnavailableException.class)
    @CircuitBreaker
    public Optional<PeriodRef> earliestOpenPeriod(String legalEntityId, String correlationId) {
        try {
            // The same reading of "open" as for the parameters (Assumption Q1 above); a period 13 counts, since a
            // mapping is valid from a period, not from a date.
            return api.periodsByStatus(legalEntityId, List.of("OPEN", "CLOSING"), correlationId).items().stream()
                    .map(period -> new PeriodRef(period.fiscalYear(), period.periodNumber()))
                    .min(Comparator.naturalOrder());
        } catch (WebApplicationException e) {
            if (e.getResponse().getStatus() == NOT_FOUND) {
                return Optional.empty();
            }
            throw new FiscalCalendarUnavailableException("The Fiscal Calendar answered an error", e);
        } catch (ProcessingException e) {
            throw new FiscalCalendarUnavailableException("The Fiscal Calendar could not be reached", e);
        }
    }

    private static FiscalYear toDomain(FiscalCalendarApi.FiscalYearResponse response) {
        List<FiscalPeriod> periods = response.periods().stream()
                .map(period -> toDomain(response, period))
                .toList();
        return new FiscalYear(response.legalEntityId(), response.fiscalYear(), periods);
    }

    private static FiscalPeriod toDomain(
            FiscalCalendarApi.FiscalYearResponse year, FiscalCalendarApi.PeriodResponse period) {
        PeriodStatus status = PeriodStatus.valueOf(period.status());
        // Period 13 has no dates of its own (DEP-BR-036): the calendar's start date, equal to its end date, is dropped.
        return period.periodNumber() == FiscalPeriod.ADJUSTMENT_PERIOD
                ? FiscalPeriod.withoutStartDate(
                        year.legalEntityId(), year.fiscalYear(), period.periodNumber(), period.endDate(), status)
                : FiscalPeriod.of(
                        year.legalEntityId(),
                        year.fiscalYear(),
                        period.periodNumber(),
                        period.startDate(),
                        period.endDate(),
                        status);
    }
}
