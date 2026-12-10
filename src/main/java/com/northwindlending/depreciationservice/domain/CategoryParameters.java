package com.northwindlending.depreciationservice.domain;

import java.math.BigDecimal;
import java.util.Objects;
import java.util.Optional;

/**
 * The values of one version of category parameters: method, useful life, declining-balance rate, residual value
 * percentage and the indicator of eligibility for low-value treatment (DEP-BR-031). Immutable, and valid by DEP-BR-032
 * once built; the existence of the category is checked by the use case, since the Asset Register owns the list.
 */
public final class CategoryParameters {

    private static final int MINIMUM_LIFE = 1;
    private static final int MAXIMUM_LIFE = 50;
    private static final BigDecimal HUNDRED = new BigDecimal("100");
    private static final BigDecimal MAXIMUM_RESIDUAL = new BigDecimal("50");
    private static final int PERCENTAGE_DECIMALS = 2;

    private final DepreciationMethod method;
    private final Integer usefulLife;
    private final BigDecimal decliningBalanceRate;
    private final BigDecimal residualValuePercentage;
    private final boolean lowValueEligible;

    private CategoryParameters(
            DepreciationMethod method,
            Integer usefulLife,
            BigDecimal decliningBalanceRate,
            BigDecimal residualValuePercentage,
            boolean lowValueEligible) {
        this.method = method;
        this.usefulLife = usefulLife;
        this.decliningBalanceRate = decliningBalanceRate;
        this.residualValuePercentage = residualValuePercentage;
        this.lowValueEligible = lowValueEligible;
    }

    /**
     * Validates the values by DEP-BR-032 and builds the parameters.
     *
     * @param method the method name: {@code SL}, {@code DB} or {@code NONE}
     * @param usefulLife the useful life in years, empty (null) for {@code NONE}
     * @param decliningBalanceRate the rate in percent, required for {@code DB} and empty (null) otherwise
     * @param residualValuePercentage the residual value in percent, 0 to 50
     * @throws InvalidCategoryParametersException naming the field that breaks the rule
     */
    public static CategoryParameters of(
            String method,
            BigDecimal usefulLife,
            BigDecimal decliningBalanceRate,
            BigDecimal residualValuePercentage,
            boolean lowValueEligible) {
        DepreciationMethod parsed = parseMethod(method);
        // Assumption Q4: DEP-BR-032 bounds the useful life only for SL and DB, so a life sent with NONE is not refused
        // but not kept either: a category that is not depreciated holds no useful life (DEP-7.2, DEP-E01-S02 AC12).
        Integer life = parsed == DepreciationMethod.NONE ? null : checkedLife(usefulLife);
        BigDecimal rate = checkedRate(parsed, decliningBalanceRate);
        BigDecimal residual = checkedResidual(residualValuePercentage);
        return new CategoryParameters(parsed, life, rate, residual, lowValueEligible);
    }

    /**
     * Like {@link #of} for percentages written as text, such as {@code 40} or {@code 5.25}, empty (null) for no rate.
     *
     * @throws InvalidCategoryParametersException when a percentage is not a decimal number
     */
    public static CategoryParameters ofText(
            String method,
            BigDecimal usefulLife,
            String decliningBalanceRate,
            String residualValuePercentage,
            boolean lowValueEligible) {
        return of(
                method,
                usefulLife,
                decimal("decliningBalanceRate", decliningBalanceRate),
                decimal("residualValuePercentage", residualValuePercentage),
                lowValueEligible);
    }

    private static BigDecimal decimal(String field, String text) {
        if (text == null) {
            return null;
        }
        try {
            return new BigDecimal(text);
        } catch (NumberFormatException e) {
            throw new InvalidCategoryParametersException(field, "The value must be a decimal number.");
        }
    }

    private static DepreciationMethod parseMethod(String method) {
        for (DepreciationMethod candidate : DepreciationMethod.values()) {
            if (candidate.name().equals(method)) {
                return candidate;
            }
        }
        throw new InvalidCategoryParametersException("method", "The method must be SL, DB or NONE.");
    }

    private static Integer checkedLife(BigDecimal usefulLife) {
        String message = "The useful life must be a whole number of years from 1 to 50.";
        if (usefulLife == null || usefulLife.stripTrailingZeros().scale() > 0) {
            throw new InvalidCategoryParametersException("usefulLife", message);
        }
        if (usefulLife.compareTo(BigDecimal.valueOf(MINIMUM_LIFE)) < 0
                || usefulLife.compareTo(BigDecimal.valueOf(MAXIMUM_LIFE)) > 0) {
            throw new InvalidCategoryParametersException("usefulLife", message);
        }
        return usefulLife.intValueExact();
    }

    private static BigDecimal checkedRate(DepreciationMethod method, BigDecimal rate) {
        if (method != DepreciationMethod.DB) {
            if (rate != null) {
                throw new InvalidCategoryParametersException(
                        "decliningBalanceRate", "The declining-balance rate must be empty unless the method is DB.");
            }
            return null;
        }
        if (rate == null || rate.signum() <= 0 || rate.compareTo(HUNDRED) > 0 || hasMoreThanTwoDecimals(rate)) {
            throw new InvalidCategoryParametersException(
                    "decliningBalanceRate",
                    "The declining-balance rate must be greater than 0 and at most 100, with up to two decimals.");
        }
        return rate;
    }

    private static BigDecimal checkedResidual(BigDecimal residual) {
        if (residual == null
                || residual.signum() < 0
                || residual.compareTo(MAXIMUM_RESIDUAL) > 0
                || hasMoreThanTwoDecimals(residual)) {
            throw new InvalidCategoryParametersException(
                    "residualValuePercentage",
                    "The residual value percentage must be from 0 to 50, with up to two decimals.");
        }
        return residual;
    }

    private static boolean hasMoreThanTwoDecimals(BigDecimal value) {
        return value.stripTrailingZeros().scale() > PERCENTAGE_DECIMALS;
    }

    /** The method. */
    public DepreciationMethod method() {
        return method;
    }

    /** The useful life in years; empty for {@code NONE}. */
    public Optional<Integer> usefulLife() {
        return Optional.ofNullable(usefulLife);
    }

    /** The declining-balance rate in percent; empty unless the method is {@code DB}. */
    public Optional<BigDecimal> decliningBalanceRate() {
        return Optional.ofNullable(decliningBalanceRate);
    }

    /** The residual value in percent of the cost, from 0 to 50. */
    public BigDecimal residualValuePercentage() {
        return residualValuePercentage;
    }

    /** Whether the category is eligible for low-value treatment (DEP-BR-097). */
    public boolean lowValueEligible() {
        return lowValueEligible;
    }

    /** Whether both hold the same values; percentages are compared by value, not by scale (COD-006). */
    public boolean sameValuesAs(CategoryParameters other) {
        Objects.requireNonNull(other, "other");
        return method == other.method
                && Objects.equals(usefulLife, other.usefulLife)
                && sameNumber(decliningBalanceRate, other.decliningBalanceRate)
                && residualValuePercentage.compareTo(other.residualValuePercentage) == 0
                && lowValueEligible == other.lowValueEligible;
    }

    private static boolean sameNumber(BigDecimal first, BigDecimal second) {
        if (first == null || second == null) {
            return first == second;
        }
        return first.compareTo(second) == 0;
    }
}
