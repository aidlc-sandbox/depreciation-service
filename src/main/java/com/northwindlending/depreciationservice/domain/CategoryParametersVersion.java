package com.northwindlending.depreciationservice.domain;

import java.time.Instant;
import java.time.LocalDate;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

/**
 * One version of the category parameters of a legal entity and category (DEP-18.1.2, DEP-BR-033). A version is proposed
 * by one user and becomes valid only when another user approves it; it is never overwritten, so each step returns a new
 * object. The end of its validity depends on the next approved version and is derived when it is read.
 */
public final class CategoryParametersVersion {

    /** Who migrated versions are recorded as proposer and approver (DEP-AD-012). */
    public static final String MIGRATION = "migration";

    private final UUID id;
    private final String legalEntityId;
    private final String categoryCode;
    private final int number;
    private final LocalDate validFrom;
    private final CategoryParameters parameters;
    private final VersionState state;
    private final String proposedBy;
    private final Instant proposedAt;
    private final String reason;
    private final String decidedBy;
    private final Instant decidedAt;
    private final String rejectionReason;
    private final boolean migrated;

    private CategoryParametersVersion(Builder b) {
        this.id = Objects.requireNonNull(b.id, "id");
        this.legalEntityId = Objects.requireNonNull(b.legalEntityId, "legalEntityId");
        this.categoryCode = Objects.requireNonNull(b.categoryCode, "categoryCode");
        this.number = b.number;
        this.validFrom = Objects.requireNonNull(b.validFrom, "validFrom");
        this.parameters = Objects.requireNonNull(b.parameters, "parameters");
        this.state = Objects.requireNonNull(b.state, "state");
        this.proposedBy = Objects.requireNonNull(b.proposedBy, "proposedBy");
        this.proposedAt = Objects.requireNonNull(b.proposedAt, "proposedAt");
        this.reason = Objects.requireNonNull(b.reason, "reason");
        this.decidedBy = b.decidedBy;
        this.decidedAt = b.decidedAt;
        this.rejectionReason = b.rejectionReason;
        this.migrated = b.migrated;
    }

    /** A new version in state {@code PROPOSED}, with the next version number of its legal entity and category. */
    public static CategoryParametersVersion propose(
            UUID id,
            String legalEntityId,
            String categoryCode,
            int number,
            LocalDate validFrom,
            CategoryParameters parameters,
            String reason,
            String proposedBy,
            Instant proposedAt) {
        Builder b = new Builder();
        b.id = id;
        b.legalEntityId = legalEntityId;
        b.categoryCode = categoryCode;
        b.number = number;
        b.validFrom = validFrom;
        b.parameters = parameters;
        b.state = VersionState.PROPOSED;
        b.proposedBy = proposedBy;
        b.proposedAt = proposedAt;
        b.reason = reason;
        return new CategoryParametersVersion(b);
    }

    /**
     * A version taken over at cut-over: approved at once, with the migration as proposer and approver, exempt from the
     * valid-from rule of DEP-BR-033 (DEP-AD-012).
     */
    public static CategoryParametersVersion migrate(
            UUID id,
            String legalEntityId,
            String categoryCode,
            int number,
            LocalDate validFrom,
            CategoryParameters parameters,
            String reason,
            Instant at) {
        Builder b = new Builder();
        b.id = id;
        b.legalEntityId = legalEntityId;
        b.categoryCode = categoryCode;
        b.number = number;
        b.validFrom = validFrom;
        b.parameters = parameters;
        b.state = VersionState.APPROVED;
        b.proposedBy = MIGRATION;
        b.proposedAt = at;
        b.reason = reason;
        b.decidedBy = MIGRATION;
        b.decidedAt = at;
        b.migrated = true;
        return new CategoryParametersVersion(b);
    }

    /** A version as the repository stored it. */
    @SuppressWarnings("java:S107")
    public static CategoryParametersVersion restore(
            UUID id,
            String legalEntityId,
            String categoryCode,
            int number,
            LocalDate validFrom,
            CategoryParameters parameters,
            VersionState state,
            String proposedBy,
            Instant proposedAt,
            String reason,
            String decidedBy,
            Instant decidedAt,
            String rejectionReason,
            boolean migrated) {
        Builder b = new Builder();
        b.id = id;
        b.legalEntityId = legalEntityId;
        b.categoryCode = categoryCode;
        b.number = number;
        b.validFrom = validFrom;
        b.parameters = parameters;
        b.state = state;
        b.proposedBy = proposedBy;
        b.proposedAt = proposedAt;
        b.reason = reason;
        b.decidedBy = decidedBy;
        b.decidedAt = decidedAt;
        b.rejectionReason = rejectionReason;
        b.migrated = migrated;
        return new CategoryParametersVersion(b);
    }

    /**
     * The version approved by {@code user} at {@code at}.
     *
     * @throws VersionNotProposedException when it was decided before
     * @throws FourEyesException when {@code user} proposed it (DEP-BR-003)
     */
    public CategoryParametersVersion approve(String user, Instant at) {
        checkDecidableBy(user);
        Builder b = copy();
        b.state = VersionState.APPROVED;
        b.decidedBy = user;
        b.decidedAt = Objects.requireNonNull(at, "at");
        return new CategoryParametersVersion(b);
    }

    /**
     * The version rejected by {@code user} at {@code at} for {@code rejectionReason}.
     *
     * @throws VersionNotProposedException when it was decided before
     * @throws FourEyesException when {@code user} proposed it (DEP-BR-003)
     * @throws RejectionReasonRequiredException when the reason is empty
     */
    public CategoryParametersVersion reject(String user, String rejectionReason, Instant at) {
        checkDecidableBy(user);
        if (rejectionReason == null || rejectionReason.isBlank()) {
            throw new RejectionReasonRequiredException();
        }
        Builder b = copy();
        b.state = VersionState.REJECTED;
        b.decidedBy = user;
        b.decidedAt = Objects.requireNonNull(at, "at");
        b.rejectionReason = rejectionReason;
        return new CategoryParametersVersion(b);
    }

    /**
     * The last day of the validity of an approved version: the day before the valid-from date of the next approved
     * version (DEP-BR-033). Empty for a version that is not approved, and for the latest approved one.
     *
     * @param approvedValidFromDates the valid-from dates of every approved version of the legal entity and category
     */
    public Optional<LocalDate> validTo(List<LocalDate> approvedValidFromDates) {
        if (state != VersionState.APPROVED) {
            return Optional.empty();
        }
        return approvedValidFromDates.stream()
                .filter(date -> date.isAfter(validFrom))
                .min(Comparator.naturalOrder())
                .map(next -> next.minusDays(1));
    }

    private void checkDecidableBy(String user) {
        Objects.requireNonNull(user, "user");
        if (state != VersionState.PROPOSED) {
            throw new VersionNotProposedException(state);
        }
        if (user.equals(proposedBy)) {
            throw new FourEyesException();
        }
    }

    private Builder copy() {
        Builder b = new Builder();
        b.id = id;
        b.legalEntityId = legalEntityId;
        b.categoryCode = categoryCode;
        b.number = number;
        b.validFrom = validFrom;
        b.parameters = parameters;
        b.state = state;
        b.proposedBy = proposedBy;
        b.proposedAt = proposedAt;
        b.reason = reason;
        b.decidedBy = decidedBy;
        b.decidedAt = decidedAt;
        b.rejectionReason = rejectionReason;
        b.migrated = migrated;
        return b;
    }

    /** The identifier of the version. */
    public UUID id() {
        return id;
    }

    /** The legal entity code. */
    public String legalEntityId() {
        return legalEntityId;
    }

    /** The asset category code. */
    public String categoryCode() {
        return categoryCode;
    }

    /** The version number among the versions of the legal entity and category, from 1. */
    public int number() {
        return number;
    }

    /** The first day the version is valid, once approved. */
    public LocalDate validFrom() {
        return validFrom;
    }

    /** The values of the version. */
    public CategoryParameters parameters() {
        return parameters;
    }

    /** The state. */
    public VersionState state() {
        return state;
    }

    /** The identifier of the user who proposed it, or {@link #MIGRATION}. */
    public String proposedBy() {
        return proposedBy;
    }

    /** When it was proposed, in UTC. */
    public Instant proposedAt() {
        return proposedAt;
    }

    /** The reason given with the proposal. */
    public String reason() {
        return reason;
    }

    /** The identifier of the user who approved or rejected it. */
    public Optional<String> decidedBy() {
        return Optional.ofNullable(decidedBy);
    }

    /** When it was approved or rejected, in UTC. */
    public Optional<Instant> decidedAt() {
        return Optional.ofNullable(decidedAt);
    }

    /** The reason of the rejection. */
    public Optional<String> rejectionReason() {
        return Optional.ofNullable(rejectionReason);
    }

    /** Whether it was taken over at cut-over. */
    public boolean migrated() {
        return migrated;
    }

    private static final class Builder {
        private UUID id;
        private String legalEntityId;
        private String categoryCode;
        private int number;
        private LocalDate validFrom;
        private CategoryParameters parameters;
        private VersionState state;
        private String proposedBy;
        private Instant proposedAt;
        private String reason;
        private String decidedBy;
        private Instant decidedAt;
        private String rejectionReason;
        private boolean migrated;
    }
}
