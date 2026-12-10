package com.northwindlending.depreciationservice.adapters.rest;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.not;
import static org.hamcrest.Matchers.notNullValue;
import static org.hamcrest.Matchers.nullValue;
import static org.junit.jupiter.api.Assertions.assertEquals;

import com.northwindlending.depreciationservice.support.TestTokens;
import io.quarkus.test.junit.QuarkusTest;
import io.restassured.response.Response;
import io.restassured.specification.RequestSpecification;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/**
 * {@code listFiscalPeriods} through the running application, with the Fiscal Calendar replaced by a stub of its
 * integration specification (DEL-006, INT-017).
 */
@QuarkusTest
class FiscalPeriodResourceIT {

    private static RequestSpecification as(String role, String... legalEntities) {
        return given().auth().oauth2(TestTokens.of(role, legalEntities));
    }

    private static Response periodsOf(String legalEntityId, int fiscalYear) {
        return as(TestTokens.ACCOUNTANT, "LE01")
                .queryParam("legalEntityId", legalEntityId)
                .queryParam("fiscalYear", fiscalYear)
                .when()
                .get("/v1/fiscal-periods");
    }

    @Test
    @DisplayName(
            "listFiscalPeriods DEP-BR-036 answers twelve consecutive periods covering fiscal year 2024 (DEP-E01-S01 AC1)")
    void listFiscalPeriodsAnswersTwelvePeriodsCoveringTheYear_DEP_BR_036() {
        Response response = periodsOf("LE01", 2024);

        response.then().statusCode(200).body("$", hasSize(12));
        List<Map<String, Object>> periods = response.jsonPath().getList("$");
        assertEquals("2024-01-01", periods.get(0).get("startDate"));
        assertEquals("2024-12-31", periods.get(11).get("endDate"));
        for (int i = 1; i < 12; i++) {
            LocalDate previousEnd = LocalDate.parse((String) periods.get(i - 1).get("endDate"));
            assertEquals(previousEnd.plusDays(1).toString(), periods.get(i).get("startDate"));
            assertEquals(i + 1, periods.get(i).get("period"));
        }
    }

    @Test
    @DisplayName(
            "listFiscalPeriods DEP-BR-036 lists period 13 with the end date of period 12 and no start date (DEP-E01-S01 AC2)")
    void listFiscalPeriodsListsPeriod13WithNoStartDate_DEP_BR_036() {
        periodsOf("LE01", 2026)
                .then()
                .statusCode(200)
                .body("$", hasSize(13))
                .body("[12].period", equalTo(13))
                .body("[12].endDate", equalTo("2026-12-31"))
                .body("[11].endDate", equalTo("2026-12-31"))
                .body("[12].startDate", nullValue());
    }

    @Test
    @DisplayName(
            "listFiscalPeriods DEP-BR-037, DEP-BR-123 shows period 3 of 2024 as calendar dates without a time (DEP-E01-S01 AC3)")
    void listFiscalPeriodsShowsDatesWithoutATime_DEP_BR_037_DEP_BR_123() {
        periodsOf("LE01", 2024)
                .then()
                .statusCode(200)
                .body("[2].startDate", equalTo("2024-03-01"))
                .body("[2].endDate", equalTo("2024-03-31"))
                .body("[3].startDate", equalTo("2024-04-01"));
    }

    @Test
    @DisplayName(
            "listFiscalPeriods DEP-BR-038 shows each period with its status: 3 closed, 4 in closing, 5 open (DEP-E01-S01 AC4)")
    void listFiscalPeriodsShowsTheStatusOfEachPeriod_DEP_BR_038() {
        periodsOf("LE01", 2024)
                .then()
                .statusCode(200)
                .body("[2].status", equalTo("CLOSED"))
                .body("[3].status", equalTo("CLOSING"))
                .body("[4].status", equalTo("OPEN"));
    }

    @ParameterizedTest(
            name =
                    "listFiscalPeriods DEP-BR-001, DEP-BR-004, DEP-3.1 shows the periods to the role {0} (DEP-E01-S01 AC7)")
    @ValueSource(strings = {TestTokens.ACCOUNTANT, TestTokens.SUPERVISOR, TestTokens.AUDITOR})
    void listFiscalPeriodsShowsThePeriodsToEachRole_DEP_BR_001_DEP_BR_004(String role) {
        as(role, "LE01")
                .queryParam("legalEntityId", "LE01")
                .queryParam("fiscalYear", 2024)
                .when()
                .get("/v1/fiscal-periods")
                .then()
                .statusCode(200)
                .body("$", hasSize(12));
    }

    @Test
    @DisplayName("listFiscalPeriods DEP-BR-001 refuses a user who holds none of the three roles")
    void listFiscalPeriodsRefusesAUserWithoutARole_DEP_BR_001() {
        as("depreciation-migrator", "LE01")
                .queryParam("legalEntityId", "LE01")
                .queryParam("fiscalYear", 2024)
                .when()
                .get("/v1/fiscal-periods")
                .then()
                .statusCode(403)
                .contentType("application/problem+json");
    }

    @ParameterizedTest(
            name = "DEP-BR-004, DEP-3.1 no user has a function to create or change a period: {0} is not allowed")
    @ValueSource(strings = {"POST", "PUT", "PATCH", "DELETE"})
    void noOperationCreatesOrChangesAPeriod_DEP_BR_004(String method) {
        as(TestTokens.SUPERVISOR, "LE01")
                .queryParam("legalEntityId", "LE01")
                .queryParam("fiscalYear", 2024)
                .when()
                .request(method, "/v1/fiscal-periods")
                .then()
                .statusCode(405);
    }

    @Test
    @DisplayName(
            "listFiscalPeriods DEP-BR-002 refuses a user of LE01 only who asks for LE02, and shows no period of LE02 (DEP-E01-S01 AC8)")
    void listFiscalPeriodsRefusesALegalEntityTheUserIsNotAuthorisedFor_DEP_BR_002() {
        as(TestTokens.ACCOUNTANT, "LE01")
                .queryParam("legalEntityId", "LE02")
                .queryParam("fiscalYear", 2024)
                .when()
                .get("/v1/fiscal-periods")
                .then()
                .statusCode(403)
                .contentType("application/problem+json")
                .body("type", containsString("legal-entity-not-authorised"))
                .body("legalEntityId", nullValue())
                .body("startDate", nullValue())
                .body("$", not(org.hamcrest.Matchers.hasKey("period")));
    }

    @Test
    @DisplayName("listFiscalPeriods answers 401 when the request carries no token")
    void listFiscalPeriodsRefusesARequestWithoutAToken() {
        given().queryParam("legalEntityId", "LE01")
                .queryParam("fiscalYear", 2024)
                .when()
                .get("/v1/fiscal-periods")
                .then()
                .statusCode(401);
    }

    @Test
    @DisplayName("listFiscalPeriods answers 400 naming the failing field when the legal entity is malformed")
    void listFiscalPeriodsAnswersAValidationProblemWhenTheLegalEntityIsMalformed() {
        as(TestTokens.ACCOUNTANT, "LE01")
                .queryParam("legalEntityId", "XX1")
                .queryParam("fiscalYear", 2024)
                .when()
                .get("/v1/fiscal-periods")
                .then()
                .statusCode(400)
                .contentType("application/problem+json")
                .body("errors[0].field", equalTo("legalEntityId"));
    }

    @Test
    @DisplayName("listFiscalPeriods answers 400 naming the failing field when the fiscal year is missing")
    void listFiscalPeriodsAnswersAValidationProblemWhenTheFiscalYearIsMissing() {
        as(TestTokens.ACCOUNTANT, "LE01")
                .queryParam("legalEntityId", "LE01")
                .when()
                .get("/v1/fiscal-periods")
                .then()
                .statusCode(400)
                .body("errors[0].field", equalTo("fiscalYear"));
    }

    @Test
    @DisplayName("listFiscalPeriods answers an empty list when the Fiscal Calendar has not generated the year")
    void listFiscalPeriodsAnswersAnEmptyListWhenTheCalendarHasNoSuchYear() {
        periodsOf("LE01", 2030).then().statusCode(200).body("$", hasSize(0));
    }

    @Test
    @DisplayName("listFiscalPeriods keeps the correlation identifier of the caller (INT-007)")
    void listFiscalPeriodsKeepsTheCorrelationIdOfTheCaller() {
        as(TestTokens.AUDITOR, "LE01")
                .header("X-Correlation-Id", "c-42")
                .queryParam("legalEntityId", "LE01")
                .queryParam("fiscalYear", 2024)
                .when()
                .get("/v1/fiscal-periods")
                .then()
                .statusCode(200)
                .header("X-Correlation-Id", equalTo("c-42"));
        as(TestTokens.AUDITOR, "LE01")
                .queryParam("legalEntityId", "LE01")
                .queryParam("fiscalYear", 2024)
                .when()
                .get("/v1/fiscal-periods")
                .then()
                .header("X-Correlation-Id", notNullValue());
    }
}
