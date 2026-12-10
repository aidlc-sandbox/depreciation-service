package com.northwindlending.depreciationservice.support;

import static io.restassured.RestAssured.given;

import io.quarkus.test.junit.QuarkusMock;
import io.restassured.http.ContentType;
import io.restassured.response.ValidatableResponse;
import io.restassured.specification.RequestSpecification;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** What the tests of the category parameters call and send, as a caller of the Contract would. */
public final class CategoryParametersApi {

    /** The path of the versions. */
    public static final String VERSIONS = "/v1/category-parameter-versions";

    private CategoryParametersApi() {}

    /** Sets the time of day the service sees for the rest of the test (COD-008). */
    public static void clockAt(String instant) throws Exception {
        QuarkusMock.installMockForType(Clock.fixed(Instant.parse(instant), ZoneOffset.UTC), Clock.class);
    }

    /** A request of the user with the given identifier, roles and legal entities. */
    public static RequestSpecification as(String subject, Set<String> roles, String... legalEntities) {
        return given().auth().oauth2(TestTokens.of(subject, roles, legalEntities));
    }

    /** A request of an accountant. */
    public static RequestSpecification accountant(String subject, String... legalEntities) {
        return as(subject, Set.of(TestTokens.ACCOUNTANT), legalEntities);
    }

    /** A request of a supervisor. */
    public static RequestSpecification supervisor(String subject, String... legalEntities) {
        return as(subject, Set.of(TestTokens.SUPERVISOR), legalEntities);
    }

    /** A request of the technical account of the cut-over load. */
    public static RequestSpecification migrator() {
        return as("migration-account", Set.of(TestTokens.MIGRATOR));
    }

    /** The body of a proposal; a null life or rate is left out. */
    public static Map<String, Object> proposal(
            String legalEntityId,
            String categoryCode,
            String validFrom,
            String method,
            Object usefulLife,
            String rate,
            String residual,
            boolean lowValueEligible) {
        Map<String, Object> body = new LinkedHashMap<>(
                migrated(legalEntityId, categoryCode, validFrom, method, usefulLife, rate, residual, lowValueEligible));
        body.put("reason", "Revised by fixed asset accounting");
        return body;
    }

    /** A record of the cut-over load; a null life or rate is left out. */
    public static Map<String, Object> migrated(
            String legalEntityId,
            String categoryCode,
            String validFrom,
            String method,
            Object usefulLife,
            String rate,
            String residual,
            boolean lowValueEligible) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("legalEntityId", legalEntityId);
        body.put("categoryCode", categoryCode);
        body.put("validFrom", validFrom);
        body.put("method", method);
        if (usefulLife != null) {
            body.put("usefulLife", usefulLife);
        }
        if (rate != null) {
            body.put("decliningBalanceRate", rate);
        }
        body.put("residualValuePercentage", residual);
        body.put("lowValueEligible", lowValueEligible);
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

    /** Proposes an SL version of 5 years, without residual value, and returns its identifier. */
    public static String proposed(String accountant, String legalEntityId, String categoryCode, String validFrom) {
        return propose(accountant, proposal(legalEntityId, categoryCode, validFrom, "SL", 5, null, "0", false))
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
    public static ValidatableResponse importAll(List<Map<String, Object>> records) {
        return migrator()
                .contentType(ContentType.JSON)
                .body(records)
                .when()
                .post("/v1/migrated-category-parameter-versions")
                .then();
    }

    /** Views one version as a user of the legal entity, with the role the caller names. */
    public static ValidatableResponse view(String role, String legalEntityId, String versionId) {
        return as("viewer-1", Set.of(role), legalEntityId)
                .when()
                .get(VERSIONS + "/" + versionId)
                .then();
    }
}
