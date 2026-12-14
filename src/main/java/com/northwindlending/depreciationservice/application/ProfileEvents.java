package com.northwindlending.depreciationservice.application;

import com.northwindlending.depreciationservice.domain.DepreciationProfile;

/**
 * The facts about depreciation profiles, published once the change is recorded (DEP-BR-111). The adapter writes each to
 * the outbox in the transaction of the change, and a relay publishes it (DEP-AD-006).
 */
public interface ProfileEvents {

    /** Records the event {@code DepreciationProfileCreated} for the profile just created (DEP-18.3). */
    void created(DepreciationProfile profile, String correlationId);
}
