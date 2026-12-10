package com.northwindlending.depreciationservice.application;

import com.northwindlending.depreciationservice.domain.AuditEntry;
import com.northwindlending.depreciationservice.domain.CategoryParameters;
import com.northwindlending.depreciationservice.domain.CategoryParametersVersion;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;

/** The audit records of the category parameters (DEP-BR-118): what the values of a version were before and after. */
final class VersionAudit {

    private static final String OBJECT_TYPE = "CATEGORY_PARAMETERS";

    private VersionAudit() {}

    /** The record of a change of a version; {@code before} is null when the version is new. */
    static AuditEntry entry(
            String userId,
            String function,
            CategoryParametersVersion before,
            CategoryParametersVersion after,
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

    private static Map<String, Object> snapshot(CategoryParametersVersion version) {
        CategoryParameters parameters = version.parameters();
        Map<String, Object> values = new LinkedHashMap<>();
        values.put("legalEntityId", version.legalEntityId());
        values.put("categoryCode", version.categoryCode());
        values.put("version", version.number());
        values.put("versionState", version.state().name());
        values.put("validFrom", version.validFrom().toString());
        values.put("method", parameters.method().name());
        values.put("usefulLife", parameters.usefulLife().orElse(null));
        values.put(
                "decliningBalanceRate",
                parameters.decliningBalanceRate().map(Percentages::text).orElse(null));
        values.put("residualValuePercentage", Percentages.text(parameters.residualValuePercentage()));
        values.put("lowValueEligible", parameters.lowValueEligible());
        values.put("proposedBy", version.proposedBy());
        values.put("proposedAt", version.proposedAt().toString());
        values.put("reason", version.reason());
        values.put("decidedBy", version.decidedBy().orElse(null));
        values.put("decidedAt", version.decidedAt().map(Instant::toString).orElse(null));
        values.put("rejectionReason", version.rejectionReason().orElse(null));
        values.put("migrated", version.migrated());
        return values;
    }
}
