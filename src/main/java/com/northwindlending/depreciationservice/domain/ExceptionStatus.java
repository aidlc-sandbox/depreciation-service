package com.northwindlending.depreciationservice.domain;

/** The status of a notice exception in the accountant's list. */
public enum ExceptionStatus {
    /** Held until its cause disappears. */
    HELD,
    /** Held once, and applied since. */
    APPLIED,
    /** Reported only: it takes no effect, such as a second capitalisation. */
    REPORTED
}
