package com.northwindlending.depreciationservice.adapters.rest;

import static com.northwindlending.depreciationservice.support.ProfileApi.as;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.everyItem;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.nullValue;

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
 * {@code getProfileSchedule} through the running application (DEP-E02-S02 AC1, AC2, AC9 to AC12). The profiles are
 * inserted through JDBC, as the cut-over would leave them, with the figures of DEP-EX-01 and DEP-EX-02. They use legal
 * entities LE27 and LE28.
 */
@QuarkusTest
class ProfileScheduleIT {

    private static final String LE = "LE27";
    private static final String OTHER = "LE28";
    private static boolean prepared;

    @Inject
    AgroalDataSource dataSource;

    @BeforeEach
    void profiles() throws Exception {
        if (prepared) {
            return;
        }
        prepared = true;
        insert("FA-02000001", LE, "SL", 5, "12000.00", "0.00", "12000.00", 2025, 3, "ACTIVE");
        insert("FA-02000002", LE, "SL", 7, "10000.00", "500.00", "9500.00", 2025, 8, "ACTIVE");
        insert("FA-02000003", LE, null, null, "800.00", null, null, 2026, 5, "PENDING");
        insert("FA-02000004", LE, "NONE", null, "900000.00", "0.00", "900000.00", 2026, 3, "NOT_DEPRECIATED");
        insert("FA-02000005", OTHER, "SL", 5, "6000.00", "0.00", "6000.00", 2025, 1, "ACTIVE");
    }

    private void insert(
            String assetId,
            String le,
            String method,
            Integer life,
            String cost,
            String residual,
            String base,
            int year,
            int period,
            String state)
            throws Exception {
        try (Connection connection = dataSource.getConnection();
                PreparedStatement statement = connection.prepareStatement(
                        "insert into depreciation_profile (asset_id, legal_entity_id, category_code, cost_centre,"
                                + " quantity, currency, acquisition_cost, in_service_date, in_service_year,"
                                + " in_service_period, method, useful_life, residual_value,"
                                + " residual_value_set_individually, low_value_treatment, depreciable_base,"
                                + " planned_end_year, planned_end_period, state, switched_to_straight_line,"
                                + " accumulated_depreciation, created_at) values (?, ?, 'MACH', 'CC-4100', 1, 'EUR',"
                                + " ?::numeric, make_date(?, ?, 1), ?, ?, ?, ?, ?::numeric, false, false,"
                                + " ?::numeric, ?, ?, ?, false, 0, now())")) {
            statement.setString(1, assetId);
            statement.setString(2, le);
            statement.setString(3, cost);
            statement.setInt(4, year);
            statement.setInt(5, period);
            statement.setInt(6, year);
            statement.setInt(7, period);
            statement.setString(8, method);
            statement.setObject(9, life);
            statement.setString(10, residual);
            statement.setString(11, base);
            statement.setObject(12, life == null ? null : year + life);
            statement.setObject(13, life == null ? null : 6);
            statement.setString(14, state);
            statement.executeUpdate();
        }
    }

    @Test
    @DisplayName(
            "getProfileSchedule DEP-BR-018, DEP-BR-021, DEP-BR-022, DEP-BR-027, DEP-BR-026, DEP-BR-028, DEP-EX-01 answers the straight-line schedule year by year (DEP-E02-S02 AC1)")
    void
            getProfileScheduleAnswersTheYearsOfExample01_DEP_BR_018_DEP_BR_021_DEP_BR_022_DEP_BR_027_DEP_BR_026_DEP_BR_028_DEP_EX_01() {
        as(TestTokens.ACCOUNTANT, LE)
                .when()
                .get("/v1/profiles/FA-02000001/schedule")
                .then()
                .statusCode(200)
                .body("assetId", equalTo("FA-02000001"))
                .body("currency", equalTo("EUR"))
                .body("plannedEndPeriod", equalTo("2030-P06"))
                .body("years.fiscalYear", contains(2025, 2026, 2027, 2028, 2029, 2030))
                .body("years[0].periods", hasSize(10))
                .body("years[5].periods", hasSize(6))
                .body(
                        "years.depreciationInYear",
                        contains("1200.00", "2400.00", "2400.00", "2400.00", "2400.00", "1200.00"))
                .body(
                        "years.accumulatedAtYearEnd",
                        contains("1200.00", "3600.00", "6000.00", "8400.00", "10800.00", "12000.00"))
                .body(
                        "years.netBookValueAtYearEnd",
                        contains("10800.00", "8400.00", "6000.00", "3600.00", "1200.00", "0.00"))
                .body("years[0].yearAmounts[0].yearAmount", equalTo("1200.00"))
                .body("years[0].yearAmounts[0].periodAmount", equalTo("120.00"))
                .body("years[1].yearAmounts[0].periodAmount", equalTo("200.00"))
                .body("years[1].yearAmounts[0].methodApplied", equalTo("STRAIGHT_LINE"))
                .body("years.periods.status.flatten()", everyItem(equalTo("PROJECTED")));
    }

    @Test
    @DisplayName(
            "getProfileSchedule DEP-BR-021, DEP-BR-022, DEP-BR-023, DEP-BR-025, DEP-EX-02 answers the periods and the segments with the rounding of example 02 (DEP-E02-S02 AC2, AC3, AC4)")
    void getProfileScheduleAnswersTheRoundedYearsOfExample02_DEP_BR_021_DEP_BR_022_DEP_BR_023_DEP_BR_025_DEP_EX_02() {
        as(TestTokens.SUPERVISOR, LE)
                .when()
                .get("/v1/profiles/FA-02000002/schedule")
                .then()
                .statusCode(200)
                .body("plannedEndPeriod", equalTo("2032-P06"))
                .body(
                        "years.depreciationInYear",
                        contains("678.55", "1357.20", "1357.20", "1357.08", "1357.08", "1357.20", "1357.08", "678.61"))
                .body(
                        "years.accumulatedAtYearEnd",
                        contains("678.55", "2035.75", "3392.95", "4750.03", "6107.11", "7464.31", "8821.39", "9500.00"))
                .body(
                        "years[0].periods.fiscalPeriod",
                        contains("2025-P08", "2025-P09", "2025-P10", "2025-P11", "2025-P12"))
                .body("years[0].periods.amount", everyItem(equalTo("135.71")))
                .body("years[7].periods.amount", contains("113.10", "113.10", "113.10", "113.10", "113.10", "113.11"))
                .body("years[7].periods[5].accumulatedDepreciation", equalTo("9500.00"))
                .body("years[7].periods[5].netBookValue", equalTo("500.00"))
                .body("years[1].yearAmounts[0].remainingDepreciableAmountAtStart", equalTo("8821.45"))
                .body("years[1].yearAmounts[0].periodsInSegment", equalTo(12))
                .body("years[1].yearAmounts[0].remainingPeriods", equalTo(78))
                .body("years[1].yearAmounts[0].yearAmount", equalTo("1357.15"))
                .body("years[1].yearAmounts[0].periodAmount", equalTo("113.10"))
                .body("years[0].yearAmounts[0].firstPeriod", equalTo("2025-P08"))
                .body("years[0].yearAmounts[0].periodsInSegment", equalTo(5))
                .body("years[0].yearAmounts[0].yearAmount", equalTo("678.57"));
    }

    @Test
    @DisplayName(
            "getProfileSchedule DEP-BR-015 answers no periods for a pending profile and one that is not depreciated (DEP-E02-S02 AC9)")
    void getProfileScheduleAnswersNoPeriodsForAProfileNotDepreciated_DEP_BR_015() {
        for (String assetId : List.of("FA-02000003", "FA-02000004")) {
            as(TestTokens.ACCOUNTANT, LE)
                    .when()
                    .get("/v1/profiles/" + assetId + "/schedule")
                    .then()
                    .statusCode(200)
                    .body("assetId", equalTo(assetId))
                    .body("years", hasSize(0))
                    .body("plannedEndPeriod", nullValue());
        }
    }

    @Test
    @DisplayName(
            "getProfileSchedule DEP-BR-001, DEP-BR-004, DEP-UF-01 is open to the accountant, the supervisor and the auditor (DEP-E02-S02 AC10)")
    void getProfileScheduleIsOpenToEveryRole_DEP_BR_001_DEP_BR_004_DEP_UF_01() {
        for (String role : List.of(TestTokens.ACCOUNTANT, TestTokens.SUPERVISOR, TestTokens.AUDITOR)) {
            as(role, LE)
                    .when()
                    .get("/v1/profiles/FA-02000001/schedule")
                    .then()
                    .statusCode(200)
                    .body("years", hasSize(6));
        }
    }

    @Test
    @DisplayName(
            "getProfileSchedule DEP-BR-002 refuses a user authorised for another legal entity as if the profile did not exist (DEP-E02-S02 AC11)")
    void getProfileScheduleRefusesAnotherLegalEntity_DEP_BR_002() {
        as(TestTokens.ACCOUNTANT, LE)
                .when()
                .get("/v1/profiles/FA-02000005/schedule")
                .then()
                .statusCode(404);
        as(TestTokens.ACCOUNTANT, OTHER)
                .when()
                .get("/v1/profiles/FA-02000001/schedule")
                .then()
                .statusCode(404);
    }

    @Test
    @DisplayName("getProfileSchedule answers 401 without a token and 404 for an unknown asset (DEP-E02-S02 AC12)")
    void getProfileScheduleAnswers401WithoutATokenAnd404ForAnUnknownAsset() {
        io.restassured.RestAssured.given()
                .when()
                .get("/v1/profiles/FA-02000001/schedule")
                .then()
                .statusCode(401);
        as(TestTokens.ACCOUNTANT, LE)
                .when()
                .get("/v1/profiles/FA-02999999/schedule")
                .then()
                .statusCode(404);
    }
}
