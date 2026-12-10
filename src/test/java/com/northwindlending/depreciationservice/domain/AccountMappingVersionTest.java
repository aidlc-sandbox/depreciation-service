package com.northwindlending.depreciationservice.domain;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Instant;
import java.time.LocalDate;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** The rules of a version of the account mapping that the domain decides without the framework (DEP-BR-058). */
class AccountMappingVersionTest {

    private static final Instant PROPOSED_AT = Instant.parse("2024-05-02T08:15:00Z");
    private static final Instant DECIDED_AT = Instant.parse("2024-05-03T09:00:00Z");
    private static final MappedAccounts MACH = new MappedAccounts("681200", "122200", "129900");

    private static AccountMappingVersion proposedBy(String user) {
        return AccountMappingVersion.propose(
                UUID.randomUUID(),
                "LE01",
                "MACH",
                1,
                new PeriodRef(2024, 5),
                MACH,
                AccountConfirmations.allOn(LocalDate.of(2024, 5, 2)),
                "Accounts confirmed",
                user,
                PROPOSED_AT);
    }

    @Test
    @DisplayName("DEP-BR-058 a proposed version holds the three accounts and the date each was confirmed")
    void aProposedVersionHoldsTheAccountsAndConfirmations_DEP_BR_058() {
        AccountMappingVersion version = proposedBy("accountant-1");

        assertEquals(VersionState.PROPOSED, version.state());
        assertEquals("681200", version.accounts().depreciationExpense());
        assertEquals("122200", version.accounts().accumulatedDepreciation());
        assertEquals("129900", version.accounts().disposalClearing());
        assertEquals(
                LocalDate.of(2024, 5, 2),
                version.confirmationDates().orElseThrow().disposalClearing());
        assertEquals(Optional.empty(), version.decider());
    }

    @Test
    @DisplayName("DEP-BR-003, DEP-BR-058 the proposer cannot approve or reject their own version")
    void theProposerCannotDecide_DEP_BR_003_DEP_BR_058() {
        AccountMappingVersion version = proposedBy("supervisor-A");

        assertThrows(FourEyesException.class, () -> version.approve("supervisor-A", DECIDED_AT));
        assertThrows(FourEyesException.class, () -> version.reject("supervisor-A", "Mine", DECIDED_AT));
    }

    @Test
    @DisplayName("DEP-BR-058 another user approves it, and the approved version carries their identifier and the time")
    void anotherUserApproves_DEP_BR_058() {
        AccountMappingVersion approved = proposedBy("supervisor-A").approve("supervisor-B", DECIDED_AT);

        assertEquals(VersionState.APPROVED, approved.state());
        assertEquals(Optional.of("supervisor-B"), approved.decider());
        assertEquals(Optional.of(DECIDED_AT), approved.decisionTime());
        assertEquals("supervisor-A", approved.proposedBy());
    }

    @Test
    @DisplayName("DEP-BR-058 approving returns a new version and leaves the proposed one as it was")
    void approvingLeavesTheProposedVersionUnchanged_DEP_BR_058() {
        AccountMappingVersion proposed = proposedBy("supervisor-A");

        proposed.approve("supervisor-B", DECIDED_AT);

        assertEquals(VersionState.PROPOSED, proposed.state());
    }

    @Test
    @DisplayName("DEP-BR-058 a rejection keeps its reason, and a rejection without a reason is refused")
    void aRejectionNeedsAReason_DEP_BR_058() {
        AccountMappingVersion proposed = proposedBy("accountant-1");

        AccountMappingVersion rejected = proposed.reject("supervisor-B", "Wrong account", DECIDED_AT);

        assertEquals(VersionState.REJECTED, rejected.state());
        assertEquals(Optional.of("Wrong account"), rejected.rejection());
        assertThrows(RejectionReasonRequiredException.class, () -> proposed.reject("supervisor-B", " ", DECIDED_AT));
        assertThrows(RejectionReasonRequiredException.class, () -> proposed.reject("supervisor-B", null, DECIDED_AT));
    }

    @Test
    @DisplayName("DEP-BR-058 a decided version is never decided again")
    void aSecondDecisionIsRefused_DEP_BR_058() {
        AccountMappingVersion approved = proposedBy("accountant-1").approve("supervisor-B", DECIDED_AT);
        AccountMappingVersion rejected = proposedBy("accountant-1").reject("supervisor-B", "No", DECIDED_AT);

        assertThrows(VersionNotProposedException.class, () -> approved.approve("supervisor-C", DECIDED_AT));
        assertThrows(VersionNotProposedException.class, () -> approved.reject("supervisor-C", "No", DECIDED_AT));
        assertThrows(VersionNotProposedException.class, () -> rejected.approve("supervisor-C", DECIDED_AT));
    }

    @Test
    @DisplayName("DEP-BR-058 a migrated version is approved at once, by the migration, without confirmations")
    void aMigratedVersionIsApprovedAtOnce_DEP_BR_058() {
        AccountMappingVersion migrated = AccountMappingVersion.migrate(
                UUID.randomUUID(), "LE01", "MACH", 1, new PeriodRef(2019, 12), MACH, "Taken over", PROPOSED_AT);

        assertEquals(VersionState.APPROVED, migrated.state());
        assertTrue(migrated.migrated());
        assertEquals(Optional.of(AccountMappingVersion.MIGRATION), migrated.decider());
        assertEquals(Optional.empty(), migrated.confirmationDates());
        assertThrows(VersionNotProposedException.class, () -> migrated.approve("supervisor-B", DECIDED_AT));
    }

    @Test
    @DisplayName("DEP-BR-058 each of the three accounts is required")
    void everyAccountIsRequired_DEP_BR_058() {
        assertThrows(InvalidAccountException.class, () -> new MappedAccounts(" ", "122200", "129900"));
        assertThrows(InvalidAccountException.class, () -> new MappedAccounts("681200", null, "129900"));
        assertThrows(InvalidAccountException.class, () -> new MappedAccounts("681200", "122200", ""));
    }

    @Test
    @DisplayName("DEP-BR-058, DEP-BR-033 periods are ordered by year then number, period 13 after period 12")
    void periodsAreOrderedByYearThenNumber_DEP_BR_058_DEP_BR_033() {
        assertTrue(PeriodRef.parse("2024-P04").compareTo(PeriodRef.parse("2024-P05")) < 0);
        assertTrue(PeriodRef.parse("2023-P12").compareTo(PeriodRef.parse("2024-P01")) < 0);
        assertTrue(PeriodRef.parse("2024-P12").compareTo(PeriodRef.parse("2024-P13")) < 0);
        assertEquals(0, PeriodRef.parse("2024-P05").compareTo(new PeriodRef(2024, 5)));
        assertEquals("2024-P05", new PeriodRef(2024, 5).toString());
    }

    @Test
    @DisplayName("DEP-BR-058 a period is written YYYY-Pnn with a number from 1 to 13")
    void aPeriodIsWrittenYyyyPnn_DEP_BR_058() {
        for (String text : new String[] {"2024-P00", "2024-P14", "2024-5", "24-P05", "", null}) {
            assertThrows(InvalidPeriodException.class, () -> PeriodRef.parse(text), String.valueOf(text));
        }
        assertThrows(InvalidPeriodException.class, () -> new PeriodRef(2024, 14));
        assertFalse(PeriodRef.parse("2024-P13").equals(PeriodRef.parse("2024-P12")));
    }
}
