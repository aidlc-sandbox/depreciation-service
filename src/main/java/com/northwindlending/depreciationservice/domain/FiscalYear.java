package com.northwindlending.depreciationservice.domain;

import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * The periods of one fiscal year of one legal entity: twelve with consecutive, non-overlapping dates covering the whole
 * year, and an optional period 13 that ends with period 12 (DEP-BR-036). Immutable: a change returns a new year.
 */
public final class FiscalYear {

    private static final int REGULAR_PERIODS = 12;

    private final String legalEntityId;
    private final int year;
    private final List<FiscalPeriod> periods;

    /** Validates the periods against DEP-BR-036. */
    public FiscalYear(String legalEntityId, int year, List<FiscalPeriod> periods) {
        this.legalEntityId = Objects.requireNonNull(legalEntityId, "legalEntityId");
        this.year = year;
        List<FiscalPeriod> sorted = new ArrayList<>(Objects.requireNonNull(periods, "periods"));
        sorted.sort(Comparator.comparingInt(FiscalPeriod::number));
        checkNumbers(sorted);
        checkDates(sorted);
        this.periods = List.copyOf(sorted);
    }

    private void checkNumbers(List<FiscalPeriod> sorted) {
        boolean valid = sorted.size() == REGULAR_PERIODS || sorted.size() == REGULAR_PERIODS + 1;
        for (int i = 0; i < sorted.size() && valid; i++) {
            valid = sorted.get(i).number() == i + 1
                    && sorted.get(i).legalEntityId().equals(legalEntityId)
                    && sorted.get(i).fiscalYear() == year;
        }
        if (!valid) {
            throw new InvalidFiscalYearException(
                    "periods", "A fiscal year has periods 1 to 12 and optionally period 13, once each.");
        }
    }

    private static void checkDates(List<FiscalPeriod> sorted) {
        for (int i = 1; i < REGULAR_PERIODS; i++) {
            LocalDate expectedStart = sorted.get(i - 1).endDate().plusDays(1);
            if (!sorted.get(i).startDate().orElseThrow().equals(expectedStart)) {
                throw new InvalidFiscalYearException(
                        "periods", "Period " + (i + 1) + " does not start the day after period " + i + " ends.");
            }
        }
        boolean endsWithPeriod12 = sorted.size() == REGULAR_PERIODS
                || sorted.get(REGULAR_PERIODS)
                        .endDate()
                        .equals(sorted.get(REGULAR_PERIODS - 1).endDate());
        if (!endsWithPeriod12) {
            throw new InvalidFiscalYearException("periods", "Period 13 ends on another day than period 12.");
        }
    }

    /** The legal entity code. */
    public String legalEntityId() {
        return legalEntityId;
    }

    /** The fiscal year, as in {@code 2026}. */
    public int year() {
        return year;
    }

    /** The periods in ascending number: 1 to 12, then period 13 when the year has it. Unmodifiable. */
    public List<FiscalPeriod> periods() {
        return periods;
    }

    /**
     * The period 1 to 12 that contains the date (DEP-BR-037). Period 13 contains no date, so the last day of the year
     * is in period 12.
     */
    public Optional<FiscalPeriod> periodOf(LocalDate date) {
        Objects.requireNonNull(date, "date");
        return periods.stream().filter(p -> p.contains(date)).findFirst();
    }

    /** The same year with the status of period {@code number} changed at {@code changedAt}, in UTC (DEP-BR-038). */
    public FiscalYear withStatus(int number, PeriodStatus status, Instant changedAt) {
        if (periods.stream().noneMatch(p -> p.number() == number)) {
            throw new InvalidFiscalYearException("period", "Fiscal year " + year + " has no period " + number + ".");
        }
        List<FiscalPeriod> changed = periods.stream()
                .map(p -> p.number() == number ? p.withStatus(status, changedAt) : p)
                .toList();
        return new FiscalYear(legalEntityId, year, changed);
    }
}
