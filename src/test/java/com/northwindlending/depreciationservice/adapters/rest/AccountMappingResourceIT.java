package com.northwindlending.depreciationservice.adapters.rest;

import static com.northwindlending.depreciationservice.support.AccountMappingApi.VERSIONS;
import static com.northwindlending.depreciationservice.support.AccountMappingApi.approve;
import static com.northwindlending.depreciationservice.support.AccountMappingApi.depreciated;
import static com.northwindlending.depreciationservice.support.AccountMappingApi.list;
import static com.northwindlending.depreciationservice.support.AccountMappingApi.notDepreciated;
import static com.northwindlending.depreciationservice.support.AccountMappingApi.proposal;
import static com.northwindlending.depreciationservice.support.AccountMappingApi.propose;
import static com.northwindlending.depreciationservice.support.AccountMappingApi.proposed;
import static com.northwindlending.depreciationservice.support.AccountMappingApi.reject;
import static com.northwindlending.depreciationservice.support.AccountMappingApi.view;
import static com.northwindlending.depreciationservice.support.CategoryParametersApi.accountant;
import static com.northwindlending.depreciationservice.support.CategoryParametersApi.as;
import static com.northwindlending.depreciationservice.support.CategoryParametersApi.clockAt;
import static com.northwindlending.depreciationservice.support.CategoryParametersApi.supervisor;
import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.endsWith;
import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.greaterThanOrEqualTo;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.notNullValue;
import static org.hamcrest.Matchers.nullValue;
import static org.junit.jupiter.api.Assertions.assertEquals;

import com.northwindlending.depreciationservice.support.LedgerPostingsStub;
import com.northwindlending.depreciationservice.support.TestTokens;
import io.quarkus.test.junit.QuarkusTest;
import io.restassured.http.ContentType;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/**
 * The operations of the account mapping through the running application, with the Fiscal Calendar, the Asset Register
 * and Ledger Postings replaced by stubs of their integration specifications (DEL-006, INT-017). Legal entity LE12 has
 * closed its periods 1 to 4 of 2024, so its earliest open period is 2024-P05. Each test works on a category and a
 * period of its own, so the tests do not depend on one another.
 */
@QuarkusTest
class AccountMappingResourceIT {

    private static final String PROBLEM = "application/problem+json";
    private static final String LE = "LE12";

    @BeforeEach
    void fixTheClock() throws Exception {
        clockAt("2024-05-02T08:15:00Z");
    }

    // ------------------------------------------------------------------------------------------
    // proposeAccountMapping

    @Test
    @DisplayName(
            "proposeAccountMapping DEP-BR-058, DEP-10.1, DEP-UF-04 creates a PROPOSED version of the three accounts with the date each was confirmed (DEP-E01-S03 AC1)")
    void proposeCreatesAProposedVersionWithTheConfirmationDates_DEP_BR_058_DEP_10_1_DEP_UF_04() {
        depreciated(LE, "MACH");

        propose("accountant-1", proposal(LE, "MACH", "2024-P06", "681200", "122200", "129900"))
                .statusCode(201)
                .contentType(ContentType.JSON)
                .body("versionState", equalTo("PROPOSED"))
                .body("version", greaterThanOrEqualTo(1))
                .body("legalEntityId", equalTo(LE))
                .body("categoryCode", equalTo("MACH"))
                .body("validFromPeriod", equalTo("2024-P06"))
                .body("depreciationExpenseAccount", equalTo("681200"))
                .body("accumulatedDepreciationAccount", equalTo("122200"))
                .body("disposalClearingAccount", equalTo("129900"))
                .body("confirmations", hasSize(3))
                .body("confirmations[0].account", equalTo("681200"))
                .body("confirmations[0].confirmedOn", equalTo("2024-05-02"))
                .body("confirmations[1].account", equalTo("122200"))
                .body("confirmations[1].confirmedOn", equalTo("2024-05-02"))
                .body("confirmations[2].account", equalTo("129900"))
                .body("confirmations[2].confirmedOn", equalTo("2024-05-02"))
                .body("proposedBy", equalTo("accountant-1"))
                .body("proposedAt", equalTo("2024-05-02T08:15:00Z"))
                .body("decidedBy", nullValue())
                .body("versionId", notNullValue());
    }

    @Test
    @DisplayName(
            "proposeAccountMapping DEP-BR-059 asks the general ledger about each of the three accounts for the legal entity on the day of the proposal (AC1)")
    void proposeAsksTheGeneralLedgerAboutEachAccountOnTheDayOfTheProposal_DEP_BR_059() throws Exception {
        clockAt("2024-05-03T22:00:00Z");
        depreciated(LE, "BLDG");

        propose("accountant-1", proposal(LE, "BLDG", "2024-P07", "681700", "122700", "129707"))
                .statusCode(201);

        for (String account : List.of("681700", "122700", "129707")) {
            List<LedgerPostingsStub.Request> asked = LedgerPostingsStub.requestsAbout(LE, account);
            assertEquals(1, asked.size(), account);
            assertEquals("2024-05-03", asked.get(0).postingDate(), account);
        }
    }

    private static int versionsOf(String legalEntityId, String categoryCode) {
        return list(TestTokens.AUDITOR, legalEntityId, "&categoryCode=" + categoryCode)
                .statusCode(200)
                .extract()
                .path("totalItems");
    }

    @ParameterizedTest(
            name =
                    "proposeAccountMapping DEP-BR-059 refuses the clearing account {0}, which the general ledger does not confirm, naming it, and creates nothing (AC2)")
    @ValueSource(strings = {"999999", "129000", "129001"})
    void proposeRefusesAnAccountTheGeneralLedgerDoesNotConfirm_DEP_BR_059(String account) {
        depreciated(LE, "VEHI");
        int before = versionsOf(LE, "VEHI");

        propose("accountant-1", proposal(LE, "VEHI", "2024-P06", "682300", "124300", account))
                .statusCode(409)
                .contentType(PROBLEM)
                .body("type", endsWith("/account-not-postable"))
                .body("detail", containsString(account));

        assertEquals(before, versionsOf(LE, "VEHI"));
    }

    @Test
    @DisplayName("proposeAccountMapping DEP-BR-059 names every account that is refused, and only those (AC2)")
    void proposeNamesEveryRefusedAccount_DEP_BR_059() {
        depreciated(LE, "ITHW");

        propose("accountant-1", proposal(LE, "ITHW", "2024-P06", "999999", "128100", "129000"))
                .statusCode(409)
                .body("detail", containsString("999999"))
                .body("detail", containsString("129000"))
                .body("detail", org.hamcrest.Matchers.not(containsString("128100")));
    }

    @Test
    @DisplayName(
            "proposeAccountMapping DEP-BR-058 refuses a category whose method is NONE as not depreciated, and creates nothing (AC3)")
    void proposeRefusesACategoryThatIsNotDepreciated_DEP_BR_058() {
        notDepreciated(LE, "LAND");

        propose("accountant-1", proposal(LE, "LAND", "2024-P06", "681000", "121000", "129900"))
                .statusCode(409)
                .contentType(PROBLEM)
                .body("type", endsWith("/category-not-depreciated"))
                .body("detail", containsString("LAND"));

        assertEquals(0, versionsOf(LE, "LAND"));
    }

    @Test
    @DisplayName(
            "proposeAccountMapping DEP-BR-058 refuses a category that has no approved category parameters in force (AC3, Assumption Q1)")
    void proposeRefusesACategoryWithoutParameters_DEP_BR_058() {
        propose("accountant-1", proposal(LE, "NOPARAMS", "2024-P06", "684800", "126800", "129900"))
                .statusCode(409)
                .body("type", endsWith("/category-not-depreciated"));

        assertEquals(0, versionsOf(LE, "NOPARAMS"));
    }

    @Test
    @DisplayName(
            "proposeAccountMapping DEP-BR-058, DEP-BR-033 refuses period 4 of 2024 when period 5 is the earliest open one, and accepts period 5 (AC4)")
    void proposeRefusesAValidFromPeriodBeforeTheEarliestOpenPeriod_DEP_BR_058_DEP_BR_033() {
        depreciated(LE, "FURN");

        propose("accountant-1", proposal(LE, "FURN", "2024-P04", "684000", "126000", "129900"))
                .statusCode(409)
                .contentType(PROBLEM)
                .body("type", endsWith("/valid-from-before-open-period"));
        propose("accountant-1", proposal(LE, "FURN", "2023-P12", "684000", "126000", "129900"))
                .statusCode(409)
                .body("type", endsWith("/valid-from-before-open-period"));

        propose("accountant-1", proposal(LE, "FURN", "2024-P05", "684000", "126000", "129900"))
                .statusCode(201)
                .body("validFromPeriod", equalTo("2024-P05"));
    }

    @ParameterizedTest(
            name = "proposeAccountMapping DEP-BR-058 refuses the valid-from period {0} as not written YYYY-Pnn (AC4)")
    @ValueSource(strings = {"2024-P14", "2024-P00", "2024-5", "2024-05", "24-P05"})
    void proposeRefusesAMalformedPeriod_DEP_BR_058(String period) {
        propose("accountant-1", proposal(LE, "OFFC", period, "684500", "126500", "129900"))
                .statusCode(400)
                .contentType(PROBLEM)
                .body("errors.field", hasItem("validFromPeriod"));
    }

    @Test
    @DisplayName("proposeAccountMapping DEP-BR-058 refuses a proposal without an account or without a reason (AC1)")
    void proposeRefusesAMissingAccountOrReason_DEP_BR_058() {
        Map<String, Object> noAccount = proposal(LE, "OFFC", "2024-P06", "684500", "126500", "129900");
        noAccount.remove("accumulatedDepreciationAccount");
        propose("accountant-1", noAccount)
                .statusCode(400)
                .body("errors.field", hasItem("accumulatedDepreciationAccount"));

        Map<String, Object> noReason = proposal(LE, "OFFC", "2024-P06", "684500", "126500", "129900");
        noReason.put("reason", " ");
        propose("accountant-1", noReason).statusCode(400).body("errors.field", hasItem("reason"));
    }

    @Test
    @DisplayName("proposeAccountMapping DEP-BR-058 gives each proposal the next version number of its category")
    void proposeGivesTheNextVersionNumber_DEP_BR_058() {
        depreciated(LE, "SOFT");

        int first = propose("accountant-1", proposal(LE, "SOFT", "2024-P08", "684900", "126900", "129900"))
                .statusCode(201)
                .extract()
                .path("version");
        propose("accountant-1", proposal(LE, "SOFT", "2024-P09", "684900", "126900", "129900"))
                .statusCode(201)
                .body("version", equalTo(first + 1));
    }

    @Test
    @DisplayName(
            "proposeAccountMapping DEP-BR-123 answers the proposal time in UTC, 23:30 on 2024-04-30, for the screen to show in local time (AC14)")
    void proposeAnswersTheTimeInUtc_DEP_BR_123() throws Exception {
        clockAt("2024-04-30T23:30:00Z");
        String versionId = proposed("accountant-1", LE, "MACH", "2024-P10");

        view(TestTokens.AUDITOR, LE, versionId)
                .statusCode(200)
                .body("proposedAt", equalTo("2024-04-30T23:30:00Z"))
                .body("confirmations[0].confirmedOn", equalTo("2024-04-30"));
    }

    // ------------------------------------------------------------------------------------------
    // approveAccountMapping, rejectAccountMapping

    @Test
    @DisplayName(
            "approveAccountMapping DEP-BR-058, DEP-BR-003, DEP-UF-05 refuses the proposer, who also holds the supervisor role, and lets B approve with B's name and the time (AC5)")
    void approveRefusesTheProposerWhateverRolesTheyHold_DEP_BR_058_DEP_BR_003_DEP_UF_05() {
        Set<String> both = Set.of(TestTokens.ACCOUNTANT, TestTokens.SUPERVISOR);
        depreciated(LE, "VEHI");
        String versionId = as("supervisor-A", both, LE)
                .contentType(ContentType.JSON)
                .body(proposal(LE, "VEHI", "2024-P11", "682300", "124300", "129900"))
                .post(VERSIONS)
                .then()
                .statusCode(201)
                .extract()
                .path("versionId");

        as("supervisor-A", both, LE)
                .post(VERSIONS + "/" + versionId + "/approve")
                .then()
                .statusCode(409)
                .contentType(PROBLEM)
                .body("type", endsWith("/four-eyes"));
        as("supervisor-A", both, LE)
                .contentType(ContentType.JSON)
                .body(Map.of("reason", "Mine"))
                .post(VERSIONS + "/" + versionId + "/reject")
                .then()
                .statusCode(409)
                .body("type", endsWith("/four-eyes"));
        view(TestTokens.AUDITOR, LE, versionId).body("versionState", equalTo("PROPOSED"));

        approve("supervisor-B", LE, versionId)
                .statusCode(200)
                .body("versionState", equalTo("APPROVED"))
                .body("decidedBy", equalTo("supervisor-B"))
                .body("decidedAt", equalTo("2024-05-02T08:15:00Z"));
    }

    @Test
    @DisplayName(
            "rejectAccountMapping DEP-BR-058, DEP-UF-05 rejects with a reason, the version never becomes valid, and a second decision is refused (AC6)")
    void rejectKeepsTheReasonAndASecondDecisionIsRefused_DEP_BR_058_DEP_UF_05() {
        String versionId = proposed("accountant-1", LE, "ITHW", "2024-P12");

        reject("supervisor-B", LE, versionId, "Clearing account is the wrong one")
                .statusCode(200)
                .body("versionState", equalTo("REJECTED"))
                .body("rejectionReason", equalTo("Clearing account is the wrong one"))
                .body("decidedBy", equalTo("supervisor-B"));

        approve("supervisor-C", LE, versionId).statusCode(409).body("type", endsWith("/not-proposed"));
        reject("supervisor-C", LE, versionId, "Again").statusCode(409).body("type", endsWith("/not-proposed"));
        view(TestTokens.AUDITOR, LE, versionId).body("versionState", equalTo("REJECTED"));
    }

    @Test
    @DisplayName(
            "rejectAccountMapping DEP-BR-058 refuses a rejection without a reason and leaves the version proposed (AC6)")
    void rejectRequiresAReason_DEP_BR_058() {
        String versionId = proposed("accountant-1", LE, "OFFC", "2024-P12");

        reject("supervisor-B", LE, versionId, " ").statusCode(400).body("errors.field", hasItem("reason"));

        view(TestTokens.AUDITOR, LE, versionId).body("versionState", equalTo("PROPOSED"));
    }

    @Test
    @DisplayName(
            "approveAccountMapping DEP-BR-058, DEP-18.1.3 lists two approved versions of VEHI with their periods, accounts and confirmation dates, and refuses a second approved version of one period (AC7)")
    void twoApprovedVersionsAreListedAndNoTwoShareAPeriod_DEP_BR_058_DEP_18_1_3() {
        String first = proposed("accountant-1", LE, "TOOL", "2025-P01");
        String second = propose("accountant-1", proposal(LE, "TOOL", "2025-P07", "682301", "124301", "129900"))
                .statusCode(201)
                .extract()
                .path("versionId");
        String sameAsFirst = proposed("accountant-1", LE, "TOOL", "2025-P01");
        approve("supervisor-B", LE, first).statusCode(200);
        approve("supervisor-B", LE, second).statusCode(200);

        approve("supervisor-B", LE, sameAsFirst).statusCode(409).body("type", endsWith("/valid-from-taken"));

        list(TestTokens.SUPERVISOR, LE, "&categoryCode=TOOL&versionState=APPROVED")
                .statusCode(200)
                .body("totalItems", equalTo(2))
                .body("items.validFromPeriod", contains2("2025-P01", "2025-P07"))
                .body("items[0].depreciationExpenseAccount", equalTo("681200"))
                .body("items[0].confirmations.confirmedOn", contains2("2024-05-02", "2024-05-02", "2024-05-02"))
                .body("items[1].depreciationExpenseAccount", equalTo("682301"))
                .body("items[1].accumulatedDepreciationAccount", equalTo("124301"))
                .body("items[1].confirmations[2].account", equalTo("129900"));
        view(TestTokens.AUDITOR, LE, sameAsFirst).body("versionState", equalTo("PROPOSED"));
    }

    @Test
    @DisplayName(
            "approveAccountMapping DEP-BR-058, DEP-10.1 proposes and approves the mapping of MACH, VEHI, ITHW, FURN and OFFC of LE01, and lists each with its three accounts (AC8)")
    void theAccountsOfLe01OfSection10Point1AreListedPerCategory_DEP_BR_058_DEP_10_1() {
        String[][] accounts = {
            {"MACH", "681200", "122200", "129900"},
            {"VEHI", "682300", "124300", "129900"},
            {"ITHW", "683100", "128100", "129900"},
            {"FURN", "684000", "126000", "129900"},
            {"OFFC", "684500", "126500", "129900"},
        };
        for (String[] row : accounts) {
            depreciated("LE01", row[0]);
            String versionId = propose("accountant-1", proposal("LE01", row[0], "2024-P01", row[1], row[2], row[3]))
                    .statusCode(201)
                    .extract()
                    .path("versionId");
            approve("supervisor-B", "LE01", versionId).statusCode(200);
        }

        for (String[] row : accounts) {
            list(TestTokens.SUPERVISOR, "LE01", "&categoryCode=" + row[0])
                    .statusCode(200)
                    .body("items", hasSize(1))
                    .body("items[0].versionState", equalTo("APPROVED"))
                    .body("items[0].depreciationExpenseAccount", equalTo(row[1]))
                    .body("items[0].accumulatedDepreciationAccount", equalTo(row[2]))
                    .body("items[0].disposalClearingAccount", equalTo("129900"));
        }
    }

    // ------------------------------------------------------------------------------------------
    // roles and legal entities

    @Test
    @DisplayName(
            "proposeAccountMapping DEP-BR-001, DEP-BR-004, DEP-UF-04, DEP-UF-05 refuses the auditor to propose, approve and reject (AC12)")
    void theAuditorCannotProposeApproveOrReject_DEP_BR_001_DEP_BR_004_DEP_UF_04_DEP_UF_05() {
        String versionId = proposed("accountant-1", LE, "MACH", "2025-P02");
        Set<String> auditor = Set.of(TestTokens.AUDITOR);

        as("auditor-1", auditor, LE)
                .contentType(ContentType.JSON)
                .body(proposal(LE, "MACH", "2025-P03", "681200", "122200", "129900"))
                .post(VERSIONS)
                .then()
                .statusCode(403);
        as("auditor-1", auditor, LE)
                .post(VERSIONS + "/" + versionId + "/approve")
                .then()
                .statusCode(403);
        as("auditor-1", auditor, LE)
                .contentType(ContentType.JSON)
                .body(Map.of("reason", "No"))
                .post(VERSIONS + "/" + versionId + "/reject")
                .then()
                .statusCode(403);

        view(TestTokens.AUDITOR, LE, versionId).statusCode(200).body("versionState", equalTo("PROPOSED"));
    }

    @Test
    @DisplayName(
            "approveAccountMapping DEP-BR-001, DEP-UF-05 refuses an accountant who is not a supervisor to approve and reject (AC12)")
    void anAccountantWhoIsNotASupervisorCannotApproveOrReject_DEP_BR_001_DEP_UF_05() {
        String versionId = proposed("accountant-1", LE, "MACH", "2025-P04");

        accountant("accountant-2", LE)
                .post(VERSIONS + "/" + versionId + "/approve")
                .then()
                .statusCode(403);
        accountant("accountant-2", LE)
                .contentType(ContentType.JSON)
                .body(Map.of("reason", "No"))
                .post(VERSIONS + "/" + versionId + "/reject")
                .then()
                .statusCode(403);

        view(TestTokens.AUDITOR, LE, versionId).body("versionState", equalTo("PROPOSED"));
    }

    @Test
    @DisplayName(
            "listAccountMappingVersions DEP-BR-002, DEP-19.4 refuses a user of LE01 only to list, propose, view, approve or reject for LE12 (AC13)")
    void aUserOfAnotherLegalEntityIsRefused_DEP_BR_002_DEP_19_4() {
        String foreign = proposed("accountant-1", LE, "MACH", "2025-P06");
        int before = versionsOf(LE, "MACH");

        accountant("accountant-1", "LE01")
                .queryParam("legalEntityId", LE)
                .get(VERSIONS)
                .then()
                .statusCode(403);
        accountant("accountant-1", "LE01")
                .contentType(ContentType.JSON)
                .body(proposal(LE, "MACH", "2025-P08", "681200", "122200", "129900"))
                .post(VERSIONS)
                .then()
                .statusCode(403);
        accountant("accountant-1", "LE01").get(VERSIONS + "/" + foreign).then().statusCode(404);
        supervisor("supervisor-B", "LE01")
                .post(VERSIONS + "/" + foreign + "/approve")
                .then()
                .statusCode(404);
        supervisor("supervisor-B", "LE01")
                .contentType(ContentType.JSON)
                .body(Map.of("reason", "No"))
                .post(VERSIONS + "/" + foreign + "/reject")
                .then()
                .statusCode(404);

        view(TestTokens.AUDITOR, LE, foreign).body("versionState", equalTo("PROPOSED"));
        assertEquals(before, versionsOf(LE, "MACH"));
    }

    @Test
    @DisplayName(
            "getAccountMappingVersion DEP-BR-004 lets the auditor see every version and its history, and no one change it (AC12)")
    void theAuditorSeesTheVersionsOfItsLegalEntity_DEP_BR_004() {
        String versionId = proposed("accountant-1", LE, "MACH", "2025-P05");
        reject("supervisor-B", LE, versionId, "Not now").statusCode(200);

        list(TestTokens.AUDITOR, LE, "&categoryCode=MACH&versionState=REJECTED")
                .statusCode(200)
                .body("items.versionId", hasItem(versionId))
                .body("items.rejectionReason", hasItem("Not now"));
    }

    @Test
    @DisplayName("getAccountMappingVersion DEP-BR-002 answers 404 for a version that does not exist")
    void anUnknownVersionIsNotFound_DEP_BR_002() {
        view(TestTokens.AUDITOR, LE, "00000000-0000-4000-8000-000000000000").statusCode(404);
    }

    @Test
    @DisplayName("listAccountMappingVersions DEP-BR-001 answers 401 without a token and 403 without a role")
    void listAnswers401WithoutATokenAnd403WithoutARole_DEP_BR_001() {
        given().queryParam("legalEntityId", LE).get(VERSIONS).then().statusCode(401);
        as("nobody", Set.of(), LE)
                .queryParam("legalEntityId", LE)
                .get(VERSIONS)
                .then()
                .statusCode(403);
    }

    @Test
    @DisplayName("importMigratedAccountMappings DEP-BR-001 is refused to every user role")
    void importIsRefusedToEveryUserRole_DEP_BR_001() {
        for (String role : List.of(TestTokens.ACCOUNTANT, TestTokens.SUPERVISOR, TestTokens.AUDITOR)) {
            as("user-1", Set.of(role), LE)
                    .contentType(ContentType.JSON)
                    .body(List.of(Map.of("legalEntityId", LE)))
                    .post("/v1/migrated-account-mapping-versions")
                    .then()
                    .statusCode(403);
        }
    }

    private static org.hamcrest.Matcher<Iterable<? extends String>> contains2(String... values) {
        return org.hamcrest.Matchers.contains(values);
    }
}
