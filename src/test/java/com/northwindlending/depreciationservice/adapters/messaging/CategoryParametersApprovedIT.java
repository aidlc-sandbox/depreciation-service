package com.northwindlending.depreciationservice.adapters.messaging;

import static com.northwindlending.depreciationservice.support.CategoryParametersApi.approve;
import static com.northwindlending.depreciationservice.support.CategoryParametersApi.clockAt;
import static com.northwindlending.depreciationservice.support.CategoryParametersApi.importAll;
import static com.northwindlending.depreciationservice.support.CategoryParametersApi.migrated;
import static com.northwindlending.depreciationservice.support.CategoryParametersApi.proposal;
import static com.northwindlending.depreciationservice.support.CategoryParametersApi.propose;
import static com.northwindlending.depreciationservice.support.CategoryParametersApi.proposed;
import static com.northwindlending.depreciationservice.support.CategoryParametersApi.reject;
import static com.northwindlending.depreciationservice.support.CategoryParametersApi.supervisor;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.fail;

import com.northwindlending.depreciationservice.support.CategoryParametersApi;
import com.northwindlending.devkit.eventenvelope.EventEnvelope;
import com.northwindlending.devkit.eventenvelope.EventEnvelopeCodec;
import io.quarkus.test.common.QuarkusTestResource;
import io.quarkus.test.junit.QuarkusTest;
import io.quarkus.test.kafka.InjectKafkaCompanion;
import io.quarkus.test.kafka.KafkaCompanionResource;
import io.smallrye.reactive.messaging.kafka.companion.ConsumerTask;
import io.smallrye.reactive.messaging.kafka.companion.KafkaCompanion;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** {@code publishCategoryParametersApproved} on its topic, against Kafka from Dev Services (DEL-006). */
@QuarkusTest
@QuarkusTestResource(KafkaCompanionResource.class)
class CategoryParametersApprovedIT {

    private static final String TOPIC = "depreciation.category-events.v1";

    @InjectKafkaCompanion
    KafkaCompanion companion;

    @BeforeEach
    void fixTheClock() throws Exception {
        clockAt("2024-05-02T08:15:00Z");
    }

    @Test
    @DisplayName(
            "publishCategoryParametersApproved DEP-BR-111 publishes one envelope keyed LE10.MACH with the version's values, after the approval (DEP-E01-S02 AC13)")
    void anApprovalPublishesOneEventWithTheValuesOfTheVersion_DEP_BR_111() {
        try (ConsumerTask<String, String> records =
                companion.consumeStrings().withOffsetReset("earliest").fromTopics(TOPIC)) {
            String versionId = propose(
                            "accountant-1", proposal("LE10", "VEHI", "2025-01-01", "DB", 5, "40", "5", false))
                    .statusCode(201)
                    .extract()
                    .path("versionId");
            supervisor("supervisor-B", "LE10")
                    .header("X-Correlation-Id", "c-approve-1")
                    .post(CategoryParametersApi.VERSIONS + "/" + versionId + "/approve")
                    .then()
                    .statusCode(200);
            String marker = proposed("accountant-1", "LE10", "FURN", "2025-01-01");
            approve("supervisor-B", "LE10", marker).statusCode(200);

            List<ConsumerRecord<String, String>> seen = readUntilKey(records, "LE10.FURN");

            List<ConsumerRecord<String, String>> vehicles = withKey(seen, "LE10.VEHI");
            assertEquals(1, vehicles.size());
            EventEnvelope<Map> envelope =
                    new EventEnvelopeCodec().fromJson(vehicles.get(0).value(), Map.class);
            assertEquals("CategoryParametersApproved", envelope.type());
            assertEquals(1, envelope.version());
            assertEquals("c-approve-1", envelope.correlationId());
            assertEquals("depreciation-service", envelope.source());
            assertEquals(Instant.parse("2024-05-02T08:15:00Z"), envelope.occurredAt());
            assertEquals(
                    Map.of(
                            "legalEntityId", "LE10",
                            "categoryCode", "VEHI",
                            "version", 1,
                            "validFrom", "2025-01-01",
                            "method", "DB",
                            "usefulLife", 5,
                            "decliningBalanceRate", "40",
                            "residualValuePercentage", "5",
                            "lowValueEligible", false),
                    envelope.payload());
        }
    }

    @Test
    @DisplayName(
            "publishCategoryParametersApproved DEP-BR-111, DEP-BR-112 publishes nothing for a proposal, a rejection, a refused approval or a load (DEP-E01-S02 AC13)")
    void onlyARecordedApprovalPublishesAnEvent_DEP_BR_111_DEP_BR_112() {
        try (ConsumerTask<String, String> records =
                companion.consumeStrings().withOffsetReset("earliest").fromTopics(TOPIC)) {
            proposed("accountant-1", "LE10", "OFFC", "2025-01-01");
            String rejected = proposed("accountant-1", "LE10", "OFFC", "2025-02-01");
            reject("supervisor-B", "LE10", rejected, "No").statusCode(200);
            String own = proposed("supervisor-A", "LE10", "OFFC", "2025-03-01");
            approve("supervisor-A", "LE10", own).statusCode(409);
            importAll(List.of(migrated("LE10", "SOFT", "2023-01-01", "SL", 3, null, "0", false)))
                    .statusCode(200);
            String marker = proposed("accountant-1", "LE10", "BLDG", "2025-01-01");
            approve("supervisor-B", "LE10", marker).statusCode(200);

            List<ConsumerRecord<String, String>> seen = readUntilKey(records, "LE10.BLDG");

            assertEquals(0, withKey(seen, "LE10.OFFC").size());
            assertEquals(0, withKey(seen, "LE10.SOFT").size());
            assertEquals(1, withKey(seen, "LE10.BLDG").size());
        }
    }

    @Test
    @DisplayName(
            "publishCategoryParametersApproved DEP-BR-111 publishes the events in the order the approvals happened")
    void theEventsFollowTheOrderOfTheApprovals_DEP_BR_111() {
        try (ConsumerTask<String, String> records =
                companion.consumeStrings().withOffsetReset("earliest").fromTopics(TOPIC)) {
            String first = proposed("accountant-1", "LE10", "TOOL", "2025-01-01");
            String second = proposed("accountant-1", "LE10", "TOOL", "2025-02-01");
            approve("supervisor-B", "LE10", first).statusCode(200);
            approve("supervisor-B", "LE10", second).statusCode(200);

            List<ConsumerRecord<String, String>> seen = readTwoRecordsOf(records, "LE10.TOOL");

            List<String> validFrom = new ArrayList<>();
            for (ConsumerRecord<String, String> record : seen) {
                validFrom.add(String.valueOf(new EventEnvelopeCodec()
                        .fromJson(record.value(), Map.class)
                        .payload()
                        .get("validFrom")));
            }
            assertEquals(List.of("2025-01-01", "2025-02-01"), validFrom);
        }
    }

    private static List<ConsumerRecord<String, String>> withKey(List<ConsumerRecord<String, String>> seen, String key) {
        return seen.stream().filter(record -> key.equals(record.key())).toList();
    }

    // The topic is shared by every test of the run: read up to the record this test ends with. The relay publishes in
    // order, so every record this test caused before it is already in the list.
    private static List<ConsumerRecord<String, String>> readUntilKey(
            ConsumerTask<String, String> records, String lastKey) {
        return readUntil(records, lastKey, 1);
    }

    private static List<ConsumerRecord<String, String>> readTwoRecordsOf(
            ConsumerTask<String, String> records, String key) {
        return withKey(readUntil(records, key, 2), key);
    }

    private static List<ConsumerRecord<String, String>> readUntil(
            ConsumerTask<String, String> records, String key, int count) {
        Instant deadline = Instant.now().plus(Duration.ofSeconds(60));
        while (Instant.now().isBefore(deadline)) {
            List<ConsumerRecord<String, String>> seen = List.copyOf(records.getRecords());
            if (withKey(seen, key).size() >= count) {
                return seen;
            }
            try {
                Thread.sleep(200);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                return fail("interrupted while waiting for " + key);
            }
        }
        return fail(count + " record(s) keyed " + key + " expected on " + TOPIC);
    }
}
