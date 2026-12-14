package com.northwindlending.depreciationservice.domain;

/** What became of a notice (DEP-BR-114). */
public enum NoticeOutcome {
    /** The notice took effect. */
    APPLIED,
    /** The notice cannot take effect yet and is held in order of receipt (DEP-BR-037). */
    HELD,
    /** The notice was received before and has no further effect (DEP-BR-114). */
    ALREADY_PROCESSED,
    /** The notice is reported to the accountant as an exception (DEP-BR-005). */
    EXCEPTION
}
