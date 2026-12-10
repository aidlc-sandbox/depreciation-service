package com.northwindlending.depreciationservice.domain;

import java.time.Instant;
import java.time.LocalDate;
import java.util.Objects;
import java.util.Optional;

/**
 * One period of a fiscal year of a legal entity, with its dates and status (DEP-BR-036, DEP-BR-038). Business dates are
 * calendar dates without time and the time of a status change is an instant in UTC (DEP-BR-123). Period 13 has no start
 * date of its own.
 */
public final class FiscalPeriod {

    /** The optional year-end adjustment period. */
    public static final int ADJUSTMENT_PERIOD = 13;

    private final String legalEntityId;
    private final int fiscalYear;
    private final int number;
    private final LocalDate start;
    private final LocalDate end;
    private final PeriodStatus status;
    private final Instant statusChangedAt;

    private FiscalPeriod(
            String legalEntityId,
            int fiscalYear,
            int number,
            LocalDate start,
            LocalDate end,
            PeriodStatus status,
            Instant statusChangedAt) {
        this.legalEntityId = Objects.requireNonNull(legalEntityId, "legalEntityId");
        this.fiscalYear = fiscalYear;
        if (number < 1 || number > ADJUSTMENT_PERIOD) {
            throw new InvalidFiscalYearException("period", "Period " + number + " is not between 1 and 13.");
        }
        this.number = number;
        this.end = Objects.requireNonNull(end, "end");
        if (number == ADJUSTMENT_PERIOD && start != null) {
            throw new InvalidFiscalYearException("startDate", "Period 13 has no start date of its own.");
        }
        if (number != ADJUSTMENT_PERIOD && (start == null || start.isAfter(end))) {
            throw new InvalidFiscalYearException("startDate", "Period " + number + " has no valid start date.");
        }
        this.start = start;
        this.status = Objects.requireNonNull(status, "status");
        this.statusChangedAt = statusChangedAt;
    }

    /**
     * A period 1 to 12 (or a period 13 that wrongly has a start date, which is refused), with its first and last day.
     */
    public static FiscalPeriod of(
            String legalEntityId, int fiscalYear, int number, LocalDate start, LocalDate end, PeriodStatus status) {
        return new FiscalPeriod(legalEntityId, fiscalYear, number, start, end, status, null);
    }

    /** A period without a start date of its own: period 13, which shares the end date of period 12. */
    public static FiscalPeriod withoutStartDate(
            String legalEntityId, int fiscalYear, int number, LocalDate end, PeriodStatus status) {
        return new FiscalPeriod(legalEntityId, fiscalYear, number, null, end, status, null);
    }

    /** The same period as it was stored, with the time of its last status change. */
    public FiscalPeriod recordedAt(Instant changedAt) {
        return new FiscalPeriod(legalEntityId, fiscalYear, number, start, end, status, changedAt);
    }

    /** The same period with another status, changed at the given instant (UTC). */
    public FiscalPeriod withStatus(PeriodStatus newStatus, Instant changedAt) {
        Objects.requireNonNull(changedAt, "changedAt");
        return new FiscalPeriod(legalEntityId, fiscalYear, number, start, end, newStatus, changedAt);
    }

    /** The legal entity code. */
    public String legalEntityId() {
        return legalEntityId;
    }

    /** The fiscal year. */
    public int fiscalYear() {
        return fiscalYear;
    }

    /** The period number, 1 to 13. */
    public int number() {
        return number;
    }

    /** The first day; none for period 13. */
    public Optional<LocalDate> startDate() {
        return Optional.ofNullable(start);
    }

    /** The last day. */
    public LocalDate endDate() {
        return end;
    }

    /** The status. */
    public PeriodStatus status() {
        return status;
    }

    /** When the status last changed, in UTC; none while it is the status the period was announced with. */
    public Optional<Instant> statusChangedAt() {
        return Optional.ofNullable(statusChangedAt);
    }

    /** Whether this regular period (1 to 12) contains the date. */
    boolean contains(LocalDate date) {
        return start != null && !date.isBefore(start) && !date.isAfter(end);
    }
}
