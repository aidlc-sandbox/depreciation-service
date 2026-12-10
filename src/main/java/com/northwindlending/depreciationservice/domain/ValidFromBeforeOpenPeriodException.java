package com.northwindlending.depreciationservice.domain;

import java.time.LocalDate;
import java.util.Optional;

/** The valid-from date of a new version is earlier than the start of the earliest open fiscal period (DEP-BR-033). */
public class ValidFromBeforeOpenPeriodException extends ConflictException {

    /** Creates the exception for the refused date and the start of the earliest open period, when there is one. */
    public ValidFromBeforeOpenPeriodException(LocalDate validFrom, Optional<LocalDate> earliestOpenStart) {
        super(
                "VALID_FROM_BEFORE_OPEN_PERIOD",
                earliestOpenStart
                        .map(start -> "The valid-from date " + validFrom + " is earlier than the start of the earliest"
                                + " open fiscal period, " + start + ".")
                        .orElse("The valid-from date " + validFrom + " is refused: the legal entity has no open fiscal"
                                + " period."));
    }
}
