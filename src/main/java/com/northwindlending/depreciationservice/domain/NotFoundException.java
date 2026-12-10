package com.northwindlending.depreciationservice.domain;

/** A request names something that does not exist. The REST adapter answers 404 with the error code. */
public abstract class NotFoundException extends DomainException {

    /** Creates the exception with its stable error code and a message for the caller. */
    protected NotFoundException(String code, String message) {
        super(code, message);
    }
}
