package com.northwindlending.depreciationservice.domain;

/** An account of a mapping is missing. */
public class InvalidAccountException extends InvalidValueException {

    /** Creates the exception for the property that holds the account and what is wrong with it. */
    public InvalidAccountException(String field, String message) {
        super("INVALID_ACCOUNT", field, message);
    }
}
