package com.northwindlending.depreciationservice.application;

import com.northwindlending.depreciationservice.domain.AuditTrail;
import com.northwindlending.depreciationservice.domain.CategoryParametersRepository;
import com.northwindlending.depreciationservice.domain.CategoryParametersVersion;
import com.northwindlending.depreciationservice.domain.CategoryParametersVersionNotFoundException;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.transaction.Transactional;
import java.time.Clock;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.UUID;
import org.jboss.logging.Logger;

/**
 * The command "Reject category parameters" (DEP-18.2, DEP-UF-05): a supervisor other than the proposer refuses a
 * proposed version with a reason (DEP-BR-003, DEP-BR-033). A rejection is not published as an event (DEP-BR-111).
 */
@ApplicationScoped
public class RejectCategoryParameters {

    private static final Logger LOG = Logger.getLogger(RejectCategoryParameters.class);
    private static final String FUNCTION = "rejectCategoryParameters";

    private final CategoryParametersRepository versions;
    private final AuditTrail audit;
    private final Clock clock;

    /** Creates the command over the versions, the audit trail and the clock. */
    public RejectCategoryParameters(CategoryParametersRepository versions, AuditTrail audit, Clock clock) {
        this.versions = versions;
        this.audit = audit;
        this.clock = clock;
    }

    /**
     * Rejects the version for the user.
     *
     * @throws CategoryParametersVersionNotFoundException when there is none, or it is of another legal entity (SEC-014)
     * @throws com.northwindlending.depreciationservice.domain.VersionNotProposedException when it was decided before
     * @throws com.northwindlending.depreciationservice.domain.FourEyesException when the user proposed it
     * @throws com.northwindlending.depreciationservice.domain.RejectionReasonRequiredException without a reason
     */
    @Transactional
    public CategoryParametersVersion reject(Caller caller, UUID versionId, String reason, String correlationId) {
        CategoryParametersVersion proposed = versions.findForDecision(versionId)
                .filter(version -> caller.holds(version.legalEntityId()))
                .orElseThrow(() -> new CategoryParametersVersionNotFoundException(versionId));
        Instant now = clock.instant().truncatedTo(ChronoUnit.MILLIS);
        CategoryParametersVersion rejected = proposed.reject(caller.userId(), reason, now);
        versions.save(rejected);
        audit.append(VersionAudit.entry(caller.userId(), FUNCTION, proposed, rejected, correlationId, now));
        LOG.infof(
                "Version %s of the category parameters of %s %s rejected",
                rejected.number(), rejected.legalEntityId(), rejected.categoryCode());
        return rejected;
    }
}
