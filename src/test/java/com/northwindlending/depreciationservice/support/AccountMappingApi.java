package com.northwindlending.depreciationservice.support;

import static com.northwindlending.depreciationservice.support.CategoryParametersApi.accountant;
import static com.northwindlending.depreciationservice.support.CategoryParametersApi.as;
import static com.northwindlending.depreciationservice.support.CategoryParametersApi.importAll;
import static com.northwindlending.depreciationservice.support.CategoryParametersApi.migrated;
import static com.northwindlending.depreciationservice.support.CategoryParametersApi.supervisor;

import io.restassured.http.ContentType;
import io.restassured.response.ValidatableResponse;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** What the tests of the account mapping call and send, as a caller of the Contract would. */
public final class AccountMappingApi {

    /** The path of the versions. */
    public static final String VERSIONS = "/v1/account-mapping-versions";

    /** The path of the cut-over load. */
    public static final String LOAD = "/v1/migrated-account-mapping-versions";

    private AccountMappingApi() {}

    /** Makes the category depreciated (SL, five years) from long before any test date, through the cut-over load. */
    public static void depreciated(String legalEntityId, String categoryCode) {
        importAll(List.of(migrated(legalEntityId, categoryCode, "2000-01-01", "SL", 5, null, "0", false)))
                .statusCode(200);
    }

    /** Makes the category not depreciated (method NONE) from long before any test date. */
    public static void notDepreciated(String legalEntityId, String categoryCode) {
        importAll(List.of(migrated(legalEntityId, categoryCode, "2000-01-01", "NONE", null, null, "0", false)))
                .statusCode(200);
    }

    /** The body of a proposal. */
    public static Map<String, Object> proposal(
            String legalEntityId,
            String categoryCode,
            String validFromPeriod,
            String expense,
            String accumulated,
            String clearing) {
        Map<String, Object> body = new LinkedHashMap<>(
                migratedRecord(legalEntityId, categoryCode, validFromPeriod, expense, accumulated, clearing));
        body.put("reason", "Accounts confirmed by the general ledger team");
        return body;
    }

    /** A record of the cut-over load. */
    public static Map<String, Object> migratedRecord(
            String legalEntityId,
            String categoryCode,
            String validFromPeriod,
            String expense,
            String accumulated,
            String clearing) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("legalEntityId", legalEntityId);
        body.put("categoryCode", categoryCode);
        body.put("validFromPeriod", validFromPeriod);
        body.put("depreciationExpenseAccount", expense);
        body.put("accumulatedDepreciationAccount", accumulated);
        body.put("disposalClearingAccount", clearing);
        return body;
    }

    /** Sends a proposal as an accountant of its legal entity. */
    public static ValidatableResponse propose(String accountant, Map<String, Object> proposal) {
        return accountant(accountant, (String) proposal.get("legalEntityId"))
                .contentType(ContentType.JSON)
                .body(proposal)
                .when()
                .post(VERSIONS)
                .then();
    }

    /** Proposes the accounts of MACH of DEP-10.1 from the period, for a category that is depreciated, and returns the id. */
    public static String proposed(String accountant, String legalEntityId, String categoryCode, String period) {
        depreciated(legalEntityId, categoryCode);
        return propose(accountant, proposal(legalEntityId, categoryCode, period, "681200", "122200", "129900"))
                .statusCode(201)
                .extract()
                .path("versionId");
    }

    /** Approves a version as a supervisor of the legal entity. */
    public static ValidatableResponse approve(String supervisor, String legalEntityId, String versionId) {
        return supervisor(supervisor, legalEntityId)
                .when()
                .post(VERSIONS + "/" + versionId + "/approve")
                .then();
    }

    /** Rejects a version as a supervisor of the legal entity. */
    public static ValidatableResponse reject(String supervisor, String legalEntityId, String versionId, String reason) {
        return supervisor(supervisor, legalEntityId)
                .contentType(ContentType.JSON)
                .body(Map.of("reason", reason))
                .when()
                .post(VERSIONS + "/" + versionId + "/reject")
                .then();
    }

    /** Sends records of the cut-over load. */
    public static ValidatableResponse load(List<Map<String, Object>> records) {
        return CategoryParametersApi.migrator()
                .contentType(ContentType.JSON)
                .body(records)
                .when()
                .post(LOAD)
                .then();
    }

    /** Views one version as a user of the legal entity, with the role the caller names. */
    public static ValidatableResponse view(String role, String legalEntityId, String versionId) {
        return as("viewer-1", Set.of(role), legalEntityId)
                .when()
                .get(VERSIONS + "/" + versionId)
                .then();
    }

    /** Lists the versions of a legal entity, with an optional query such as {@code &categoryCode=MACH}. */
    public static ValidatableResponse list(String role, String legalEntityId, String query) {
        return as("viewer-1", Set.of(role), legalEntityId)
                .when()
                .get(VERSIONS + "?legalEntityId=" + legalEntityId + query)
                .then();
    }
}
