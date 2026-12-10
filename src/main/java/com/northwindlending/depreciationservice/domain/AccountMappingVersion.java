package com.northwindlending.depreciationservice.domain;

import java.time.Instant;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

/**
 * One version of the account mapping of a legal entity and depreciated category (DEP-18.1.3, DEP-BR-058). A version is
 * proposed by one user and becomes valid only when another user approves it; it is never overwritten, so each step
 * returns a new object.
 *
 * @param id the identifier of the version
 * @param legalEntityId the legal entity code
 * @param categoryCode the asset category code
 * @param number the version number among the versions of the legal entity and category, from 1
 * @param validFrom the first fiscal period the version is valid, once approved
 * @param accounts the three accounts
 * @param confirmations the date each account was confirmed by the general ledger; none for a migrated version
 * @param state the state
 * @param proposedBy the identifier of the user who proposed it, or {@link #MIGRATION}
 * @param proposedAt when it was proposed, in UTC
 * @param reason the reason given with the proposal
 * @param decidedBy the identifier of the user who approved or rejected it, or null
 * @param decidedAt when it was approved or rejected, in UTC, or null
 * @param rejectionReason the reason of the rejection, or null
 * @param migrated whether it was taken over at cut-over
 */
public record AccountMappingVersion(
        UUID id,
        String legalEntityId,
        String categoryCode,
        int number,
        PeriodRef validFrom,
        MappedAccounts accounts,
        AccountConfirmations confirmations,
        VersionState state,
        String proposedBy,
        Instant proposedAt,
        String reason,
        String decidedBy,
        Instant decidedAt,
        String rejectionReason,
        boolean migrated) {

    /** Who migrated versions are recorded as proposer and approver (DEP-AD-012). */
    public static final String MIGRATION = "migration";

    /** Checks the members that every version has. */
    public AccountMappingVersion {
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(legalEntityId, "legalEntityId");
        Objects.requireNonNull(categoryCode, "categoryCode");
        Objects.requireNonNull(validFrom, "validFrom");
        Objects.requireNonNull(accounts, "accounts");
        Objects.requireNonNull(state, "state");
        Objects.requireNonNull(proposedBy, "proposedBy");
        Objects.requireNonNull(proposedAt, "proposedAt");
        Objects.requireNonNull(reason, "reason");
    }

    /** A new version in state {@code PROPOSED}, with the accounts the general ledger confirmed. */
    @SuppressWarnings("java:S107")
    public static AccountMappingVersion propose(
            UUID id,
            String legalEntityId,
            String categoryCode,
            int number,
            PeriodRef validFrom,
            MappedAccounts accounts,
            AccountConfirmations confirmations,
            String reason,
            String proposedBy,
            Instant proposedAt) {
        Objects.requireNonNull(confirmations, "confirmations");
        return new AccountMappingVersion(
                id,
                legalEntityId,
                categoryCode,
                number,
                validFrom,
                accounts,
                confirmations,
                VersionState.PROPOSED,
                proposedBy,
                proposedAt,
                reason,
                null,
                null,
                null,
                false);
    }

    /**
     * A version taken over at cut-over: approved at once, with the migration as proposer and approver, without the
     * confirmation of its accounts and exempt from the valid-from rule of DEP-BR-033 (DEP-AD-012).
     */
    @SuppressWarnings("java:S107")
    public static AccountMappingVersion migrate(
            UUID id,
            String legalEntityId,
            String categoryCode,
            int number,
            PeriodRef validFrom,
            MappedAccounts accounts,
            String reason,
            Instant at) {
        return new AccountMappingVersion(
                id,
                legalEntityId,
                categoryCode,
                number,
                validFrom,
                accounts,
                null,
                VersionState.APPROVED,
                MIGRATION,
                at,
                reason,
                MIGRATION,
                at,
                null,
                true);
    }

    /**
     * The version approved by {@code user} at {@code at}.
     *
     * @throws VersionNotProposedException when it was decided before
     * @throws FourEyesException when {@code user} proposed it (DEP-BR-003)
     */
    public AccountMappingVersion approve(String user, Instant at) {
        checkDecidableBy(user);
        return decided(VersionState.APPROVED, user, at, null);
    }

    /**
     * The version rejected by {@code user} at {@code at} for {@code why}.
     *
     * @throws VersionNotProposedException when it was decided before
     * @throws FourEyesException when {@code user} proposed it (DEP-BR-003)
     * @throws RejectionReasonRequiredException when the reason is empty
     */
    public AccountMappingVersion reject(String user, String why, Instant at) {
        checkDecidableBy(user);
        if (why == null || why.isBlank()) {
            throw new RejectionReasonRequiredException();
        }
        return decided(VersionState.REJECTED, user, at, why);
    }

    /** The date each account was confirmed by the general ledger; none for a migrated version. */
    public Optional<AccountConfirmations> confirmationDates() {
        return Optional.ofNullable(confirmations);
    }

    /** The identifier of the user who approved or rejected it. */
    public Optional<String> decider() {
        return Optional.ofNullable(decidedBy);
    }

    /** When it was approved or rejected, in UTC. */
    public Optional<Instant> decisionTime() {
        return Optional.ofNullable(decidedAt);
    }

    /** The reason of the rejection. */
    public Optional<String> rejection() {
        return Optional.ofNullable(rejectionReason);
    }

    private AccountMappingVersion decided(VersionState newState, String user, Instant at, String why) {
        return new AccountMappingVersion(
                id,
                legalEntityId,
                categoryCode,
                number,
                validFrom,
                accounts,
                confirmations,
                newState,
                proposedBy,
                proposedAt,
                reason,
                user,
                Objects.requireNonNull(at, "at"),
                why,
                migrated);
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
}
