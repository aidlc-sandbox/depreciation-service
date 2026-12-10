package com.northwindlending.depreciationservice.domain;

/**
 * A business rule refuses the command in the current state of the object. The REST adapter answers 409, and the problem
 * {@code type} names the rule kind through the error code (DEP-AD-010).
 */
public abstract class ConflictException extends DomainException {

    /** Creates the exception with its stable error code and a message for the caller. */
    protected ConflictException(String code, String message) {
        super(code, message);
    }
}
