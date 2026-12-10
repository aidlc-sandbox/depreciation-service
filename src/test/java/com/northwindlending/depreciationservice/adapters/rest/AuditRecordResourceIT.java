package com.northwindlending.depreciationservice.adapters.rest;

import static com.northwindlending.depreciationservice.support.AccountMappingApi.approve;
import static com.northwindlending.depreciationservice.support.AccountMappingApi.proposed;
import static com.northwindlending.depreciationservice.support.AccountMappingApi.reject;
import static com.northwindlending.depreciationservice.support.CategoryParametersApi.as;
import static com.northwindlending.depreciationservice.support.CategoryParametersApi.clockAt;
import static org.hamcrest.Matchers.anyOf;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.empty;
import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.everyItem;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.notNullValue;
import static org.hamcrest.Matchers.nullValue;

import com.northwindlending.depreciationservice.support.AccountMappingApi;
import com.northwindlending.depreciationservice.support.CategoryParametersApi;
import com.northwindlending.depreciationservice.support.TestTokens;
import io.quarkus.test.junit.QuarkusTest;
import io.restassured.RestAssured;
import io.restassured.http.ContentType;
import io.restassured.response.ValidatableResponse;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * listAuditRecords through the running service (DEP-E01-S04 T1): the records written by the proposals, approvals and
 * rejections of the earlier stories are read back, filtered, and only for the legal entities of the user.
 *
 * <p>The tests share one database with the others, so each one acts in a month of its own in 2030 (the clock is set by
 * the test) and reads that month only.
 */
@QuarkusTest
class AuditRecordResourceIT {

    private static final String AUDIT = "/v1/audit-records";

    /** The time filter of a whole month of 2030, in the form the screen sends it. */
    private static String during(String month) {
        return "&from=2030-" + month + "-01T00:00:00Z&to=2030-" + month + "-28T23:59:59Z";
    }

    private static ValidatableResponse read(String role, String legalEntityId, String query) {
        // The query is written already encoded, as a browser sends it: an offset's plus sign is %2B.
        return as("viewer-1", Set.of(role), legalEntityId)
                .urlEncodingEnabled(false)
                .when()
                .get(AUDIT + "?legalEntityId=" + legalEntityId + query)
                .then();
    }

    @Test
    @DisplayName(
            "listAuditRecords DEP-BR-118, DEP-UF-12 lists a proposal, an approval and a rejection with object, before and after, user, function and time, latest first (DEP-E01-S04 AC1)")
    void listAuditRecordsListsEachChangeLatestFirst_DEP_BR_118_DEP_UF_12() throws Exception {
        // Assumption Q3: AC1 speaks of five changes, but a parameters version proposed and approved plus a mapping
        // version proposed and rejected make four records (S02 and S03 write one record per command), so this test
        // lists the four of the mapping and the two of the parameters in their own tests.
        String le = "LE11";
        clockAt("2030-01-02T08:15:00Z");
        String approved = proposed("accountant-A", le, "MACH", "2027-P01");
        clockAt("2030-01-03T09:00:00Z");
        approve("supervisor-B", le, approved).statusCode(200);
        clockAt("2030-01-04T10:00:00Z");
        String rejected = proposed("accountant-A", le, "VEHI", "2027-P02");
        clockAt("2030-01-05T11:00:00Z");
        reject("supervisor-B", le, rejected, "Wrong clearing account").statusCode(200);

        read(TestTokens.AUDITOR, le, "&objectType=ACCOUNT_MAPPING" + during("01"))
                .statusCode(200)
                .body("totalItems", equalTo(4))
                .body("page", equalTo(0))
                .body("size", equalTo(50))
                .body(
                        "items.function",
                        contains(
                                "rejectAccountMapping",
                                "proposeAccountMapping",
                                "approveAccountMapping",
                                "proposeAccountMapping"))
                .body("items[0].userId", equalTo("supervisor-B"))
                .body("items[0].objectType", equalTo("ACCOUNT_MAPPING"))
                .body("items[0].objectId", equalTo(rejected))
                .body("items[0].legalEntityId", equalTo(le))
                .body("items[0].recordedAt", equalTo("2030-01-05T11:00:00Z"))
                .body("items[0].before.versionState", equalTo("PROPOSED"))
                .body("items[0].after.versionState", equalTo("REJECTED"))
                .body("items[0].after.rejectionReason", equalTo("Wrong clearing account"))
                .body("items[0].recordId", notNullValue())
                .body("items[0].correlationId", notNullValue())
                .body("items[0].noticeId", nullValue())
                .body("items[3].userId", equalTo("accountant-A"))
                .body("items[3].before", nullValue())
                .body("items[3].after.versionState", equalTo("PROPOSED"))
                .body("items[3].recordedAt", equalTo("2030-01-02T08:15:00Z"));
    }

    @Test
    @DisplayName(
            "listAuditRecords DEP-BR-118, DEP-UF-12 lists the category parameters changes of one version, latest first (DEP-E01-S04 AC1)")
    void listAuditRecordsListsCategoryParametersChanges_DEP_BR_118_DEP_UF_12() throws Exception {
        String le = "LE11";
        clockAt("2030-02-02T08:15:00Z");
        String version = CategoryParametersApi.proposed("accountant-A", le, "TOOL", "2027-01-01");
        clockAt("2030-02-03T09:00:00Z");
        CategoryParametersApi.approve("supervisor-B", le, version).statusCode(200);

        read(TestTokens.AUDITOR, le, "&objectType=CATEGORY_PARAMETERS&objectId=" + version + during("02"))
                .statusCode(200)
                .body("totalItems", equalTo(2))
                .body("items.function", contains("approveCategoryParameters", "proposeCategoryParameters"))
                .body("items.userId", contains("supervisor-B", "accountant-A"))
                .body("items.objectId", everyItem(equalTo(version)))
                .body("items[0].before.versionState", equalTo("PROPOSED"))
                .body("items[0].after.versionState", equalTo("APPROVED"));
    }

    @Test
    @DisplayName("listAuditRecords DEP-BR-118 filtered by object lists only the records of that object (AC2)")
    void filteringByObjectListsOnlyThatObject_DEP_BR_118() throws Exception {
        String le = "LE11";
        clockAt("2030-03-02T08:15:00Z");
        String first = proposed("accountant-A", le, "MACH", "2027-P03");
        proposed("accountant-A", le, "VEHI", "2027-P03");

        read(TestTokens.AUDITOR, le, "&objectType=ACCOUNT_MAPPING&objectId=" + first + during("03"))
                .statusCode(200)
                .body("totalItems", equalTo(1))
                .body("items.objectId", contains(first));
        read(TestTokens.AUDITOR, le, "&objectType=ACCOUNT_MAPPING" + during("03"))
                .statusCode(200)
                .body("totalItems", equalTo(2));
    }

    @Test
    @DisplayName(
            "listAuditRecords DEP-BR-118 filtered by user, function and time range lists only matching records, and combined filters all of them (AC3)")
    void filteringByUserFunctionAndTimeCombines_DEP_BR_118() throws Exception {
        String le = "LE11";
        String all = "&from=2030-04-01T00:00:00Z&to=2030-06-28T23:59:59Z";
        clockAt("2030-04-20T08:00:00Z");
        String early = proposed("accountant-A", le, "MACH", "2027-P04");
        clockAt("2030-05-10T08:00:00Z");
        approve("supervisor-B", le, early).statusCode(200);
        clockAt("2030-05-15T08:00:00Z");
        String mid = proposed("accountant-A", le, "VEHI", "2027-P04");
        clockAt("2030-05-20T08:00:00Z");
        approve("supervisor-B", le, mid).statusCode(200);
        clockAt("2030-06-02T08:00:00Z");
        String late = proposed("accountant-A", le, "ITHW", "2027-P04");
        clockAt("2030-06-03T08:00:00Z");
        approve("supervisor-C", le, late).statusCode(200);

        read(TestTokens.AUDITOR, le, "&userId=supervisor-B" + all)
                .statusCode(200)
                .body("totalItems", equalTo(2))
                .body("items.userId", everyItem(equalTo("supervisor-B")));
        read(TestTokens.AUDITOR, le, "&function=approveAccountMapping" + all)
                .statusCode(200)
                .body("totalItems", equalTo(3))
                .body("items.function", everyItem(equalTo("approveAccountMapping")));
        read(TestTokens.AUDITOR, le, "&objectType=ACCOUNT_MAPPING&from=2030-05-01T00:00:00Z&to=2030-05-31T23:59:00Z")
                .statusCode(200)
                .body("totalItems", equalTo(3))
                .body(
                        "items.recordedAt",
                        contains("2030-05-20T08:00:00Z", "2030-05-15T08:00:00Z", "2030-05-10T08:00:00Z"));
        read(
                        TestTokens.AUDITOR,
                        le,
                        "&userId=supervisor-B&function=approveAccountMapping&from=2030-05-01T00:00:00Z&to=2030-05-31T23:59:00Z")
                .statusCode(200)
                .body("totalItems", equalTo(2))
                .body("items.objectId", contains(mid, early));
    }

    @Test
    @DisplayName("listAuditRecords DEP-BR-123 understands a time filter with the offset of the user's local time (AC8)")
    void aTimeFilterWithAnOffsetIsUnderstoodAsThatInstant_DEP_BR_123() throws Exception {
        String le = "LE11";
        clockAt("2030-07-01T23:30:00Z");
        String id = proposed("accountant-A", le, "MACH", "2027-P05");

        // 01:30 on 2030-07-02 at +02:00 is 23:30 UTC on 2030-07-01.
        read(
                        TestTokens.AUDITOR,
                        le,
                        "&objectType=ACCOUNT_MAPPING&from=2030-07-02T01:30:00%2B02:00&to=2030-07-02T01:30:00%2B02:00")
                .statusCode(200)
                .body("items.objectId", contains(id))
                .body("items[0].recordedAt", equalTo("2030-07-01T23:30:00Z"));
        read(TestTokens.AUDITOR, le, "&from=2030-07-02T01:31:00%2B02:00&to=2030-07-03T00:00:00Z")
                .statusCode(200)
                .body("items", empty());
    }

    @Test
    @DisplayName("listAuditRecords DEP-BR-118 refuses a time range that ends before it starts, and a time that is none")
    void listAuditRecordsRefusesAnInvalidTimeRange_DEP_BR_118() {
        read(TestTokens.AUDITOR, "LE08", "&from=2030-06-01T00:00:00Z&to=2030-05-01T00:00:00Z")
                .statusCode(400)
                .body("errors.field", contains("to"));
        read(TestTokens.AUDITOR, "LE08", "&from=yesterday").statusCode(400).body("errors.field", contains("from"));
        read(TestTokens.AUDITOR, "LE08", "&objectType=UNKNOWN").statusCode(400);
    }

    @Test
    @DisplayName(
            "listAuditRecords DEP-BR-118, DEP-BR-004 offers no way to change or delete a record, through the service (AC4)")
    void noOperationChangesOrDeletesAnAuditRecord_DEP_BR_118_DEP_BR_004() throws Exception {
        String le = "LE11";
        clockAt("2030-08-02T08:15:00Z");
        String id = proposed("accountant-A", le, "MACH", "2027-P06");
        String recordId = read(TestTokens.AUDITOR, le, "&objectId=" + id + during("08"))
                .statusCode(200)
                .extract()
                .path("items[0].recordId");

        for (String role : List.of(TestTokens.AUDITOR, TestTokens.SUPERVISOR, TestTokens.ACCOUNTANT)) {
            for (String method : List.of("POST", "PUT", "PATCH", "DELETE")) {
                for (String path : List.of(AUDIT, AUDIT + "/" + recordId)) {
                    as("viewer-1", Set.of(role), le)
                            .contentType(ContentType.JSON)
                            .body(Map.of("function", "changed"))
                            .when()
                            .request(method, path)
                            .then()
                            .statusCode(anyOf(equalTo(404), equalTo(405)));
                }
            }
        }

        read(TestTokens.AUDITOR, le, "&objectId=" + id + during("08"))
                .statusCode(200)
                .body("totalItems", equalTo(1))
                .body("items[0].function", equalTo("proposeAccountMapping"))
                .body("items[0].recordId", equalTo(recordId));
    }

    @Test
    @DisplayName("listAuditRecords DEP-BR-118 holds no record for a proposal a validation refused (AC5)")
    void aRefusedProposalLeavesNoRecord_DEP_BR_118() throws Exception {
        String le = "LE11";
        clockAt("2030-09-02T08:15:00Z");
        AccountMappingApi.depreciated(le, "OFFC");
        AccountMappingApi.propose(
                        "accountant-A",
                        AccountMappingApi.proposal(le, "OFFC", "2027-P07", "684500", "126500", "999999"))
                .statusCode(409);

        read(TestTokens.AUDITOR, le, "&objectType=ACCOUNT_MAPPING" + during("09"))
                .statusCode(200)
                .body("items", empty())
                .body("totalItems", equalTo(0));
    }

    @Test
    @DisplayName("listAuditRecords DEP-BR-001, DEP-UF-12 answers the accountant, the supervisor and the auditor (AC6)")
    void everyRoleCanReadTheAuditTrail_DEP_BR_001_DEP_UF_12() throws Exception {
        String le = "LE11";
        clockAt("2030-10-02T08:15:00Z");
        proposed("accountant-A", le, "MACH", "2027-P08");

        for (String role : List.of(TestTokens.ACCOUNTANT, TestTokens.SUPERVISOR, TestTokens.AUDITOR)) {
            read(role, le, "&objectType=ACCOUNT_MAPPING" + during("10"))
                    .statusCode(200)
                    .body("items", hasSize(1));
        }
        as("viewer-1", Set.of(TestTokens.MIGRATOR), le)
                .when()
                .get(AUDIT + "?legalEntityId=" + le)
                .then()
                .statusCode(403);
        RestAssured.given().when().get(AUDIT + "?legalEntityId=" + le).then().statusCode(401);
    }

    @Test
    @DisplayName(
            "listAuditRecords DEP-BR-002, DEP-BR-004, DEP-19.4 lists only legal entities of the user and refuses another (AC7)")
    void aUserSeesOnlyTheirLegalEntities_DEP_BR_002_DEP_BR_004_DEP_19_4() throws Exception {
        clockAt("2030-11-02T08:15:00Z");
        proposed("accountant-A", "LE11", "MACH", "2027-P09");
        proposed("accountant-A", "LE10", "MACH", "2027-P09");

        as("viewer-1", Set.of(TestTokens.AUDITOR), "LE11")
                .when()
                .get(AUDIT + "?legalEntityId=LE11&objectType=ACCOUNT_MAPPING" + during("11"))
                .then()
                .statusCode(200)
                .body("items.legalEntityId", everyItem(equalTo("LE11")))
                .body("totalItems", equalTo(1));
        as("viewer-1", Set.of(TestTokens.AUDITOR), "LE11")
                .when()
                .get(AUDIT + "?legalEntityId=LE10&objectType=ACCOUNT_MAPPING" + during("11"))
                .then()
                .statusCode(403);
        as("viewer-1", Set.of(TestTokens.AUDITOR), "LE11")
                .when()
                .get(AUDIT)
                .then()
                .statusCode(400);
    }

    @Test
    @DisplayName("listAuditRecords answers a page, with its size and the total, of the records (INT-004)")
    void listAuditRecordsPages() throws Exception {
        String le = "LE11";
        clockAt("2030-12-02T08:15:00Z");
        String id = proposed("accountant-A", le, "VEHI", "2027-P10");
        clockAt("2030-12-03T08:15:00Z");
        approve("supervisor-B", le, id).statusCode(200);

        read(TestTokens.AUDITOR, le, "&objectType=ACCOUNT_MAPPING&page=1&size=1" + during("12"))
                .statusCode(200)
                .body("items", hasSize(1))
                .body("items[0].function", equalTo("proposeAccountMapping"))
                .body("page", equalTo(1))
                .body("size", equalTo(1))
                .body("totalItems", equalTo(2));
    }
}
