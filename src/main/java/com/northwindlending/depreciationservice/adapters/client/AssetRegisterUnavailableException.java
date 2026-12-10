package com.northwindlending.depreciationservice.adapters.client;

/** The Asset Register could not answer; the call may be tried again (INT-008). */
public class AssetRegisterUnavailableException extends RuntimeException {

    /** Creates the exception with what went wrong and its cause. */
    public AssetRegisterUnavailableException(String message, Throwable cause) {
        super(message, cause);
    }
}
