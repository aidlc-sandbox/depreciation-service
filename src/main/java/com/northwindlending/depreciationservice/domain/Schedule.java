package com.northwindlending.depreciationservice.domain;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * The schedule of a profile (DEP-3.2): the periods from the period of entry into service up to the planned end period,
 * grouped by fiscal year, each year made of segments (DEP-BR-016). Immutable. Only the straight-line method is
 * calculated here (DEP-5.3, DEP-6.2); every period is projected, since no run has posted yet.
 *
 * @param plannedEnd the planned end period, null for a profile that has none
 * @param years the fiscal years with their periods; none for a profile that is not depreciated
 */
public record Schedule(PeriodRef plannedEnd, List<Year> years) {

    private static final int LAST_PERIOD = 12;

    /** The method whose year amount a segment uses (DEP-BR-015). */
    public enum MethodApplied {
        STRAIGHT_LINE
    }

    /** Whether a period is posted, calculated or projected; every period is projected until a run has posted. */
    public enum Status {
        PROJECTED
    }

    /**
     * A segment (DEP-BR-016, DEP-BR-017).
     *
     * @param remainingDepreciableAmountAtStart R
     * @param periodsInSegment m
     * @param remainingPeriods M
     * @param yearAmount the year amount rounded half-up (DEP-BR-021)
     * @param periodAmount the year amount divided by m, rounded half-up (DEP-BR-022)
     */
    public record Segment(
            PeriodRef firstPeriod,
            PeriodRef lastPeriod,
            BigDecimal remainingDepreciableAmountAtStart,
            int periodsInSegment,
            int remainingPeriods,
            BigDecimal yearAmount,
            BigDecimal periodAmount,
            MethodApplied methodApplied) {}

    /** One period with its amount, the accumulated depreciation and the NBV at its end. */
    public record Row(
            PeriodRef period,
            BigDecimal amount,
            BigDecimal accumulatedDepreciation,
            BigDecimal netBookValue,
            Status status) {}

    /** One fiscal year with its subtotals. */
    public record Year(
            int fiscalYear,
            List<Segment> segments,
            List<Row> periods,
            BigDecimal depreciationInYear,
            BigDecimal accumulatedAtYearEnd,
            BigDecimal netBookValueAtYearEnd) {}

    /** The planned end period, empty for a profile that has none. */
    public Optional<PeriodRef> plannedEndPeriod() {
        return Optional.ofNullable(plannedEnd);
    }

    /** A schedule with no periods. */
    static Schedule withoutPeriods(PeriodRef plannedEnd) {
        return new Schedule(plannedEnd, List.of());
    }

    /**
     * The straight-line schedule of a profile (DEP-BR-018, DEP-BR-021 to DEP-BR-025, DEP-BR-027, DEP-BR-030). The first
     * fiscal year is one segment bearing half the depreciable base divided by the useful life; each later fiscal year
     * is a segment of R times m divided by M, where R is the base less what the schedule has depreciated so far.
     */
    static Schedule straightLine(
            BigDecimal base, BigDecimal cost, int usefulLife, PeriodRef start, PeriodRef plannedEnd) {
        List<Year> years = new ArrayList<>();
        BigDecimal accumulated = BigDecimal.ZERO.setScale(2);
        for (int fiscalYear = start.fiscalYear(); fiscalYear <= plannedEnd.fiscalYear(); fiscalYear++) {
            int first = fiscalYear == start.fiscalYear() ? start.number() : 1;
            int last = fiscalYear == plannedEnd.fiscalYear() ? plannedEnd.number() : LAST_PERIOD;
            int periods = last - first + 1;
            int remainingPeriods =
                    (plannedEnd.fiscalYear() - fiscalYear) * LAST_PERIOD + plannedEnd.number() - first + 1;
            BigDecimal remaining = base.subtract(accumulated);
            BigDecimal yearAmount = fiscalYear == start.fiscalYear()
                    ? base.divide(BigDecimal.valueOf(2L * usefulLife), 2, RoundingMode.HALF_UP)
                    : remaining
                            .multiply(BigDecimal.valueOf(periods))
                            .divide(BigDecimal.valueOf(remainingPeriods), 2, RoundingMode.HALF_UP);
            BigDecimal periodAmount = yearAmount.divide(BigDecimal.valueOf(periods), 2, RoundingMode.HALF_UP);
            List<Row> rows = new ArrayList<>();
            BigDecimal inYear = BigDecimal.ZERO.setScale(2);
            for (int number = first; number <= last; number++) {
                BigDecimal left = base.subtract(accumulated);
                boolean plannedEndPeriod = fiscalYear == plannedEnd.fiscalYear() && number == plannedEnd.number();
                BigDecimal amount = plannedEndPeriod ? left : periodAmount.min(left);
                accumulated = accumulated.add(amount);
                inYear = inYear.add(amount);
                rows.add(new Row(
                        new PeriodRef(fiscalYear, number),
                        amount,
                        accumulated,
                        cost.subtract(accumulated),
                        Status.PROJECTED));
            }
            Segment segment = new Segment(
                    new PeriodRef(fiscalYear, first),
                    new PeriodRef(fiscalYear, last),
                    remaining,
                    periods,
                    remainingPeriods,
                    yearAmount,
                    periodAmount,
                    MethodApplied.STRAIGHT_LINE);
            years.add(new Year(
                    fiscalYear, List.of(segment), List.copyOf(rows), inYear, accumulated, cost.subtract(accumulated)));
        }
        return new Schedule(plannedEnd, List.copyOf(years));
    }
}
