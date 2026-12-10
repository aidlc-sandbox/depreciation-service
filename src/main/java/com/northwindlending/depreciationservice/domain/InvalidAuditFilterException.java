package com.northwindlending.depreciationservice.domain;

/** A filter of the audit trail is not a time, or asks for a time range that ends before it starts. */
public class InvalidAuditFilterException extends InvalidValueException {

    /** Creates the exception for the query parameter that holds the filter and what is wrong with it. */
    public InvalidAuditFilterException(String field, String message) {
        super("INVALID_AUDIT_FILTER", field, message);
    }
}
