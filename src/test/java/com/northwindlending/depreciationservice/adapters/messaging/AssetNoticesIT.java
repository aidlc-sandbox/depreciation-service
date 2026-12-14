package com.northwindlending.depreciationservice.adapters.messaging;

import static com.northwindlending.depreciationservice.support.CategoryParametersApi.clockAt;
import static com.northwindlending.depreciationservice.support.ProfileApi.PROFILE_TOPIC;
import static com.northwindlending.depreciationservice.support.ProfileApi.awaitExceptions;
import static com.northwindlending.depreciationservice.support.ProfileApi.awaitNotices;
import static com.northwindlending.depreciationservice.support.ProfileApi.awaitProfile;
import static com.northwindlending.depreciationservice.support.ProfileApi.capitalised;
import static com.northwindlending.depreciationservice.support.ProfileApi.parametersOfDep72;
import static com.northwindlending.depreciationservice.support.ProfileApi.profile;
import static com.northwindlending.depreciationservice.support.ProfileApi.publish;
import static org.hamcrest.Matchers.equalTo;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.fail;

import com.northwindlending.depreciationservice.support.AssetRegisterStub;
import com.northwindlending.depreciationservice.support.FiscalCalendarStub;
import com.northwindlending.devkit.eventenvelope.EventEnvelope;
import com.northwindlending.devkit.eventenvelope.EventEnvelopeCodec;
import io.agroal.api.AgroalDataSource;
import io.quarkus.test.common.QuarkusTestResource;
import io.quarkus.test.junit.QuarkusTest;
import io.quarkus.test.kafka.InjectKafkaCompanion;
import io.quarkus.test.kafka.KafkaCompanionResource;
import io.smallrye.reactive.messaging.kafka.companion.ConsumerTask;
import io.smallrye.reactive.messaging.kafka.companion.KafkaCompanion;
import jakarta.inject.Inject;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * What becomes of the notices of the Asset Register: duplicates, a second capitalisation, notices held for a missing
 * fiscal period, the event published for a profile and the audit record (DEP-E02-S01 AC4 to AC6, AC16, AC17). These
 * tests use legal entity LE25 and asset identifiers of their own.
 */
@QuarkusTest
@QuarkusTestResource(KafkaCompanionResource.class)
class AssetNoticesIT {

    private static final String LE = "LE25";
    private static boolean prepared;

    @InjectKafkaCompanion
    KafkaCompanion companion;

    @Inject
    AgroalDataSource dataSource;

    @BeforeEach
    void parametersAndClock() throws Exception {
        clockAt("2026-05-12T23:30:00Z");
        if (!prepared) {
            prepared = true;
            parametersOfDep72(LE);
        }
    }

    private static List<String> outcomes(List<Map<String, Object>> notices) {
        return notices.stream()
                .map(notice -> (String) notice.get("outcome"))
                .sorted()
                .toList();
    }

    @Test
    @DisplayName(
            "DEP-BR-114 a notice delivered twice creates one profile and is shown once as applied and once as already processed (DEP-E02-S01 AC4)")
    void aDuplicateNoticeHasNoEffect_DEP_BR_114() {
        UUID eventId = UUID.randomUUID();
        String message = capitalised(eventId, "FA-00610001", LE, "MACH", "10000.00", "2026-03-10");
        publish(companion, "FA-00610001", message);
        publish(companion, "FA-00610001", message);

        List<Map<String, Object>> notices = awaitNotices(LE, "FA-00610001", 2);

        assertEquals(List.of("ALREADY_PROCESSED", "APPLIED"), outcomes(notices));
        awaitProfile(LE, "FA-00610001").body("acquisitionCost", equalTo("10000.00"));
    }

    @Test
    @DisplayName(
            "DEP-BR-005, DEP-BR-114 a second capitalisation of an asset creates nothing, leaves the profile as it was and is reported as an exception (DEP-E02-S01 AC5)")
    void aSecondCapitalisationIsReported_DEP_BR_005_DEP_BR_114() {
        publish(
                companion,
                "FA-00620001",
                capitalised(UUID.randomUUID(), "FA-00620001", LE, "MACH", "10000.00", "2026-03-10"));
        awaitProfile(LE, "FA-00620001");
        UUID second = UUID.randomUUID();
        publish(companion, "FA-00620001", capitalised(second, "FA-00620001", LE, "ITHW", "99.00", "2026-04-10"));

        List<Map<String, Object>> exceptions = awaitExceptions(
                LE,
                items -> items.stream().anyMatch(item -> second.toString().equals(item.get("noticeId"))),
                "the second capitalisation of FA-00620001 reported");

        Map<String, Object> reported = exceptions.stream()
                .filter(item -> second.toString().equals(item.get("noticeId")))
                .findFirst()
                .orElseThrow();
        assertEquals("SECOND_CAPITALISATION", reported.get("reason"));
        assertEquals("REPORTED", reported.get("status"));
        assertEquals("FA-00620001", reported.get("assetId"));
        profile(LE, "FA-00620001")
                .statusCode(200)
                .body("categoryCode", equalTo("MACH"))
                .body("acquisitionCost", equalTo("10000.00"));
    }

    @Test
    @DisplayName(
            "DEP-BR-037, DEP-BR-122 a notice for a date with no fiscal period is held, and a later notice of the same asset waits behind it; both are dealt with in order once the period exists (DEP-E02-S01 AC6)")
    void aNoticeWithoutAPeriodIsHeldAndThenApplied_DEP_BR_037_DEP_BR_122() {
        UUID first = UUID.randomUUID();
        UUID later = UUID.randomUUID();
        publish(companion, "FA-00630001", capitalised(first, "FA-00630001", LE, "MACH", "10000.00", "2029-03-10"));
        List<Map<String, Object>> held = awaitExceptions(
                LE,
                items -> items.stream().anyMatch(item -> first.toString().equals(item.get("noticeId"))),
                "the notice of FA-00630001 held");
        assertEquals(
                "HELD",
                held.stream()
                        .filter(item -> first.toString().equals(item.get("noticeId")))
                        .findFirst()
                        .orElseThrow()
                        .get("status"));
        profile(LE, "FA-00630001").statusCode(404);
        publish(companion, "FA-00630001", capitalised(later, "FA-00630001", LE, "MACH", "5000.00", "2029-03-10"));
        awaitExceptions(
                LE,
                items -> items.stream().anyMatch(item -> later.toString().equals(item.get("noticeId"))),
                "the later notice of FA-00630001 held behind the first");
        profile(LE, "FA-00630001").statusCode(404);

        FiscalCalendarStub.generate(LE, 2029);

        awaitProfile(LE, "FA-00630001")
                .body("acquisitionCost", equalTo("10000.00"))
                .body("inServicePeriod", equalTo("2029-P03"));
        List<Map<String, Object>> notices = awaitNotices(LE, "FA-00630001", 2);
        awaitOutcomes("FA-00630001", List.of("APPLIED", "EXCEPTION"));
        assertEquals(2, notices.size());
    }

    private void awaitOutcomes(String assetId, List<String> expected) {
        com.northwindlending.depreciationservice.support.ProfileApi.await(
                () -> outcomes(awaitNotices(LE, assetId, 2)),
                expected::equals,
                "outcomes " + expected + " of " + assetId);
    }

    @Test
    @DisplayName(
            "DEP-BR-113 creating profiles sends nothing to the Asset Register, which the service only reads (DEP-E02-S01 AC16)")
    void theAssetRegisterIsOnlyRead_DEP_BR_113() {
        publish(
                companion,
                "FA-00640001",
                capitalised(UUID.randomUUID(), "FA-00640001", LE, "ITHW", "1000.00", "2026-03-10"));
        awaitProfile(LE, "FA-00640001");

        assertEquals(List.of(), AssetRegisterStub.changingRequests());
    }

    @Test
    @DisplayName(
            "DEP-BR-111, DEP-BR-112 one DepreciationProfileCreated keyed by asset after the profile is recorded, and none for a duplicate or a second capitalisation (DEP-E02-S01 AC17)")
    void oneEventForEachProfileCreated_DEP_BR_111_DEP_BR_112() {
        try (ConsumerTask<String, String> records =
                companion.consumeStrings().withOffsetReset("earliest").fromTopics(PROFILE_TOPIC)) {
            String message = capitalised(UUID.randomUUID(), "FA-00650001", LE, "VEHI", "31990.00", "2026-03-10");
            publish(companion, "FA-00650001", message);
            publish(companion, "FA-00650001", message);
            publish(
                    companion,
                    "FA-00650001",
                    capitalised(UUID.randomUUID(), "FA-00650001", LE, "VEHI", "1.00", "2026-03-10"));
            publish(
                    companion,
                    "FA-00650002",
                    capitalised(UUID.randomUUID(), "FA-00650002", LE, "ITHW", "100.00", "2026-03-10"));

            List<ConsumerRecord<String, String>> seen = readUntilKey(records, "FA-00650002");

            List<ConsumerRecord<String, String>> created = seen.stream()
                    .filter(record -> "FA-00650001".equals(record.key()))
                    .toList();
            assertEquals(1, created.size());
            EventEnvelope<Map> envelope =
                    new EventEnvelopeCodec().fromJson(created.get(0).value(), Map.class);
            assertEquals("DepreciationProfileCreated", envelope.type());
            assertEquals("depreciation-service", envelope.source());
            assertEquals("3f0c2a8e-4b1d-4d4e-9a57-0b8f0f6a2c11", envelope.correlationId());
            Map<?, ?> payload = envelope.payload();
            assertEquals("FA-00650001", payload.get("assetId"));
            assertEquals(LE, payload.get("legalEntityId"));
            assertEquals("DB", payload.get("method"));
            assertEquals("1599.50", payload.get("residualValue"));
            assertEquals("30390.50", payload.get("depreciableBase"));
            assertEquals("2026-P03", payload.get("inServicePeriod"));
            assertEquals("2031-P06", payload.get("plannedEndPeriod"));
            assertEquals("ACTIVE", payload.get("state"));
        }
    }

    @Test
    @DisplayName(
            "DEP-BR-118 the creation of a profile is recorded in the audit trail with the notice, the function, the time and no user (DEP-E02-S01 AC17)")
    void theCreationIsAudited_DEP_BR_118() throws Exception {
        UUID noticeId = UUID.randomUUID();
        publish(companion, "FA-00660001", capitalised(noticeId, "FA-00660001", LE, "ITHW", "1000.00", "2026-03-10"));
        awaitProfile(LE, "FA-00660001");

        try (Connection connection = dataSource.getConnection();
                PreparedStatement statement = connection.prepareStatement(
                        "select user_id, notice_id::text, function, object_type, legal_entity_id, before_values::text,"
                                + " after_values::text, recorded_at, correlation_id from audit_record"
                                + " where object_id = ?")) {
            statement.setString(1, "FA-00660001");
            try (ResultSet rows = statement.executeQuery()) {
                assertTrue(rows.next());
                assertEquals(null, rows.getString(1));
                assertEquals(noticeId.toString(), rows.getString(2));
                assertEquals("onAssetCapitalised", rows.getString(3));
                assertEquals("PROFILE", rows.getString(4));
                assertEquals(LE, rows.getString(5));
                assertEquals(null, rows.getString(6));
                assertTrue(rows.getString(7).contains("\"state\""));
                assertEquals(
                        Instant.parse("2026-05-12T23:30:00Z"),
                        rows.getTimestamp(8).toInstant());
                assertEquals("3f0c2a8e-4b1d-4d4e-9a57-0b8f0f6a2c11", rows.getString(9));
            }
        }
    }

    @Test
    @DisplayName(
            "DEP-BR-123 the time a notice was received is kept in UTC: 23:30 of 2026-05-12 is shown as 2026-05-12T23:30:00Z (DEP-E02-S01 AC17)")
    void theTimeOfReceiptIsUtc_DEP_BR_123() {
        publish(
                companion,
                "FA-00670001",
                capitalised(UUID.randomUUID(), "FA-00670001", LE, "ITHW", "1000.00", "2026-03-10"));
        awaitProfile(LE, "FA-00670001");

        Map<String, Object> notice = awaitNotices(LE, "FA-00670001", 1).get(0);

        assertEquals("2026-05-12T23:30:00Z", notice.get("receivedAt"));
        assertEquals("ASSET_CAPITALISED", notice.get("type"));
        assertEquals("2026-03-10", notice.get("effectiveDate"));
    }

    // The topic is shared by every test of the run: read up to the record this test ends with. The relay publishes in
    // order, so every record this test caused before it is already in the list.
    private static List<ConsumerRecord<String, String>> readUntilKey(
            ConsumerTask<String, String> records, String lastKey) {
        Instant deadline = Instant.now().plus(Duration.ofSeconds(60));
        while (Instant.now().isBefore(deadline)) {
            List<ConsumerRecord<String, String>> seen = new ArrayList<>(records.getRecords());
            if (seen.stream().anyMatch(record -> lastKey.equals(record.key()))) {
                return seen;
            }
            try {
                Thread.sleep(200);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                return fail("interrupted while waiting for " + lastKey);
            }
        }
        return fail("a record keyed " + lastKey + " expected on " + PROFILE_TOPIC);
    }
}
