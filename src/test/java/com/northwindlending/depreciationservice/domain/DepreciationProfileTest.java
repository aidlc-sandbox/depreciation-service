package com.northwindlending.depreciationservice.domain;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Optional;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/** What the domain decides when an asset is capitalised, without the framework (DEP-4, DEP-7.3, DEP-16). */
class DepreciationProfileTest {

    private static final Instant NOW = Instant.parse("2026-05-12T08:00:00Z");
    private static final BigDecimal THRESHOLD = new BigDecimal("500.00");

    private static Capitalisation asset(String assetId, String category, String cost, String inService) {
        return new Capitalisation(
                assetId,
                "LE01",
                "An asset",
                category,
                new BigDecimal(cost),
                "EUR",
                LocalDate.parse(inService),
                "CC-4100",
                "SITE-1",
                1);
    }

    private static CategoryParameters straightLine(int life, String residual, boolean lowValueEligible) {
        return CategoryParameters.of("SL", BigDecimal.valueOf(life), null, new BigDecimal(residual), lowValueEligible);
    }

    private static PeriodRef period(String text) {
        return PeriodRef.parse(text);
    }

    @Test
    @DisplayName(
            "DEP-BR-006, DEP-BR-007, DEP-BR-026, DEP-BR-028 a capitalised asset takes the data of the notice and the parameters of its category (DEP-E02-S01 AC1)")
    void aCapitalisedAssetTakesTheNoticeAndTheCategoryParameters_DEP_BR_006_DEP_BR_007_DEP_BR_026_DEP_BR_028() {
        DepreciationProfile profile = DepreciationProfile.create(
                asset("FA-00010231", "ITHW", "12000.00", "2025-03-10"),
                straightLine(5, "0", false),
                true,
                period("2025-P03"),
                THRESHOLD,
                NOW);

        assertEquals("FA-00010231", profile.assetId());
        assertEquals("LE01", profile.legalEntityId());
        assertEquals("ITHW", profile.categoryCode());
        assertEquals("CC-4100", profile.costCentre());
        assertEquals(1, profile.quantity());
        assertEquals(LocalDate.parse("2025-03-10"), profile.inServiceDate());
        assertEquals(new BigDecimal("12000.00"), profile.acquisitionCost());
        assertEquals(DepreciationMethod.SL, profile.method().orElseThrow());
        assertEquals(5, profile.usefulLife().orElseThrow());
        assertEquals(new BigDecimal("0.00"), profile.residualValue().orElseThrow());
        assertEquals(period("2025-P03"), profile.inServicePeriod());
        assertEquals(period("2030-P06"), profile.plannedEndPeriod().orElseThrow());
        assertEquals(ProfileState.ACTIVE, profile.state());
    }

    @ParameterizedTest(name = "[{index}] {0} {1} at {2} % gives residual value {3} and base {4}")
    @CsvSource({
        "FA-00040011, BLDG, 1250000.00, 10, 125000.00, 1125000.00",
        "FA-00040012, MACH, 84333.30, 5, 4216.67, 80116.63",
        "FA-00040013, VEHI, 31990.00, 5, 1599.50, 30390.50",
        "FA-00040014, ITHW, 7420.55, 0, 0.00, 7420.55",
        "FA-00040015, FURN, 18205.90, 0, 0.00, 18205.90"
    })
    @DisplayName("DEP-EX-06, DEP-BR-011, DEP-BR-010 residual value rounded half-up and depreciable base")
    void residualValueAndDepreciableBase_DEP_EX_06_DEP_BR_011_DEP_BR_010(
            String assetId, String category, String cost, String percentage, String residual, String base) {
        DepreciationProfile profile = DepreciationProfile.create(
                asset(assetId, category, cost, "2025-03-10"),
                CategoryParameters.of("SL", BigDecimal.valueOf(5), null, new BigDecimal(percentage), false),
                true,
                period("2025-P03"),
                THRESHOLD,
                NOW);

        assertEquals(new BigDecimal(residual), profile.residualValue().orElseThrow());
        assertEquals(new BigDecimal(base), profile.depreciableBase().orElseThrow());
        assertFalse(profile.residualValueSetIndividually());
    }

    @Test
    @DisplayName(
            "DEP-BR-012, DEP-BR-013 a profile just created has no accumulated depreciation, NBV equal to cost and the whole base left (DEP-E02-S01 AC8)")
    void aNewProfileHasNothingDepreciated_DEP_BR_012_DEP_BR_013() {
        DepreciationProfile profile = DepreciationProfile.create(
                asset("FA-00040012", "MACH", "84333.30", "2025-03-10"),
                straightLine(7, "5", false),
                true,
                period("2025-P03"),
                THRESHOLD,
                NOW);

        assertEquals(new BigDecimal("0.00"), profile.accumulatedDepreciation());
        assertEquals(new BigDecimal("84333.30"), profile.netBookValue());
        assertEquals(
                new BigDecimal("80116.63"), profile.remainingDepreciableAmount().orElseThrow());
    }

    @Test
    @DisplayName(
            "DEP-BR-008, DEP-BR-014 no valid parameters: pending, with no method, no useful life and no planned end period (DEP-E02-S01 AC9)")
    void withoutParametersTheProfileIsPending_DEP_BR_008_DEP_BR_014() {
        DepreciationProfile profile = DepreciationProfile.withoutParameters(
                asset("FA-00090001", "FURN", "800.00", "2025-06-01"), period("2025-P06"), NOW);

        assertEquals(ProfileState.PENDING, profile.state());
        assertTrue(profile.method().isEmpty());
        assertTrue(profile.usefulLife().isEmpty());
        assertTrue(profile.plannedEndPeriod().isEmpty());
        assertTrue(profile.residualValue().isEmpty());
        assertTrue(profile.depreciableBase().isEmpty());
        assertTrue(profile.remainingDepreciableAmount().isEmpty());
        assertTrue(profile.lowValueTreatment().isEmpty());
    }

    @Test
    @DisplayName(
            "DEP-BR-008, DEP-BR-014 no account mapping: pending with the parameters of the version valid at the in-service date (DEP-E02-S01 AC10)")
    void withoutAnAccountMappingTheProfileIsPendingWithTheParameters_DEP_BR_008_DEP_BR_014() {
        DepreciationProfile profile = DepreciationProfile.create(
                asset("FA-00100001", "OFFC", "300.00", "2025-06-01"),
                straightLine(5, "0", true),
                false,
                period("2025-P06"),
                THRESHOLD,
                NOW);

        assertEquals(ProfileState.PENDING, profile.state());
        assertEquals(DepreciationMethod.SL, profile.method().orElseThrow());
        assertEquals(5, profile.usefulLife().orElseThrow());
        assertEquals(Optional.of(true), profile.lowValueTreatment());
    }

    @Test
    @DisplayName(
            "DEP-BR-035, DEP-BR-014 a category with method NONE gives a profile not depreciated, with no life, rate or planned end (DEP-E02-S01 AC11)")
    void aCategoryNotDepreciatedGivesAProfileNotDepreciated_DEP_BR_035_DEP_BR_014() {
        DepreciationProfile profile = DepreciationProfile.create(
                asset("FA-00110001", "LAND", "900000.00", "2025-06-01"),
                CategoryParameters.of("NONE", null, null, BigDecimal.ZERO, false),
                false,
                period("2025-P06"),
                THRESHOLD,
                NOW);

        assertEquals(ProfileState.NOT_DEPRECIATED, profile.state());
        assertEquals(DepreciationMethod.NONE, profile.method().orElseThrow());
        assertTrue(profile.usefulLife().isEmpty());
        assertTrue(profile.decliningBalanceRate().isEmpty());
        assertTrue(profile.plannedEndPeriod().isEmpty());
    }

    @Test
    @DisplayName(
            "DEP-BR-101, DEP-BR-014, DEP-16.3 a cost of 0.00 gives a depreciable base of 0.00 and a fully depreciated profile (DEP-E02-S01 AC12)")
    void aZeroCostGivesAFullyDepreciatedProfile_DEP_BR_101_DEP_BR_014() {
        DepreciationProfile profile = DepreciationProfile.create(
                asset("FA-00120001", "ITHW", "0.00", "2025-06-01"),
                straightLine(5, "0", false),
                true,
                period("2025-P06"),
                THRESHOLD,
                NOW);

        assertEquals(new BigDecimal("0.00"), profile.depreciableBase().orElseThrow());
        assertEquals(ProfileState.FULLY_DEPRECIATED, profile.state());
    }

    @Test
    @DisplayName(
            "DEP-BR-101 a zero cost in a category eligible for low-value treatment is fully depreciated without low-value treatment (DEP-E02-S01 Q5)")
    void aZeroCostIsNotLowValue_DEP_BR_101() {
        DepreciationProfile profile = DepreciationProfile.create(
                asset("FA-00120002", "OFFC", "0.00", "2025-06-01"),
                straightLine(5, "0", true),
                true,
                period("2025-P06"),
                THRESHOLD,
                NOW);

        assertEquals(ProfileState.FULLY_DEPRECIATED, profile.state());
        assertEquals(Optional.of(false), profile.lowValueTreatment());
    }

    @Test
    @DisplayName(
            "DEP-BR-103, DEP-16.5 an in-service period after the current one gives an active profile (DEP-E02-S01 AC13)")
    void aFutureInServicePeriodGivesAnActiveProfile_DEP_BR_103() {
        DepreciationProfile profile = DepreciationProfile.create(
                asset("FA-00130001", "ITHW", "5000.00", "2026-09-15"),
                straightLine(5, "0", false),
                true,
                period("2026-P09"),
                THRESHOLD,
                NOW);

        assertEquals(ProfileState.ACTIVE, profile.state());
        assertEquals(period("2026-P09"), profile.inServicePeriod());
    }

    @ParameterizedTest(name = "[{index}] {0} {1} {2}: low value {3}, ends {4}")
    @CsvSource({
        "FA-00140001, OFFC, 480.00, true, 2026-P05, 5",
        "FA-00140002, OFFC, 500.00, true, 2026-P05, 5",
        "FA-00140003, OFFC, 520.00, false, 2031-P06, 5",
        "FA-00140004, TOOL, 480.00, false, 2030-P06, 4"
    })
    @DisplayName("DEP-EX-14, DEP-BR-097, DEP-BR-098, DEP-16.1 low-value treatment decided at creation")
    void lowValueTreatmentIsDecidedAtCreation_DEP_EX_14_DEP_BR_097_DEP_BR_098(
            String assetId, String category, String cost, boolean lowValue, String plannedEnd, int life) {
        boolean eligible = category.equals("OFFC");
        DepreciationProfile profile = DepreciationProfile.create(
                asset(assetId, category, cost, "2026-05-12"),
                straightLine(life, "0", eligible),
                true,
                period("2026-P05"),
                THRESHOLD,
                NOW);

        assertEquals(Optional.of(lowValue), profile.lowValueTreatment());
        assertEquals(new BigDecimal("0.00"), profile.residualValue().orElseThrow());
        assertEquals(period(plannedEnd), profile.plannedEndPeriod().orElseThrow());
        assertEquals(ProfileState.ACTIVE, profile.state());
    }

    @Test
    @DisplayName(
            "DEP-BR-098 the profile keeps its low-value decision whatever the later eligibility or threshold (DEP-E02-S01 AC15)")
    void theProfileKeepsItsLowValueDecision_DEP_BR_098() {
        DepreciationProfile created = DepreciationProfile.create(
                asset("FA-00150001", "OFFC", "480.00", "2026-05-12"),
                straightLine(5, "0", true),
                true,
                period("2026-P05"),
                THRESHOLD,
                NOW);

        DepreciationProfile restored = DepreciationProfile.restore(created.stored());

        assertEquals(Optional.of(true), restored.lowValueTreatment());
        assertEquals(period("2026-P05"), restored.plannedEndPeriod().orElseThrow());
    }

    @Test
    @DisplayName("DEP-BR-007 a declining-balance profile keeps the rate of its category version")
    void aDecliningBalanceProfileKeepsTheRate_DEP_BR_007() {
        DepreciationProfile profile = DepreciationProfile.create(
                asset("FA-00160001", "VEHI", "31990.00", "2025-03-10"),
                CategoryParameters.of("DB", BigDecimal.valueOf(5), new BigDecimal("40"), new BigDecimal("5"), false),
                true,
                period("2025-P03"),
                THRESHOLD,
                NOW);

        assertEquals(DepreciationMethod.DB, profile.method().orElseThrow());
        assertEquals(
                0, new BigDecimal("40").compareTo(profile.decliningBalanceRate().orElseThrow()));
        assertFalse(profile.switchedToStraightLine());
    }

    @Test
    @DisplayName("DEP-BR-006 a notice with a cost of more than two decimals is refused")
    void aCostWithMoreThanTwoDecimalsIsRefused_DEP_BR_006() {
        assertThrows(InvalidValueException.class, () -> asset("FA-00170001", "ITHW", "12000.001", "2025-03-10"));
    }
}
