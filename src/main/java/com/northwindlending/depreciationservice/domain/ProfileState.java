package com.northwindlending.depreciationservice.domain;

/** The state of a depreciation profile; a profile is in exactly one of them (DEP-BR-014). */
public enum ProfileState {
    /** Created, but parameters or account mapping are missing, or awaiting review by the accountant. */
    PENDING,
    /** In service and being depreciated. */
    ACTIVE,
    /** The asset is out of use (DEP-BR-084). */
    SUSPENDED,
    /** Held for review by the accountant because of an inconsistency. */
    HELD,
    /** The remaining depreciable amount is zero (DEP-BR-100, DEP-BR-101). */
    FULLY_DEPRECIATED,
    /** The category is not depreciated (DEP-BR-035). */
    NOT_DEPRECIATED,
    /** The asset has been fully disposed of and its disposal posted. */
    CLOSED
}
