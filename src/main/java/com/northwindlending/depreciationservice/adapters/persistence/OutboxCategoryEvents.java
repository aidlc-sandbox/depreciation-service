package com.northwindlending.depreciationservice.adapters.persistence;

import com.northwindlending.depreciationservice.application.CategoryEvents;
import com.northwindlending.depreciationservice.application.Percentages;
import com.northwindlending.depreciationservice.domain.AccountMappingVersion;
import com.northwindlending.depreciationservice.domain.CategoryParameters;
import com.northwindlending.depreciationservice.domain.CategoryParametersVersion;
import com.northwindlending.devkit.eventenvelope.EventEnvelope;
import com.northwindlending.devkit.eventenvelope.EventEnvelopeCodec;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.persistence.EntityManager;
import java.time.Clock;
import java.time.LocalDate;
import org.eclipse.microprofile.config.inject.ConfigProperty;

/**
 * Writes the events about category parameters to the outbox table, in the transaction of the change they report, as
 * envelopes of {@code event-envelope} keyed by legal entity and category (DEP-AD-006, INT-010, INT-013). The relay of
 * the messaging adapter publishes them.
 */
@ApplicationScoped
public class OutboxCategoryEvents implements CategoryEvents {

    /** The topic the service owns for the facts about category parameters and account mapping (INT-012). */
    public static final String TOPIC = "depreciation.category-events.v1";

    private static final String APPROVED = "CategoryParametersApproved";
    private static final String MAPPING_APPROVED = "AccountMappingApproved";
    private static final int PAYLOAD_VERSION = 1;

    /** The payload of {@code AccountMappingApproved} (DEP-18.3): the period is written {@code YYYY-Pnn}. */
    public record MappingApprovedPayload(
            String legalEntityId,
            String categoryCode,
            int version,
            String validFromPeriod,
            String depreciationExpenseAccount,
            String accumulatedDepreciationAccount,
            String disposalClearingAccount) {}

    /** The payload of {@code CategoryParametersApproved} (DEP-18.3); the percentages are decimal strings. */
    public record ApprovedPayload(
            String legalEntityId,
            String categoryCode,
            int version,
            LocalDate validFrom,
            String method,
            Integer usefulLife,
            String decliningBalanceRate,
            String residualValuePercentage,
            boolean lowValueEligible) {}

    private final EntityManager entityManager;
    private final EventEnvelopeCodec codec = new EventEnvelopeCodec();
    private final Clock clock;
    private final String source;

    OutboxCategoryEvents(
            EntityManager entityManager,
            Clock clock,
            @ConfigProperty(name = "quarkus.application.name") String source) {
        this.entityManager = entityManager;
        this.clock = clock;
        this.source = source;
    }

    @Override
    public void approved(CategoryParametersVersion version, String correlationId) {
        CategoryParameters parameters = version.parameters();
        ApprovedPayload payload = new ApprovedPayload(
                version.legalEntityId(),
                version.categoryCode(),
                version.number(),
                version.validFrom(),
                parameters.method().name(),
                parameters.usefulLife().orElse(null),
                parameters.decliningBalanceRate().map(Percentages::text).orElse(null),
                Percentages.text(parameters.residualValuePercentage()),
                parameters.lowValueEligible());
        write(APPROVED, payload, version.legalEntityId() + "." + version.categoryCode(), correlationId);
    }

    @Override
    public void accountMappingApproved(AccountMappingVersion version, String correlationId) {
        MappingApprovedPayload payload = new MappingApprovedPayload(
                version.legalEntityId(),
                version.categoryCode(),
                version.number(),
                version.validFrom().toString(),
                version.accounts().depreciationExpense(),
                version.accounts().accumulatedDepreciation(),
                version.accounts().disposalClearing());
        write(MAPPING_APPROVED, payload, version.legalEntityId() + "." + version.categoryCode(), correlationId);
    }

    private <T> void write(String type, T payload, String key, String correlationId) {
        // The envelope takes its time from the injected clock: the event occurred when the approval was recorded.
        EventEnvelope<T> envelope = EventEnvelope.create(type, PAYLOAD_VERSION, correlationId, source, payload, clock);
        entityManager
                .createNativeQuery("INSERT INTO outbox_event (event_id, topic, message_key, message, created_at)"
                        + " VALUES (?1, ?2, ?3, ?4, ?5)")
                .setParameter(1, envelope.eventId())
                .setParameter(2, TOPIC)
                .setParameter(3, key)
                .setParameter(4, codec.toJson(envelope))
                .setParameter(5, envelope.occurredAt())
                .executeUpdate();
    }
}
