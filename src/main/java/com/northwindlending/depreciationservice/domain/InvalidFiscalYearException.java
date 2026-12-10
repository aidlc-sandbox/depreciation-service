package com.northwindlending.depreciationservice.domain;

/** The periods announced for a fiscal year break DEP-BR-036. */
public class InvalidFiscalYearException extends InvalidValueException {

    /** Creates the exception for the failing {@code field} and the reason. */
    public InvalidFiscalYearException(String field, String message) {
        super("INVALID_FISCAL_YEAR", field, message);
    }
}
