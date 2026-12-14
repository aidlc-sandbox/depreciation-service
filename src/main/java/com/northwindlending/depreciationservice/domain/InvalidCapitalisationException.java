package com.northwindlending.depreciationservice.domain;

/** A value of a capitalisation notice breaks a rule of the Contract. The consumer sends the notice to the dead-letter topic. */
public class InvalidCapitalisationException extends InvalidValueException {

    /** Creates the exception for the property of the notice that holds the refused value and the reason. */
    public InvalidCapitalisationException(String field, String message) {
        super("INVALID_CAPITALISATION", field, message);
    }
}
