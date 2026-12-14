package com.northwindlending.depreciationservice.adapters.messaging;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.northwindlending.depreciationservice.application.CapitaliseAsset;
import com.northwindlending.depreciationservice.domain.Capitalisation;
import com.northwindlending.depreciationservice.domain.InvalidCapitalisationException;
import com.northwindlending.devkit.eventenvelope.EventEnvelope;
import com.northwindlending.devkit.eventenvelope.EventEnvelopeCodec;
import jakarta.enterprise.context.ApplicationScoped;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import org.eclipse.microprofile.faulttolerance.Retry;
import org.jboss.logging.Logger;

/**
 * Reads one message of the asset event stream with the {@code event-envelope} library and hands the notice
 * {@code AssetCapitalised} to the command that creates the profile (DEP-AD-003). Other types on the topic are
 * acknowledged without effect: the stories of their rules build them. A failure is tried three times in all (INT-018)
 * before the consumer sends the message to the dead-letter topic.
 */
@ApplicationScoped
public class AssetNoticeHandler {

    /** The type of the notice this story handles on {@code assets.asset-events.v1}. */
    static final String CAPITALISED = "AssetCapitalised";

    private static final Logger LOG = Logger.getLogger(AssetNoticeHandler.class);

    /**
     * The body of the notice, as the AsyncAPI Contract names its fields (the Asset Register's integration
     * specification). Fields the service does not need, such as {@code revision}, are ignored (INT-015).
     */
    public record AssetCapitalisedBody(
            String assetId,
            String legalEntityId,
            String description,
            String categoryCode,
            String acquisitionCost,
            String currency,
            String inServiceDate,
            String costCentre,
            String location,
            Integer quantity) {}

    private final EventEnvelopeCodec codec = new EventEnvelopeCodec();
    private final ObjectMapper json;
    private final CapitaliseAsset capitalise;

    AssetNoticeHandler(ObjectMapper json, CapitaliseAsset capitalise) {
        this.json = json;
        this.capitalise = capitalise;
    }

    /** Takes the notice carried by the message value; a notice of another type is acknowledged without effect. */
    @Retry(maxRetries = 2, delay = 200, jitter = 100)
    public void handle(String value) {
        EventEnvelope<JsonNode> notice = codec.fromJson(value, JsonNode.class);
        // Assumption Q10: the other types of notice on the topic are acknowledged and logged, not dead-lettered; the
        // stories that build their rules (ASSET_WITHOUT_PROFILE and the rest) take them up.
        if (!CAPITALISED.equals(notice.type())) {
            LOG.infof("Notice %s of type %s is acknowledged without effect", notice.eventId(), notice.type());
            return;
        }
        capitalise.receive(new CapitaliseAsset.Notice(
                notice.eventId(), capitalisationOf(notice.payload()), notice.correlationId()));
    }

    private Capitalisation capitalisationOf(JsonNode payload) {
        AssetCapitalisedBody body;
        try {
            body = json.treeToValue(payload, AssetCapitalisedBody.class);
        } catch (JsonProcessingException e) {
            throw new InvalidCapitalisationException(
                    "payload", "The notice body is not valid: " + e.getOriginalMessage());
        }
        try {
            return new Capitalisation(
                    body.assetId(),
                    body.legalEntityId(),
                    body.description(),
                    body.categoryCode(),
                    new BigDecimal(required(body.acquisitionCost(), "acquisitionCost")),
                    body.currency(),
                    LocalDate.parse(required(body.inServiceDate(), "inServiceDate")),
                    body.costCentre(),
                    body.location(),
                    required(body.quantity(), "quantity"));
        } catch (NumberFormatException | DateTimeParseException | NullPointerException e) {
            throw new InvalidCapitalisationException("payload", "The notice body is not valid: " + e.getMessage());
        }
    }

    private static <T> T required(T value, String field) {
        if (value == null) {
            throw new InvalidCapitalisationException(field, "The field is required.");
        }
        return value;
    }
}
