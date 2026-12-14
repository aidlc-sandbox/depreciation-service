package com.northwindlending.depreciationservice.domain;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.northwindlending.depreciationservice.domain.Schedule.MethodApplied;
import com.northwindlending.depreciationservice.domain.Schedule.Row;
import com.northwindlending.depreciationservice.domain.Schedule.Segment;
import com.northwindlending.depreciationservice.domain.Schedule.Year;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.stream.Stream;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** What the domain decides for the schedule of a declining-balance profile, without the framework (DEP-5.4, DEP-6.2). */
class DecliningBalanceScheduleTest {

    private static final Instant NOW = Instant.parse("2026-05-12T08:00:00Z");
    private static final BigDecimal THRESHOLD = new BigDecimal("500.00");

    private static DepreciationProfile profile(
            String cost, String residualPercentage, int life, String rate, String inService, String period) {
        Capitalisation notice = new Capitalisation(
                "FA-00050302",
                "LE01",
                "A delivery van",
                "VEHI",
                new BigDecimal(cost),
                "EUR",
                LocalDate.parse(inService),
                "CC-4100",
                "SITE-1",
                1);
        CategoryParameters parameters = CategoryParameters.of(
                "DB", BigDecimal.valueOf(life), new BigDecimal(rate), new BigDecimal(residualPercentage), false);
        return DepreciationProfile.create(notice, parameters, true, PeriodRef.parse(period), THRESHOLD, NOW);
    }

    private static DepreciationProfile deliveryVan() {
        return profile("25000.00", "5", 5, "40", "2025-04-15", "2025-P04");
    }

    private static Year year(Schedule schedule, int fiscalYear) {
        return schedule.years().stream()
                .filter(year -> year.fiscalYear() == fiscalYear)
                .findFirst()
                .orElseThrow();
    }

    private static List<String> text(Stream<BigDecimal> amounts) {
        return amounts.map(BigDecimal::toPlainString).toList();
    }

    private static Segment segment(Schedule schedule, int fiscalYear) {
        return year(schedule, fiscalYear).segments().get(0);
    }

    @Test
    @DisplayName(
            "DEP-BR-027, DEP-BR-019, DEP-BR-020, DEP-BR-022, DEP-BR-023, DEP-EX-03 the delivery van year by year (DEP-E02-S03 AC1)")
    void theDeliveryVanYearByYear_DEP_BR_027_DEP_BR_019_DEP_BR_020_DEP_BR_022_DEP_BR_023_DEP_EX_03() {
        Schedule schedule = deliveryVan().schedule();

        assertEquals(PeriodRef.parse("2030-P06"), schedule.plannedEndPeriod().orElseThrow());
        assertEquals(9, year(schedule, 2025).periods().size());
        assertEquals(6, year(schedule, 2030).periods().size());
        assertEquals(
                List.of("23750.00", "18999.98", "11400.02", "6840.02", "4104.02", "1368.02"),
                text(schedule.years().stream().map(y -> y.segments().get(0).remainingDepreciableAmountAtStart())));
        assertEquals(
                List.of("4750.00", "7599.99", "4560.01", "2736.01", "2736.01", "1368.02"),
                text(schedule.years().stream().map(y -> y.segments().get(0).yearAmount())));
        assertEquals(
                List.of("527.78", "633.33", "380.00", "228.00", "228.00", "228.00"),
                text(schedule.years().stream().map(y -> y.segments().get(0).periodAmount())));
        assertEquals(
                List.of("4750.02", "7599.96", "4560.00", "2736.00", "2736.00", "1368.02"),
                text(schedule.years().stream().map(Year::depreciationInYear)));
        assertEquals(
                List.of("4750.02", "12349.98", "16909.98", "19645.98", "22381.98", "23750.00"),
                text(schedule.years().stream().map(Year::accumulatedAtYearEnd)));
        assertEquals(
                List.of("20249.98", "12650.02", "8090.02", "5354.02", "2618.02", "1250.00"),
                text(schedule.years().stream().map(Year::netBookValueAtYearEnd)));
        assertEquals(
                List.of("228.00", "228.00", "228.00", "228.00", "228.00", "228.02"),
                text(year(schedule, 2030).periods().stream().map(Row::amount)));
    }

    @Test
    @DisplayName(
            "DEP-BR-020, DEP-EX-03 the methods applied, the amounts compared and the year of the switch (DEP-E02-S03 AC2)")
    void theMethodsAppliedAndTheAmountsCompared_DEP_BR_020_DEP_EX_03() {
        DepreciationProfile van = deliveryVan();
        Schedule schedule = van.schedule();

        assertEquals(
                List.of(
                        MethodApplied.DECLINING_BALANCE,
                        MethodApplied.DECLINING_BALANCE,
                        MethodApplied.DECLINING_BALANCE,
                        MethodApplied.DECLINING_BALANCE,
                        MethodApplied.STRAIGHT_LINE_AFTER_SWITCH,
                        MethodApplied.STRAIGHT_LINE_AFTER_SWITCH),
                schedule.years().stream()
                        .map(y -> y.segments().get(0).methodApplied())
                        .toList());
        assertEquals(
                List.of(false, false, false, false, true, false),
                schedule.years().stream()
                        .map(y -> y.segments().get(0).switchedInSegment())
                        .toList());
        assertEquals(
                List.of("4750.00", "7599.99", "4560.01", "2736.01", "1641.61", "273.60"),
                text(schedule.years().stream().map(y -> y.segments().get(0).decliningBalanceYearAmount())));
        assertEquals(
                List.of("2375.00", "4222.22", "3257.15", "2736.01", "2736.01", "1368.02"),
                text(schedule.years().stream().map(y -> y.segments().get(0).straightLineYearAmount())));
        assertTrue(van.schedule().switchedToStraightLine());
        assertFalse(van.switchedToStraightLine());
    }

    @Test
    @DisplayName(
            "DEP-BR-020 later segments use the straight-line amount of their own R, m and M without comparing again (DEP-E02-S03 AC3)")
    void laterSegmentsKeepTheStraightLineAmount_DEP_BR_020() {
        Schedule schedule = deliveryVan().schedule();

        // 2030: the declining-balance amount (273.60) is far below, and the amount used is the straight-line one.
        assertEquals(new BigDecimal("1368.02"), segment(schedule, 2030).yearAmount());
        assertEquals(
                MethodApplied.STRAIGHT_LINE_AFTER_SWITCH,
                segment(schedule, 2030).methodApplied());
        // 2029: 4104.02 x 12 / 18 = 2736.0133, rounded to the straight-line amount.
        assertEquals(new BigDecimal("2736.01"), segment(schedule, 2029).yearAmount());
    }

    @Test
    @DisplayName(
            "DEP-BR-020 the comparison is made before rounding: higher straight-line switches, equal keeps declining balance (DEP-E02-S03 AC4)")
    void theComparisonIsMadeBeforeRounding_DEP_BR_020() {
        Schedule schedule = deliveryVan().schedule();

        // 2028: both are 2736.008 before rounding, so the declining-balance amount is kept.
        assertEquals(MethodApplied.DECLINING_BALANCE, segment(schedule, 2028).methodApplied());
        assertFalse(segment(schedule, 2028).switchedInSegment());
        // 2027: the declining-balance amount is the higher one before rounding.
        assertEquals(MethodApplied.DECLINING_BALANCE, segment(schedule, 2027).methodApplied());
        // 2029: the straight-line amount is the higher one, so the profile switches.
        assertEquals(
                MethodApplied.STRAIGHT_LINE_AFTER_SWITCH,
                segment(schedule, 2029).methodApplied());
        assertTrue(segment(schedule, 2029).switchedInSegment());
    }

    @Test
    @DisplayName("DEP-BR-022, DEP-BR-027, DEP-EX-04 the periods of the first fiscal year (DEP-E02-S03 AC5)")
    void thePeriodsOfTheFirstFiscalYear_DEP_BR_022_DEP_BR_027_DEP_EX_04() {
        Schedule schedule = deliveryVan().schedule();
        List<Row> periods = year(schedule, 2025).periods();

        assertEquals(
                List.of(
                        "2025-P04",
                        "2025-P05",
                        "2025-P06",
                        "2025-P07",
                        "2025-P08",
                        "2025-P09",
                        "2025-P10",
                        "2025-P11",
                        "2025-P12"),
                periods.stream().map(r -> r.period().toString()).toList());
        assertTrue(periods.stream().allMatch(r -> r.amount().equals(new BigDecimal("527.78"))));
        assertEquals(
                List.of(
                        "527.78", "1055.56", "1583.34", "2111.12", "2638.90", "3166.68", "3694.46", "4222.24",
                        "4750.02"),
                text(periods.stream().map(Row::accumulatedDepreciation)));
        assertEquals(
                List.of(
                        "24472.22",
                        "23944.44",
                        "23416.66",
                        "22888.88",
                        "22361.10",
                        "21833.32",
                        "21305.54",
                        "20777.76",
                        "20249.98"),
                text(periods.stream().map(Row::netBookValue)));
    }

    @Test
    @DisplayName(
            "DEP-BR-029, DEP-BR-027 a rate below one divided by the life switches from the first fiscal year (DEP-E02-S03 AC6)")
    void aLowRateSwitchesInTheFirstFiscalYear_DEP_BR_029_DEP_BR_027() {
        DepreciationProfile asset = profile("10000.00", "0", 5, "10", "2025-01-10", "2025-P01");
        Schedule schedule = asset.schedule();
        Segment first = segment(schedule, 2025);

        assertEquals(new BigDecimal("500.00"), first.decliningBalanceYearAmount());
        assertEquals(new BigDecimal("1000.00"), first.straightLineYearAmount());
        assertEquals(new BigDecimal("1000.00"), first.yearAmount());
        assertEquals(12, first.periodsInSegment());
        assertEquals(new BigDecimal("83.33"), first.periodAmount());
        assertEquals(MethodApplied.STRAIGHT_LINE_AFTER_SWITCH, first.methodApplied());
        assertTrue(first.switchedInSegment());
        assertEquals(new BigDecimal("999.96"), year(schedule, 2025).depreciationInYear());
        assertTrue(asset.schedule().switchedToStraightLine());
        assertEquals(
                0,
                schedule.years().stream()
                        .skip(1)
                        .filter(y -> y.segments().get(0).switchedInSegment())
                        .count());
    }

    @Test
    @DisplayName(
            "DEP-BR-016, DEP-BR-017, DEP-BR-025, DEP-BR-021, DEP-BR-024 segments state R, m, M and amounts, and no period exceeds what remains (DEP-E02-S03 AC7)")
    void
            segmentsStateTheirFiguresAndNothingExceedsWhatRemains_DEP_BR_016_DEP_BR_017_DEP_BR_025_DEP_BR_021_DEP_BR_024() {
        Schedule schedule = deliveryVan().schedule();

        Segment second = segment(schedule, 2026);
        assertEquals(new BigDecimal("18999.98"), second.remainingDepreciableAmountAtStart());
        assertEquals(12, second.periodsInSegment());
        assertEquals(54, second.remainingPeriods());
        assertEquals(new BigDecimal("7599.99"), second.yearAmount());
        assertEquals(new BigDecimal("633.33"), second.periodAmount());
        // The rounding difference of 2025 (4750.02 against 4750.00) is taken into R of 2026.
        assertEquals(
                new BigDecimal("18999.98"),
                schedule.years().get(1).segments().get(0).remainingDepreciableAmountAtStart());

        BigDecimal base = new BigDecimal("23750.00");
        BigDecimal accumulated = BigDecimal.ZERO;
        for (Row row :
                schedule.years().stream().flatMap(y -> y.periods().stream()).toList()) {
            assertTrue(
                    row.amount().compareTo(base.subtract(accumulated)) <= 0,
                    row.period().toString());
            accumulated = accumulated.add(row.amount());
            assertTrue(
                    row.netBookValue().compareTo(new BigDecimal("1250.00")) >= 0,
                    row.period().toString());
        }
    }

    @Test
    @DisplayName(
            "DEP-BR-015, DEP-BR-020 a declining-balance profile has switched at the latest in its last fiscal year (DEP-E02-S03 AC8)")
    void switchedAtTheLatestInTheLastYear_DEP_BR_015_DEP_BR_020() {
        for (String rate : List.of("40", "25", "1")) {
            DepreciationProfile asset = profile("9000.00", "10", 4, rate, "2025-06-01", "2025-P06");
            Schedule schedule = asset.schedule();
            Year last = schedule.years().get(schedule.years().size() - 1);

            assertTrue(
                    schedule.years().stream().anyMatch(y -> y.segments().get(0).switchedInSegment()), "rate " + rate);
            assertEquals(
                    MethodApplied.STRAIGHT_LINE_AFTER_SWITCH,
                    last.segments().get(0).methodApplied());
            assertEquals(new BigDecimal("900.00"), last.netBookValueAtYearEnd());
            assertTrue(asset.schedule().switchedToStraightLine());
        }
    }

    @Test
    @DisplayName("DEP-BR-015 a straight-line profile compares nothing and has not switched")
    void aStraightLineProfileHasNoComparison_DEP_BR_015() {
        Capitalisation notice = new Capitalisation(
                "FA-00000009",
                "LE01",
                "A machine",
                "MACH",
                new BigDecimal("12000.00"),
                "EUR",
                LocalDate.parse("2025-03-10"),
                "CC-4100",
                "SITE-1",
                1);
        DepreciationProfile asset = DepreciationProfile.create(
                notice,
                CategoryParameters.of("SL", BigDecimal.valueOf(5), null, BigDecimal.ZERO, false),
                true,
                PeriodRef.parse("2025-P03"),
                THRESHOLD,
                NOW);

        Segment first = segment(asset.schedule(), 2025);
        assertNull(first.decliningBalanceYearAmount());
        assertNull(first.straightLineYearAmount());
        assertFalse(first.switchedInSegment());
        assertFalse(asset.switchedToStraightLine());
    }
}
