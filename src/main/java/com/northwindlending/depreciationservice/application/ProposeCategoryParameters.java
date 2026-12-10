package com.northwindlending.depreciationservice.application;

import com.northwindlending.depreciationservice.domain.AuditTrail;
import com.northwindlending.depreciationservice.domain.CategoryParameters;
import com.northwindlending.depreciationservice.domain.CategoryParametersRepository;
import com.northwindlending.depreciationservice.domain.CategoryParametersVersion;
import com.northwindlending.depreciationservice.domain.UnknownCategoryException;
import com.northwindlending.depreciationservice.domain.ValidFromBeforeOpenPeriodException;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.transaction.Transactional;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import org.jboss.logging.Logger;

/**
 * The command "Propose category parameters" (DEP-18.2, DEP-UF-04): creates a {@code PROPOSED} version of the category
 * parameters of a legal entity and category, when the category is in the Asset Register's list and the valid-from date
 * is not before the earliest open period (DEP-BR-032, DEP-BR-033).
 */
@ApplicationScoped
public class ProposeCategoryParameters {

    private static final Logger LOG = Logger.getLogger(ProposeCategoryParameters.class);
    private static final String FUNCTION = "proposeCategoryParameters";

    /** What the accountant proposes: the values are valid by DEP-BR-032 once built. */
    public record Proposal(
            String legalEntityId,
            String categoryCode,
            LocalDate validFrom,
            CategoryParameters parameters,
            String reason) {

        /** Checks the members. */
        public Proposal {
            Objects.requireNonNull(legalEntityId, "legalEntityId");
            Objects.requireNonNull(categoryCode, "categoryCode");
            Objects.requireNonNull(validFrom, "validFrom");
            Objects.requireNonNull(parameters, "parameters");
            Objects.requireNonNull(reason, "reason");
        }
    }

    private final CategoryParametersRepository versions;
    private final AssetCategories assetCategories;
    private final FiscalCalendar calendar;
    private final AuditTrail audit;
    private final Clock clock;

    /** Creates the command over the versions, the Asset Register, the Fiscal Calendar, the audit trail and the clock. */
    public ProposeCategoryParameters(
            CategoryParametersRepository versions,
            AssetCategories assetCategories,
            FiscalCalendar calendar,
            AuditTrail audit,
            Clock clock) {
        this.versions = versions;
        this.assetCategories = assetCategories;
        this.calendar = calendar;
        this.audit = audit;
        this.clock = clock;
    }

    /**
     * Proposes the version for the user, who is authorised for its legal entity.
     *
     * @throws com.northwindlending.depreciationservice.domain.LegalEntityNotAuthorisedException when the user is not
     * @throws UnknownCategoryException when the Asset Register has no such category
     * @throws ValidFromBeforeOpenPeriodException when the date is before the earliest open period
     */
    @Transactional
    // Assumption Q7: no span is opened for this use case (OBS-002): the service has no OpenTelemetry extension yet, as
    // the template has none, and adding one is outside this story. The correlation identifier reaches the logs only
    // through the calls, the audit record and the event.
    public CategoryParametersVersion propose(Caller caller, Proposal proposal, String correlationId) {
        caller.requireLegalEntity(proposal.legalEntityId());
        if (!assetCategories.categoryCodes(correlationId).contains(proposal.categoryCode())) {
            throw new UnknownCategoryException(proposal.categoryCode());
        }
        Optional<LocalDate> earliestOpen = calendar.earliestOpenPeriodStart(proposal.legalEntityId(), correlationId);
        // Assumption Q2: a legal entity with no open period at all refuses every valid-from date, like one before it.
        if (earliestOpen.isEmpty() || proposal.validFrom().isBefore(earliestOpen.get())) {
            throw new ValidFromBeforeOpenPeriodException(proposal.validFrom(), earliestOpen);
        }
        Instant now = clock.instant().truncatedTo(ChronoUnit.MILLIS);
        versions.lockCategory(proposal.legalEntityId(), proposal.categoryCode());
        CategoryParametersVersion version = CategoryParametersVersion.propose(
                UUID.randomUUID(),
                proposal.legalEntityId(),
                proposal.categoryCode(),
                versions.nextNumber(proposal.legalEntityId(), proposal.categoryCode()),
                proposal.validFrom(),
                proposal.parameters(),
                proposal.reason(),
                caller.userId(),
                now);
        versions.save(version);
        audit.append(VersionAudit.entry(caller.userId(), FUNCTION, null, version, correlationId, now));
        LOG.infof(
                "Version %s of the category parameters of %s %s proposed",
                version.number(), version.legalEntityId(), version.categoryCode());
        return version;
    }
}
