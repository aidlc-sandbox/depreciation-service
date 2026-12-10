package com.northwindlending.depreciationservice.adapters.rest;

import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * The body of {@code proposeCategoryParameters}, as the Contract's {@code CategoryParametersProposal} has it. The
 * boundary checks the types and formats (SEC-007); the limits of DEP-BR-032 are decided by the domain.
 */
public record CategoryParametersProposalRequest(
        @NotNull @Pattern(regexp = "^LE[0-9]{2}$") String legalEntityId,
        @NotNull @Size(min = 1, max = 10) String categoryCode,
        @NotNull LocalDate validFrom,
        @NotNull @Pattern(regexp = "^(SL|DB|NONE)$") String method,
        @Digits(integer = 3, fraction = 0) BigDecimal usefulLife,
        @Pattern(regexp = PERCENTAGE) String decliningBalanceRate,
        @NotNull @Pattern(regexp = PERCENTAGE) String residualValuePercentage,
        @NotNull Boolean lowValueEligible,
        @NotBlank @Size(max = 500) String reason) {

    /** A percentage with up to two decimals, as the Contract writes it. */
    static final String PERCENTAGE = "^[0-9]{1,3}(\\.[0-9]{1,2})?$";
}
