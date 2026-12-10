package com.northwindlending.depreciationservice.domain;

/** A rejection comes without a reason (DEP-BR-033). The REST adapter answers 400 with the field. */
public class RejectionReasonRequiredException extends InvalidValueException {

    /** Creates the exception. */
    public RejectionReasonRequiredException() {
        super("REJECTION_REASON_REQUIRED", "reason", "A rejection needs a reason.");
    }
}
