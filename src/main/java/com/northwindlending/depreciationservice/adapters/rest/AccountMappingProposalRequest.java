package com.northwindlending.depreciationservice.adapters.rest;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * The body of {@code proposeAccountMapping}, as the Contract's {@code AccountMappingProposal} has it. The boundary
 * checks the types and formats (SEC-007); the rules of DEP-BR-058 and DEP-BR-059 are decided by the domain.
 */
public record AccountMappingProposalRequest(
        @NotNull @Pattern(regexp = "^LE[0-9]{2}$") String legalEntityId,
        @NotNull @Size(min = 1, max = 10) String categoryCode,
        @NotNull @Pattern(regexp = PERIOD) String validFromPeriod,
        @NotBlank @Size(max = 30) String depreciationExpenseAccount,
        @NotBlank @Size(max = 30) String accumulatedDepreciationAccount,
        @NotBlank @Size(max = 30) String disposalClearingAccount,
        @NotBlank @Size(max = 500) String reason) {

    /** A fiscal period written {@code YYYY-Pnn}, as the Contract writes it. */
    static final String PERIOD = "^[0-9]{4}-P(0[1-9]|1[0-3])$";
}
