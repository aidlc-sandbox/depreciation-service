package com.northwindlending.depreciationservice.adapters.messaging;

import io.smallrye.common.annotation.Blocking;
import jakarta.enterprise.context.ApplicationScoped;
import java.util.concurrent.CompletionStage;
import org.eclipse.microprofile.reactive.messaging.Incoming;
import org.eclipse.microprofile.reactive.messaging.Message;
import org.jboss.logging.Logger;

/**
 * Consumes {@code assets.asset-events.v1} (the AsyncAPI operation {@code onAssetCapitalised}). The Asset Register keys
 * the stream by asset, so the notices of one asset arrive in order; they are handled one after the other. A message that
 * still fails after its attempts is nacked, and the connector sends it to {@code assets.asset-events-dlt.v1} and goes on
 * with the next one (INT-018).
 */
@ApplicationScoped
public class AssetEventsConsumer {

    private static final Logger LOG = Logger.getLogger(AssetEventsConsumer.class);

    private final AssetNoticeHandler handler;

    AssetEventsConsumer(AssetNoticeHandler handler) {
        this.handler = handler;
    }

    /** Hands the message to the handler, then acknowledges it, or nacks it with the failure. */
    @Incoming("asset-events")
    @Blocking
    public CompletionStage<Void> onAssetCapitalised(Message<String> message) {
        try {
            handler.handle(message.getPayload());
        } catch (RuntimeException failure) {
            LOG.errorf(failure, "An asset notice failed and goes to the dead-letter topic: %s", failure.getMessage());
            return message.nack(failure);
        }
        return message.ack();
    }
}
