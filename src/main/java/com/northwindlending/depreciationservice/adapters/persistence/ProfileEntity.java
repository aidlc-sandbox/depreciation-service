package com.northwindlending.depreciationservice.adapters.persistence;

import com.northwindlending.depreciationservice.domain.DepreciationMethod;
import com.northwindlending.depreciationservice.domain.DepreciationProfile;
import com.northwindlending.depreciationservice.domain.PeriodRef;
import com.northwindlending.depreciationservice.domain.ProfileState;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;

/** The table row of a depreciation profile; mapped to and from the domain object (COD-005). */
@Entity
@Table(name = "depreciation_profile")
public class ProfileEntity {

    @Id
    @Column(name = "asset_id", length = 11)
    String assetId;

    @Column(name = "legal_entity_id", nullable = false, length = 4)
    String legalEntityId;

    @Column(length = 200)
    String description;

    @Column(name = "category_code", nullable = false, length = 10)
    String categoryCode;

    @Column(name = "cost_centre", nullable = false, length = 50)
    String costCentre;

    @Column(length = 50)
    String location;

    @Column(nullable = false)
    int quantity;

    @Column(nullable = false, length = 3)
    String currency;

    @Column(name = "acquisition_cost", nullable = false, precision = 17, scale = 2)
    BigDecimal acquisitionCost;

    @Column(name = "in_service_date", nullable = false)
    LocalDate inServiceDate;

    @Column(name = "in_service_year", nullable = false)
    int inServiceYear;

    @Column(name = "in_service_period", nullable = false)
    int inServicePeriod;

    @Column(length = 4)
    String method;

    @Column(name = "useful_life")
    Integer usefulLife;

    @Column(name = "declining_balance_rate", precision = 5, scale = 2)
    BigDecimal decliningBalanceRate;

    @Column(name = "residual_value_percentage", precision = 5, scale = 2)
    BigDecimal residualValuePercentage;

    @Column(name = "residual_value", nullable = false, precision = 17, scale = 2)
    BigDecimal residualValue;

    @Column(name = "residual_value_set_individually", nullable = false)
    boolean residualValueSetIndividually;

    @Column(name = "low_value_treatment", nullable = false)
    boolean lowValueTreatment;

    @Column(name = "depreciable_base", nullable = false, precision = 17, scale = 2)
    BigDecimal depreciableBase;

    @Column(name = "planned_end_year")
    Integer plannedEndYear;

    @Column(name = "planned_end_period")
    Integer plannedEndPeriod;

    @Column(nullable = false, length = 20)
    String state;

    @Column(name = "switched_to_straight_line", nullable = false)
    boolean switchedToStraightLine;

    @Column(name = "accumulated_depreciation", nullable = false, precision = 17, scale = 2)
    BigDecimal accumulatedDepreciation;

    @Column(name = "created_at", nullable = false)
    Instant createdAt;

    /** Copies the values of a new profile into the row. */
    void copyFrom(DepreciationProfile profile) {
        DepreciationProfile.Stored values = profile.stored();
        assetId = values.assetId();
        legalEntityId = values.legalEntityId();
        description = values.description();
        categoryCode = values.categoryCode();
        costCentre = values.costCentre();
        location = values.location();
        quantity = values.quantity();
        currency = values.currency();
        acquisitionCost = values.acquisitionCost();
        inServiceDate = values.inServiceDate();
        inServiceYear = values.inServicePeriod().fiscalYear();
        inServicePeriod = values.inServicePeriod().number();
        method = values.method() == null ? null : values.method().name();
        usefulLife = values.usefulLife();
        decliningBalanceRate = values.decliningBalanceRate();
        residualValuePercentage = values.residualValuePercentage();
        residualValue = values.residualValue();
        residualValueSetIndividually = values.residualValueSetIndividually();
        lowValueTreatment = values.lowValueTreatment();
        depreciableBase = values.depreciableBase();
        plannedEndYear = values.plannedEndPeriod() == null
                ? null
                : values.plannedEndPeriod().fiscalYear();
        plannedEndPeriod = values.plannedEndPeriod() == null
                ? null
                : values.plannedEndPeriod().number();
        state = values.state().name();
        switchedToStraightLine = values.switchedToStraightLine();
        accumulatedDepreciation = values.accumulatedDepreciation();
        createdAt = values.createdAt();
    }

    /** The profile the row holds. */
    DepreciationProfile toDomain() {
        return DepreciationProfile.restore(new DepreciationProfile.Stored(
                assetId,
                legalEntityId,
                description,
                categoryCode,
                costCentre,
                location,
                quantity,
                currency,
                acquisitionCost,
                inServiceDate,
                new PeriodRef(inServiceYear, inServicePeriod),
                method == null ? null : DepreciationMethod.valueOf(method),
                usefulLife,
                decliningBalanceRate,
                residualValuePercentage,
                residualValue,
                residualValueSetIndividually,
                lowValueTreatment,
                depreciableBase,
                plannedEndYear == null ? null : new PeriodRef(plannedEndYear, plannedEndPeriod),
                ProfileState.valueOf(state),
                switchedToStraightLine,
                accumulatedDepreciation,
                createdAt));
    }
}
