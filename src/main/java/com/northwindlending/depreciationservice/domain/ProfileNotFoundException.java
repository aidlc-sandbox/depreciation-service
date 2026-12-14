package com.northwindlending.depreciationservice.domain;

/** No profile has the asset identifier, or the caller may not see it (SEC-014). */
public class ProfileNotFoundException extends NotFoundException {

    /** Creates the exception for the asset identifier the request named. */
    public ProfileNotFoundException(String assetId) {
        super("PROFILE_NOT_FOUND", "No depreciation profile for asset " + assetId + ".");
    }
}
