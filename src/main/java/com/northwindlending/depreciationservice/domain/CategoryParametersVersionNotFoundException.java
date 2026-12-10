package com.northwindlending.depreciationservice.domain;

import java.util.UUID;

/** No version of category parameters has the identifier, or the caller may not see it (SEC-014). */
public class CategoryParametersVersionNotFoundException extends NotFoundException {

    /** Creates the exception for the identifier the request named. */
    public CategoryParametersVersionNotFoundException(UUID versionId) {
        super("CATEGORY_PARAMETERS_VERSION_NOT_FOUND", "No version of category parameters " + versionId + ".");
    }
}
