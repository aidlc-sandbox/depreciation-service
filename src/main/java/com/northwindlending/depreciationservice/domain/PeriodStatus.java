package com.northwindlending.depreciationservice.domain;

/** The status of a fiscal period, as General Accounting sets it (DEP-BR-038). */
public enum PeriodStatus {
    /** Open for postings. */
    OPEN,
    /** Being closed, and still open for postings. */
    CLOSING,
    /** Closed: it accepts no posting. */
    CLOSED;

    /** Whether depreciation may still be posted into a period in this status (DEP-BR-038). */
    public boolean acceptsPostings() {
        return this != CLOSED;
    }
}
