package com.northwindlending.depreciationservice.domain;

/** A value that breaks a rule. It names the field, and the REST adapter answers 400 with it as a failing field. */
public abstract class InvalidValueException extends DomainException {

    private final String field;

    /** Creates the exception with its stable error code, the failing field and the reason. */
    protected InvalidValueException(String code, String field, String message) {
        super(code, message);
        this.field = field;
    }

    /** The JSON property that holds the refused value. */
    public String field() {
        return field;
    }
}
