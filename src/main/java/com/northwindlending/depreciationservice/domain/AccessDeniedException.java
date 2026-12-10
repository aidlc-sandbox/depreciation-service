package com.northwindlending.depreciationservice.domain;

/** The caller asks for what the caller may not use. The REST adapter answers 403 with the error code. */
public abstract class AccessDeniedException extends DomainException {

    /** Creates the exception with its stable error code and a message for the caller. */
    protected AccessDeniedException(String code, String message) {
        super(code, message);
    }
}
