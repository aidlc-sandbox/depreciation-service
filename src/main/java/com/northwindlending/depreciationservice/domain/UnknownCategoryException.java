package com.northwindlending.depreciationservice.domain;

/** The category is not in the list of categories of the Asset Register (DEP-BR-032). */
public class UnknownCategoryException extends ConflictException {

    /** Creates the exception for the category code the request named. */
    public UnknownCategoryException(String categoryCode) {
        super("UNKNOWN_CATEGORY", "The Asset Register has no category " + categoryCode + ".");
    }
}
