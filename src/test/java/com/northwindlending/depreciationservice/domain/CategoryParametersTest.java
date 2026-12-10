package com.northwindlending.depreciationservice.domain;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.math.BigDecimal;
import java.util.Optional;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

/** What DEP-BR-032 accepts and refuses as a version of category parameters, decided without the framework. */
class CategoryParametersTest {

    private static BigDecimal decimal(String value) {
        return value == null ? null : new BigDecimal(value);
    }

    private static CategoryParameters of(String method, String usefulLife, String rate, String residual) {
        return CategoryParameters.of(method, decimal(usefulLife), decimal(rate), decimal(residual), false);
    }

    @Test
    @DisplayName("DEP-BR-032 accepts SL with useful life 33, no rate and residual value 10 % (DEP-E01-S02 AC1)")
    void acceptsStraightLineBuildings_DEP_BR_032() {
        CategoryParameters parameters = of("SL", "33", null, "10");

        assertEquals(DepreciationMethod.SL, parameters.method());
        assertEquals(Optional.of(33), parameters.usefulLife());
        assertEquals(Optional.empty(), parameters.decliningBalanceRate());
        assertEquals(0, new BigDecimal("10").compareTo(parameters.residualValuePercentage()));
        assertFalse(parameters.lowValueEligible());
    }

    @ParameterizedTest(name = "DEP-BR-032 refuses method {0} (DEP-E01-S02 AC2)")
    @ValueSource(strings = {"XX", "sl", "STRAIGHT_LINE", ""})
    void refusesAMethodThatIsNotSlDbOrNone_DEP_BR_032(String method) {
        assertThrows(InvalidCategoryParametersException.class, () -> of(method, "5", null, "0"));
    }

    @ParameterizedTest(name = "DEP-BR-032 refuses useful life {0} for SL and for DB (DEP-E01-S02 AC2)")
    @ValueSource(strings = {"0", "51", "7.5", "-1"})
    void refusesAUsefulLifeOutsideOneToFiftyWholeYears_DEP_BR_032(String usefulLife) {
        assertThrows(InvalidCategoryParametersException.class, () -> of("SL", usefulLife, null, "0"));
        assertThrows(InvalidCategoryParametersException.class, () -> of("DB", usefulLife, "40", "0"));
    }

    @ParameterizedTest(name = "DEP-BR-032 accepts useful life {0} (DEP-E01-S02 AC2)")
    @ValueSource(strings = {"1", "50"})
    void acceptsAUsefulLifeOfOneAndOfFifty_DEP_BR_032(String usefulLife) {
        assertEquals(
                Optional.of(Integer.parseInt(usefulLife)),
                of("SL", usefulLife, null, "0").usefulLife());
    }

    @Test
    @DisplayName("DEP-BR-032 refuses SL and DB without a useful life (DEP-E01-S02 AC2)")
    void refusesStraightLineAndDecliningBalanceWithoutAUsefulLife_DEP_BR_032() {
        assertThrows(InvalidCategoryParametersException.class, () -> of("SL", null, null, "0"));
        assertThrows(InvalidCategoryParametersException.class, () -> of("DB", null, "40", "0"));
    }

    @Test
    @DisplayName("DEP-BR-032 accepts DB for VEHI with life 5, rate 40 % and residual value 5 % (DEP-E01-S02 AC3)")
    void acceptsDecliningBalanceForVehicles_DEP_BR_032() {
        CategoryParameters parameters = of("DB", "5", "40", "5");

        assertEquals(DepreciationMethod.DB, parameters.method());
        assertEquals(
                0,
                new BigDecimal("40").compareTo(parameters.decliningBalanceRate().orElseThrow()));
    }

    @ParameterizedTest(name = "DEP-BR-032 accepts the declining-balance rate {0} (DEP-E01-S02 AC3)")
    @ValueSource(strings = {"0.01", "100", "100.00", "33.33"})
    void acceptsADecliningBalanceRateAboveZeroAndUpToOneHundred_DEP_BR_032(String rate) {
        assertEquals(
                0,
                new BigDecimal(rate)
                        .compareTo(
                                of("DB", "5", rate, "5").decliningBalanceRate().orElseThrow()));
    }

    @ParameterizedTest(name = "DEP-BR-032 refuses the declining-balance rate {0} for DB (DEP-E01-S02 AC3)")
    @ValueSource(strings = {"0", "0.00", "100.01", "40.123", "-5"})
    void refusesADecliningBalanceRateOutsideZeroToOneHundred_DEP_BR_032(String rate) {
        assertThrows(InvalidCategoryParametersException.class, () -> of("DB", "5", rate, "5"));
    }

    @Test
    @DisplayName("DEP-BR-032 refuses DB without a rate (DEP-E01-S02 AC3)")
    void refusesDecliningBalanceWithoutARate_DEP_BR_032() {
        assertThrows(InvalidCategoryParametersException.class, () -> of("DB", "5", null, "5"));
    }

    @ParameterizedTest(name = "DEP-BR-032 refuses a rate for method {0} (DEP-E01-S02 AC3)")
    @ValueSource(strings = {"SL", "NONE"})
    void refusesARateForStraightLineAndNone_DEP_BR_032(String method) {
        assertThrows(InvalidCategoryParametersException.class, () -> of(method, "5", "40", "5"));
    }

    @ParameterizedTest(name = "DEP-BR-032 accepts the residual value {0} % (DEP-E01-S02 AC4)")
    @CsvSource({"0", "50", "50.00", "12.34"})
    void acceptsAResidualValueFromZeroToFiftyPercent_DEP_BR_032(String residual) {
        assertEquals(
                0,
                new BigDecimal(residual).compareTo(of("SL", "5", null, residual).residualValuePercentage()));
    }

    @ParameterizedTest(name = "DEP-BR-032 refuses the residual value {0} % (DEP-E01-S02 AC4)")
    @ValueSource(strings = {"50.01", "-1", "10.123"})
    void refusesAResidualValueOutsideZeroToFiftyPercent_DEP_BR_032(String residual) {
        assertThrows(InvalidCategoryParametersException.class, () -> of("SL", "5", null, residual));
    }

    @Test
    @DisplayName("DEP-7.2 keeps no useful life for NONE, even when one is sent")
    void keepsNoUsefulLifeForNone_DEP_7_2() {
        assertEquals(Optional.empty(), of("NONE", "10", null, "0").usefulLife());
    }

    @Test
    @DisplayName("DEP-BR-032, DEP-7.2 accepts NONE for LAND with no useful life and no rate (DEP-E01-S02 AC12)")
    void acceptsNoneWithoutUsefulLifeAndRate_DEP_BR_032_DEP_7_2() {
        CategoryParameters parameters = of("NONE", null, null, "0");

        assertEquals(DepreciationMethod.NONE, parameters.method());
        assertEquals(Optional.empty(), parameters.usefulLife());
        assertEquals(Optional.empty(), parameters.decliningBalanceRate());
    }
}
