package com.northwindlending.depreciationservice.application;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.northwindlending.depreciationservice.domain.FiscalPeriod;
import com.northwindlending.depreciationservice.domain.FiscalYear;
import com.northwindlending.depreciationservice.domain.FiscalYearRepository;
import com.northwindlending.depreciationservice.domain.PeriodStatus;
import io.quarkus.test.TestTransaction;
import io.quarkus.test.junit.QuarkusTest;
import jakarta.inject.Inject;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** The period that contains a date, resolved from the read model held in PostgreSQL of Dev Services (DEL-006). */
@QuarkusTest
class FindPeriodOfDateIT {

    @Inject
    FindPeriodOfDate findPeriodOfDate;

    @Inject
    FiscalYearRepository repository;

    private void storeYearWithPeriod13(int year) {
        List<FiscalPeriod> periods = new ArrayList<>();
        for (int month = 1; month <= 12; month++) {
            LocalDate first = LocalDate.of(year, month, 1);
            periods.add(FiscalPeriod.of(
                    "LE01", year, month, first, first.withDayOfMonth(first.lengthOfMonth()), PeriodStatus.OPEN));
        }
        periods.add(FiscalPeriod.withoutStartDate("LE01", year, 13, LocalDate.of(year, 12, 31), PeriodStatus.OPEN));
        repository.save(new FiscalYear("LE01", year, periods));
    }

    @Test
    @TestTransaction
    @DisplayName(
            "DEP-BR-037, DEP-BR-123 2024-03-15 and 2024-03-31 are in period 3 only, 2024-04-01 is in period 4 (DEP-E01-S01 AC3)")
    void resolvesThePeriodThatContainsACalendarDate_DEP_BR_037_DEP_BR_123() {
        storeYearWithPeriod13(2031);

        assertEquals(
                3,
                findPeriodOfDate
                        .find("LE01", LocalDate.of(2031, 3, 15))
                        .orElseThrow()
                        .number());
        assertEquals(
                3,
                findPeriodOfDate
                        .find("LE01", LocalDate.of(2031, 3, 31))
                        .orElseThrow()
                        .number());
        assertEquals(
                4,
                findPeriodOfDate
                        .find("LE01", LocalDate.of(2031, 4, 1))
                        .orElseThrow()
                        .number());
    }

    @Test
    @TestTransaction
    @DisplayName("DEP-BR-037 the last day of the fiscal year is in period 12, never in period 13")
    void resolvesTheLastDayOfTheYearToPeriod12_DEP_BR_037() {
        storeYearWithPeriod13(2032);

        assertEquals(
                12,
                findPeriodOfDate
                        .find("LE01", LocalDate.of(2032, 12, 31))
                        .orElseThrow()
                        .number());
    }

    @Test
    @TestTransaction
    @DisplayName("DEP-BR-037 a date of no fiscal period of the legal entity has no period")
    void resolvesNoPeriodForADateOfNoFiscalPeriod_DEP_BR_037() {
        storeYearWithPeriod13(2033);

        assertTrue(findPeriodOfDate.find("LE01", LocalDate.of(2040, 1, 1)).isEmpty());
        assertTrue(findPeriodOfDate.find("LE02", LocalDate.of(2033, 3, 15)).isEmpty());
    }
}
