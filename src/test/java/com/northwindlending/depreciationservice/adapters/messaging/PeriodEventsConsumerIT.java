package com.northwindlending.depreciationservice.adapters.messaging;

import static io.restassured.RestAssured.given;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.fail;

import com.northwindlending.depreciationservice.support.TestTokens;
import io.quarkus.test.common.QuarkusTestResource;
import io.quarkus.test.junit.QuarkusTest;
import io.quarkus.test.kafka.InjectKafkaCompanion;
import io.quarkus.test.kafka.KafkaCompanionResource;
import io.smallrye.reactive.messaging.kafka.companion.ConsumerTask;
import io.smallrye.reactive.messaging.kafka.companion.KafkaCompanion;
import java.time.Duration;
import java.time.Instant;
import java.util.UUID;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.apache.kafka.clients.producer.ProducerRecord;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * The consumed topic {@code calendar.period-events.v1} through the running application and Kafka from Dev Services,
 * with notices built from the integration specification of the Fiscal Calendar (DEL-006, INT-017).
 */
@QuarkusTest
@QuarkusTestResource(KafkaCompanionResource.class)
class PeriodEventsConsumerIT {

    private static final String TOPIC = "calendar.period-events.v1";
    private static final String DEAD_LETTER_TOPIC = "calendar.period-events-dlt.v1";

    @InjectKafkaCompanion
    KafkaCompanion companion;

    /** A notice with the payload fields the Contract names. */
    private static String contractNotice(UUID eventId, int fiscalYear, int period, String status) {
        return envelope(
                eventId,
                "{\"legalEntityId\":\"LE01\",\"fiscalYear\":" + fiscalYear + ",\"period\":" + period
                        + ",\"previousStatus\":\"OPEN\",\"status\":\"" + status + "\"}");
    }

    /** A notice with the payload of the example of the Fiscal Calendar's integration specification. */
    private static String calendarNotice(UUID eventId, int fiscalYear, int period, String status) {
        return envelope(
                eventId,
                "{\"legalEntityId\":\"LE01\",\"fiscalYear\":" + fiscalYear + ",\"periodNumber\":" + period
                        + ",\"oldStatus\":\"OPEN\",\"newStatus\":\"" + status
                        + "\",\"changedAt\":\"2026-04-01T16:00:12Z\",\"reason\":\"Month-end close started\"}");
    }

    private static String envelope(UUID eventId, String payload) {
        return "{\"eventId\":\"" + eventId + "\",\"type\":\"FiscalPeriodStatusChanged\",\"version\":1,"
                + "\"correlationId\":\"7d6c5b4a-3f2e-4d1c-8b0a-9f8e7d6c5b4a\",\"occurredAt\":\"2026-04-01T16:00:12Z\","
                + "\"source\":\"fiscal-calendar\",\"payload\":" + payload + "}";
    }

    private void publish(String value) {
        companion
                .produceStrings()
                .fromRecords(new ProducerRecord<>(TOPIC, "LE01", value))
                .awaitCompletion();
    }

    private static String statusOfPeriod(int fiscalYear, int period) {
        return given().auth()
                .oauth2(TestTokens.of(TestTokens.ACCOUNTANT, "LE01"))
                .queryParam("legalEntityId", "LE01")
                .queryParam("fiscalYear", fiscalYear)
                .when()
                .get("/v1/fiscal-periods")
                .then()
                .statusCode(200)
                .extract()
                .path("[" + (period - 1) + "].status");
    }

    private static void awaitStatus(int fiscalYear, int period, String expected) {
        Instant deadline = Instant.now().plus(Duration.ofSeconds(60));
        String status = statusOfPeriod(fiscalYear, period);
        while (!expected.equals(status) && Instant.now().isBefore(deadline)) {
            sleep();
            status = statusOfPeriod(fiscalYear, period);
        }
        assertEquals(expected, status);
    }

    private static void sleep() {
        try {
            Thread.sleep(250);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            fail("interrupted while waiting for the notice to be processed");
        }
    }

    @Test
    @DisplayName(
            "onFiscalPeriodStatusChanged DEP-BR-038 shows period 5 closed on the next view once General Accounting reports it closed (DEP-E01-S01 AC5)")
    void onFiscalPeriodStatusChangedShowsThePeriodClosedOnTheNextView_DEP_BR_038() {
        assertEquals("OPEN", statusOfPeriod(2025, 5));

        publish(contractNotice(UUID.randomUUID(), 2025, 5, "CLOSED"));

        awaitStatus(2025, 5, "CLOSED");
    }

    @Test
    @DisplayName(
            "onFiscalPeriodStatusChanged reads a notice with the field names of the Fiscal Calendar's integration specification")
    void onFiscalPeriodStatusChangedReadsTheFieldNamesOfTheCalendarSpecification() {
        assertEquals("OPEN", statusOfPeriod(2027, 7));

        publish(calendarNotice(UUID.randomUUID(), 2027, 7, "CLOSING"));

        awaitStatus(2027, 7, "CLOSING");
    }

    @Test
    @DisplayName("onFiscalPeriodStatusChanged sends a message that cannot be processed to the dead-letter topic")
    void onFiscalPeriodStatusChangedSendsAFailingMessageToTheDeadLetterTopic() {
        String poison = "{\"not\":\"an envelope\"}";
        try (ConsumerTask<String, String> records =
                companion.consumeStrings().withOffsetReset("earliest").fromTopics(DEAD_LETTER_TOPIC)) {
            publish(poison);

            ConsumerRecord<String, String> record = records.awaitNextRecord(Duration.ofSeconds(60))
                    .getLastRecord();
            assertEquals(poison, record.value());
        }
    }
}
