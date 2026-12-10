package com.northwindlending.depreciationservice.domain;

/** A notice names a fiscal year that neither the read model nor the Fiscal Calendar has. */
public class FiscalYearUnknownException extends DomainException {

    /** Creates the exception for the legal entity and fiscal year of the notice. */
    public FiscalYearUnknownException(String legalEntityId, int fiscalYear) {
        super(
                "FISCAL_YEAR_UNKNOWN",
                "No fiscal year " + fiscalYear + " is known for legal entity " + legalEntityId + ".");
    }
}
