package com.northwindlending.depreciationservice.adapters.client;

/** Ledger Postings could not answer; the call may be tried again (INT-008). */
public class LedgerPostingsUnavailableException extends RuntimeException {

    /** Creates the exception with what went wrong and its cause. */
    public LedgerPostingsUnavailableException(String message, Throwable cause) {
        super(message, cause);
    }
}
