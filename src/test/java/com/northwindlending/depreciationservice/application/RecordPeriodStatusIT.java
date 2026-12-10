package com.northwindlending.depreciationservice.application;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.northwindlending.depreciationservice.domain.FiscalPeriod;
import com.northwindlending.depreciationservice.domain.FiscalYearRepository;
import com.northwindlending.depreciationservice.domain.FiscalYearUnknownException;
import com.northwindlending.depreciationservice.domain.PeriodStatus;
import io.quarkus.test.junit.QuarkusTest;
import jakarta.inject.Inject;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** The command "Record period status" with the database of Dev Services and the calendar stub (DEL-006). */
@QuarkusTest
class RecordPeriodStatusIT {

    @Inject
    RecordPeriodStatus recordPeriodStatus;

    @Inject
    FiscalYearRepository repository;

    private FiscalPeriod stored(int fiscalYear, int period) {
        return repository.find("LE01", fiscalYear).orElseThrow().periods().get(period - 1);
    }

    @Test
    @DisplayName(
            "DEP-BR-038, DEP-BR-123 records the status of the period and the time of the change in coordinated universal time")
    void recordsTheStatusAndTheTimeOfTheChangeInUtc_DEP_BR_038_DEP_BR_123() {
        Instant changedAt = Instant.parse("2026-06-03T07:30:00Z");

        recordPeriodStatus.record(UUID.randomUUID(), "LE01", 2026, 8, PeriodStatus.CLOSED, changedAt, "c-1");

        assertEquals(PeriodStatus.CLOSED, stored(2026, 8).status());
        assertEquals(Optional.of(changedAt), stored(2026, 8).statusChangedAt());
    }

    @Test
    @DisplayName("a notice received again has no further effect (INT-014)")
    void aNoticeReceivedAgainHasNoFurtherEffect() {
        UUID eventId = UUID.randomUUID();
        recordPeriodStatus.record(
                eventId, "LE01", 2026, 9, PeriodStatus.CLOSED, Instant.parse("2026-06-03T07:30:00Z"), "c-2");

        recordPeriodStatus.record(
                eventId, "LE01", 2026, 9, PeriodStatus.OPEN, Instant.parse("2026-06-04T08:00:00Z"), "c-2");

        assertEquals(PeriodStatus.CLOSED, stored(2026, 9).status());
        assertEquals(
                Optional.of(Instant.parse("2026-06-03T07:30:00Z")),
                stored(2026, 9).statusChangedAt());
    }

    @Test
    @DisplayName("a notice for a fiscal year that neither the read model nor the calendar has is refused")
    void aNoticeForAnUnknownFiscalYearIsRefused() {
        assertThrows(
                FiscalYearUnknownException.class,
                () -> recordPeriodStatus.record(
                        UUID.randomUUID(),
                        "LE01",
                        2031,
                        1,
                        PeriodStatus.CLOSED,
                        Instant.parse("2031-02-01T07:30:00Z"),
                        "c-3"));
    }
}
