package com.northwindlending.depreciationservice.domain;

/** A fiscal period is not written {@code YYYY-Pnn}, or its number is not from 1 to 13. */
public class InvalidPeriodException extends InvalidValueException {

    /** Creates the exception for the property that holds the period and what is wrong with it. */
    public InvalidPeriodException(String field, String message) {
        super("INVALID_PERIOD", field, message);
    }
}
