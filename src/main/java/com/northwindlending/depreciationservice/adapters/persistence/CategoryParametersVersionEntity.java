package com.northwindlending.depreciationservice.adapters.persistence;

import com.northwindlending.depreciationservice.domain.CategoryParameters;
import com.northwindlending.depreciationservice.domain.CategoryParametersVersion;
import com.northwindlending.depreciationservice.domain.VersionState;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

/** The table row of a version of category parameters; mapped to and from the domain object (COD-005). */
@Entity
@Table(name = "category_parameter_version")
public class CategoryParametersVersionEntity {

    @Id
    @Column(name = "version_id")
    UUID versionId;

    @Column(name = "legal_entity_id", nullable = false, length = 4)
    String legalEntityId;

    @Column(name = "category_code", nullable = false, length = 10)
    String categoryCode;

    @Column(name = "version_number", nullable = false)
    int versionNumber;

    @Column(name = "valid_from", nullable = false)
    LocalDate validFrom;

    @Column(nullable = false, length = 4)
    String method;

    @Column(name = "useful_life")
    Integer usefulLife;

    @Column(name = "declining_balance_rate", precision = 5, scale = 2)
    BigDecimal decliningBalanceRate;

    @Column(name = "residual_value_percentage", nullable = false, precision = 5, scale = 2)
    BigDecimal residualValuePercentage;

    @Column(name = "low_value_eligible", nullable = false)
    boolean lowValueEligible;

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

    void copyFrom(CategoryParametersVersion version) {
        CategoryParameters parameters = version.parameters();
        versionId = version.id();
        legalEntityId = version.legalEntityId();
        categoryCode = version.categoryCode();
        versionNumber = version.number();
        validFrom = version.validFrom();
        method = parameters.method().name();
        usefulLife = parameters.usefulLife().orElse(null);
        decliningBalanceRate = parameters.decliningBalanceRate().orElse(null);
        residualValuePercentage = parameters.residualValuePercentage();
        lowValueEligible = parameters.lowValueEligible();
        versionState = version.state().name();
        proposedBy = version.proposedBy();
        proposedAt = version.proposedAt();
        reason = version.reason();
        decidedBy = version.decidedBy().orElse(null);
        decidedAt = version.decidedAt().orElse(null);
        rejectionReason = version.rejectionReason().orElse(null);
        migrated = version.migrated();
    }

    CategoryParametersVersion toDomain() {
        CategoryParameters parameters = CategoryParameters.of(
                method,
                usefulLife == null ? null : BigDecimal.valueOf(usefulLife),
                decliningBalanceRate,
                residualValuePercentage,
                lowValueEligible);
        return CategoryParametersVersion.restore(
                versionId,
                legalEntityId,
                categoryCode,
                versionNumber,
                validFrom,
                parameters,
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
