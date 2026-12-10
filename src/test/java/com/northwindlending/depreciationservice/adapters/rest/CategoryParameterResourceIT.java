package com.northwindlending.depreciationservice.adapters.rest;

import static com.northwindlending.depreciationservice.support.CategoryParametersApi.VERSIONS;
import static com.northwindlending.depreciationservice.support.CategoryParametersApi.accountant;
import static com.northwindlending.depreciationservice.support.CategoryParametersApi.approve;
import static com.northwindlending.depreciationservice.support.CategoryParametersApi.as;
import static com.northwindlending.depreciationservice.support.CategoryParametersApi.clockAt;
import static com.northwindlending.depreciationservice.support.CategoryParametersApi.importAll;
import static com.northwindlending.depreciationservice.support.CategoryParametersApi.migrated;
import static com.northwindlending.depreciationservice.support.CategoryParametersApi.proposal;
import static com.northwindlending.depreciationservice.support.CategoryParametersApi.propose;
import static com.northwindlending.depreciationservice.support.CategoryParametersApi.proposed;
import static com.northwindlending.depreciationservice.support.CategoryParametersApi.reject;
import static com.northwindlending.depreciationservice.support.CategoryParametersApi.supervisor;
import static com.northwindlending.depreciationservice.support.CategoryParametersApi.view;
import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.endsWith;
import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.notNullValue;
import static org.hamcrest.Matchers.nullValue;

import com.northwindlending.depreciationservice.support.TestTokens;
import io.quarkus.test.junit.QuarkusTest;
import io.restassured.http.ContentType;
import io.restassured.response.ValidatableResponse;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/**
 * The operations of the category parameters through the running application, with the Fiscal Calendar and the Asset
 * Register replaced by stubs of their integration specifications (DEL-006, INT-017). Each test works on a legal entity
 * and category of its own, so the tests do not depend on one another.
 */
@QuarkusTest
class CategoryParameterResourceIT {

    private static final String PROBLEM = "application/problem+json";

    @BeforeEach
    void fixTheClock() throws Exception {
        clockAt("2024-05-02T08:15:00Z");
    }

    private static ValidatableResponse list(String role, String legalEntityId, String query) {
        return as("viewer-1", Set.of(role), legalEntityId)
                .when()
                .get(VERSIONS + "?legalEntityId=" + legalEntityId + query)
                .then();
    }

    // ------------------------------------------------------------------------------------------
    // proposeCategoryParameters

    @Test
    @DisplayName(
            "proposeCategoryParameters DEP-BR-031, DEP-BR-032, DEP-UF-04 creates a PROPOSED version with its number, proposer and time (DEP-E01-S02 AC1)")
    void proposeCreatesAProposedVersion_DEP_BR_031_DEP_BR_032_DEP_UF_04() {
        propose("accountant-1", proposal("LE06", "BLDG", "2025-01-01", "SL", 33, null, "10", false))
                .statusCode(201)
                .contentType(ContentType.JSON)
                .body("versionState", equalTo("PROPOSED"))
                .body("version", equalTo(1))
                .body("legalEntityId", equalTo("LE06"))
                .body("categoryCode", equalTo("BLDG"))
                .body("validFrom", equalTo("2025-01-01"))
                .body("method", equalTo("SL"))
                .body("usefulLife", equalTo(33))
                .body("decliningBalanceRate", nullValue())
                .body("residualValuePercentage", equalTo("10"))
                .body("lowValueEligible", equalTo(false))
                .body("proposedBy", equalTo("accountant-1"))
                .body("proposedAt", equalTo("2024-05-02T08:15:00Z"))
                .body("decidedBy", nullValue())
                .body("versionId", notNullValue());
    }

    @Test
    @DisplayName("proposeCategoryParameters DEP-BR-031 gives each proposal the next version number of its category")
    void proposeGivesTheNextVersionNumber_DEP_BR_031() {
        propose("accountant-1", proposal("LE06", "TOOL", "2025-01-01", "SL", 4, null, "0", false))
                .statusCode(201)
                .body("version", equalTo(1));

        propose("accountant-1", proposal("LE06", "TOOL", "2025-02-01", "SL", 4, null, "0", false))
                .statusCode(201)
                .body("version", equalTo(2));
    }

    @ParameterizedTest(name = "proposeCategoryParameters DEP-BR-032 refuses useful life {0} and creates nothing (AC2)")
    @ValueSource(strings = {"0", "51", "7.5"})
    void proposeRefusesAUsefulLifeOutsideOneToFifty_DEP_BR_032(String usefulLife) {
        Object life = usefulLife.contains(".") ? Double.valueOf(usefulLife) : Integer.valueOf(usefulLife);

        propose("accountant-1", proposal("LE05", "FURN", "2025-01-01", "SL", life, null, "0", false))
                .statusCode(400)
                .contentType(PROBLEM)
                .body("errors.field", hasItem("usefulLife"));

        list(TestTokens.AUDITOR, "LE05", "&categoryCode=FURN").statusCode(200).body("totalItems", equalTo(0));
    }

    @Test
    @DisplayName("proposeCategoryParameters DEP-BR-032 refuses a method that is not SL, DB or NONE (DEP-E01-S02 AC2)")
    void proposeRefusesAnUnknownMethod_DEP_BR_032() {
        propose("accountant-1", proposal("LE05", "FURN", "2025-01-01", "STRAIGHT", 5, null, "0", false))
                .statusCode(400)
                .body("errors.field", hasItem("method"));

        list(TestTokens.AUDITOR, "LE05", "&categoryCode=FURN").body("totalItems", equalTo(0));
    }

    @Test
    @DisplayName(
            "proposeCategoryParameters DEP-BR-032 accepts DB for VEHI with life 5, rate 40 % and residual 5 % (AC3)")
    void proposeAcceptsDecliningBalanceForVehicles_DEP_BR_032() {
        propose("accountant-1", proposal("LE05", "VEHI", "2025-01-01", "DB", 5, "40", "5", false))
                .statusCode(201)
                .body("method", equalTo("DB"))
                .body("decliningBalanceRate", equalTo("40"))
                .body("residualValuePercentage", equalTo("5"));
    }

    @ParameterizedTest(name = "proposeCategoryParameters DEP-BR-032 refuses DB with the rate {0} (AC3)")
    @ValueSource(strings = {"0", "100.01", "40.123", "-1"})
    void proposeRefusesADecliningBalanceRateOutsideZeroToOneHundred_DEP_BR_032(String rate) {
        propose("accountant-1", proposal("LE05", "OFFC", "2025-01-01", "DB", 5, rate, "5", false))
                .statusCode(400)
                .body("errors.field", hasItem("decliningBalanceRate"));
    }

    @Test
    @DisplayName("proposeCategoryParameters DEP-BR-032 refuses DB without a rate (DEP-E01-S02 AC3)")
    void proposeRefusesDecliningBalanceWithoutARate_DEP_BR_032() {
        propose("accountant-1", proposal("LE05", "OFFC", "2025-01-01", "DB", 5, null, "5", false))
                .statusCode(400)
                .body("errors.field", hasItem("decliningBalanceRate"));
    }

    @ParameterizedTest(name = "proposeCategoryParameters DEP-BR-032 refuses a rate for method {0} (AC3)")
    @ValueSource(strings = {"SL", "NONE"})
    void proposeRefusesARateForStraightLineAndNone_DEP_BR_032(String method) {
        propose("accountant-1", proposal("LE05", "OFFC", "2025-01-01", method, 5, "40", "5", false))
                .statusCode(400)
                .body("errors.field", hasItem("decliningBalanceRate"));

        list(TestTokens.AUDITOR, "LE05", "&categoryCode=OFFC").body("totalItems", equalTo(0));
    }

    @Test
    @DisplayName("proposeCategoryParameters DEP-BR-032 accepts a residual value of 50 % (DEP-E01-S02 AC4)")
    void proposeAcceptsAResidualValueOfFiftyPercent_DEP_BR_032() {
        propose("accountant-1", proposal("LE05", "SOFT", "2025-01-01", "SL", 3, null, "50", false))
                .statusCode(201)
                .body("residualValuePercentage", equalTo("50"));
    }

    @ParameterizedTest(name = "proposeCategoryParameters DEP-BR-032 refuses the residual value {0} % (AC4)")
    @ValueSource(strings = {"50.01", "-1", "10.123"})
    void proposeRefusesAResidualValueOutsideZeroToFiftyPercent_DEP_BR_032(String residual) {
        propose("accountant-1", proposal("LE05", "ITHW", "2025-01-01", "SL", 3, null, residual, false))
                .statusCode(400)
                .body("errors.field", hasItem("residualValuePercentage"));

        list(TestTokens.AUDITOR, "LE05", "&categoryCode=ITHW").body("totalItems", equalTo(0));
    }

    @Test
    @DisplayName("proposeCategoryParameters DEP-BR-032 refuses a category that is not in the Asset Register (AC5)")
    void proposeRefusesAnUnknownCategory_DEP_BR_032() {
        propose("accountant-1", proposal("LE05", "ZZZZ", "2025-01-01", "SL", 5, null, "0", false))
                .statusCode(409)
                .contentType(PROBLEM)
                .body("type", endsWith("/unknown-category"));

        list(TestTokens.AUDITOR, "LE05", "&categoryCode=ZZZZ").body("totalItems", equalTo(0));
    }

    @Test
    @DisplayName(
            "proposeCategoryParameters DEP-BR-033 refuses a valid-from date before the earliest open period, 2024-04-30 against 2024-05-01 (AC6)")
    void proposeRefusesAValidFromBeforeTheEarliestOpenPeriod_DEP_BR_033() {
        propose("accountant-1", proposal("LE03", "ITHW", "2024-04-30", "SL", 5, null, "0", false))
                .statusCode(409)
                .contentType(PROBLEM)
                .body("type", endsWith("/valid-from-before-open-period"));

        propose("accountant-1", proposal("LE03", "ITHW", "2024-05-01", "SL", 5, null, "0", false))
                .statusCode(201)
                .body("validFrom", equalTo("2024-05-01"));
    }

    @Test
    @DisplayName("proposeCategoryParameters DEP-BR-123 answers the proposal time in UTC, 23:30 on 2024-04-30 (AC17)")
    void proposeAnswersTheTimeInUtc_DEP_BR_123() throws Exception {
        clockAt("2024-04-30T23:30:00Z");

        String versionId = proposed("accountant-1", "LE06", "ITHW", "2025-01-01");

        view(TestTokens.AUDITOR, "LE06", versionId).statusCode(200).body("proposedAt", equalTo("2024-04-30T23:30:00Z"));
    }

    // -------------------------------------------------------------- approveCategoryParameters,
    // rejectCategoryParameters

    @Test
    @DisplayName(
            "approveCategoryParameters DEP-BR-033, DEP-BR-003, DEP-UF-05 refuses the proposer, who also holds the accountant role, and lets B approve (AC7)")
    void approveRefusesTheProposerWhateverRolesTheyHold_DEP_BR_033_DEP_BR_003_DEP_UF_05() {
        Set<String> both = Set.of(TestTokens.ACCOUNTANT, TestTokens.SUPERVISOR);
        String versionId = as("supervisor-A", both, "LE04")
                .contentType(ContentType.JSON)
                .body(proposal("LE04", "MACH", "2025-01-01", "SL", 7, null, "5", false))
                .post(VERSIONS)
                .then()
                .statusCode(201)
                .extract()
                .path("versionId");

        as("supervisor-A", both, "LE04")
                .post(VERSIONS + "/" + versionId + "/approve")
                .then()
                .statusCode(409)
                .contentType(PROBLEM)
                .body("type", endsWith("/four-eyes"));
        as("supervisor-A", both, "LE04")
                .contentType(ContentType.JSON)
                .body(Map.of("reason", "Mine"))
                .post(VERSIONS + "/" + versionId + "/reject")
                .then()
                .statusCode(409)
                .body("type", endsWith("/four-eyes"));
        view(TestTokens.AUDITOR, "LE04", versionId).body("versionState", equalTo("PROPOSED"));

        approve("supervisor-B", "LE04", versionId)
                .statusCode(200)
                .body("versionState", equalTo("APPROVED"))
                .body("decidedBy", equalTo("supervisor-B"))
                .body("decidedAt", equalTo("2024-05-02T08:15:00Z"));
    }

    @Test
    @DisplayName(
            "listCategoryParameterVersions DEP-BR-033, DEP-18.1.2 gives each approved version its validity up to the day before the next, and changes none (AC8)")
    void listDerivesTheEndOfValidityFromTheNextApprovedVersion_DEP_BR_033_DEP_18_1_2() {
        importAll(List.of(migrated("LE04", "FURN", "2023-01-01", "SL", 8, null, "0", true)))
                .statusCode(200);
        String second = proposed("accountant-1", "LE04", "FURN", "2024-07-01");
        approve("supervisor-B", "LE04", second).statusCode(200);

        list(TestTokens.SUPERVISOR, "LE04", "&categoryCode=FURN&versionState=APPROVED")
                .statusCode(200)
                .body("totalItems", equalTo(2))
                .body("items.validFrom", contains("2023-01-01", "2024-07-01"))
                .body("items[0].validTo", equalTo("2024-06-30"))
                .body("items[1].validTo", nullValue())
                .body("items.version", contains(1, 2))
                .body("items.versionState", contains("APPROVED", "APPROVED"));
        view(TestTokens.SUPERVISOR, "LE04", second)
                .body("validTo", nullValue())
                .body("proposedBy", equalTo("accountant-1"));
    }

    @Test
    @DisplayName(
            "approveCategoryParameters DEP-BR-033, DEP-18.1.2 refuses an approval whose valid-from date an approved version already has (AC9)")
    void approveRefusesAValidFromDateThatIsTaken_DEP_BR_033_DEP_18_1_2() {
        String first = proposed("accountant-1", "LE06", "MACH", "2024-07-01");
        String second = proposed("accountant-2", "LE06", "MACH", "2024-07-01");
        approve("supervisor-B", "LE06", first).statusCode(200);

        approve("supervisor-B", "LE06", second)
                .statusCode(409)
                .contentType(PROBLEM)
                .body("type", endsWith("/valid-from-taken"));

        view(TestTokens.AUDITOR, "LE06", second).body("versionState", equalTo("PROPOSED"));
    }

    @Test
    @DisplayName(
            "rejectCategoryParameters DEP-BR-033, DEP-UF-05 keeps the reason, the rejecter and the time, and the version never becomes valid (AC10)")
    void rejectKeepsTheReasonTheRejecterAndTheTime_DEP_BR_033_DEP_UF_05() {
        String versionId = proposed("accountant-1", "LE04", "ITHW", "2025-01-01");

        reject("supervisor-B", "LE04", versionId, "Five years is too short")
                .statusCode(200)
                .body("versionState", equalTo("REJECTED"))
                .body("rejectionReason", equalTo("Five years is too short"))
                .body("decidedBy", equalTo("supervisor-B"))
                .body("decidedAt", equalTo("2024-05-02T08:15:00Z"))
                .body("validTo", nullValue());
    }

    @Test
    @DisplayName("rejectCategoryParameters DEP-BR-033 refuses a rejection without a reason (DEP-E01-S02 AC10)")
    void rejectRefusesARejectionWithoutAReason_DEP_BR_033() {
        String versionId = proposed("accountant-1", "LE04", "OFFC", "2025-01-01");

        supervisor("supervisor-B", "LE04")
                .contentType(ContentType.JSON)
                .body(Map.of("reason", "  "))
                .post(VERSIONS + "/" + versionId + "/reject")
                .then()
                .statusCode(400)
                .contentType(PROBLEM)
                .body("errors.field", hasItem("reason"));

        view(TestTokens.AUDITOR, "LE04", versionId).body("versionState", equalTo("PROPOSED"));
    }

    @Test
    @DisplayName(
            "approveCategoryParameters, rejectCategoryParameters DEP-BR-033 refuse a version that is already APPROVED or REJECTED (AC11)")
    void decidedVersionsCannotBeDecidedAgain_DEP_BR_033() {
        String approved = proposed("accountant-1", "LE04", "SOFT", "2025-01-01");
        approve("supervisor-B", "LE04", approved).statusCode(200);
        String rejected = proposed("accountant-1", "LE04", "SOFT", "2025-02-01");
        reject("supervisor-B", "LE04", rejected, "No").statusCode(200);

        approve("supervisor-C", "LE04", approved).statusCode(409).body("type", endsWith("/not-proposed"));
        reject("supervisor-C", "LE04", approved, "Late").statusCode(409).body("type", endsWith("/not-proposed"));
        approve("supervisor-C", "LE04", rejected).statusCode(409).body("type", endsWith("/not-proposed"));
        reject("supervisor-C", "LE04", rejected, "Again").statusCode(409).body("type", endsWith("/not-proposed"));
    }

    // ------------------------------------------------------------------------------------------------ roles and legal
    // entities

    @Test
    @DisplayName(
            "proposeCategoryParameters, approveCategoryParameters, rejectCategoryParameters DEP-BR-001, DEP-BR-004 refuse the auditor (AC15)")
    void theAuditorCannotProposeApproveOrReject_DEP_BR_001_DEP_BR_004_DEP_UF_04_DEP_UF_05() {
        String versionId = proposed("accountant-1", "LE04", "VEHI", "2025-01-01");
        Map<String, Object> proposal = proposal("LE04", "VEHI", "2025-02-01", "SL", 5, null, "0", false);

        as("auditor-1", Set.of(TestTokens.AUDITOR), "LE04")
                .contentType(ContentType.JSON)
                .body(proposal)
                .post(VERSIONS)
                .then()
                .statusCode(403)
                .contentType(PROBLEM);
        as("auditor-1", Set.of(TestTokens.AUDITOR), "LE04")
                .post(VERSIONS + "/" + versionId + "/approve")
                .then()
                .statusCode(403);
        as("auditor-1", Set.of(TestTokens.AUDITOR), "LE04")
                .contentType(ContentType.JSON)
                .body(Map.of("reason", "No"))
                .post(VERSIONS + "/" + versionId + "/reject")
                .then()
                .statusCode(403);

        list(TestTokens.AUDITOR, "LE04", "&categoryCode=VEHI").body("totalItems", equalTo(1));
        view(TestTokens.AUDITOR, "LE04", versionId).body("versionState", equalTo("PROPOSED"));
    }

    @Test
    @DisplayName(
            "approveCategoryParameters, rejectCategoryParameters DEP-BR-001, DEP-UF-05 refuse an accountant who is not a supervisor (AC15)")
    void anAccountantWhoIsNotASupervisorCannotApproveOrReject_DEP_BR_001_DEP_UF_05() {
        String versionId = proposed("accountant-1", "LE04", "TOOL", "2025-01-01");

        accountant("accountant-2", "LE04")
                .post(VERSIONS + "/" + versionId + "/approve")
                .then()
                .statusCode(403);
        accountant("accountant-2", "LE04")
                .contentType(ContentType.JSON)
                .body(Map.of("reason", "No"))
                .post(VERSIONS + "/" + versionId + "/reject")
                .then()
                .statusCode(403);

        view(TestTokens.AUDITOR, "LE04", versionId).body("versionState", equalTo("PROPOSED"));
    }

    @Test
    @DisplayName(
            "proposeCategoryParameters DEP-BR-002, DEP-19.4 refuses a proposal for a legal entity the user is not authorised for (AC16)")
    void proposeRefusesAForeignLegalEntity_DEP_BR_002_DEP_19_4() {
        accountant("accountant-1", "LE05")
                .contentType(ContentType.JSON)
                .body(proposal("LE01", "TOOL", "2025-03-01", "SL", 4, null, "0", false))
                .post(VERSIONS)
                .then()
                .statusCode(403)
                .contentType(PROBLEM);
    }

    @Test
    @DisplayName(
            "listCategoryParameterVersions DEP-BR-002, DEP-19.4 refuses a legal entity the user is not authorised for (AC16)")
    void listRefusesAForeignLegalEntity_DEP_BR_002_DEP_19_4() {
        accountant("accountant-1", "LE01")
                .get(VERSIONS + "?legalEntityId=LE05")
                .then()
                .statusCode(403)
                .contentType(PROBLEM);
    }

    @Test
    @DisplayName(
            "getCategoryParameterVersion, approveCategoryParameters, rejectCategoryParameters DEP-BR-002, DEP-19.4 answer 404 for a version of another legal entity (AC16)")
    void aVersionOfAnotherLegalEntityIsNotFound_DEP_BR_002_DEP_19_4() {
        String foreign = proposed("accountant-1", "LE05", "BLDG", "2025-01-01");

        accountant("accountant-1", "LE01")
                .get(VERSIONS + "/" + foreign)
                .then()
                .statusCode(404)
                .contentType(PROBLEM);
        approve("supervisor-B", "LE01", foreign).statusCode(404);
        reject("supervisor-B", "LE01", foreign, "No").statusCode(404);
        view(TestTokens.AUDITOR, "LE05", foreign).body("versionState", equalTo("PROPOSED"));
    }

    @Test
    @DisplayName(
            "listCategoryParameterVersions DEP-BR-004, DEP-19.4 shows the auditor every version with state, proposer, decider, times and reasons (AC16)")
    void theAuditorSeesEveryVersionWithItsHistory_DEP_BR_004_DEP_19_4() {
        String approved = proposed("accountant-1", "LE05", "MACH", "2025-01-01");
        approve("supervisor-B", "LE05", approved).statusCode(200);
        String rejected = proposed("accountant-2", "LE05", "MACH", "2025-02-01");
        reject("supervisor-C", "LE05", rejected, "Not needed").statusCode(200);
        proposed("accountant-1", "LE05", "MACH", "2025-03-01");

        list(TestTokens.AUDITOR, "LE05", "&categoryCode=MACH")
                .statusCode(200)
                .body("items.versionState", contains("APPROVED", "REJECTED", "PROPOSED"))
                .body("items.proposedBy", contains("accountant-1", "accountant-2", "accountant-1"))
                .body("items.decidedBy", contains("supervisor-B", "supervisor-C", null))
                .body("items.proposedAt", hasSize(3))
                .body("items[0].decidedAt", equalTo("2024-05-02T08:15:00Z"))
                .body("items.rejectionReason", contains(null, "Not needed", null))
                .body("items.reason", hasSize(3));
    }

    // ------------------------------------------------------------------------------------- listing, filters and the
    // token

    @Test
    @DisplayName(
            "listCategoryParameterVersions DEP-3.2, DEP-UF-04 lists the versions filtered by category and by state, a page at a time (AC18)")
    void listFiltersByCategoryAndStateAndPages_DEP_3_2_DEP_UF_04() {
        String approved = proposed("accountant-1", "LE06", "SOFT", "2025-01-01");
        approve("supervisor-B", "LE06", approved).statusCode(200);
        proposed("accountant-1", "LE06", "SOFT", "2025-02-01");
        proposed("accountant-1", "LE06", "OFFC", "2025-01-01");

        list(TestTokens.ACCOUNTANT, "LE06", "&categoryCode=SOFT").body("totalItems", equalTo(2));
        list(TestTokens.ACCOUNTANT, "LE06", "&versionState=APPROVED&categoryCode=SOFT")
                .body("items.versionId", contains(approved));
        list(TestTokens.ACCOUNTANT, "LE06", "&categoryCode=SOFT&size=1&page=1")
                .body("items", hasSize(1))
                .body("page", equalTo(1))
                .body("size", equalTo(1))
                .body("totalItems", equalTo(2))
                .body("items[0].version", equalTo(2));
        list(TestTokens.ACCOUNTANT, "LE06", "&categoryCode=OFFC").body("items.categoryCode", contains("OFFC"));
    }

    @Test
    @DisplayName("listCategoryParameterVersions refuses a page size above 500 as invalid input (SEC-007)")
    void listRefusesAPageSizeAbove500() {
        list(TestTokens.ACCOUNTANT, "LE06", "&size=501").statusCode(400).contentType(PROBLEM);
    }

    @Test
    @DisplayName("getCategoryParameterVersion answers a version that does not exist with 404 (SEC-014)")
    void getAnswers404ForAnUnknownVersion() {
        view(TestTokens.ACCOUNTANT, "LE06", UUID.randomUUID().toString())
                .statusCode(404)
                .contentType(PROBLEM)
                .body("status", equalTo(404));
    }

    @Test
    @DisplayName("listCategoryParameterVersions DEP-BR-001 answers 401 without a bearer token (SEC-001)")
    void listAnswers401WithoutAToken_DEP_BR_001() {
        given().get(VERSIONS + "?legalEntityId=LE06").then().statusCode(401);
    }

    @Test
    @DisplayName(
            "importMigratedCategoryParameters DEP-BR-001 refuses every role of a user, as the load is the migrator's alone (SEC-003)")
    void importIsRefusedToEveryUserRole_DEP_BR_001() {
        for (String role : List.of(TestTokens.ACCOUNTANT, TestTokens.SUPERVISOR, TestTokens.AUDITOR)) {
            as("user-1", Set.of(role), "LE06")
                    .contentType(ContentType.JSON)
                    .body(List.of(migrated("LE06", "LAND", "2023-01-01", "NONE", null, null, "0", false)))
                    .post("/v1/migrated-category-parameter-versions")
                    .then()
                    .statusCode(403);
        }
        list(TestTokens.AUDITOR, "LE06", "&categoryCode=LAND").body("totalItems", equalTo(0));
    }
}
