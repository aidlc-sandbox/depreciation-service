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
        STRAIGHT_LINE,
        DECLINING_BALANCE,
        STRAIGHT_LINE_AFTER_SWITCH,
        LOW_VALUE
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
     * @param switchedInSegment whether the profile switched to straight-line at the start of this segment (DEP-BR-020)
     * @param decliningBalanceYearAmount the declining-balance amount compared, rounded; null unless method {@code DB}
     * @param straightLineYearAmount the straight-line amount compared, rounded; null unless method {@code DB}
     */
    public record Segment(
            PeriodRef firstPeriod,
            PeriodRef lastPeriod,
            BigDecimal remainingDepreciableAmountAtStart,
            int periodsInSegment,
            int remainingPeriods,
            BigDecimal yearAmount,
            BigDecimal periodAmount,
            MethodApplied methodApplied,
            boolean switchedInSegment,
            BigDecimal decliningBalanceYearAmount,
            BigDecimal straightLineYearAmount) {}

    /** What a method decides for one segment: its year amount, how it was reached and what was compared. */
    private record Decision(
            BigDecimal yearAmount,
            MethodApplied methodApplied,
            boolean switched,
            BigDecimal decliningBalance,
            BigDecimal straightLine) {}

    /** Decides the year amount of each segment, in order, from its R, m and M. */
    private interface Method {
        Decision decide(boolean firstYear, BigDecimal remaining, int periods, int remainingPeriods);
    }

    /** Whether a profile switched to straight-line in some segment of the schedule (DEP-BR-020). */
    public boolean switchedToStraightLine() {
        return years.stream().flatMap(year -> year.segments().stream()).anyMatch(Segment::switchedInSegment);
    }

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
        Method straightLine = (firstYear, remaining, periods, remainingPeriods) -> new Decision(
                round(straightLineAmount(base, usefulLife, firstYear, remaining, periods, remainingPeriods)),
                MethodApplied.STRAIGHT_LINE,
                false,
                null,
                null);
        return calculate(base, cost, start, plannedEnd, straightLine);
    }

    /**
     * The declining-balance schedule of a profile (DEP-BR-019, DEP-BR-020, DEP-BR-029). At the start of each segment the
     * declining-balance and the straight-line amounts are compared before rounding; the straight-line amount is taken
     * when it is higher, and from then on for every later segment without comparing again. In the first fiscal year
     * half of each full annual amount is compared (DEP-BR-029). Rounding, allocation and limits are those of the
     * straight-line schedule.
     *
     * @param rate the declining-balance rate in percent
     */
    static Schedule decliningBalance(
            BigDecimal base, BigDecimal cost, int usefulLife, BigDecimal rate, PeriodRef start, PeriodRef plannedEnd) {
        boolean[] switched = {false};
        Method decliningBalance = (firstYear, remaining, periods, remainingPeriods) -> {
            Ratio declining = firstYear
                    ? new Ratio(base.multiply(rate), HALF_YEAR_PERCENT)
                    : new Ratio(
                            remaining.multiply(rate).multiply(BigDecimal.valueOf(periods)),
                            BigDecimal.valueOf(100L * LAST_PERIOD));
            Ratio straight = straightLineAmount(base, usefulLife, firstYear, remaining, periods, remainingPeriods);
            boolean switchNow = !switched[0] && straight.compareTo(declining) > 0;
            boolean useStraightLine = switched[0] || switchNow;
            switched[0] = useStraightLine;
            return new Decision(
                    round(useStraightLine ? straight : declining),
                    useStraightLine ? MethodApplied.STRAIGHT_LINE_AFTER_SWITCH : MethodApplied.DECLINING_BALANCE,
                    switchNow,
                    round(declining),
                    round(straight));
        };
        return calculate(base, cost, start, plannedEnd, decliningBalance);
    }

    /**
     * The schedule of a low-value profile (DEP-BR-097): one period, the period of entry into service, bearing the whole
     * cost. The half-year convention, the planned end period of the useful life and the allocation of the first-year
     * amount do not apply (DEP-BR-027, DEP-BR-028, DEP-BR-030), so the segment is one period long and its year amount
     * is the base itself. The residual value is zero, so the base is the cost.
     */
    static Schedule lowValue(BigDecimal base, BigDecimal cost, PeriodRef inServicePeriod) {
        Method wholeCost = (firstYear, remaining, periods, remainingPeriods) ->
                new Decision(remaining, MethodApplied.LOW_VALUE, false, null, null);
        return calculate(base, cost, inServicePeriod, inServicePeriod, wholeCost);
    }

    private static final BigDecimal HALF_YEAR_PERCENT = BigDecimal.valueOf(200);

    /** A number as a numerator over a denominator, so that two amounts are compared before any rounding (DEP-BR-020). */
    private record Ratio(BigDecimal numerator, BigDecimal denominator) {

        int compareTo(Ratio other) {
            return numerator.multiply(other.denominator).compareTo(other.numerator.multiply(denominator));
        }
    }

    private static BigDecimal round(Ratio amount) {
        return amount.numerator().divide(amount.denominator(), 2, RoundingMode.HALF_UP);
    }

    /** The straight-line year amount before rounding: half a year in the first fiscal year (DEP-BR-018, DEP-BR-027). */
    private static Ratio straightLineAmount(
            BigDecimal base,
            int usefulLife,
            boolean firstYear,
            BigDecimal remaining,
            int periods,
            int remainingPeriods) {
        return firstYear
                ? new Ratio(base, BigDecimal.valueOf(2L * usefulLife))
                : new Ratio(remaining.multiply(BigDecimal.valueOf(periods)), BigDecimal.valueOf(remainingPeriods));
    }

    private static Schedule calculate(
            BigDecimal base, BigDecimal cost, PeriodRef start, PeriodRef plannedEnd, Method method) {
        List<Year> years = new ArrayList<>();
        BigDecimal accumulated = BigDecimal.ZERO.setScale(2);
        for (int fiscalYear = start.fiscalYear(); fiscalYear <= plannedEnd.fiscalYear(); fiscalYear++) {
            int first = fiscalYear == start.fiscalYear() ? start.number() : 1;
            int last = fiscalYear == plannedEnd.fiscalYear() ? plannedEnd.number() : LAST_PERIOD;
            int periods = last - first + 1;
            int remainingPeriods =
                    (plannedEnd.fiscalYear() - fiscalYear) * LAST_PERIOD + plannedEnd.number() - first + 1;
            BigDecimal remaining = base.subtract(accumulated);
            Decision decision = method.decide(fiscalYear == start.fiscalYear(), remaining, periods, remainingPeriods);
            BigDecimal yearAmount = decision.yearAmount();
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
                    decision.methodApplied(),
                    decision.switched(),
                    decision.decliningBalance(),
                    decision.straightLine());
            years.add(new Year(
                    fiscalYear, List.of(segment), List.copyOf(rows), inYear, accumulated, cost.subtract(accumulated)));
        }
        return new Schedule(plannedEnd, List.copyOf(years));
    }
}
