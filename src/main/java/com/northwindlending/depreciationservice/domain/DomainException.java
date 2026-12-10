package com.northwindlending.depreciationservice.domain;

/**
 * A violated business rule (COD-010). Each subclass has a stable error code, which the REST adapter turns into the
 * {@code type} of the error response through {@code error-model}.
 */
public abstract class DomainException extends RuntimeException {

    private final String code;

    /** Creates the exception with its stable error code, in UPPER_SNAKE_CASE, and a message for the caller. */
    protected DomainException(String code, String message) {
        super(message);
        this.code = code;
    }

    /** The stable error code. */
    public String code() {
        return code;
    }
}
