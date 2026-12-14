package com.northwindlending.depreciationservice.domain;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Objects;
import java.util.Optional;

/**
 * The depreciation profile of one asset (DEP-18.1.1, DEP-BR-005): how the asset is depreciated, what has been
 * depreciated so far, and its state. Immutable. This story creates it from a capitalisation notice; it copies the
 * parameters of the category valid at the in-service date and keeps them after (DEP-BR-007, DEP-BR-034).
 */
public final class DepreciationProfile {

    private static final BigDecimal HUNDRED = new BigDecimal("100");
    private static final BigDecimal NOTHING = new BigDecimal("0.00");
    private static final int LAST_PERIOD_OF_THE_LIFE = 6;

    /**
     * The values of a stored profile, with null for what the profile does not have: the adapter that keeps profiles
     * builds a profile back from them.
     */
    public record Stored(
            String assetId,
            String legalEntityId,
            String description,
            String categoryCode,
            String costCentre,
            String location,
            int quantity,
            String currency,
            BigDecimal acquisitionCost,
            LocalDate inServiceDate,
            PeriodRef inServicePeriod,
            DepreciationMethod method,
            Integer usefulLife,
            BigDecimal decliningBalanceRate,
            BigDecimal residualValuePercentage,
            BigDecimal residualValue,
            boolean residualValueSetIndividually,
            Boolean lowValueTreatment,
            BigDecimal depreciableBase,
            PeriodRef plannedEndPeriod,
            ProfileState state,
            boolean switchedToStraightLine,
            BigDecimal accumulatedDepreciation,
            Instant createdAt) {}

    private final Stored values;

    private DepreciationProfile(Stored values) {
        this.values = Objects.requireNonNull(values, "values");
    }

    /** Builds a profile back from what was stored. */
    public static DepreciationProfile restore(Stored stored) {
        return new DepreciationProfile(stored);
    }

    /**
     * Creates the profile of an asset for which no category parameters are valid at the in-service date: it is
     * {@code PENDING}, with no method, useful life or planned end period, and nothing is decided about low-value
     * treatment until the accountant resolves it (DEP-BR-008, DEP-BR-098).
     */
    public static DepreciationProfile withoutParameters(
            Capitalisation notice, PeriodRef inServicePeriod, Instant createdAt) {
        Objects.requireNonNull(notice, "notice");
        Objects.requireNonNull(inServicePeriod, "inServicePeriod");
        Objects.requireNonNull(createdAt, "createdAt");
        return new DepreciationProfile(new Stored(
                notice.assetId(),
                notice.legalEntityId(),
                notice.description(),
                notice.categoryCode(),
                notice.costCentre(),
                notice.location(),
                notice.quantity(),
                notice.currency(),
                notice.acquisitionCost(),
                notice.inServiceDate(),
                inServicePeriod,
                null,
                null,
                null,
                null,
                // With no parameters there is no residual value, low-value treatment or depreciable base until the
                // profile is resolved; the Contract leaves them absent (DEP-BR-008).
                null,
                false,
                null,
                null,
                null,
                ProfileState.PENDING,
                false,
                NOTHING,
                createdAt));
    }

    /**
     * Creates the profile of an asset from the category parameters valid at its in-service date (DEP-BR-006,
     * DEP-BR-007): derives the residual value and the depreciable base (DEP-BR-010, DEP-BR-011), decides the low-value
     * treatment once (DEP-BR-097, DEP-BR-098), sets the planned end period (DEP-BR-028) and the state (DEP-BR-014).
     *
     * @param accountMapped whether an account mapping is valid for the category at the in-service period (DEP-BR-008)
     * @param lowValueThreshold the cost up to which an eligible asset is depreciated at once (DEP-BR-097)
     */
    public static DepreciationProfile create(
            Capitalisation notice,
            CategoryParameters parameters,
            boolean accountMapped,
            PeriodRef inServicePeriod,
            BigDecimal lowValueThreshold,
            Instant createdAt) {
        Objects.requireNonNull(notice, "notice");
        Objects.requireNonNull(parameters, "parameters");
        Objects.requireNonNull(inServicePeriod, "inServicePeriod");
        Objects.requireNonNull(lowValueThreshold, "lowValueThreshold");
        Objects.requireNonNull(createdAt, "createdAt");
        boolean depreciated = parameters.method() != DepreciationMethod.NONE;
        boolean lowValue = depreciated && isLowValue(notice.acquisitionCost(), parameters, lowValueThreshold);
        BigDecimal residual = lowValue ? NOTHING : residualValue(notice.acquisitionCost(), parameters);
        BigDecimal base = notice.acquisitionCost().subtract(residual);
        PeriodRef plannedEnd = plannedEnd(parameters, inServicePeriod, lowValue);
        ProfileState state = stateOf(parameters, accountMapped, base);
        return new DepreciationProfile(new Stored(
                notice.assetId(),
                notice.legalEntityId(),
                notice.description(),
                notice.categoryCode(),
                notice.costCentre(),
                notice.location(),
                notice.quantity(),
                notice.currency(),
                notice.acquisitionCost(),
                notice.inServiceDate(),
                inServicePeriod,
                parameters.method(),
                parameters.usefulLife().orElse(null),
                parameters.decliningBalanceRate().orElse(null),
                parameters.residualValuePercentage(),
                residual,
                false,
                lowValue,
                base,
                plannedEnd,
                state,
                false,
                NOTHING,
                createdAt));
    }

    /** At most the threshold, in a category eligible for it; an asset of no cost has nothing to expense (DEP-BR-101). */
    private static boolean isLowValue(BigDecimal cost, CategoryParameters parameters, BigDecimal threshold) {
        return parameters.lowValueEligible() && cost.signum() > 0 && cost.compareTo(threshold) <= 0;
    }

    /** The cost times the percentage, rounded half-up to two decimals (DEP-BR-011). */
    private static BigDecimal residualValue(BigDecimal cost, CategoryParameters parameters) {
        return cost.multiply(parameters.residualValuePercentage()).divide(HUNDRED, 2, RoundingMode.HALF_UP);
    }

    /** Period 6 of the fiscal year that follows the first one by the useful life; the period itself if low value. */
    private static PeriodRef plannedEnd(CategoryParameters parameters, PeriodRef inServicePeriod, boolean lowValue) {
        if (lowValue) {
            return inServicePeriod;
        }
        return parameters
                .usefulLife()
                .map(life -> new PeriodRef(inServicePeriod.fiscalYear() + life, LAST_PERIOD_OF_THE_LIFE))
                .orElse(null);
    }

    private static ProfileState stateOf(CategoryParameters parameters, boolean accountMapped, BigDecimal base) {
        if (parameters.method() == DepreciationMethod.NONE) {
            return ProfileState.NOT_DEPRECIATED;
        }
        // Assumption Q9: a missing account mapping keeps the profile PENDING even when the base is zero, so that it is
        // resolved like any pending profile; FULLY_DEPRECIATED is for a mapped profile with nothing left to depreciate.
        if (!accountMapped) {
            return ProfileState.PENDING;
        }
        return base.signum() == 0 ? ProfileState.FULLY_DEPRECIATED : ProfileState.ACTIVE;
    }

    /** The values as they are stored. */
    public Stored stored() {
        return values;
    }

    /** The asset identifier, which identifies the profile (DEP-BR-005). */
    public String assetId() {
        return values.assetId();
    }

    /** The legal entity of the asset. */
    public String legalEntityId() {
        return values.legalEntityId();
    }

    /** The description of the asset, from the Asset Register; empty when the notice had none. */
    public String description() {
        return values.description() == null ? "" : values.description();
    }

    /** The asset category. */
    public String categoryCode() {
        return values.categoryCode();
    }

    /** The cost centre. */
    public String costCentre() {
        return values.costCentre();
    }

    /** The location; empty when the notice had none. */
    public String location() {
        return values.location() == null ? "" : values.location();
    }

    /** The quantity. */
    public int quantity() {
        return values.quantity();
    }

    /** The currency of every amount of the profile. */
    public String currency() {
        return values.currency();
    }

    /** The acquisition cost, with two decimals. */
    public BigDecimal acquisitionCost() {
        return values.acquisitionCost();
    }

    /** The date of entry into service. */
    public LocalDate inServiceDate() {
        return values.inServiceDate();
    }

    /** The fiscal period that contains the in-service date (DEP-BR-026). */
    public PeriodRef inServicePeriod() {
        return values.inServicePeriod();
    }

    /** The method; empty while no parameters were valid (DEP-BR-008). */
    public Optional<DepreciationMethod> method() {
        return Optional.ofNullable(values.method());
    }

    /** The useful life in years; empty for a profile with no method or method {@code NONE}. */
    public Optional<Integer> usefulLife() {
        return Optional.ofNullable(values.usefulLife());
    }

    /** The declining-balance rate in percent; empty unless the method is {@code DB}. */
    public Optional<BigDecimal> decliningBalanceRate() {
        return Optional.ofNullable(values.decliningBalanceRate());
    }

    /** The residual value percentage taken from the category parameters; empty while none were valid. */
    public Optional<BigDecimal> residualValuePercentage() {
        return Optional.ofNullable(values.residualValuePercentage());
    }

    /** The residual value, with two decimals; empty while no parameters were valid (DEP-BR-008). */
    public Optional<BigDecimal> residualValue() {
        return Optional.ofNullable(values.residualValue());
    }

    /** Whether the accountant set the residual value individually (DEP-BR-011). */
    public boolean residualValueSetIndividually() {
        return values.residualValueSetIndividually();
    }

    /** The low-value treatment, decided once at creation (DEP-BR-098); empty while no parameters were valid. */
    public Optional<Boolean> lowValueTreatment() {
        return Optional.ofNullable(values.lowValueTreatment());
    }

    /** The acquisition cost less the residual value (DEP-BR-010). */
    public Optional<BigDecimal> depreciableBase() {
        return Optional.ofNullable(values.depreciableBase());
    }

    /** The last period in which depreciation is planned; empty for a profile with no useful life. */
    public Optional<PeriodRef> plannedEndPeriod() {
        return Optional.ofNullable(values.plannedEndPeriod());
    }

    /** The state (DEP-BR-014). */
    public ProfileState state() {
        return values.state();
    }

    /**
     * Whether a declining-balance profile has switched to straight-line, as recorded when the run that calculates the
     * switching segment posts (DEP-BR-020). The projected switch is read from the schedule's {@code switchedInSegment}.
     */
    public boolean switchedToStraightLine() {
        return values.switchedToStraightLine();
    }

    /** The sum of the period amounts of posted runs (DEP-BR-012); nothing before the first run. */
    public BigDecimal accumulatedDepreciation() {
        return values.accumulatedDepreciation();
    }

    /** The net book value: the acquisition cost less the accumulated depreciation (DEP-BR-012). */
    public BigDecimal netBookValue() {
        return values.acquisitionCost().subtract(values.accumulatedDepreciation());
    }

    /** The depreciable base less the accumulated depreciation (DEP-BR-013). */
    public Optional<BigDecimal> remainingDepreciableAmount() {
        return depreciableBase().map(base -> base.subtract(values.accumulatedDepreciation()));
    }

    /**
     * The schedule of the profile (DEP-3.2): the periods from the in-service period to the planned end period. A
     * profile that is {@code PENDING} or {@code NOT_DEPRECIATED} has no periods (DEP-BR-015).
     */
    public Schedule schedule() {
        PeriodRef plannedEnd = values.plannedEndPeriod();
        boolean noPeriods = values.state() == ProfileState.PENDING || values.state() == ProfileState.NOT_DEPRECIATED;
        boolean lowValue = Boolean.TRUE.equals(values.lowValueTreatment());
        if (lowValue && !noPeriods && values.depreciableBase() != null) {
            // DEP-BR-097: the whole cost in the period of entry into service, whatever the category or the threshold
            // have become since the decision of DEP-BR-098 was recorded.
            return Schedule.lowValue(values.depreciableBase(), values.acquisitionCost(), values.inServicePeriod());
        }
        boolean otherMethod = values.method() != DepreciationMethod.SL && values.method() != DepreciationMethod.DB;
        boolean incomplete = plannedEnd == null
                || values.depreciableBase() == null
                || values.usefulLife() == null
                || (values.method() == DepreciationMethod.DB && values.decliningBalanceRate() == null);
        if (noPeriods || otherMethod || incomplete) {
            return Schedule.withoutPeriods(plannedEnd);
        }
        if (values.method() == DepreciationMethod.DB) {
            return Schedule.decliningBalance(
                    values.depreciableBase(),
                    values.acquisitionCost(),
                    values.usefulLife(),
                    values.decliningBalanceRate(),
                    values.inServicePeriod(),
                    plannedEnd);
        }
        return Schedule.straightLine(
                values.depreciableBase(),
                values.acquisitionCost(),
                values.usefulLife(),
                values.inServicePeriod(),
                plannedEnd);
    }

    /** When the profile was created, in UTC (DEP-BR-123). */
    public Instant createdAt() {
        return values.createdAt();
    }
}
