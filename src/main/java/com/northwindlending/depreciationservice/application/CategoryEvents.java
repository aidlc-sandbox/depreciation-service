package com.northwindlending.depreciationservice.application;

import com.northwindlending.depreciationservice.domain.AccountMappingVersion;
import com.northwindlending.depreciationservice.domain.CategoryParametersVersion;

/**
 * The facts about category parameters, published once the change is recorded (DEP-BR-111). The adapter writes each to
 * the outbox in the transaction of the change, and a relay publishes it (DEP-AD-006).
 */
public interface CategoryEvents {

    /** Records the event {@code CategoryParametersApproved} for the approved version. */
    void approved(CategoryParametersVersion version, String correlationId);

    /** Records the event {@code AccountMappingApproved} for the approved version of the account mapping. */
    void accountMappingApproved(AccountMappingVersion version, String correlationId);
}
