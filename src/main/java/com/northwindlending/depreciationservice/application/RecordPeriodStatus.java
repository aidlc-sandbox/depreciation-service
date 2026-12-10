package com.northwindlending.depreciationservice.application;

import com.northwindlending.depreciationservice.domain.FiscalYearRepository;
import com.northwindlending.depreciationservice.domain.FiscalYearUnknownException;
import com.northwindlending.depreciationservice.domain.PeriodStatus;
import com.northwindlending.depreciationservice.domain.ProcessedNotices;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.transaction.Transactional;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;
import org.jboss.logging.Logger;

/**
 * The command "Record period status" (DEP-18.2): applies a status change announced by General Accounting to the read
 * model, once per notice (INT-014, DEP-BR-038).
 */
@ApplicationScoped
public class RecordPeriodStatus {

    private static final Logger LOG = Logger.getLogger(RecordPeriodStatus.class);

    private final FiscalYears fiscalYears;
    private final FiscalYearRepository repository;
    private final ProcessedNotices processed;

    /** Creates the command over the read model, its repository and the identifiers of the processed notices. */
    public RecordPeriodStatus(FiscalYears fiscalYears, FiscalYearRepository repository, ProcessedNotices processed) {
        this.fiscalYears = fiscalYears;
        this.repository = repository;
        this.processed = processed;
    }

    /**
     * Records that period {@code period} of the fiscal year of the legal entity is now {@code status}, as of
     * {@code occurredAt} (UTC). A notice received again has no further effect.
     *
     * @throws FiscalYearUnknownException when neither the read model nor the calendar has the fiscal year
     */
    @Transactional
    public void record(
            UUID eventId,
            String legalEntityId,
            int fiscalYear,
            int period,
            PeriodStatus status,
            Instant occurredAt,
            String correlationId) {
        Objects.requireNonNull(eventId, "eventId");
        if (!processed.markProcessed(eventId)) {
            LOG.infof("Notice %s was processed before; nothing to do", eventId);
            return;
        }
        // Assumption Q4: a notice for a year that nobody has fails, and after three attempts goes to the dead-letter
        // topic; holding it until the period exists (DEP-AD-003) is not built in this story.
        // Assumption Q5: the time of the change is the `occurredAt` of the envelope, in UTC; the Contract has no field
        // for it in the response, so it is kept in the read model only.
        repository.save(fiscalYears
                .get(legalEntityId, fiscalYear, correlationId)
                .orElseThrow(() -> new FiscalYearUnknownException(legalEntityId, fiscalYear))
                .withStatus(period, status, occurredAt));
        LOG.infof("Period %s of fiscal year %s of %s is now %s", period, fiscalYear, legalEntityId, status);
    }
}
