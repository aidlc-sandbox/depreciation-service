package com.northwindlending.depreciationservice.application;

import com.northwindlending.depreciationservice.domain.DepreciationProfile;
import com.northwindlending.depreciationservice.domain.ProfileNotFoundException;
import com.northwindlending.depreciationservice.domain.ProfileRepository;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.transaction.Transactional;

/** The query behind the Profile detail screen (DEP-3.2, DEP-UF-01): one profile of a legal entity of the user. */
@ApplicationScoped
public class GetProfile {

    private final ProfileRepository profiles;

    /** Creates the query over the profiles. */
    public GetProfile(ProfileRepository profiles) {
        this.profiles = profiles;
    }

    /**
     * Returns the profile of the asset.
     *
     * @throws ProfileNotFoundException when there is none, or it is of a legal entity the user is not authorised for,
     *     which is not told apart (SEC-014)
     */
    @Transactional
    public DepreciationProfile get(Caller caller, String assetId) {
        return profiles.find(assetId)
                .filter(profile -> caller.holds(profile.legalEntityId()))
                .orElseThrow(() -> new ProfileNotFoundException(assetId));
    }
}
