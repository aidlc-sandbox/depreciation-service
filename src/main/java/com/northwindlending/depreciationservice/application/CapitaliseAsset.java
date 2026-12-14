package com.northwindlending.depreciationservice.application;

import com.northwindlending.depreciationservice.domain.AccountMappingRepository;
import com.northwindlending.depreciationservice.domain.AuditTrail;
import com.northwindlending.depreciationservice.domain.Capitalisation;
import com.northwindlending.depreciationservice.domain.CategoryParameters;
import com.northwindlending.depreciationservice.domain.CategoryParametersRepository;
import com.northwindlending.depreciationservice.domain.CategoryParametersVersion;
import com.northwindlending.depreciationservice.domain.DepreciationProfile;
import com.northwindlending.depreciationservice.domain.ExceptionStatus;
import com.northwindlending.depreciationservice.domain.HeldCapitalisation;
import com.northwindlending.depreciationservice.domain.LowValueThresholds;
import com.northwindlending.depreciationservice.domain.NoticeOutcome;
import com.northwindlending.depreciationservice.domain.NoticeReason;
import com.northwindlending.depreciationservice.domain.NoticeRepository;
import com.northwindlending.depreciationservice.domain.NoticeType;
import com.northwindlending.depreciationservice.domain.PeriodRef;
import com.northwindlending.depreciationservice.domain.ProcessedNotices;
import com.northwindlending.depreciationservice.domain.ProfileNotice;
import com.northwindlending.depreciationservice.domain.ProfileRepository;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.transaction.Transactional;
import jakarta.transaction.Transactional.TxType;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import org.jboss.logging.Logger;

/**
 * The command "Create profile" (DEP-18.2), triggered by the notice "Asset capitalised" of the Asset Register: one
 * profile per asset with the parameters of its category (DEP-BR-005 to DEP-BR-008, DEP-BR-097, DEP-BR-098), the notice
 * processed once (DEP-BR-114), held in order of receipt while the fiscal period of its date is missing (DEP-BR-037,
 * DEP-BR-122), and the creation published once it is recorded (DEP-BR-111). Nothing is sent to the Asset Register
 * (DEP-BR-113).
 */
@ApplicationScoped
public class CapitaliseAsset {

    private static final Logger LOG = Logger.getLogger(CapitaliseAsset.class);

    /** What the Asset Register notified, with the identifier of the notice and its correlation identifier (INT-007). */
    public record Notice(UUID eventId, Capitalisation capitalisation, String correlationId) {

        /** Checks the members. */
        public Notice {
            Objects.requireNonNull(eventId, "eventId");
            Objects.requireNonNull(capitalisation, "capitalisation");
            Objects.requireNonNull(correlationId, "correlationId");
        }
    }

    /** What became of a notice when it was decided. */
    private enum Decision {
        CREATED,
        SECOND_CAPITALISATION,
        PERIOD_MISSING
    }

    private final ProfileRepository profiles;
    private final NoticeRepository notices;
    private final ProcessedNotices processed;
    private final CategoryParametersRepository categoryParameters;
    private final AccountMappingRepository accountMappings;
    private final LowValueThresholds thresholds;
    private final FindPeriodOfDate periods;
    private final AuditTrail audit;
    private final ProfileEvents events;
    private final Clock clock;

    /** Creates the command over the profiles, the notices, the parameters, the periods, the audit trail and events. */
    public CapitaliseAsset(
            ProfileRepository profiles,
            NoticeRepository notices,
            ProcessedNotices processed,
            CategoryParametersRepository categoryParameters,
            AccountMappingRepository accountMappings,
            LowValueThresholds thresholds,
            FindPeriodOfDate periods,
            AuditTrail audit,
            ProfileEvents events,
            Clock clock) {
        this.profiles = profiles;
        this.notices = notices;
        this.processed = processed;
        this.categoryParameters = categoryParameters;
        this.accountMappings = accountMappings;
        this.thresholds = thresholds;
        this.periods = periods;
        this.audit = audit;
        this.events = events;
        this.clock = clock;
    }

    /**
     * Takes a notice that has just arrived. A notice received before has no further effect and is shown as already
     * processed (DEP-BR-114). A second capitalisation creates nothing and is reported (DEP-BR-005). A notice whose date
     * has no fiscal period, or that follows a held notice of the same asset, is held (DEP-BR-037, DEP-BR-122).
     */
    @Transactional
    public void receive(Notice notice) {
        Capitalisation capitalisation = notice.capitalisation();
        profiles.lockAsset(capitalisation.assetId());
        Instant now = clock.instant().truncatedTo(ChronoUnit.MILLIS);
        if (!processed.markProcessed(notice.eventId())) {
            notices.add(row(notice, now, NoticeOutcome.ALREADY_PROCESSED, null, null), notice.correlationId());
            LOG.infof("Notice %s of asset %s was received before; nothing to do", notice.eventId(), assetOf(notice));
            return;
        }
        // Assumption Q11: a notice of an asset that already has a held notice is held too, whatever its date, so that
        // the notices of one asset are applied in order of receipt (DEP-BR-122) and a later one is never applied first.
        Decision decision = notices.hasHeld(capitalisation.assetId()) ? Decision.PERIOD_MISSING : decide(notice, now);
        switch (decision) {
            case CREATED -> notices.add(row(notice, now, NoticeOutcome.APPLIED, null, null), notice.correlationId());
            case SECOND_CAPITALISATION ->
                notices.add(
                        row(
                                notice,
                                now,
                                NoticeOutcome.EXCEPTION,
                                NoticeReason.SECOND_CAPITALISATION,
                                ExceptionStatus.REPORTED),
                        notice.correlationId());
            case PERIOD_MISSING -> hold(notice, now);
        }
    }

    /** The held capitalisations, in order of receipt. */
    @Transactional
    public List<HeldCapitalisation> held() {
        return notices.held();
    }

    /**
     * Applies a held notice if its cause is gone, in a transaction of its own so that the others go on whatever
     * happens to it (DEP-AD-003).
     *
     * @return whether the notice was dealt with; false when it stays held
     */
    @Transactional(TxType.REQUIRES_NEW)
    public boolean release(HeldCapitalisation held) {
        profiles.lockAsset(held.capitalisation().assetId());
        if (!notices.isHeld(held.id())) {
            return true;
        }
        Notice notice = new Notice(held.eventId(), held.capitalisation(), held.correlationId());
        Decision decision = decide(notice, clock.instant().truncatedTo(ChronoUnit.MILLIS));
        switch (decision) {
            case CREATED ->
                notices.release(held.id(), NoticeOutcome.APPLIED, NoticeReason.PERIOD_MISSING, ExceptionStatus.APPLIED);
            case SECOND_CAPITALISATION ->
                notices.release(
                        held.id(),
                        NoticeOutcome.EXCEPTION,
                        NoticeReason.SECOND_CAPITALISATION,
                        ExceptionStatus.REPORTED);
            case PERIOD_MISSING -> {
                return false;
            }
        }
        return true;
    }

    private Decision decide(Notice notice, Instant now) {
        Capitalisation capitalisation = notice.capitalisation();
        if (profiles.find(capitalisation.assetId()).isPresent()) {
            audit.append(ProfileAudit.notice(
                    notice.eventId(),
                    capitalisation.assetId(),
                    capitalisation.legalEntityId(),
                    NoticeOutcome.EXCEPTION,
                    NoticeReason.SECOND_CAPITALISATION,
                    notice.correlationId(),
                    now));
            LOG.infof("Second capitalisation of asset %s reported; its profile is unchanged", assetOf(notice));
            return Decision.SECOND_CAPITALISATION;
        }
        Optional<PeriodRef> period =
                periods.resolve(capitalisation.legalEntityId(), capitalisation.inServiceDate(), notice.correlationId());
        if (period.isEmpty()) {
            return Decision.PERIOD_MISSING;
        }
        DepreciationProfile profile = profileOf(capitalisation, period.get(), now);
        profiles.save(profile);
        audit.append(ProfileAudit.created(notice.eventId(), profile, notice.correlationId(), now));
        events.created(profile, notice.correlationId());
        LOG.infof("Profile of asset %s created in state %s", profile.assetId(), profile.state());
        return Decision.CREATED;
    }

    private DepreciationProfile profileOf(Capitalisation capitalisation, PeriodRef period, Instant now) {
        Optional<CategoryParameters> parameters = categoryParameters
                .findInForce(
                        capitalisation.legalEntityId(), capitalisation.categoryCode(), capitalisation.inServiceDate())
                .map(CategoryParametersVersion::parameters);
        if (parameters.isEmpty()) {
            return DepreciationProfile.withoutParameters(capitalisation, period, now);
        }
        boolean mapped = accountMappings.hasApprovedInForce(
                capitalisation.legalEntityId(), capitalisation.categoryCode(), period);
        BigDecimal threshold =
                thresholds.inForce(capitalisation.inServiceDate()).orElse(BigDecimal.ZERO);
        return DepreciationProfile.create(capitalisation, parameters.get(), mapped, period, threshold, now);
    }

    private void hold(Notice notice, Instant now) {
        Capitalisation capitalisation = notice.capitalisation();
        notices.addHeld(
                row(notice, now, NoticeOutcome.HELD, NoticeReason.PERIOD_MISSING, ExceptionStatus.HELD),
                capitalisation,
                notice.correlationId());
        audit.append(ProfileAudit.notice(
                notice.eventId(),
                capitalisation.assetId(),
                capitalisation.legalEntityId(),
                NoticeOutcome.HELD,
                NoticeReason.PERIOD_MISSING,
                notice.correlationId(),
                now));
        LOG.infof("Notice %s of asset %s is held: no fiscal period for its date", notice.eventId(), assetOf(notice));
    }

    private static ProfileNotice row(
            Notice notice, Instant now, NoticeOutcome outcome, NoticeReason reason, ExceptionStatus status) {
        Capitalisation capitalisation = notice.capitalisation();
        return new ProfileNotice(
                notice.eventId(),
                capitalisation.assetId(),
                capitalisation.legalEntityId(),
                NoticeType.ASSET_CAPITALISED,
                capitalisation.inServiceDate(),
                now,
                outcome,
                reason,
                status);
    }

    private static String assetOf(Notice notice) {
        return notice.capitalisation().assetId();
    }
}
