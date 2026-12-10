package com.northwindlending.depreciationservice.adapters.rest;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.northwindlending.depreciationservice.application.CategoryParametersView;
import com.northwindlending.depreciationservice.application.Percentages;
import com.northwindlending.depreciationservice.domain.CategoryParameters;
import com.northwindlending.depreciationservice.domain.CategoryParametersVersion;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

/**
 * A version of category parameters as the Contract's {@code CategoryParametersVersion} has it. Users are identifiers,
 * never names (SEC-009), times are instants in UTC (DEP-BR-123), and percentages are decimal strings.
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record CategoryParametersVersionResponse(
        UUID versionId,
        int version,
        String versionState,
        String legalEntityId,
        String categoryCode,
        LocalDate validFrom,
        LocalDate validTo,
        String method,
        Integer usefulLife,
        String decliningBalanceRate,
        String residualValuePercentage,
        boolean lowValueEligible,
        String reason,
        String proposedBy,
        Instant proposedAt,
        String decidedBy,
        Instant decidedAt,
        String rejectionReason,
        boolean migrated) {

    static CategoryParametersVersionResponse of(CategoryParametersView view) {
        CategoryParametersVersion version = view.version();
        CategoryParameters parameters = version.parameters();
        return new CategoryParametersVersionResponse(
                version.id(),
                version.number(),
                version.state().name(),
                version.legalEntityId(),
                version.categoryCode(),
                version.validFrom(),
                view.validTo().orElse(null),
                parameters.method().name(),
                parameters.usefulLife().orElse(null),
                parameters.decliningBalanceRate().map(Percentages::text).orElse(null),
                Percentages.text(parameters.residualValuePercentage()),
                parameters.lowValueEligible(),
                version.reason(),
                version.proposedBy(),
                version.proposedAt(),
                version.decidedBy().orElse(null),
                version.decidedAt().orElse(null),
                version.rejectionReason().orElse(null),
                version.migrated());
    }

    static CategoryParametersVersionResponse of(CategoryParametersVersion version) {
        return of(new CategoryParametersView(version, java.util.Optional.empty()));
    }
}
