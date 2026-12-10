package com.northwindlending.depreciationservice.domain;

import java.util.Optional;

/** The valid-from period of a new mapping version is earlier than the earliest open fiscal period (DEP-BR-033). */
public class PeriodBeforeOpenPeriodException extends ConflictException {

    /** Creates the exception for the refused period and the earliest open period, when there is one. */
    public PeriodBeforeOpenPeriodException(PeriodRef validFrom, Optional<PeriodRef> earliestOpen) {
        super(
                "VALID_FROM_BEFORE_OPEN_PERIOD",
                earliestOpen
                        .map(open -> "The valid-from period " + validFrom
                                + " is earlier than the earliest open fiscal period, " + open + ".")
                        .orElse("The valid-from period " + validFrom
                                + " is refused: the legal entity has no open fiscal period."));
    }
}
