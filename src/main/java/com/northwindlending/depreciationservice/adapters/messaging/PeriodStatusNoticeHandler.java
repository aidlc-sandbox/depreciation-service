package com.northwindlending.depreciationservice.adapters.messaging;

import com.northwindlending.depreciationservice.application.RecordPeriodStatus;
import com.northwindlending.depreciationservice.domain.PeriodStatus;
import com.northwindlending.devkit.eventenvelope.EventEnvelope;
import com.northwindlending.devkit.eventenvelope.EventEnvelopeCodec;
import jakarta.enterprise.context.ApplicationScoped;
import org.eclipse.microprofile.faulttolerance.Retry;
import org.jboss.logging.Logger;

/**
 * Reads one {@code FiscalPeriodStatusChanged} notice of the Fiscal Calendar with the {@code event-envelope} library and
 * records it. A failure is tried three times in all (INT-018) before the consumer sends the message to the dead-letter
 * topic.
 */
@ApplicationScoped
public class PeriodStatusNoticeHandler {

    /** The type of the notice this service consumes on {@code calendar.period-events.v1}. */
    static final String TYPE = "FiscalPeriodStatusChanged";

    private static final Logger LOG = Logger.getLogger(PeriodStatusNoticeHandler.class);

    /**
     * The body of the notice, as the AsyncAPI Contract names its fields (the Fiscal Calendar's integration
     * specification). It carries the status of one period, never its dates (DEP-AD-004); other fields, such as
     * {@code oldStatus} and {@code changedAt}, are ignored (INT-015).
     */
    public record PeriodStatusChanged(String legalEntityId, int fiscalYear, int periodNumber, String newStatus) {}

    private final EventEnvelopeCodec codec = new EventEnvelopeCodec();
    private final RecordPeriodStatus recordPeriodStatus;

    PeriodStatusNoticeHandler(RecordPeriodStatus recordPeriodStatus) {
        this.recordPeriodStatus = recordPeriodStatus;
    }

    /** Records the notice carried by the message value; a notice of another type is ignored. */
    @Retry(maxRetries = 2, delay = 200, jitter = 100)
    public void handle(String value) {
        EventEnvelope<PeriodStatusChanged> notice = codec.fromJson(value, PeriodStatusChanged.class);
        if (!TYPE.equals(notice.type())) {
            LOG.warnf("Ignored a notice of type %s", notice.type());
            return;
        }
        PeriodStatusChanged body = notice.payload();
        recordPeriodStatus.record(
                notice.eventId(),
                body.legalEntityId(),
                body.fiscalYear(),
                body.periodNumber(),
                PeriodStatus.valueOf(body.newStatus()),
                notice.occurredAt(),
                notice.correlationId());
    }
}
