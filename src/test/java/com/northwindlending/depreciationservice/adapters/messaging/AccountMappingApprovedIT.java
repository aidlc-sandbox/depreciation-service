package com.northwindlending.depreciationservice.adapters.messaging;

import static com.northwindlending.depreciationservice.support.AccountMappingApi.VERSIONS;
import static com.northwindlending.depreciationservice.support.AccountMappingApi.approve;
import static com.northwindlending.depreciationservice.support.AccountMappingApi.depreciated;
import static com.northwindlending.depreciationservice.support.AccountMappingApi.load;
import static com.northwindlending.depreciationservice.support.AccountMappingApi.migratedRecord;
import static com.northwindlending.depreciationservice.support.AccountMappingApi.proposal;
import static com.northwindlending.depreciationservice.support.AccountMappingApi.propose;
import static com.northwindlending.depreciationservice.support.AccountMappingApi.proposed;
import static com.northwindlending.depreciationservice.support.AccountMappingApi.reject;
import static com.northwindlending.depreciationservice.support.CategoryParametersApi.clockAt;
import static com.northwindlending.depreciationservice.support.CategoryParametersApi.supervisor;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.fail;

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
import java.util.List;
import java.util.Map;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** {@code publishAccountMappingApproved} on its topic, against Kafka from Dev Services (DEL-006). */
@QuarkusTest
@QuarkusTestResource(KafkaCompanionResource.class)
class AccountMappingApprovedIT {

    private static final String TOPIC = "depreciation.category-events.v1";
    private static final String LE = "LE12";

    @InjectKafkaCompanion
    KafkaCompanion companion;

    @BeforeEach
    void fixTheClock() throws Exception {
        clockAt("2024-05-02T08:15:00Z");
    }

    @Test
    @DisplayName(
            "publishAccountMappingApproved DEP-BR-111 publishes one envelope keyed LE12.BLDG with the version, the valid-from period and the three accounts, after the approval (DEP-E01-S03 AC10)")
    void anApprovalPublishesOneEventWithTheValuesOfTheVersion_DEP_BR_111() {
        try (ConsumerTask<String, String> records =
                companion.consumeStrings().withOffsetReset("earliest").fromTopics(TOPIC)) {
            depreciated(LE, "BLDG");
            Map<String, Object> proposal = proposal(LE, "BLDG", "2026-P03", "681100", "121100", "129900");
            var created = propose("accountant-1", proposal).statusCode(201).extract();
            String versionId = created.path("versionId");
            int number = created.path("version");
            supervisor("supervisor-B", LE)
                    .header("X-Correlation-Id", "c-approve-1")
                    .post(VERSIONS + "/" + versionId + "/approve")
                    .then()
                    .statusCode(200);
            String marker = proposed("accountant-1", LE, "SOFT", "2026-P01");
            approve("supervisor-B", LE, marker).statusCode(200);

            List<ConsumerRecord<String, String>> seen = readUntilKey(records, "LE12.SOFT");

            List<ConsumerRecord<String, String>> buildings = withKey(seen, "LE12.BLDG");
            assertEquals(1, buildings.size());
            EventEnvelope<Map> envelope =
                    new EventEnvelopeCodec().fromJson(buildings.get(0).value(), Map.class);
            assertEquals("AccountMappingApproved", envelope.type());
            assertEquals(1, envelope.version());
            assertEquals("c-approve-1", envelope.correlationId());
            assertEquals("depreciation-service", envelope.source());
            assertEquals(Instant.parse("2024-05-02T08:15:00Z"), envelope.occurredAt());
            assertEquals(
                    Map.of(
                            "legalEntityId", LE,
                            "categoryCode", "BLDG",
                            "version", number,
                            "validFromPeriod", "2026-P03",
                            "depreciationExpenseAccount", "681100",
                            "accumulatedDepreciationAccount", "121100",
                            "disposalClearingAccount", "129900"),
                    envelope.payload());
        }
    }

    @Test
    @DisplayName(
            "publishAccountMappingApproved DEP-BR-111, DEP-BR-112 publishes nothing for a proposal, a rejection, a refused approval or a load (AC10)")
    void onlyARecordedApprovalPublishesAnEvent_DEP_BR_111_DEP_BR_112() {
        try (ConsumerTask<String, String> records =
                companion.consumeStrings().withOffsetReset("earliest").fromTopics(TOPIC)) {
            proposed("accountant-1", LE, "OFFC", "2026-P01");
            String rejected = proposed("accountant-1", LE, "OFFC", "2026-P02");
            reject("supervisor-B", LE, rejected, "No").statusCode(200);
            String own = proposed("supervisor-A", LE, "OFFC", "2026-P03");
            approve("supervisor-A", LE, own).statusCode(409);
            load(List.of(migratedRecord("LE01", "SOFT", "2016-P01", "684900", "126900", "129900")))
                    .statusCode(200);
            String marker = proposed("accountant-1", LE, "FURN", "2026-P01");
            approve("supervisor-B", LE, marker).statusCode(200);

            List<ConsumerRecord<String, String>> seen = readUntilKey(records, "LE12.FURN");

            assertEquals(0, withKey(seen, "LE12.OFFC").size());
            assertEquals(0, withKey(seen, "LE01.SOFT").size());
            assertEquals(1, withKey(seen, "LE12.FURN").size());
        }
    }

    private static List<ConsumerRecord<String, String>> withKey(List<ConsumerRecord<String, String>> seen, String key) {
        return seen.stream().filter(record -> key.equals(record.key())).toList();
    }

    // The topic is shared by every test of the run: read up to the record this test ends with. The relay publishes in
    // order, so every record this test caused before it is already in the list.
    private static List<ConsumerRecord<String, String>> readUntilKey(
            ConsumerTask<String, String> records, String lastKey) {
        Instant deadline = Instant.now().plus(Duration.ofSeconds(60));
        while (Instant.now().isBefore(deadline)) {
            List<ConsumerRecord<String, String>> seen = List.copyOf(records.getRecords());
            if (!withKey(seen, lastKey).isEmpty()) {
                return seen;
            }
            try {
                Thread.sleep(200);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                return fail("interrupted while waiting for " + lastKey);
            }
        }
        return fail("a record keyed " + lastKey + " expected on " + TOPIC);
    }
}
