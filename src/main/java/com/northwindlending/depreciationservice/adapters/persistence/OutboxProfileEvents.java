package com.northwindlending.depreciationservice.adapters.persistence;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.northwindlending.depreciationservice.application.Percentages;
import com.northwindlending.depreciationservice.application.ProfileEvents;
import com.northwindlending.depreciationservice.domain.DepreciationProfile;
import com.northwindlending.devkit.eventenvelope.EventEnvelope;
import com.northwindlending.devkit.eventenvelope.EventEnvelopeCodec;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.persistence.EntityManager;
import java.math.BigDecimal;
import java.time.Clock;
import org.eclipse.microprofile.config.inject.ConfigProperty;

/**
 * Writes the events about depreciation profiles to the outbox table, in the transaction of the change they report, as
 * envelopes of {@code event-envelope} keyed by asset identifier (DEP-AD-006, INT-010, INT-013). The relay of the
 * messaging adapter publishes them in the order they were written, so the events of one profile keep their order
 * (DEP-BR-111).
 */
@ApplicationScoped
public class OutboxProfileEvents implements ProfileEvents {

    /** The topic the service owns for the facts about profiles (INT-012). */
    public static final String TOPIC = "depreciation.profile-events.v1";

    private static final String CREATED = "DepreciationProfileCreated";
    private static final int PAYLOAD_VERSION = 1;

    /**
     * The payload of {@code DepreciationProfileCreated} (DEP-18.3). Amounts and percentages are decimal strings, and
     * what the profile does not have, such as the method of a pending profile, is left out.
     */
    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record CreatedPayload(
            String assetId,
            String legalEntityId,
            String categoryCode,
            String method,
            Integer usefulLife,
            String decliningBalanceRate,
            String residualValue,
            boolean residualValueSetIndividually,
            String depreciableBase,
            String inServicePeriod,
            String plannedEndPeriod,
            Boolean lowValueTreatment,
            String state,
            String currency) {}

    private final EntityManager entityManager;
    private final EventEnvelopeCodec codec = new EventEnvelopeCodec();
    private final Clock clock;
    private final String source;

    OutboxProfileEvents(
            EntityManager entityManager,
            Clock clock,
            @ConfigProperty(name = "quarkus.application.name") String source) {
        this.entityManager = entityManager;
        this.clock = clock;
        this.source = source;
    }

    @Override
    public void created(DepreciationProfile profile, String correlationId) {
        CreatedPayload payload = new CreatedPayload(
                profile.assetId(),
                profile.legalEntityId(),
                profile.categoryCode(),
                profile.method().map(Enum::name).orElse(null),
                profile.usefulLife().orElse(null),
                profile.decliningBalanceRate().map(Percentages::text).orElse(null),
                profile.residualValue().map(BigDecimal::toPlainString).orElse(null),
                profile.residualValueSetIndividually(),
                profile.depreciableBase().map(BigDecimal::toPlainString).orElse(null),
                profile.inServicePeriod().toString(),
                profile.plannedEndPeriod().map(Object::toString).orElse(null),
                profile.lowValueTreatment().orElse(null),
                profile.state().name(),
                profile.currency());
        // The envelope takes its time from the injected clock: the event occurred when the creation was recorded.
        EventEnvelope<CreatedPayload> envelope =
                EventEnvelope.create(CREATED, PAYLOAD_VERSION, correlationId, source, payload, clock);
        entityManager
                .createNativeQuery("INSERT INTO outbox_event (event_id, topic, message_key, message, created_at)"
                        + " VALUES (?1, ?2, ?3, ?4, ?5)")
                .setParameter(1, envelope.eventId())
                .setParameter(2, TOPIC)
                .setParameter(3, profile.assetId())
                .setParameter(4, codec.toJson(envelope))
                .setParameter(5, envelope.occurredAt())
                .executeUpdate();
    }
}
