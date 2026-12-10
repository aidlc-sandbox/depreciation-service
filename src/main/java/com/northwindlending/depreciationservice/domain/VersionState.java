package com.northwindlending.depreciationservice.domain;

/** The state of a version of category parameters (DEP-18.1.2). */
public enum VersionState {
    /** Waiting for a supervisor other than the proposer. */
    PROPOSED,
    /** Valid from its valid-from date until the next approved version. */
    APPROVED,
    /** Refused, with a reason; it never becomes valid. */
    REJECTED
}
