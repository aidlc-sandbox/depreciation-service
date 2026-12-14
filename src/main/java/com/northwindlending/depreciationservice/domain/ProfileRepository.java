package com.northwindlending.depreciationservice.domain;

import java.util.List;
import java.util.Optional;
import java.util.Set;

/** Where the depreciation profiles are kept; the persistence adapter implements it (COD-002, COD-005). */
public interface ProfileRepository {

    /**
     * What the Profile list is restricted to (DEP-3.2).
     *
     * @param categoryCode the category, when given
     * @param costCentre the cost centre, when given
     * @param states the states wanted; none means every state
     * @param method the method, when given
     * @param inServicePeriod the in-service period, when given
     * @param assetIdPrefix the leading part of the asset identifier, when given
     */
    record Filter(
            Optional<String> categoryCode,
            Optional<String> costCentre,
            Set<ProfileState> states,
            Optional<DepreciationMethod> method,
            Optional<PeriodRef> inServicePeriod,
            Optional<String> assetIdPrefix) {}

    /** One page of profiles and the number of profiles that match, whatever the page. */
    record ProfilePage(List<DepreciationProfile> items, long totalItems) {}

    /** Takes the lock of an asset until the end of the transaction, so that its notices follow one another. */
    void lockAsset(String assetId);

    /** The profile of the asset. */
    Optional<DepreciationProfile> find(String assetId);

    /** Stores a new profile. */
    void save(DepreciationProfile profile);

    /** The profiles of a legal entity in the order of their asset identifiers, restricted by the filter. */
    ProfilePage page(String legalEntityId, Filter filter, int page, int size);
}
