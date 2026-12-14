package com.northwindlending.depreciationservice.domain;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.northwindlending.depreciationservice.domain.Schedule.Row;
import com.northwindlending.depreciationservice.domain.Schedule.Year;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.stream.Stream;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** What the domain decides for the schedule of a straight-line profile, without the framework (DEP-5, DEP-6). */
class StraightLineScheduleTest {

    private static final Instant NOW = Instant.parse("2026-05-12T08:00:00Z");
    private static final BigDecimal THRESHOLD = new BigDecimal("500.00");

    private static DepreciationProfile profile(
            String assetId, String cost, String residualPercentage, int life, String inService, String period) {
        Capitalisation notice = new Capitalisation(
                assetId,
                "LE01",
                "An asset",
                "MACH",
                new BigDecimal(cost),
                "EUR",
                LocalDate.parse(inService),
                "CC-4100",
                "SITE-1",
                1);
        CategoryParameters parameters =
                CategoryParameters.of("SL", BigDecimal.valueOf(life), null, new BigDecimal(residualPercentage), false);
        return DepreciationProfile.create(notice, parameters, true, PeriodRef.parse(period), THRESHOLD, NOW);
    }

    private static DepreciationProfile packagingMachine() {
        return profile("FA-00020417", "10000.00", "5", 7, "2025-08-20", "2025-P08");
    }

    private static Year year(Schedule schedule, int fiscalYear) {
        return schedule.years().stream()
                .filter(year -> year.fiscalYear() == fiscalYear)
                .findFirst()
                .orElseThrow();
    }

    private static Row row(Schedule schedule, String period) {
        PeriodRef wanted = PeriodRef.parse(period);
        return schedule.years().stream()
                .flatMap(year -> year.periods().stream())
                .filter(row -> row.period().equals(wanted))
                .findFirst()
                .orElseThrow();
    }

    private static List<String> text(Stream<BigDecimal> amounts) {
        return amounts.map(BigDecimal::toPlainString).toList();
    }

    @Test
    @DisplayName(
            "DEP-BR-018, DEP-BR-021, DEP-BR-022, DEP-BR-027, DEP-BR-026, DEP-BR-028, DEP-EX-01 straight-line without rounding differences (DEP-E02-S02 AC1)")
    void
            straightLineWithoutRoundingDifferences_DEP_BR_018_DEP_BR_021_DEP_BR_022_DEP_BR_027_DEP_BR_026_DEP_BR_028_DEP_EX_01() {
        Schedule schedule = profile("FA-00010231", "12000.00", "0", 5, "2025-03-10", "2025-P03")
                .schedule();

        assertEquals(PeriodRef.parse("2030-P06"), schedule.plannedEndPeriod().orElseThrow());
        assertEquals(
                List.of(2025, 2026, 2027, 2028, 2029, 2030),
                schedule.years().stream().map(Year::fiscalYear).toList());
        assertEquals(10, year(schedule, 2025).periods().size());
        assertEquals(
                PeriodRef.parse("2025-P03"),
                year(schedule, 2025).periods().get(0).period());
        assertEquals(6, year(schedule, 2030).periods().size());
        assertEquals(
                List.of("1200.00", "2400.00", "2400.00", "2400.00", "2400.00", "1200.00"),
                text(schedule.years().stream().map(Year::depreciationInYear)));
        assertEquals(
                List.of("1200.00", "3600.00", "6000.00", "8400.00", "10800.00", "12000.00"),
                text(schedule.years().stream().map(Year::accumulatedAtYearEnd)));
        assertEquals(
                List.of("10800.00", "8400.00", "6000.00", "3600.00", "1200.00", "0.00"),
                text(schedule.years().stream().map(Year::netBookValueAtYearEnd)));
        assertEquals(
                List.of("1200.00", "2400.00", "2400.00", "2400.00", "2400.00", "1200.00"),
                text(schedule.years().stream()
                        .map(year -> year.segments().get(0).yearAmount())));
        assertEquals(
                List.of("120.00", "200.00", "200.00", "200.00", "200.00", "200.00"),
                text(schedule.years().stream()
                        .map(year -> year.segments().get(0).periodAmount())));
    }

    @Test
    @DisplayName(
            "DEP-BR-021, DEP-BR-022, DEP-BR-023, DEP-BR-025, DEP-EX-02 straight-line with rounding, year by year (DEP-E02-S02 AC2)")
    void straightLineWithRoundingYearByYear_DEP_BR_021_DEP_BR_022_DEP_BR_023_DEP_BR_025_DEP_EX_02() {
        Schedule schedule = packagingMachine().schedule();

        assertEquals(PeriodRef.parse("2032-P06"), schedule.plannedEndPeriod().orElseThrow());
        assertEquals(
                List.of("678.57", "1357.15", "1357.14", "1357.12", "1357.13", "1357.16", "1357.13", "678.61"),
                text(schedule.years().stream()
                        .map(year -> year.segments().get(0).yearAmount())));
        assertEquals(
                List.of("678.55", "1357.20", "1357.20", "1357.08", "1357.08", "1357.20", "1357.08", "678.61"),
                text(schedule.years().stream().map(Year::depreciationInYear)));
        assertEquals(
                List.of("678.55", "2035.75", "3392.95", "4750.03", "6107.11", "7464.31", "8821.39", "9500.00"),
                text(schedule.years().stream().map(Year::accumulatedAtYearEnd)));
        assertEquals(
                List.of("9321.45", "7964.25", "6607.05", "5249.97", "3892.89", "2535.69", "1178.61", "500.00"),
                text(schedule.years().stream().map(Year::netBookValueAtYearEnd)));
    }

    @Test
    @DisplayName(
            "DEP-BR-022, DEP-BR-023, DEP-EX-02 the periods of the first and the last fiscal year, the last absorbing the difference (DEP-E02-S02 AC3)")
    void thePeriodsOfTheFirstAndTheLastYear_DEP_BR_022_DEP_BR_023_DEP_EX_02() {
        Schedule schedule = packagingMachine().schedule();

        assertEquals(
                List.of("135.71", "135.71", "135.71", "135.71", "135.71"),
                text(year(schedule, 2025).periods().stream().map(Row::amount)));
        assertEquals(
                List.of("135.71", "271.42", "407.13", "542.84", "678.55"),
                text(year(schedule, 2025).periods().stream().map(Row::accumulatedDepreciation)));
        assertEquals(
                List.of("9864.29", "9728.58", "9592.87", "9457.16", "9321.45"),
                text(year(schedule, 2025).periods().stream().map(Row::netBookValue)));
        assertEquals(
                List.of("113.10", "113.10", "113.10", "113.10", "113.10", "113.11"),
                text(year(schedule, 2032).periods().stream().map(Row::amount)));
        assertEquals(
                List.of("8934.49", "9047.59", "9160.69", "9273.79", "9386.89", "9500.00"),
                text(year(schedule, 2032).periods().stream().map(Row::accumulatedDepreciation)));
        assertEquals(new BigDecimal("500.00"), row(schedule, "2032-P06").netBookValue());
    }

    @Test
    @DisplayName("DEP-BR-016, DEP-BR-017, DEP-BR-018, DEP-EX-02 the segments state R, m and M (DEP-E02-S02 AC4)")
    void theSegmentsStateRMAndBigM_DEP_BR_016_DEP_BR_017_DEP_BR_018_DEP_EX_02() {
        Schedule schedule = packagingMachine().schedule();

        Schedule.Segment first = year(schedule, 2025).segments().get(0);
        assertEquals(PeriodRef.parse("2025-P08"), first.firstPeriod());
        assertEquals(PeriodRef.parse("2025-P12"), first.lastPeriod());
        assertEquals(5, first.periodsInSegment());
        assertEquals(new BigDecimal("678.57"), first.yearAmount());

        Schedule.Segment second = year(schedule, 2026).segments().get(0);
        assertEquals(new BigDecimal("8821.45"), second.remainingDepreciableAmountAtStart());
        assertEquals(12, second.periodsInSegment());
        assertEquals(78, second.remainingPeriods());
        assertEquals(new BigDecimal("1357.15"), second.yearAmount());
        assertEquals(new BigDecimal("113.10"), second.periodAmount());
        assertEquals(Schedule.MethodApplied.STRAIGHT_LINE, second.methodApplied());
    }

    @Test
    @DisplayName(
            "DEP-BR-025 the difference between the periods of a year and its year amount is taken into R of the next segment (DEP-E02-S02 AC5)")
    void theYearsRoundingDifferenceGoesIntoTheNextSegment_DEP_BR_025() {
        Schedule schedule = packagingMachine().schedule();

        assertEquals(new BigDecimal("1357.20"), year(schedule, 2026).depreciationInYear());
        assertEquals(
                new BigDecimal("1357.15"),
                year(schedule, 2026).segments().get(0).yearAmount());
        // R of 2027 is the base less what 2025 and 2026 really depreciated: 9500.00 - 2035.75.
        assertEquals(
                new BigDecimal("7464.25"),
                year(schedule, 2027).segments().get(0).remainingDepreciableAmountAtStart());
    }

    @Test
    @DisplayName(
            "DEP-BR-027, DEP-BR-030, DEP-BR-026, DEP-EX-05 the first-year amount is half a year whatever the date of entry into service (DEP-E02-S02 AC6)")
    void theFirstYearAmountIsHalfAYear_DEP_BR_027_DEP_BR_030_DEP_BR_026_DEP_EX_05() {
        Schedule january = profile("FA-00031001", "6000.00", "0", 5, "2025-01-02", "2025-P01")
                .schedule();
        Schedule december = profile("FA-00031002", "6000.00", "0", 5, "2025-12-30", "2025-P12")
                .schedule();

        assertEquals(
                PeriodRef.parse("2025-P01"),
                january.years().get(0).periods().get(0).period());
        assertEquals(12, year(january, 2025).periods().size());
        assertEquals(
                new BigDecimal("50.00"), year(january, 2025).periods().get(0).amount());
        assertEquals(
                PeriodRef.parse("2025-P12"),
                december.years().get(0).periods().get(0).period());
        assertEquals(1, year(december, 2025).periods().size());
        assertEquals(
                new BigDecimal("600.00"), year(december, 2025).periods().get(0).amount());
        for (Schedule schedule : List.of(january, december)) {
            assertEquals(new BigDecimal("600.00"), year(schedule, 2025).depreciationInYear());
            assertEquals(new BigDecimal("1200.00"), year(schedule, 2026).depreciationInYear());
            assertEquals(
                    PeriodRef.parse("2030-P06"), schedule.plannedEndPeriod().orElseThrow());
        }
    }

    @Test
    @DisplayName(
            "DEP-BR-024, DEP-BR-023 an asset of 0.01 depreciates 0.01 in its first period and nothing after (DEP-E02-S02 AC7)")
    void aCentIsDepreciatedOnceAndNeverExceeded_DEP_BR_024_DEP_BR_023() {
        Schedule schedule =
                profile("FA-00000001", "0.01", "0", 1, "2025-12-05", "2025-P12").schedule();

        assertEquals(new BigDecimal("0.01"), row(schedule, "2025-P12").amount());
        assertEquals(new BigDecimal("0.01"), row(schedule, "2025-P12").accumulatedDepreciation());
        List<Row> later = year(schedule, 2026).periods();
        assertEquals(6, later.size());
        assertTrue(later.stream().allMatch(row -> row.amount().signum() == 0));
        assertEquals(new BigDecimal("0.01"), year(schedule, 2026).accumulatedAtYearEnd());
    }

    @Test
    @DisplayName(
            "DEP-BR-024 no period amount exceeds the remaining depreciable amount at the start of its period (DEP-E02-S02 AC7)")
    void noPeriodExceedsTheRemainingAmount_DEP_BR_024() {
        for (String cost : List.of("0.01", "0.05", "1.00", "7.77", "100.03", "9999.99")) {
            for (int life : List.of(1, 2, 3, 7)) {
                Schedule schedule = profile("FA-00000002", cost, "5", life, "2025-07-01", "2025-P07")
                        .schedule();
                BigDecimal base = new BigDecimal(cost)
                        .subtract(new BigDecimal(cost)
                                .multiply(new BigDecimal("5"))
                                .divide(new BigDecimal("100"), 2, java.math.RoundingMode.HALF_UP));
                BigDecimal accumulated = BigDecimal.ZERO;
                for (Row row : schedule.years().stream()
                        .flatMap(y -> y.periods().stream())
                        .toList()) {
                    assertTrue(row.amount().compareTo(base.subtract(accumulated)) <= 0, cost + " " + row.period());
                    accumulated = accumulated.add(row.amount());
                }
                assertEquals(base, accumulated, cost + " over " + life + " years");
            }
        }
    }

    @Test
    @DisplayName(
            "DEP-BR-013, DEP-BR-017 a profile in service in a future period starts there with R equal to the depreciable base (DEP-E02-S02 AC8)")
    void aFutureInServicePeriodStartsThereWithTheWholeBase_DEP_BR_013_DEP_BR_017() {
        Schedule schedule = profile("FA-00000003", "12000.00", "0", 5, "2027-09-15", "2027-P09")
                .schedule();

        assertEquals(2027, schedule.years().get(0).fiscalYear());
        assertEquals(
                PeriodRef.parse("2027-P09"),
                schedule.years().get(0).periods().get(0).period());
        assertEquals(
                new BigDecimal("12000.00"),
                schedule.years().get(0).segments().get(0).remainingDepreciableAmountAtStart());
        assertEquals(PeriodRef.parse("2032-P06"), schedule.plannedEndPeriod().orElseThrow());
    }

    @Test
    @DisplayName("DEP-BR-015, DEP-3.2 a profile that is pending or not depreciated has no periods (DEP-E02-S02 AC9)")
    void aProfileNotDepreciatedHasNoPeriods_DEP_BR_015() {
        Capitalisation notice = new Capitalisation(
                "FA-00000004",
                "LE01",
                "A plot",
                "LAND",
                new BigDecimal("900000.00"),
                "EUR",
                LocalDate.parse("2026-03-10"),
                "CC-4100",
                "SITE-1",
                1);
        DepreciationProfile notDepreciated = DepreciationProfile.create(
                notice,
                CategoryParameters.of("NONE", null, null, BigDecimal.ZERO, false),
                true,
                PeriodRef.parse("2026-P03"),
                THRESHOLD,
                NOW);
        DepreciationProfile pending = DepreciationProfile.withoutParameters(notice, PeriodRef.parse("2026-P03"), NOW);

        assertTrue(notDepreciated.schedule().years().isEmpty());
        assertTrue(pending.schedule().years().isEmpty());
    }
}
