package com.northwindlending.depreciationservice.domain;

/** The user who proposed a version tries to decide it, whatever roles they hold (DEP-BR-003, DEP-BR-033). */
public class FourEyesException extends ConflictException {

    /** Creates the exception. */
    public FourEyesException() {
        super("FOUR_EYES", "A version cannot be approved or rejected by the user who proposed it.");
    }
}
