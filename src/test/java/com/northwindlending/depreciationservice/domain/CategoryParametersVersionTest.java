package com.northwindlending.depreciationservice.domain;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/** The life of one version of category parameters: proposed, then approved or rejected by someone else, once. */
class CategoryParametersVersionTest {

    private static final Instant PROPOSED_AT = Instant.parse("2024-04-30T23:30:00Z");
    private static final Instant DECIDED_AT = Instant.parse("2024-05-02T08:15:00Z");

    private static CategoryParametersVersion proposedBy(String user) {
        CategoryParameters buildings =
                CategoryParameters.of("SL", new BigDecimal("33"), null, new BigDecimal("10"), false);
        return CategoryParametersVersion.propose(
                UUID.randomUUID(),
                "LE01",
                "BLDG",
                3,
                LocalDate.parse("2024-05-01"),
                buildings,
                "Useful life revised",
                user,
                PROPOSED_AT);
    }

    @Test
    @DisplayName("DEP-BR-031, DEP-BR-032, DEP-UF-04 a proposal is PROPOSED with its number, proposer and time (AC1)")
    void aProposalIsProposedWithItsNumberItsProposerAndTheTime_DEP_BR_031_DEP_BR_032_DEP_UF_04() {
        CategoryParametersVersion version = proposedBy("accountant-1");

        assertEquals(VersionState.PROPOSED, version.state());
        assertEquals(3, version.number());
        assertEquals("accountant-1", version.proposedBy());
        assertEquals(PROPOSED_AT, version.proposedAt());
        assertEquals(Optional.empty(), version.decidedBy());
        assertEquals(Optional.empty(), version.decidedAt());
    }

    @Test
    @DisplayName("DEP-BR-033, DEP-BR-003, DEP-UF-05 another user approves it, with their identifier and the time (AC7)")
    void anotherUserApprovesAProposedVersion_DEP_BR_033_DEP_BR_003_DEP_UF_05() {
        CategoryParametersVersion approved = proposedBy("supervisor-A").approve("supervisor-B", DECIDED_AT);

        assertEquals(VersionState.APPROVED, approved.state());
        assertEquals(Optional.of("supervisor-B"), approved.decidedBy());
        assertEquals(Optional.of(DECIDED_AT), approved.decidedAt());
    }

    @Test
    @DisplayName("DEP-BR-033, DEP-BR-003, DEP-UF-05 the proposer cannot approve their own version (AC7)")
    void theProposerCannotApproveTheirOwnVersion_DEP_BR_033_DEP_BR_003_DEP_UF_05() {
        CategoryParametersVersion proposed = proposedBy("supervisor-A");

        assertThrows(FourEyesException.class, () -> proposed.approve("supervisor-A", DECIDED_AT));
        assertEquals(VersionState.PROPOSED, proposed.state());
    }

    @Test
    @DisplayName("DEP-BR-033, DEP-BR-003, DEP-UF-05 the proposer cannot reject their own version (AC7)")
    void theProposerCannotRejectTheirOwnVersion_DEP_BR_033_DEP_BR_003_DEP_UF_05() {
        assertThrows(
                FourEyesException.class, () -> proposedBy("supervisor-A").reject("supervisor-A", "No", DECIDED_AT));
    }

    @Test
    @DisplayName("DEP-BR-033, DEP-UF-05 a rejection keeps the reason, the rejecter and the time (AC10)")
    void aRejectionKeepsTheReasonTheRejecterAndTheTime_DEP_BR_033_DEP_UF_05() {
        CategoryParametersVersion rejected =
                proposedBy("accountant-1").reject("supervisor-B", "Life too long for buildings", DECIDED_AT);

        assertEquals(VersionState.REJECTED, rejected.state());
        assertEquals(Optional.of("Life too long for buildings"), rejected.rejectionReason());
        assertEquals(Optional.of("supervisor-B"), rejected.decidedBy());
        assertEquals(Optional.of(DECIDED_AT), rejected.decidedAt());
    }

    @ParameterizedTest(name = "DEP-BR-033 refuses a rejection with the reason \"{0}\" (AC10)")
    @ValueSource(strings = {"", "   "})
    void aRejectionNeedsAReason_DEP_BR_033(String reason) {
        CategoryParametersVersion proposed = proposedBy("accountant-1");

        assertThrows(RejectionReasonRequiredException.class, () -> proposed.reject("supervisor-B", reason, DECIDED_AT));
    }

    @Test
    @DisplayName("DEP-BR-033 an approved version cannot be approved or rejected again (AC11)")
    void anApprovedVersionCannotBeDecidedAgain_DEP_BR_033() {
        CategoryParametersVersion approved = proposedBy("accountant-1").approve("supervisor-B", DECIDED_AT);

        assertThrows(VersionNotProposedException.class, () -> approved.approve("supervisor-C", DECIDED_AT));
        assertThrows(VersionNotProposedException.class, () -> approved.reject("supervisor-C", "Late", DECIDED_AT));
    }

    @Test
    @DisplayName("DEP-BR-033 a rejected version cannot be approved or rejected again (AC11)")
    void aRejectedVersionCannotBeDecidedAgain_DEP_BR_033() {
        CategoryParametersVersion rejected = proposedBy("accountant-1").reject("supervisor-B", "No", DECIDED_AT);

        assertThrows(VersionNotProposedException.class, () -> rejected.approve("supervisor-C", DECIDED_AT));
        assertThrows(VersionNotProposedException.class, () -> rejected.reject("supervisor-C", "Again", DECIDED_AT));
    }

    @Test
    @DisplayName(
            "DEP-BR-033, DEP-18.1.2 an approved version is valid until the day before the next approved version (AC8)")
    void anApprovedVersionIsValidUntilTheDayBeforeTheNextOne_DEP_BR_033_DEP_18_1_2() {
        CategoryParametersVersion first = proposedBy("accountant-1").approve("supervisor-B", DECIDED_AT);
        List<LocalDate> approved = List.of(first.validFrom(), LocalDate.parse("2024-07-01"));

        assertEquals(Optional.of(LocalDate.parse("2024-06-30")), first.validTo(approved));
    }

    @Test
    @DisplayName("DEP-BR-033, DEP-18.1.2 the latest approved version has no end, and a proposed version none either")
    void theLatestApprovedVersionHasNoEnd_DEP_BR_033_DEP_18_1_2() {
        CategoryParametersVersion latest = proposedBy("accountant-1").approve("supervisor-B", DECIDED_AT);

        assertEquals(Optional.empty(), latest.validTo(List.of(latest.validFrom(), LocalDate.parse("2023-01-01"))));
        assertEquals(Optional.empty(), proposedBy("accountant-1").validTo(List.of(LocalDate.parse("2030-01-01"))));
    }

    @Test
    @DisplayName("DEP-BR-033 a deciding step leaves the version it started from unchanged")
    void aDecidingStepLeavesTheOriginalUnchanged_DEP_BR_033() {
        CategoryParametersVersion proposed = proposedBy("accountant-1");

        proposed.approve("supervisor-B", DECIDED_AT);

        assertEquals(VersionState.PROPOSED, proposed.state());
    }
}
