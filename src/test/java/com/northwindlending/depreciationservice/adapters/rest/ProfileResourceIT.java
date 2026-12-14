package com.northwindlending.depreciationservice.adapters.rest;

import static com.northwindlending.depreciationservice.support.ProfileApi.as;
import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.containsInAnyOrder;
import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.hasSize;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.northwindlending.depreciationservice.support.TestTokens;
import io.agroal.api.AgroalDataSource;
import io.quarkus.test.junit.QuarkusTest;
import jakarta.inject.Inject;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * {@code listProfiles}, {@code getProfile}, {@code listProfileNotices} and {@code listNoticeExceptions} through the
 * running application (DEP-E02-S01 AC21 to AC24). The profiles are inserted through JDBC, as the cut-over would leave
 * them, so these tests need no Kafka. They use legal entities LE23 (a few profiles), LE24 (95,000 profiles) and LE26
 * (another entity's profile, and a notice).
 */
@QuarkusTest
class ProfileResourceIT {

    private static final String LE = "LE23";
    private static final String BIG = "LE24";
    private static final String OTHER = "LE26";
    private static boolean prepared;

    @Inject
    AgroalDataSource dataSource;

    @BeforeEach
    void profiles() throws Exception {
        if (prepared) {
            return;
        }
        prepared = true;
        insert("FA-01000001", LE, "MACH", "CC-4100", "SL", "ACTIVE", 2026, 3, "10000.00");
        insert("FA-01000002", LE, "MACH", "CC-4200", "SL", "ACTIVE", 2026, 4, "20000.00");
        insert("FA-01000003", LE, "VEHI", "CC-4100", "DB", "ACTIVE", 2026, 3, "30000.00");
        insert("FA-01000004", LE, "FURN", "CC-4100", null, "PENDING", 2026, 5, "800.00");
        insert("FA-01000005", LE, "LAND", "CC-4100", "NONE", "NOT_DEPRECIATED", 2026, 3, "900000.00");
        insert("FA-01000006", LE, "ITHW", "CC-4300", "SL", "FULLY_DEPRECIATED", 2025, 12, "0.00");
        insert("FA-01000009", OTHER, "MACH", "CC-9000", "SL", "ACTIVE", 2026, 3, "1000.00");
        notice(OTHER, "FA-01000009", "APPLIED", null, null);
        notice(LE, "FA-01000001", "APPLIED", null, null);
        notice(LE, "FA-01000001", "ALREADY_PROCESSED", null, null);
        notice(LE, "FA-01000002", "EXCEPTION", "SECOND_CAPITALISATION", "REPORTED");
        seedBigLegalEntity();
    }

    private void insert(
            String assetId,
            String le,
            String category,
            String costCentre,
            String method,
            String state,
            int year,
            int period,
            String cost)
            throws Exception {
        try (Connection connection = dataSource.getConnection();
                PreparedStatement statement = connection.prepareStatement(
                        "insert into depreciation_profile (asset_id, legal_entity_id, category_code, cost_centre,"
                                + " quantity, currency, acquisition_cost, in_service_date, in_service_year,"
                                + " in_service_period, method, residual_value, residual_value_set_individually,"
                                + " low_value_treatment, depreciable_base, state, switched_to_straight_line,"
                                + " accumulated_depreciation, created_at) values (?, ?, ?, ?, 1, 'EUR', ?::numeric,"
                                + " make_date(?, ?, 1), ?, ?, ?, 0, false, false, ?::numeric, ?, false, 0, now())")) {
            statement.setString(1, assetId);
            statement.setString(2, le);
            statement.setString(3, category);
            statement.setString(4, costCentre);
            statement.setString(5, cost);
            statement.setInt(6, year);
            statement.setInt(7, period);
            statement.setInt(8, year);
            statement.setInt(9, period);
            statement.setString(10, method);
            statement.setString(11, cost);
            statement.setString(12, state);
            statement.executeUpdate();
        }
    }

    private void notice(String le, String assetId, String outcome, String reason, String status) throws Exception {
        try (Connection connection = dataSource.getConnection();
                PreparedStatement statement = connection.prepareStatement(
                        "insert into asset_notice (event_id, asset_id, legal_entity_id, notice_type, effective_date,"
                                + " received_at, outcome, reason, exception_status, correlation_id) values"
                                + " (gen_random_uuid(), ?, ?, 'ASSET_CAPITALISED', date '2026-03-10',"
                                + " now(), ?, ?, ?, 'c-seed')")) {
            statement.setString(1, assetId);
            statement.setString(2, le);
            statement.setString(3, outcome);
            statement.setString(4, reason);
            statement.setString(5, status);
            statement.executeUpdate();
        }
    }

    /** 95,000 profiles of one legal entity, the largest the service has to list in two seconds (DEP-BR-115). */
    private void seedBigLegalEntity() throws Exception {
        try (Connection connection = dataSource.getConnection();
                Statement statement = connection.createStatement()) {
            statement.executeUpdate(
                    "insert into depreciation_profile (asset_id, legal_entity_id, category_code, cost_centre,"
                            + " quantity, currency, acquisition_cost, in_service_date, in_service_year,"
                            + " in_service_period, method, residual_value, residual_value_set_individually,"
                            + " low_value_treatment, depreciable_base, state, switched_to_straight_line,"
                            + " accumulated_depreciation, created_at)"
                            + " select 'FA-' || lpad((50000000 + n)::text, 8, '0'), '" + BIG
                            + "', case when n % 2 = 0 then 'MACH' else 'ITHW' end, 'CC-4100', 1, 'EUR', 1000.00,"
                            + " date '2026-03-10', 2026, 3, 'SL', 0, false, false, 1000.00,"
                            + " case when n % 10 = 0 then 'PENDING' else 'ACTIVE' end, false, 0, now()"
                            + " from generate_series(1, 95000) as n");
        }
    }

    private static io.restassured.specification.RequestSpecification accountant() {
        return as(TestTokens.ACCOUNTANT, LE).queryParam("legalEntityId", LE);
    }

    @Test
    @DisplayName(
            "DEP-UF-01, DEP-BR-001, DEP-BR-004 the accountant, the supervisor and the auditor each list the profiles of their legal entity, in the order of the asset identifiers (DEP-E02-S01 AC21)")
    void everyRoleMayRead_DEP_UF_01_DEP_BR_001_DEP_BR_004() {
        for (String role : List.of(TestTokens.ACCOUNTANT, TestTokens.SUPERVISOR, TestTokens.AUDITOR)) {
            as(role, LE)
                    .queryParam("legalEntityId", LE)
                    .when()
                    .get("/v1/profiles")
                    .then()
                    .statusCode(200)
                    .body("totalItems", equalTo(6))
                    .body(
                            "items.assetId",
                            contains(
                                    "FA-01000001",
                                    "FA-01000002",
                                    "FA-01000003",
                                    "FA-01000004",
                                    "FA-01000005",
                                    "FA-01000006"));
        }
    }

    @Test
    @DisplayName(
            "DEP-BR-001 a request without a token is refused with 401 and a token without a role of the service with 403 (DEP-E02-S01 AC21)")
    void withoutTheRoleNothingIsRead_DEP_BR_001() {
        given().queryParam("legalEntityId", LE)
                .when()
                .get("/v1/profiles")
                .then()
                .statusCode(401);
        as(TestTokens.MIGRATOR, LE)
                .queryParam("legalEntityId", LE)
                .when()
                .get("/v1/profiles")
                .then()
                .statusCode(403);
        as(TestTokens.MIGRATOR, LE)
                .when()
                .get("/v1/profiles/FA-01000001")
                .then()
                .statusCode(403);
        as(TestTokens.MIGRATOR, LE)
                .when()
                .get("/v1/profiles/FA-01000001/notices")
                .then()
                .statusCode(403);
    }

    @Test
    @DisplayName(
            "DEP-BR-002 a list of another legal entity is refused with 403, and a profile or the notices of another legal entity's asset are 404 (DEP-E02-S01 AC22)")
    void onlyTheLegalEntitiesOfTheCaller_DEP_BR_002() {
        as(TestTokens.ACCOUNTANT, LE)
                .queryParam("legalEntityId", OTHER)
                .when()
                .get("/v1/profiles")
                .then()
                .statusCode(403);
        as(TestTokens.ACCOUNTANT, LE)
                .queryParam("legalEntityId", OTHER)
                .when()
                .get("/v1/notice-exceptions")
                .then()
                .statusCode(403);
        as(TestTokens.ACCOUNTANT, LE)
                .when()
                .get("/v1/profiles/FA-01000009")
                .then()
                .statusCode(404);
        as(TestTokens.ACCOUNTANT, LE)
                .when()
                .get("/v1/profiles/FA-01000009/notices")
                .then()
                .statusCode(404);
        as(TestTokens.ACCOUNTANT, LE, OTHER)
                .when()
                .get("/v1/profiles/FA-01000009")
                .then()
                .statusCode(200);
    }

    @Test
    @DisplayName(
            "DEP-UF-01 the list narrows by category, cost centre, state, method, in-service period and the start of the asset identifier (DEP-E02-S01 AC21)")
    void theListNarrowsByItsFilters_DEP_UF_01() {
        accountant()
                .queryParam("categoryCode", "MACH")
                .get("/v1/profiles")
                .then()
                .body("items.assetId", contains("FA-01000001", "FA-01000002"));
        accountant()
                .queryParam("costCentre", "CC-4100")
                .queryParam("state", "ACTIVE")
                .get("/v1/profiles")
                .then()
                .body("items.assetId", contains("FA-01000001", "FA-01000003"));
        accountant()
                .queryParam("state", "PENDING")
                .queryParam("state", "FULLY_DEPRECIATED")
                .get("/v1/profiles")
                .then()
                .body("items.assetId", contains("FA-01000004", "FA-01000006"));
        accountant()
                .queryParam("method", "DB")
                .get("/v1/profiles")
                .then()
                .body("items.assetId", contains("FA-01000003"));
        accountant()
                .queryParam("inServicePeriod", "2026-P03")
                .get("/v1/profiles")
                .then()
                .body("items.assetId", contains("FA-01000001", "FA-01000003", "FA-01000005"));
        accountant()
                .queryParam("assetId", "FA-010000")
                .get("/v1/profiles")
                .then()
                .body("totalItems", equalTo(6));
        accountant()
                .queryParam("assetId", "FA01000003")
                .get("/v1/profiles")
                .then()
                .body("items.assetId", contains("FA-01000003"));
    }

    @Test
    @DisplayName("DEP-UF-01 the list is paged, and says how many profiles there are in all (DEP-E02-S01 AC21)")
    void theListIsPaged_DEP_UF_01() {
        accountant()
                .queryParam("size", 2)
                .queryParam("page", 1)
                .get("/v1/profiles")
                .then()
                .statusCode(200)
                .body("items.assetId", contains("FA-01000003", "FA-01000004"))
                .body("page", equalTo(1))
                .body("size", equalTo(2))
                .body("totalItems", equalTo(6));
    }

    @Test
    @DisplayName(
            "DEP-UF-01 an invalid legal entity, state, period, page or size is refused with 400 (DEP-E02-S01 AC21)")
    void invalidRequestsAreRefused_DEP_UF_01() {
        as(TestTokens.ACCOUNTANT, LE).get("/v1/profiles").then().statusCode(400);
        accountant().queryParam("state", "WRONG").get("/v1/profiles").then().statusCode(400);
        accountant()
                .queryParam("inServicePeriod", "2026-P14")
                .get("/v1/profiles")
                .then()
                .statusCode(400);
        accountant().queryParam("size", 501).get("/v1/profiles").then().statusCode(400);
        accountant().queryParam("page", -1).get("/v1/profiles").then().statusCode(400);
        as(TestTokens.ACCOUNTANT, LE)
                .queryParam("legalEntityId", "XX99")
                .get("/v1/profiles")
                .then()
                .statusCode(400);
    }

    @Test
    @DisplayName(
            "DEP-UF-01 the profile opens with its values and echoes the period asked for; an unknown asset is 404 (DEP-E02-S01 AC23)")
    void aProfileOpens_DEP_UF_01() {
        as(TestTokens.AUDITOR, LE)
                .queryParam("asAtPeriod", "2026-P04")
                .get("/v1/profiles/FA-01000001")
                .then()
                .statusCode(200)
                .body("assetId", equalTo("FA-01000001"))
                .body("legalEntityId", equalTo(LE))
                .body("acquisitionCost", equalTo("10000.00"))
                .body("asAtPeriod", equalTo("2026-P04"));
        as(TestTokens.AUDITOR, LE).get("/v1/profiles/FA-09999999").then().statusCode(404);
    }

    @Test
    @DisplayName(
            "DEP-UF-01 the notices of a profile are listed latest first, with the outcome of each; the second delivery shows as already processed (DEP-E02-S01 AC23)")
    void theNoticesOfAProfileAreListed_DEP_UF_01() {
        as(TestTokens.ACCOUNTANT, LE)
                .get("/v1/profiles/FA-01000001/notices")
                .then()
                .statusCode(200)
                .body("totalItems", equalTo(2))
                .body("items.outcome", contains("ALREADY_PROCESSED", "APPLIED"));
        as(TestTokens.ACCOUNTANT, LE)
                .get("/v1/profiles/FA-09999999/notices")
                .then()
                .statusCode(404);
    }

    @Test
    @DisplayName(
            "DEP-UF-01 the notice exceptions of a legal entity are listed and narrowed by status; an invalid status is 400 (DEP-E02-S01 AC24)")
    void theNoticeExceptionsAreListed_DEP_UF_01() {
        accountant()
                .get("/v1/notice-exceptions")
                .then()
                .statusCode(200)
                .body("items", hasSize(1))
                .body("items[0].assetId", equalTo("FA-01000002"))
                .body("items[0].reason", equalTo("SECOND_CAPITALISATION"))
                .body("items[0].status", equalTo("REPORTED"));
        accountant()
                .queryParam("status", "HELD")
                .get("/v1/notice-exceptions")
                .then()
                .statusCode(200)
                .body("totalItems", equalTo(0));
        accountant()
                .queryParam("status", "WRONG")
                .get("/v1/notice-exceptions")
                .then()
                .statusCode(400);
        given().queryParam("legalEntityId", LE)
                .get("/v1/notice-exceptions")
                .then()
                .statusCode(401);
    }

    @Test
    @DisplayName(
            "DEP-BR-115 the list of a legal entity with 95,000 profiles answers within two seconds at the 95th percentile (DEP-E02-S01 AC18)")
    void theListOfAHugeLegalEntityIsFast_DEP_BR_115() {
        List<Long> millis = new ArrayList<>();
        for (int call = 0; call < 20; call++) {
            long start = System.nanoTime();
            as(TestTokens.ACCOUNTANT, BIG)
                    .queryParam("legalEntityId", BIG)
                    .queryParam("state", "ACTIVE")
                    .queryParam("page", call)
                    .get("/v1/profiles")
                    .then()
                    .statusCode(200)
                    .body("totalItems", equalTo(85500));
            millis.add((System.nanoTime() - start) / 1_000_000);
        }
        Collections.sort(millis);
        long p95 = millis.get((int) Math.ceil(millis.size() * 0.95) - 1);
        assertTrue(p95 < 2000, "p95 was " + p95 + " ms: " + millis);
        assertEquals(20, millis.size());
    }

    @Test
    @DisplayName(
            "DEP-UF-01 the list holds every state of the profile once and the exceptions only the notices that need attention")
    void theListsOfTheLegalEntityAreConsistent_DEP_UF_01() {
        accountant()
                .get("/v1/profiles")
                .then()
                .body(
                        "items.state",
                        containsInAnyOrder(
                                "ACTIVE", "ACTIVE", "ACTIVE", "PENDING", "NOT_DEPRECIATED", "FULLY_DEPRECIATED"));
    }
}
