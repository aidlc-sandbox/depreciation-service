package com.northwindlending.depreciationservice.domain;

/** The category has no mapping to propose: it is not depreciated (DEP-BR-035, DEP-BR-058). */
public class CategoryNotDepreciatedException extends ConflictException {

    /** Creates the exception for the category and the reason it is not depreciated. */
    public CategoryNotDepreciatedException(String categoryCode, String why) {
        super("CATEGORY_NOT_DEPRECIATED", "The category " + categoryCode + " is not depreciated: " + why);
    }
}
