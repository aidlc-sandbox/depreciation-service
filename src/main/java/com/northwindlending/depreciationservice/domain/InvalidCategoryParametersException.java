package com.northwindlending.depreciationservice.domain;

/** A value of a version of category parameters breaks DEP-BR-032. The REST adapter answers 400 with the field. */
public class InvalidCategoryParametersException extends InvalidValueException {

    /** Creates the exception for the JSON property that holds the refused value and the reason. */
    public InvalidCategoryParametersException(String field, String message) {
        super("INVALID_CATEGORY_PARAMETERS", field, message);
    }
}
