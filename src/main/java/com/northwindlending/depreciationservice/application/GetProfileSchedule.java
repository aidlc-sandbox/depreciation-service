package com.northwindlending.depreciationservice.application;

import com.northwindlending.depreciationservice.domain.DepreciationProfile;
import com.northwindlending.depreciationservice.domain.ProfileNotFoundException;
import com.northwindlending.depreciationservice.domain.ProfileRepository;
import com.northwindlending.depreciationservice.domain.Schedule;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.transaction.Transactional;

/** The query behind the Schedule view (DEP-3.2, DEP-UF-01): the schedule of one profile of a legal entity of the user. */
@ApplicationScoped
public class GetProfileSchedule {

    private final ProfileRepository profiles;

    /** Creates the query over the profiles. */
    public GetProfileSchedule(ProfileRepository profiles) {
        this.profiles = profiles;
    }

    /** The profile of the asset and its schedule. */
    public record Result(DepreciationProfile profile, Schedule schedule) {}

    /**
     * Returns the schedule of the asset's profile.
     *
     * @throws ProfileNotFoundException when there is no such profile, or it is of a legal entity the user is not
     *     authorised for, which is not told apart (DEP-BR-002, SEC-014)
     */
    @Transactional
    public Result get(Caller caller, String assetId) {
        DepreciationProfile profile = profiles.find(assetId)
                .filter(found -> caller.holds(found.legalEntityId()))
                .orElseThrow(() -> new ProfileNotFoundException(assetId));
        return new Result(profile, profile.schedule());
    }
}
