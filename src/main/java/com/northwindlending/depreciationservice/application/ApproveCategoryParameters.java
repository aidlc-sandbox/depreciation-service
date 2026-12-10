package com.northwindlending.depreciationservice.application;

import com.northwindlending.depreciationservice.domain.AuditTrail;
import com.northwindlending.depreciationservice.domain.CategoryParametersRepository;
import com.northwindlending.depreciationservice.domain.CategoryParametersVersion;
import com.northwindlending.depreciationservice.domain.CategoryParametersVersionNotFoundException;
import com.northwindlending.depreciationservice.domain.FourEyesException;
import com.northwindlending.depreciationservice.domain.ValidFromTakenException;
import com.northwindlending.depreciationservice.domain.VersionNotProposedException;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.transaction.Transactional;
import java.time.Clock;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.UUID;
import org.jboss.logging.Logger;

/**
 * The command "Approve category parameters" (DEP-18.2, DEP-UF-05): a supervisor other than the proposer makes a proposed
 * version valid (DEP-BR-003, DEP-BR-033) and the approval is published once it is recorded (DEP-BR-111).
 */
@ApplicationScoped
public class ApproveCategoryParameters {

    private static final Logger LOG = Logger.getLogger(ApproveCategoryParameters.class);
    private static final String FUNCTION = "approveCategoryParameters";

    private final CategoryParametersRepository versions;
    private final AuditTrail audit;
    private final CategoryEvents events;
    private final Clock clock;

    /** Creates the command over the versions, the audit trail, the events and the clock. */
    public ApproveCategoryParameters(
            CategoryParametersRepository versions, AuditTrail audit, CategoryEvents events, Clock clock) {
        this.versions = versions;
        this.audit = audit;
        this.events = events;
        this.clock = clock;
    }

    /**
     * Approves the version for the user.
     *
     * @throws CategoryParametersVersionNotFoundException when there is none, or it is of another legal entity (SEC-014)
     * @throws VersionNotProposedException when it was decided before
     * @throws FourEyesException when the user proposed it, whatever roles they hold
     * @throws ValidFromTakenException when another approved version has its valid-from date
     */
    @Transactional
    public CategoryParametersVersion approve(Caller caller, UUID versionId, String correlationId) {
        CategoryParametersVersion proposed = versions.findForDecision(versionId)
                .filter(version -> caller.holds(version.legalEntityId()))
                .orElseThrow(() -> new CategoryParametersVersionNotFoundException(versionId));
        Instant now = clock.instant().truncatedTo(ChronoUnit.MILLIS);
        CategoryParametersVersion approved = proposed.approve(caller.userId(), now);
        versions.lockCategory(approved.legalEntityId(), approved.categoryCode());
        if (versions.findApproved(approved.legalEntityId(), approved.categoryCode(), approved.validFrom())
                .isPresent()) {
            throw new ValidFromTakenException(approved.validFrom());
        }
        versions.save(approved);
        audit.append(VersionAudit.entry(caller.userId(), FUNCTION, proposed, approved, correlationId, now));
        events.approved(approved, correlationId);
        LOG.infof(
                "Version %s of the category parameters of %s %s approved",
                approved.number(), approved.legalEntityId(), approved.categoryCode());
        return approved;
    }
}
