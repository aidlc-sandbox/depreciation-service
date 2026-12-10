package com.northwindlending.depreciationservice.application;

import com.northwindlending.depreciationservice.domain.AccountConfirmations;
import com.northwindlending.depreciationservice.domain.AccountMappingVersion;
import com.northwindlending.depreciationservice.domain.AuditEntry;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;

/** The audit records of the account mapping (DEP-BR-118): what the values of a version were before and after. */
final class AccountMappingAudit {

    private static final String OBJECT_TYPE = "ACCOUNT_MAPPING";

    private AccountMappingAudit() {}

    /** The record of a change of a version; {@code before} is null when the version is new. */
    static AuditEntry entry(
            String userId,
            String function,
            AccountMappingVersion before,
            AccountMappingVersion after,
            String correlationId,
            Instant at) {
        return new AuditEntry(
                userId,
                function,
                OBJECT_TYPE,
                after.id().toString(),
                after.legalEntityId(),
                before == null ? null : snapshot(before),
                snapshot(after),
                correlationId,
                at);
    }

    private static Map<String, Object> snapshot(AccountMappingVersion version) {
        Map<String, Object> values = new LinkedHashMap<>();
        values.put("legalEntityId", version.legalEntityId());
        values.put("categoryCode", version.categoryCode());
        values.put("version", version.number());
        values.put("versionState", version.state().name());
        values.put("validFromPeriod", version.validFrom().toString());
        values.put("depreciationExpenseAccount", version.accounts().depreciationExpense());
        values.put("accumulatedDepreciationAccount", version.accounts().accumulatedDepreciation());
        values.put("disposalClearingAccount", version.accounts().disposalClearing());
        AccountConfirmations confirmations = version.confirmationDates().orElse(null);
        values.put(
                "depreciationExpenseConfirmedOn", confirmations == null ? null : confirmations.depreciationExpense());
        values.put(
                "accumulatedDepreciationConfirmedOn",
                confirmations == null ? null : confirmations.accumulatedDepreciation());
        values.put("disposalClearingConfirmedOn", confirmations == null ? null : confirmations.disposalClearing());
        values.put("proposedBy", version.proposedBy());
        values.put("proposedAt", version.proposedAt().toString());
        values.put("reason", version.reason());
        values.put("decidedBy", version.decider().orElse(null));
        values.put("decidedAt", version.decisionTime().map(Instant::toString).orElse(null));
        values.put("rejectionReason", version.rejection().orElse(null));
        values.put("migrated", version.migrated());
        return values;
    }
}
