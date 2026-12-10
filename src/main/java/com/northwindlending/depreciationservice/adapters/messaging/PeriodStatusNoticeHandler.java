package com.northwindlending.depreciationservice.adapters.messaging;

import com.fasterxml.jackson.annotation.JsonAlias;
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
     * The body of the notice, as the AsyncAPI Contract names its fields. The aliases are the names the Fiscal
     * Calendar's integration specification gives the same fields; other fields are ignored (INT-015).
     */
    // Assumption Q1: the Contract names the fields `period` and `status`, the Fiscal Calendar's integration
    // specification `periodNumber` and `newStatus`. Both are read, so the notice of the real producer and the one of
    // the Contract are processed alike, until the Contract is corrected.
    public record PeriodStatusChanged(
            String legalEntityId,
            int fiscalYear,
            @JsonAlias("periodNumber") int period,
            @JsonAlias("newStatus") String status) {}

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
                body.period(),
                PeriodStatus.valueOf(body.status()),
                notice.occurredAt(),
                notice.correlationId());
    }
}
