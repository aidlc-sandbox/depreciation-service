package com.northwindlending.depreciationservice.adapters.persistence;

import com.northwindlending.depreciationservice.domain.AccountConfirmations;
import com.northwindlending.depreciationservice.domain.AccountMappingVersion;
import com.northwindlending.depreciationservice.domain.MappedAccounts;
import com.northwindlending.depreciationservice.domain.PeriodRef;
import com.northwindlending.depreciationservice.domain.VersionState;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

/** The table row of a version of the account mapping; mapped to and from the domain object (COD-005). */
@Entity
@Table(name = "account_mapping_version")
public class AccountMappingVersionEntity {

    @Id
    @Column(name = "version_id")
    UUID versionId;

    @Column(name = "legal_entity_id", nullable = false, length = 4)
    String legalEntityId;

    @Column(name = "category_code", nullable = false, length = 10)
    String categoryCode;

    @Column(name = "version_number", nullable = false)
    int versionNumber;

    @Column(name = "valid_from_year", nullable = false)
    int validFromYear;

    @Column(name = "valid_from_period", nullable = false)
    int validFromPeriod;

    @Column(name = "depreciation_expense_account", nullable = false, length = 30)
    String depreciationExpenseAccount;

    @Column(name = "accumulated_depreciation_account", nullable = false, length = 30)
    String accumulatedDepreciationAccount;

    @Column(name = "disposal_clearing_account", nullable = false, length = 30)
    String disposalClearingAccount;

    @Column(name = "depreciation_expense_confirmed_on")
    LocalDate depreciationExpenseConfirmedOn;

    @Column(name = "accumulated_depreciation_confirmed_on")
    LocalDate accumulatedDepreciationConfirmedOn;

    @Column(name = "disposal_clearing_confirmed_on")
    LocalDate disposalClearingConfirmedOn;

    @Column(name = "version_state", nullable = false, length = 8)
    String versionState;

    @Column(name = "proposed_by", nullable = false, length = 100)
    String proposedBy;

    @Column(name = "proposed_at", nullable = false)
    Instant proposedAt;

    @Column(nullable = false, length = 500)
    String reason;

    @Column(name = "decided_by", length = 100)
    String decidedBy;

    @Column(name = "decided_at")
    Instant decidedAt;

    @Column(name = "rejection_reason", length = 500)
    String rejectionReason;

    @Column(nullable = false)
    boolean migrated;

    void copyFrom(AccountMappingVersion version) {
        versionId = version.id();
        legalEntityId = version.legalEntityId();
        categoryCode = version.categoryCode();
        versionNumber = version.number();
        validFromYear = version.validFrom().fiscalYear();
        validFromPeriod = version.validFrom().number();
        depreciationExpenseAccount = version.accounts().depreciationExpense();
        accumulatedDepreciationAccount = version.accounts().accumulatedDepreciation();
        disposalClearingAccount = version.accounts().disposalClearing();
        AccountConfirmations confirmations = version.confirmationDates().orElse(null);
        depreciationExpenseConfirmedOn = confirmations == null ? null : confirmations.depreciationExpense();
        accumulatedDepreciationConfirmedOn = confirmations == null ? null : confirmations.accumulatedDepreciation();
        disposalClearingConfirmedOn = confirmations == null ? null : confirmations.disposalClearing();
        versionState = version.state().name();
        proposedBy = version.proposedBy();
        proposedAt = version.proposedAt();
        reason = version.reason();
        decidedBy = version.decidedBy();
        decidedAt = version.decidedAt();
        rejectionReason = version.rejectionReason();
        migrated = version.migrated();
    }

    AccountMappingVersion toDomain() {
        AccountConfirmations confirmations = depreciationExpenseConfirmedOn == null
                ? null
                : new AccountConfirmations(
                        depreciationExpenseConfirmedOn,
                        accumulatedDepreciationConfirmedOn,
                        disposalClearingConfirmedOn);
        return new AccountMappingVersion(
                versionId,
                legalEntityId,
                categoryCode,
                versionNumber,
                new PeriodRef(validFromYear, validFromPeriod),
                new MappedAccounts(depreciationExpenseAccount, accumulatedDepreciationAccount, disposalClearingAccount),
                confirmations,
                VersionState.valueOf(versionState),
                proposedBy,
                proposedAt,
                reason,
                decidedBy,
                decidedAt,
                rejectionReason,
                migrated);
    }
}
