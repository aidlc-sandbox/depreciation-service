package com.northwindlending.depreciationservice.adapters.rest;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.northwindlending.depreciationservice.domain.DepreciationProfile;
import java.time.LocalDate;

/**
 * A profile as the Contract's {@code Profile} schema has it (DEP-18.1.1): the row of the list and the data of the
 * detail. Amounts are decimal strings with two decimals, periods are written {@code YYYY-Pnn} (DEP-AD-010). What the
 * profile does not have, such as the method of a pending profile or the unposted depreciation before any run, is left
 * out.
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record ProfileResponse(
        String assetId,
        String legalEntityId,
        String description,
        String categoryCode,
        String costCentre,
        String method,
        Integer usefulLife,
        String inServicePeriod,
        String plannedEndPeriod,
        String currency,
        String acquisitionCost,
        String accumulatedDepreciation,
        String netBookValue,
        String state,
        String asAtPeriod,
        String location,
        int quantity,
        LocalDate inServiceDate,
        String decliningBalanceRate,
        boolean switchedToStraightLine,
        String residualValue,
        boolean residualValueSetIndividually,
        String residualValuePercentage,
        Boolean lowValueTreatment,
        String depreciableBase,
        String remainingDepreciableAmount,
        boolean firstDepreciationPosted,
        boolean migrated) {

    /** The profile as the detail shows it; {@code asAtPeriod} is echoed when the caller named one. */
    static ProfileResponse of(DepreciationProfile profile, String asAtPeriod) {
        return new ProfileResponse(
                profile.assetId(),
                profile.legalEntityId(),
                blankToNull(profile.description()),
                profile.categoryCode(),
                profile.costCentre(),
                profile.method().map(Enum::name).orElse(null),
                profile.usefulLife().orElse(null),
                profile.inServicePeriod().toString(),
                profile.plannedEndPeriod().map(Object::toString).orElse(null),
                profile.currency(),
                DecimalText.amount(profile.acquisitionCost()),
                DecimalText.amount(profile.accumulatedDepreciation()),
                DecimalText.amount(profile.netBookValue()),
                profile.state().name(),
                asAtPeriod,
                blankToNull(profile.location()),
                profile.quantity(),
                profile.inServiceDate(),
                profile.decliningBalanceRate().map(DecimalText::percentage).orElse(null),
                profile.switchedToStraightLine(),
                profile.residualValue().map(DecimalText::amount).orElse(null),
                profile.residualValueSetIndividually(),
                profile.residualValuePercentage().map(DecimalText::percentage).orElse(null),
                profile.lowValueTreatment().orElse(null),
                profile.depreciableBase().map(DecimalText::amount).orElse(null),
                profile.remainingDepreciableAmount().map(DecimalText::amount).orElse(null),
                false,
                false);
    }

    private static String blankToNull(String text) {
        return text == null || text.isBlank() ? null : text;
    }
}
