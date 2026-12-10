package com.northwindlending.depreciationservice.domain;

import java.util.UUID;

/** No version of the account mapping has the identifier, or the caller may not see it (SEC-014). */
public class AccountMappingVersionNotFoundException extends NotFoundException {

    /** Creates the exception for the identifier the request named. */
    public AccountMappingVersionNotFoundException(UUID versionId) {
        super("ACCOUNT_MAPPING_VERSION_NOT_FOUND", "No version of the account mapping " + versionId + ".");
    }
}
