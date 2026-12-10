package com.northwindlending.depreciationservice.domain;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** The rules of the fiscal periods (DEP-8.3), decided by the domain without the framework. */
class FiscalYearTest {

    private static final String LE01 = "LE01";

    /** The periods of a calendar-month fiscal year, as the Fiscal Calendar announces them. */
    private static List<FiscalPeriod> months(int year, PeriodStatus status) {
        List<FiscalPeriod> periods = new ArrayList<>();
        for (int month = 1; month <= 12; month++) {
            LocalDate first = LocalDate.of(year, month, 1);
            periods.add(FiscalPeriod.of(LE01, year, month, first, first.withDayOfMonth(first.lengthOfMonth()), status));
        }
        return periods;
    }

    private static FiscalPeriod period13(int year) {
        return FiscalPeriod.withoutStartDate(LE01, year, 13, LocalDate.of(year, 12, 31), PeriodStatus.OPEN);
    }

    private static FiscalYear yearWithPeriod13(int year) {
        List<FiscalPeriod> periods = months(year, PeriodStatus.OPEN);
        periods.add(period13(year));
        return new FiscalYear(LE01, year, periods);
    }

    @Test
    @DisplayName(
            "DEP-BR-036 twelve periods with consecutive, non-overlapping dates cover the whole fiscal year (DEP-E01-S01 AC1)")
    void listsTwelvePeriodsCoveringTheWholeFiscalYear_DEP_BR_036() {
        FiscalYear year = new FiscalYear(LE01, 2024, months(2024, PeriodStatus.OPEN));

        assertEquals(12, year.periods().size());
        assertEquals(LocalDate.of(2024, 1, 1), year.periods().get(0).startDate().orElseThrow());
        assertEquals(LocalDate.of(2024, 12, 31), year.periods().get(11).endDate());
        assertEquals(LocalDate.of(2024, 2, 29), year.periods().get(1).endDate());
    }

    @Test
    @DisplayName("DEP-BR-036 periods that leave a gap are refused")
    void refusesPeriodsWithAGap_DEP_BR_036() {
        List<FiscalPeriod> periods = months(2024, PeriodStatus.OPEN);
        periods.set(
                2,
                FiscalPeriod.of(
                        LE01, 2024, 3, LocalDate.of(2024, 3, 2), LocalDate.of(2024, 3, 31), PeriodStatus.OPEN));

        assertThrows(InvalidFiscalYearException.class, () -> new FiscalYear(LE01, 2024, periods));
    }

    @Test
    @DisplayName("DEP-BR-036 periods that overlap are refused")
    void refusesOverlappingPeriods_DEP_BR_036() {
        List<FiscalPeriod> periods = months(2024, PeriodStatus.OPEN);
        periods.set(
                1,
                FiscalPeriod.of(
                        LE01, 2024, 2, LocalDate.of(2024, 2, 1), LocalDate.of(2024, 3, 1), PeriodStatus.OPEN));

        assertThrows(InvalidFiscalYearException.class, () -> new FiscalYear(LE01, 2024, periods));
    }

    @Test
    @DisplayName("DEP-BR-036 a fiscal year of fewer than twelve periods is refused")
    void refusesAYearWithoutTwelvePeriods_DEP_BR_036() {
        List<FiscalPeriod> periods = months(2024, PeriodStatus.OPEN).subList(0, 11);

        assertThrows(InvalidFiscalYearException.class, () -> new FiscalYear(LE01, 2024, periods));
    }

    @Test
    @DisplayName("DEP-BR-036 optional period 13 has the end date of period 12 and no start date (DEP-E01-S01 AC2)")
    void listsPeriod13WithTheEndDateOfPeriod12AndNoStartDate_DEP_BR_036() {
        FiscalYear year = yearWithPeriod13(2024);

        FiscalPeriod thirteenth = year.periods().get(12);
        assertEquals(13, thirteenth.number());
        assertEquals(year.periods().get(11).endDate(), thirteenth.endDate());
        assertEquals(Optional.empty(), thirteenth.startDate());
    }

    @Test
    @DisplayName("DEP-BR-036 period 13 that ends on another day than period 12 is refused")
    void refusesPeriod13EndingAfterPeriod12_DEP_BR_036() {
        List<FiscalPeriod> periods = months(2024, PeriodStatus.OPEN);
        periods.add(FiscalPeriod.withoutStartDate(LE01, 2024, 13, LocalDate.of(2025, 1, 15), PeriodStatus.OPEN));

        assertThrows(InvalidFiscalYearException.class, () -> new FiscalYear(LE01, 2024, periods));
    }

    @Test
    @DisplayName("DEP-BR-036 a period 13 with a start date of its own is refused")
    void refusesPeriod13WithAStartDate_DEP_BR_036() {
        assertThrows(
                InvalidFiscalYearException.class,
                () -> FiscalPeriod.of(
                        LE01, 2024, 13, LocalDate.of(2024, 12, 31), LocalDate.of(2024, 12, 31), PeriodStatus.OPEN));
    }

    @Test
    @DisplayName(
            "DEP-BR-037, DEP-BR-123 2024-03-15 and 2024-03-31 fall in period 3 only, 2024-04-01 in period 4 (DEP-E01-S01 AC3)")
    void findsThePeriodThatContainsACalendarDate_DEP_BR_037_DEP_BR_123() {
        FiscalYear year = new FiscalYear(LE01, 2024, months(2024, PeriodStatus.OPEN));

        assertEquals(3, year.periodOf(LocalDate.of(2024, 3, 15)).orElseThrow().number());
        assertEquals(3, year.periodOf(LocalDate.of(2024, 3, 31)).orElseThrow().number());
        assertEquals(4, year.periodOf(LocalDate.of(2024, 4, 1)).orElseThrow().number());
        assertEquals(
                LocalDate.of(2024, 3, 1), year.periods().get(2).startDate().orElseThrow());
        assertEquals(LocalDate.of(2024, 3, 31), year.periods().get(2).endDate());
    }

    @Test
    @DisplayName("DEP-BR-037 no date is mapped to period 13: the last day of the year is in period 12")
    void neverMapsADateToPeriod13_DEP_BR_037() {
        FiscalYear year = yearWithPeriod13(2024);

        assertEquals(12, year.periodOf(LocalDate.of(2024, 12, 31)).orElseThrow().number());
    }

    @Test
    @DisplayName("DEP-BR-037 a date outside the fiscal year has no period in it")
    void findsNoPeriodForADateOutsideTheYear_DEP_BR_037() {
        FiscalYear year = new FiscalYear(LE01, 2024, months(2024, PeriodStatus.OPEN));

        assertTrue(year.periodOf(LocalDate.of(2025, 1, 1)).isEmpty());
    }

    @Test
    @DisplayName("DEP-BR-038 a period in closing accepts postings, a closed period accepts none (DEP-E01-S01 AC4)")
    void periodInClosingIsOpenForPostingsAndClosedAcceptsNone_DEP_BR_038() {
        List<FiscalPeriod> periods = months(2024, PeriodStatus.OPEN);
        FiscalYear year = new FiscalYear(LE01, 2024, periods)
                .withStatus(3, PeriodStatus.CLOSED, Instant.parse("2024-04-01T10:00:00Z"))
                .withStatus(4, PeriodStatus.CLOSING, Instant.parse("2024-05-01T10:00:00Z"));

        assertEquals(PeriodStatus.CLOSED, year.periods().get(2).status());
        assertFalse(year.periods().get(2).status().acceptsPostings());
        assertEquals(PeriodStatus.CLOSING, year.periods().get(3).status());
        assertTrue(year.periods().get(3).status().acceptsPostings());
        assertEquals(PeriodStatus.OPEN, year.periods().get(4).status());
        assertTrue(year.periods().get(4).status().acceptsPostings());
    }

    @Test
    @DisplayName(
            "DEP-BR-038, DEP-BR-123 a period reported closed shows closed and keeps the time of the change in UTC (DEP-E01-S01 AC5)")
    void recordsTheTimeOfAStatusChangeInUtc_DEP_BR_038_DEP_BR_123() {
        FiscalYear open = new FiscalYear(LE01, 2024, months(2024, PeriodStatus.OPEN));
        Instant changedAt = Instant.parse("2024-06-03T07:30:00Z");

        FiscalYear closed = open.withStatus(5, PeriodStatus.CLOSED, changedAt);

        assertEquals(PeriodStatus.CLOSED, closed.periods().get(4).status());
        assertEquals(Optional.of(changedAt), closed.periods().get(4).statusChangedAt());
        assertEquals(PeriodStatus.OPEN, open.periods().get(4).status());
        assertEquals(Optional.empty(), open.periods().get(4).statusChangedAt());
    }

    @Test
    @DisplayName("DEP-BR-038 the status of a period the year does not have is refused")
    void refusesTheStatusOfAPeriodTheYearDoesNotHave_DEP_BR_038() {
        FiscalYear year = new FiscalYear(LE01, 2024, months(2024, PeriodStatus.OPEN));

        assertThrows(
                InvalidFiscalYearException.class,
                () -> year.withStatus(13, PeriodStatus.CLOSED, Instant.parse("2024-06-03T07:30:00Z")));
    }
}
