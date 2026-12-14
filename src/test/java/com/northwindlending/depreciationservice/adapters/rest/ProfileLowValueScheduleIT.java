package com.northwindlending.depreciationservice.adapters.rest;

import static com.northwindlending.depreciationservice.support.ProfileApi.as;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.hasSize;

import com.northwindlending.depreciationservice.support.TestTokens;
import io.agroal.api.AgroalDataSource;
import io.quarkus.test.junit.QuarkusTest;
import jakarta.inject.Inject;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * {@code getProfileSchedule} and {@code getProfile} for low-value profiles, through the running application
 * (DEP-E02-S04 AC1 to AC9), with the four assets of DEP-EX-14. The profiles are inserted through JDBC as the decision of
 * creation leaves them. They use legal entities LE31 and LE32.
 */
@QuarkusTest
class ProfileLowValueScheduleIT {

    private static final String LE = "LE31";
    private static final String OTHER = "LE32";
    private static boolean prepared;

    @Inject
    AgroalDataSource dataSource;

    @BeforeEach
    void profiles() throws Exception {
        if (prepared) {
            return;
        }
        prepared = true;
        insert("FA-04140001", "OFFC", "480.00", 5, true, 2026);
        insert("FA-04140002", "OFFC", "500.00", 5, true, 2026);
        insert("FA-04140003", "OFFC", "520.00", 5, false, 2031);
        insert("FA-04140004", "TOOL", "480.00", 4, false, 2030);
    }

    private void insert(String assetId, String category, String cost, int life, boolean lowValue, int endYear)
            throws Exception {
        try (Connection connection = dataSource.getConnection();
                PreparedStatement statement = connection.prepareStatement(
                        "insert into depreciation_profile (asset_id, legal_entity_id, category_code, cost_centre,"
                                + " quantity, currency, acquisition_cost, in_service_date, in_service_year,"
                                + " in_service_period, method, useful_life, residual_value,"
                                + " residual_value_set_individually, low_value_treatment, depreciable_base,"
                                + " planned_end_year, planned_end_period, state, switched_to_straight_line,"
                                + " accumulated_depreciation, created_at) values (?, ?, ?, 'CC-4100', 1, 'EUR',"
                                + " ?::numeric, '2026-05-12', 2026, 5, 'SL', ?, 0.00, false, ?, ?::numeric,"
                                + " ?, ?, 'ACTIVE', false, 0, now())")) {
            statement.setString(1, assetId);
            statement.setString(2, LE);
            statement.setString(3, category);
            statement.setString(4, cost);
            statement.setInt(5, life);
            statement.setBoolean(6, lowValue);
            statement.setString(7, cost);
            statement.setInt(8, endYear);
            statement.setInt(9, lowValue ? 5 : 6);
            statement.executeUpdate();
        }
    }

    @Test
    @DisplayName(
            "getProfileSchedule DEP-EX-14, DEP-BR-097, DEP-BR-027, DEP-BR-028, DEP-BR-030 shows the whole cost in 2026-P05 for 480.00 and for the threshold of 500.00 (DEP-E02-S04 AC1, AC2, AC5)")
    void getProfileScheduleShowsTheWholeCostInOnePeriod_DEP_EX_14_DEP_BR_097_DEP_BR_027_DEP_BR_028_DEP_BR_030() {
        for (String cost : List.of("480.00", "500.00")) {
            String assetId = cost.equals("480.00") ? "FA-04140001" : "FA-04140002";
            as(TestTokens.ACCOUNTANT, LE)
                    .when()
                    .get("/v1/profiles/" + assetId + "/schedule")
                    .then()
                    .statusCode(200)
                    .body("plannedEndPeriod", equalTo("2026-P05"))
                    .body("years", hasSize(1))
                    .body("years[0].fiscalYear", equalTo(2026))
                    .body("years[0].periods", hasSize(1))
                    .body("years[0].periods.fiscalPeriod", contains("2026-P05"))
                    .body("years[0].periods[0].amount", equalTo(cost))
                    .body("years[0].periods[0].accumulatedDepreciation", equalTo(cost))
                    .body("years[0].periods[0].netBookValue", equalTo("0.00"))
                    .body("years[0].depreciationInYear", equalTo(cost))
                    .body("years[0].netBookValueAtYearEnd", equalTo("0.00"))
                    .body("years[0].yearAmounts", hasSize(1))
                    .body("years[0].yearAmounts[0].yearAmount", equalTo(cost))
                    .body("years[0].yearAmounts[0].methodApplied", equalTo("LOW_VALUE"))
                    .body("years[0].yearAmounts[0].periodsInSegment", equalTo(1));
        }
    }

    @Test
    @DisplayName(
            "getProfileSchedule DEP-EX-14, DEP-BR-097 follows the general rules above the threshold and in a category not eligible (DEP-E02-S04 AC3, AC4)")
    void getProfileScheduleFollowsTheGeneralRulesOtherwise_DEP_EX_14_DEP_BR_097() {
        as(TestTokens.ACCOUNTANT, LE)
                .when()
                .get("/v1/profiles/FA-04140003/schedule")
                .then()
                .statusCode(200)
                .body("plannedEndPeriod", equalTo("2031-P06"))
                .body("years[0].yearAmounts[0].yearAmount", equalTo("52.00"))
                .body("years[0].periods", hasSize(8))
                .body("years[0].periods[0].fiscalPeriod", equalTo("2026-P05"))
                .body("years[0].periods[0].amount", equalTo("6.50"))
                .body("years[0].periods[7].amount", equalTo("6.50"))
                .body("years[0].netBookValueAtYearEnd", equalTo("468.00"));
        as(TestTokens.ACCOUNTANT, LE)
                .when()
                .get("/v1/profiles/FA-04140004/schedule")
                .then()
                .statusCode(200)
                .body("plannedEndPeriod", equalTo("2030-P06"))
                .body("years[0].periods[0].amount", equalTo("7.50"))
                .body("years[0].depreciationInYear", equalTo("60.00"))
                .body("years[0].netBookValueAtYearEnd", equalTo("420.00"));
    }

    @Test
    @DisplayName(
            "getProfile DEP-BR-098, DEP-BR-097, DEP-3.2, DEP-UF-01 answers whether the low-value treatment applies, as decided at creation and kept (DEP-E02-S04 AC6, AC7, AC9)")
    void getProfileAnswersTheDecisionOfCreation_DEP_BR_098_DEP_BR_097_DEP_3_2_DEP_UF_01() {
        as(TestTokens.ACCOUNTANT, LE)
                .when()
                .get("/v1/profiles/FA-04140001")
                .then()
                .statusCode(200)
                .body("lowValueTreatment", equalTo(true))
                .body("plannedEndPeriod", equalTo("2026-P05"))
                .body("residualValue", equalTo("0.00"));
        as(TestTokens.ACCOUNTANT, LE)
                .when()
                .get("/v1/profiles/FA-04140003")
                .then()
                .statusCode(200)
                .body("lowValueTreatment", equalTo(false));
    }

    @Test
    @DisplayName(
            "getProfileSchedule, getProfile DEP-BR-001, DEP-BR-004, DEP-BR-002, DEP-UF-01 are open to the three roles of the legal entity and refused to a user of another (DEP-E02-S04 AC8)")
    void aLowValueProfileIsOpenToTheRolesOfItsLegalEntity_DEP_BR_001_DEP_BR_004_DEP_BR_002_DEP_UF_01() {
        for (String role : List.of(TestTokens.ACCOUNTANT, TestTokens.SUPERVISOR, TestTokens.AUDITOR)) {
            as(role, LE)
                    .when()
                    .get("/v1/profiles/FA-04140001/schedule")
                    .then()
                    .statusCode(200)
                    .body("years[0].periods[0].amount", equalTo("480.00"));
            as(role, LE)
                    .when()
                    .get("/v1/profiles/FA-04140001")
                    .then()
                    .statusCode(200)
                    .body("lowValueTreatment", equalTo(true));
        }
        as(TestTokens.ACCOUNTANT, OTHER)
                .when()
                .get("/v1/profiles/FA-04140001/schedule")
                .then()
                .statusCode(404);
        as(TestTokens.ACCOUNTANT, OTHER)
                .when()
                .get("/v1/profiles/FA-04140001")
                .then()
                .statusCode(404);
    }
}
