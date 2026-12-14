package com.northwindlending.depreciationservice.domain;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Objects;

/**
 * The data of the notice "Asset capitalised" of the Asset Register that Depreciation needs (DEP-19.1, DEP-BR-006). The
 * cost has exactly two decimals, as every amount (DEP-18.1.1).
 *
 * @param assetId the asset identifier, {@code FA-} and eight digits
 * @param legalEntityId the legal entity of the asset
 * @param description the description of the asset, from the register; may be empty
 * @param categoryCode the asset category
 * @param acquisitionCost the cost, not negative
 * @param currency the ISO 4217 code of the cost
 * @param inServiceDate the date the asset entered into service
 * @param costCentre the cost centre
 * @param location the location code; may be empty
 * @param quantity the number of units
 */
public record Capitalisation(
        String assetId,
        String legalEntityId,
        String description,
        String categoryCode,
        BigDecimal acquisitionCost,
        String currency,
        LocalDate inServiceDate,
        String costCentre,
        String location,
        int quantity) {

    /** Checks the mandatory members and puts the cost at two decimals. */
    public Capitalisation {
        Objects.requireNonNull(assetId, "assetId");
        Objects.requireNonNull(legalEntityId, "legalEntityId");
        Objects.requireNonNull(categoryCode, "categoryCode");
        Objects.requireNonNull(acquisitionCost, "acquisitionCost");
        Objects.requireNonNull(currency, "currency");
        Objects.requireNonNull(inServiceDate, "inServiceDate");
        Objects.requireNonNull(costCentre, "costCentre");
        if (!assetId.matches("^FA-[0-9]{8}$")) {
            throw new InvalidCapitalisationException("assetId", "An asset identifier is FA- and eight digits.");
        }
        if (!legalEntityId.matches("^LE[0-9]{2}$")) {
            throw new InvalidCapitalisationException("legalEntityId", "A legal entity is LE and two digits.");
        }
        acquisitionCost = twoDecimals(acquisitionCost);
        if (acquisitionCost.signum() < 0) {
            throw new InvalidCapitalisationException("acquisitionCost", "The cost must not be negative.");
        }
        if (quantity < 0) {
            throw new InvalidCapitalisationException("quantity", "The quantity must not be negative.");
        }
    }

    private static BigDecimal twoDecimals(BigDecimal amount) {
        try {
            return amount.setScale(2, java.math.RoundingMode.UNNECESSARY);
        } catch (ArithmeticException e) {
            throw new InvalidCapitalisationException("acquisitionCost", "The cost has two decimals at most.");
        }
    }
}
