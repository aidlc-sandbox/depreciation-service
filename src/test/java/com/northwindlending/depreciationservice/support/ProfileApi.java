package com.northwindlending.depreciationservice.support;

import static io.restassured.RestAssured.given;
import static org.junit.jupiter.api.Assertions.fail;

import io.restassured.response.Response;
import io.restassured.response.ValidatableResponse;
import io.smallrye.reactive.messaging.kafka.companion.KafkaCompanion;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Predicate;
import org.apache.kafka.clients.producer.ProducerRecord;

/**
 * What the tests of the profiles send and ask, as the Asset Register and a user would: capitalisation notices built
 * from the Asset Register's integration specification (its example of {@code AssetCapitalised}), put on its topic, and
 * the Contract's operations to read the result (INT-017).
 */
public final class ProfileApi {

    /** The topic the Asset Register publishes its notices on. */
    public static final String ASSET_TOPIC = "assets.asset-events.v1";

    /** The topic Depreciation publishes the events of its profiles on. */
    public static final String PROFILE_TOPIC = "depreciation.profile-events.v1";

    private static final Duration PATIENCE = Duration.ofSeconds(60);

    private ProfileApi() {}

    /** Makes the category depreciated by the method from the date, through the cut-over load of the parameters. */
    public static void parameters(
            String legalEntityId,
            String categoryCode,
            String validFrom,
            String method,
            Object usefulLife,
            String rate,
            String residual,
            boolean lowValueEligible) {
        CategoryParametersApi.importAll(List.of(CategoryParametersApi.migrated(
                        legalEntityId, categoryCode, validFrom, method, usefulLife, rate, residual, lowValueEligible)))
                .statusCode(200);
    }

    /** Gives the category an account mapping valid from the period, through the cut-over load. */
    public static void mapped(String legalEntityId, String categoryCode, String validFromPeriod) {
        AccountMappingApi.load(List.of(AccountMappingApi.migratedRecord(
                        legalEntityId, categoryCode, validFromPeriod, "681200", "122200", "129900")))
                .statusCode(200);
    }

    /** The parameters and the account mapping of DEP-7.2 for the categories, valid from 2023-01-01. */
    public static void parametersOfDep72(String legalEntityId) {
        parameters(legalEntityId, "BLDG", "2023-01-01", "SL", 33, null, "10", false);
        parameters(legalEntityId, "MACH", "2023-01-01", "SL", 7, null, "5", false);
        parameters(legalEntityId, "VEHI", "2023-01-01", "DB", 5, "40", "5", false);
        parameters(legalEntityId, "ITHW", "2023-01-01", "SL", 5, null, "0", false);
        parameters(legalEntityId, "FURN", "2023-01-01", "SL", 8, null, "0", true);
        parameters(legalEntityId, "OFFC", "2023-01-01", "SL", 5, null, "0", true);
        parameters(legalEntityId, "TOOL", "2023-01-01", "SL", 4, null, "0", false);
        for (String category : List.of("BLDG", "MACH", "VEHI", "ITHW", "FURN", "OFFC", "TOOL")) {
            mapped(legalEntityId, category, "2023-P01");
        }
    }

    /** The message value of {@code AssetCapitalised}, the envelope of INT-010 with the payload of the Asset Register. */
    public static String capitalised(
            UUID eventId, String assetId, String legalEntityId, String categoryCode, String cost, String inService) {
        return capitalised(eventId, assetId, legalEntityId, categoryCode, cost, inService, "CC-4100");
    }

    /** Like {@link #capitalised(UUID, String, String, String, String, String)} for a cost centre. */
    public static String capitalised(
            UUID eventId,
            String assetId,
            String legalEntityId,
            String categoryCode,
            String cost,
            String inService,
            String costCentre) {
        return "{\"eventId\":\"" + eventId + "\",\"type\":\"AssetCapitalised\",\"version\":1,"
                + "\"correlationId\":\"3f0c2a8e-4b1d-4d4e-9a57-0b8f0f6a2c11\",\"occurredAt\":\"2026-03-02T08:14:55Z\","
                + "\"source\":\"asset-register\",\"payload\":{\"assetId\":\"" + assetId + "\",\"legalEntityId\":\""
                + legalEntityId + "\",\"revision\":1,\"description\":\"CNC milling machine, hall 3\","
                + "\"categoryCode\":\"" + categoryCode + "\",\"acquisitionCost\":\"" + cost
                + "\",\"currency\":\"EUR\",\"acquisitionDate\":\"2026-02-10\",\"inServiceDate\":\"" + inService
                + "\",\"costCentre\":\"" + costCentre + "\",\"location\":\"SITE-NORTH-03\",\"quantity\":1}}";
    }

    /** Puts a message on the topic of the Asset Register, keyed by asset as the register does (INT-013). */
    public static void publish(KafkaCompanion companion, String assetId, String value) {
        companion
                .produceStrings()
                .fromRecords(new ProducerRecord<>(ASSET_TOPIC, assetId, value))
                .awaitCompletion();
    }

    /** A request of a user with the role and the legal entities. */
    public static io.restassured.specification.RequestSpecification as(String role, String... legalEntities) {
        return given().auth().oauth2(TestTokens.of(role, legalEntities));
    }

    /** Opens the profile as an accountant of the legal entity, once, whatever the answer. */
    public static ValidatableResponse profile(String legalEntityId, String assetId) {
        return as(TestTokens.ACCOUNTANT, legalEntityId)
                .when()
                .get("/v1/profiles/" + assetId)
                .then();
    }

    /** Opens the profile as soon as it exists, and fails when it does not within a minute. */
    public static ValidatableResponse awaitProfile(String legalEntityId, String assetId) {
        Instant deadline = Instant.now().plus(PATIENCE);
        while (Instant.now().isBefore(deadline)) {
            Response response = as(TestTokens.ACCOUNTANT, legalEntityId).when().get("/v1/profiles/" + assetId);
            if (response.statusCode() == 200) {
                return response.then();
            }
            pause();
        }
        return fail("profile of " + assetId + " expected");
    }

    /** The notices of the asset as soon as at least {@code count} are there. */
    public static List<Map<String, Object>> awaitNotices(String legalEntityId, String assetId, int count) {
        return await(
                () -> as(TestTokens.ACCOUNTANT, legalEntityId)
                        .when()
                        .get("/v1/profiles/" + assetId + "/notices")
                        .then()
                        .extract()
                        .path("items"),
                notices -> notices != null && notices.size() >= count,
                count + " notice(s) of " + assetId);
    }

    /** The exceptions of the legal entity as soon as the predicate holds for them. */
    public static List<Map<String, Object>> awaitExceptions(
            String legalEntityId, Predicate<List<Map<String, Object>>> condition, String what) {
        return await(
                () -> as(TestTokens.ACCOUNTANT, legalEntityId)
                        .queryParam("legalEntityId", legalEntityId)
                        .queryParam("size", 500)
                        .when()
                        .get("/v1/notice-exceptions")
                        .then()
                        .statusCode(200)
                        .extract()
                        .path("items"),
                condition,
                what);
    }

    /** Calls the supplier until the condition holds for what it returns, for a minute at most. */
    public static <T> T await(java.util.function.Supplier<T> supplier, Predicate<T> condition, String what) {
        Instant deadline = Instant.now().plus(PATIENCE);
        T value = supplier.get();
        while (!condition.test(value) && Instant.now().isBefore(deadline)) {
            pause();
            value = supplier.get();
        }
        if (!condition.test(value)) {
            fail("expected: " + what + ", last seen: " + value);
        }
        return value;
    }

    private static void pause() {
        try {
            Thread.sleep(250);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            fail("interrupted while waiting");
        }
    }
}
