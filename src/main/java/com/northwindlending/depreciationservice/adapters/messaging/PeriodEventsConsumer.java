package com.northwindlending.depreciationservice.adapters.messaging;

import io.smallrye.common.annotation.Blocking;
import jakarta.enterprise.context.ApplicationScoped;
import java.util.concurrent.CompletionStage;
import org.eclipse.microprofile.reactive.messaging.Incoming;
import org.eclipse.microprofile.reactive.messaging.Message;
import org.jboss.logging.Logger;

/**
 * Consumes {@code calendar.period-events.v1} (the AsyncAPI operation {@code onFiscalPeriodStatusChanged}). A message
 * that still fails after its attempts is nacked, and the connector sends it to {@code calendar.period-events-dlt.v1}
 * and goes on with the next one (INT-018).
 */
@ApplicationScoped
public class PeriodEventsConsumer {

    private static final Logger LOG = Logger.getLogger(PeriodEventsConsumer.class);

    private final PeriodStatusNoticeHandler handler;

    PeriodEventsConsumer(PeriodStatusNoticeHandler handler) {
        this.handler = handler;
    }

    /** Hands the message to the handler, then acknowledges it, or nacks it with the failure. */
    @Incoming("period-events")
    @Blocking
    public CompletionStage<Void> onFiscalPeriodStatusChanged(Message<String> message) {
        try {
            handler.handle(message.getPayload());
        } catch (RuntimeException failure) {
            LOG.errorf(failure, "A period notice failed and goes to the dead-letter topic: %s", failure.getMessage());
            return message.nack(failure);
        }
        return message.ack();
    }
}
