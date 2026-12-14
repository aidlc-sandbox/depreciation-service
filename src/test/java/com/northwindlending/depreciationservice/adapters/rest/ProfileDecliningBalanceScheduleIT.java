package com.northwindlending.depreciationservice.adapters.rest;

import static com.northwindlending.depreciationservice.support.ProfileApi.as;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.nullValue;

import com.northwindlending.depreciationservice.support.TestTokens;
import io.agroal.api.AgroalDataSource;
import io.quarkus.test.junit.QuarkusTest;
import jakarta.inject.Inject;
import java.sql.Connection;
import java.sql.PreparedStatement;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * {@code getProfileSchedule} and {@code getProfile} of a declining-balance profile through the running application
 * (DEP-E02-S03 AC1, AC2, AC9, AC10), with the figures of DEP-EX-03. The profiles use legal entities LE29 and LE30.
 */
@QuarkusTest
class ProfileDecliningBalanceScheduleIT {

    private static final String LE = "LE29";
    private static final String OTHER = "LE30";
    private static boolean prepared;

    @Inject
    AgroalDataSource dataSource;

    @BeforeEach
    void profiles() throws Exception {
        if (prepared) {
            return;
        }
        prepared = true;
        insert("FA-00050302", LE, "VEHI", "DB", 5, "40", "25000.00", "1250.00", "23750.00", 2025, 4);
        insert("FA-03000002", LE, "MACH", "SL", 5, null, "12000.00", "0.00", "12000.00", 2025, 3);
    }

    private void insert(
            String assetId,
            String le,
            String category,
            String method,
            int life,
            String rate,
            String cost,
            String residual,
            String base,
            int year,
            int period)
            throws Exception {
        try (Connection connection = dataSource.getConnection();
                PreparedStatement statement = connection.prepareStatement(
                        "insert into depreciation_profile (asset_id, legal_entity_id, category_code, cost_centre,"
                                + " quantity, currency, acquisition_cost, in_service_date, in_service_year,"
                                + " in_service_period, method, useful_life, declining_balance_rate, residual_value,"
                                + " residual_value_set_individually, low_value_treatment, depreciable_base,"
                                + " planned_end_year, planned_end_period, state, switched_to_straight_line,"
                                + " accumulated_depreciation, created_at) values (?, ?, ?, 'CC-4100', 1, 'EUR',"
                                + " ?::numeric, make_date(?, ?, 15), ?, ?, ?, ?, ?::numeric, ?::numeric, false, false,"
                                + " ?::numeric, ?, 6, 'ACTIVE', false, 0, now())")) {
            statement.setString(1, assetId);
            statement.setString(2, le);
            statement.setString(3, category);
            statement.setString(4, cost);
            statement.setInt(5, year);
            statement.setInt(6, period);
            statement.setInt(7, year);
            statement.setInt(8, period);
            statement.setString(9, method);
            statement.setInt(10, life);
            statement.setString(11, rate);
            statement.setString(12, residual);
            statement.setString(13, base);
            statement.setInt(14, year + life);
            statement.executeUpdate();
        }
    }

    @Test
    @DisplayName(
            "getProfileSchedule DEP-BR-027, DEP-BR-019, DEP-BR-020, DEP-BR-022, DEP-BR-023, DEP-EX-03 answers the declining-balance years of example 03 (DEP-E02-S03 AC1)")
    void
            getProfileScheduleAnswersTheYearsOfExample03_DEP_BR_027_DEP_BR_019_DEP_BR_020_DEP_BR_022_DEP_BR_023_DEP_EX_03() {
        as(TestTokens.ACCOUNTANT, LE)
                .when()
                .get("/v1/profiles/FA-00050302/schedule")
                .then()
                .statusCode(200)
                .body("plannedEndPeriod", equalTo("2030-P06"))
                .body("years.fiscalYear", contains(2025, 2026, 2027, 2028, 2029, 2030))
                .body(
                        "years.yearAmounts.remainingDepreciableAmountAtStart.flatten()",
                        contains("23750.00", "18999.98", "11400.02", "6840.02", "4104.02", "1368.02"))
                .body(
                        "years.yearAmounts.yearAmount.flatten()",
                        contains("4750.00", "7599.99", "4560.01", "2736.01", "2736.01", "1368.02"))
                .body(
                        "years.yearAmounts.periodAmount.flatten()",
                        contains("527.78", "633.33", "380.00", "228.00", "228.00", "228.00"))
                .body(
                        "years.depreciationInYear",
                        contains("4750.02", "7599.96", "4560.00", "2736.00", "2736.00", "1368.02"))
                .body(
                        "years.accumulatedAtYearEnd",
                        contains("4750.02", "12349.98", "16909.98", "19645.98", "22381.98", "23750.00"))
                .body(
                        "years.netBookValueAtYearEnd",
                        contains("20249.98", "12650.02", "8090.02", "5354.02", "2618.02", "1250.00"))
                .body("years[5].periods[5].amount", equalTo("228.02"));
    }

    @Test
    @DisplayName(
            "getProfileSchedule DEP-BR-020, DEP-EX-03 states the method applied, the amounts compared and the segment that switched (DEP-E02-S03 AC2, AC10)")
    void getProfileScheduleStatesTheMethodAppliedAndTheAmountsCompared_DEP_BR_020_DEP_EX_03() {
        as(TestTokens.SUPERVISOR, LE)
                .when()
                .get("/v1/profiles/FA-00050302/schedule")
                .then()
                .statusCode(200)
                .body(
                        "years.yearAmounts.methodApplied.flatten()",
                        contains(
                                "DECLINING_BALANCE",
                                "DECLINING_BALANCE",
                                "DECLINING_BALANCE",
                                "DECLINING_BALANCE",
                                "STRAIGHT_LINE_AFTER_SWITCH",
                                "STRAIGHT_LINE_AFTER_SWITCH"))
                .body(
                        "years.yearAmounts.switchedInSegment.flatten()",
                        contains(false, false, false, false, true, false))
                .body(
                        "years.yearAmounts.decliningBalanceYearAmount.flatten()",
                        contains("4750.00", "7599.99", "4560.01", "2736.01", "1641.61", "273.60"))
                .body(
                        "years.yearAmounts.straightLineYearAmount.flatten()",
                        contains("2375.00", "4222.22", "3257.15", "2736.01", "2736.01", "1368.02"));
    }

    @Test
    @DisplayName("getProfileSchedule DEP-BR-015 leaves the amounts compared out for a straight-line profile")
    void getProfileScheduleLeavesTheComparisonOutForStraightLine_DEP_BR_015() {
        as(TestTokens.ACCOUNTANT, LE)
                .when()
                .get("/v1/profiles/FA-03000002/schedule")
                .then()
                .statusCode(200)
                .body("years[0].yearAmounts[0].decliningBalanceYearAmount", nullValue())
                .body("years[0].yearAmounts[0].straightLineYearAmount", nullValue())
                .body("years[0].yearAmounts[0].switchedInSegment", equalTo(false));
    }

    @Test
    @DisplayName(
            "getProfile DEP-BR-020, DEP-BR-029 records the switch only when a run switches it; the schedule shows it projected (DEP-E02-S03 AC2)")
    void getProfileRecordsTheSwitchOnlyWhenARunSwitchesIt_DEP_BR_020_DEP_BR_029() {
        as(TestTokens.ACCOUNTANT, LE)
                .when()
                .get("/v1/profiles/FA-00050302")
                .then()
                .statusCode(200)
                .body("switchedToStraightLine", equalTo(false));
        as(TestTokens.ACCOUNTANT, LE)
                .when()
                .get("/v1/profiles/FA-03000002")
                .then()
                .statusCode(200)
                .body("switchedToStraightLine", equalTo(false));
    }

    @Test
    @DisplayName(
            "getProfileSchedule DEP-BR-001, DEP-BR-004, DEP-BR-002, DEP-UF-01 is open to the three roles of the legal entity and refused to another (DEP-E02-S03 AC9)")
    void getProfileScheduleIsOpenToTheRolesOfTheLegalEntity_DEP_BR_001_DEP_BR_004_DEP_BR_002_DEP_UF_01() {
        for (String role : new String[] {TestTokens.ACCOUNTANT, TestTokens.SUPERVISOR, TestTokens.AUDITOR}) {
            as(role, LE).when().get("/v1/profiles/FA-00050302/schedule").then().statusCode(200);
            as(role, LE).when().get("/v1/profiles/FA-00050302").then().statusCode(200);
        }
        as(TestTokens.ACCOUNTANT, OTHER)
                .when()
                .get("/v1/profiles/FA-00050302/schedule")
                .then()
                .statusCode(404);
        as(TestTokens.ACCOUNTANT, OTHER)
                .when()
                .get("/v1/profiles/FA-00050302")
                .then()
                .statusCode(404);
    }
}
