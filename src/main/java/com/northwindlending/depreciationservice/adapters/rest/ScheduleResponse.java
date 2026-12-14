package com.northwindlending.depreciationservice.adapters.rest;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.northwindlending.depreciationservice.domain.Schedule;
import java.util.List;

/**
 * A schedule as the Contract's {@code Schedule} schema has it (DEP-3.2). Amounts are decimal strings with two decimals
 * and periods are written {@code YYYY-Pnn} (DEP-AD-010).
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record ScheduleResponse(String assetId, String currency, String plannedEndPeriod, List<YearResponse> years) {

    /** One fiscal year of the schedule. */
    public record YearResponse(
            int fiscalYear,
            List<SegmentResponse> yearAmounts,
            List<RowResponse> periods,
            String depreciationInYear,
            String accumulatedAtYearEnd,
            String netBookValueAtYearEnd) {}

    /** A segment of a year, with R, m and M (DEP-BR-017). */
    public record SegmentResponse(
            String firstPeriod,
            String lastPeriod,
            String remainingDepreciableAmountAtStart,
            int periodsInSegment,
            int remainingPeriods,
            String yearAmount,
            String periodAmount,
            String methodApplied,
            boolean switchedInSegment,
            String decliningBalanceYearAmount,
            String straightLineYearAmount) {}

    /** A period of a year. */
    public record RowResponse(
            String fiscalPeriod, String amount, String accumulatedDepreciation, String netBookValue, String status) {}

    /**
     * The schedule of the profile as the Schedule view shows it. Assumption Q3: a profile with no planned end period
     * (pending for want of parameters, or not depreciated) answers a schedule without {@code plannedEndPeriod}, although
     * the Contract lists it as required, as its {@code Profile} answers none, and with no years.
     */
    static ScheduleResponse of(String assetId, String currency, Schedule schedule) {
        return new ScheduleResponse(
                assetId,
                currency,
                schedule.plannedEndPeriod().map(Object::toString).orElse(null),
                schedule.years().stream().map(ScheduleResponse::year).toList());
    }

    private static YearResponse year(Schedule.Year year) {
        return new YearResponse(
                year.fiscalYear(),
                year.segments().stream().map(ScheduleResponse::segment).toList(),
                year.periods().stream().map(ScheduleResponse::row).toList(),
                DecimalText.amount(year.depreciationInYear()),
                DecimalText.amount(year.accumulatedAtYearEnd()),
                DecimalText.amount(year.netBookValueAtYearEnd()));
    }

    private static SegmentResponse segment(Schedule.Segment segment) {
        return new SegmentResponse(
                segment.firstPeriod().toString(),
                segment.lastPeriod().toString(),
                DecimalText.amount(segment.remainingDepreciableAmountAtStart()),
                segment.periodsInSegment(),
                segment.remainingPeriods(),
                DecimalText.amount(segment.yearAmount()),
                DecimalText.amount(segment.periodAmount()),
                segment.methodApplied().name(),
                segment.switchedInSegment(),
                segment.decliningBalanceYearAmount() == null
                        ? null
                        : DecimalText.amount(segment.decliningBalanceYearAmount()),
                segment.straightLineYearAmount() == null ? null : DecimalText.amount(segment.straightLineYearAmount()));
    }

    private static RowResponse row(Schedule.Row row) {
        return new RowResponse(
                row.period().toString(),
                DecimalText.amount(row.amount()),
                DecimalText.amount(row.accumulatedDepreciation()),
                DecimalText.amount(row.netBookValue()),
                row.status().name());
    }
}
