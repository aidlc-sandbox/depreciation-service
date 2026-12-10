package com.northwindlending.depreciationservice.domain;

import java.time.LocalDate;

/** An approved version of the same legal entity and category already has the valid-from date (DEP-18.1.2). */
public class ValidFromTakenException extends ConflictException {

    /** Creates the exception for the date another approved version has. */
    public ValidFromTakenException(LocalDate validFrom) {
        super("VALID_FROM_TAKEN", "An approved version is already valid from " + validFrom + ".");
    }

    /** Creates the exception for the period another approved version of the account mapping has. */
    public ValidFromTakenException(PeriodRef validFrom) {
        super("VALID_FROM_TAKEN", "An approved version is already valid from " + validFrom + ".");
    }
}
