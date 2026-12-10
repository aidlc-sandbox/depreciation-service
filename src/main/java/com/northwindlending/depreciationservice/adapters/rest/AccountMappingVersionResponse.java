package com.northwindlending.depreciationservice.adapters.rest;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.northwindlending.depreciationservice.domain.AccountConfirmations;
import com.northwindlending.depreciationservice.domain.AccountMappingVersion;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/**
 * A version of the account mapping as the Contract's {@code AccountMappingVersion} has it. Users are identifiers, never
 * names (SEC-009), and times are instants in UTC, which the user's screen shows in local time (DEP-BR-123).
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record AccountMappingVersionResponse(
        UUID versionId,
        int version,
        String versionState,
        String legalEntityId,
        String categoryCode,
        String validFromPeriod,
        String depreciationExpenseAccount,
        String accumulatedDepreciationAccount,
        String disposalClearingAccount,
        List<Confirmation> confirmations,
        String reason,
        String proposedBy,
        Instant proposedAt,
        String decidedBy,
        Instant decidedAt,
        String rejectionReason,
        boolean migrated) {

    /** The date the general ledger confirmed one account (DEP-BR-059). */
    public record Confirmation(String account, LocalDate confirmedOn) {}

    static AccountMappingVersionResponse of(AccountMappingVersion version) {
        return new AccountMappingVersionResponse(
                version.id(),
                version.number(),
                version.state().name(),
                version.legalEntityId(),
                version.categoryCode(),
                version.validFrom().toString(),
                version.accounts().depreciationExpense(),
                version.accounts().accumulatedDepreciation(),
                version.accounts().disposalClearing(),
                confirmationsOf(version),
                version.reason(),
                version.proposedBy(),
                version.proposedAt(),
                version.decidedBy(),
                version.decidedAt(),
                version.rejectionReason(),
                version.migrated());
    }

    private static List<Confirmation> confirmationsOf(AccountMappingVersion version) {
        AccountConfirmations dates = version.confirmationDates().orElse(null);
        if (dates == null) {
            return List.of();
        }
        return List.of(
                new Confirmation(version.accounts().depreciationExpense(), dates.depreciationExpense()),
                new Confirmation(version.accounts().accumulatedDepreciation(), dates.accumulatedDepreciation()),
                new Confirmation(version.accounts().disposalClearing(), dates.disposalClearing()));
    }
}
