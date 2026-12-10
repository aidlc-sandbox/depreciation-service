package com.northwindlending.depreciationservice.adapters.client;

/** The Fiscal Calendar did not answer, or answered an error; the call may be tried again. */
public class FiscalCalendarUnavailableException extends RuntimeException {

    /** Creates the exception with what went wrong and its cause. */
    public FiscalCalendarUnavailableException(String message, Throwable cause) {
        super(message, cause);
    }
}
