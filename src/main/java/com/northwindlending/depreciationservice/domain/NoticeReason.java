package com.northwindlending.depreciationservice.domain;

/** Why a notice is held or reported to the accountant (DEP-AD-003). */
public enum NoticeReason {
    /** A second capitalisation of an asset that has a profile (DEP-BR-005). */
    SECOND_CAPITALISATION,
    /** A notice for an asset without profile (DEP-BR-114). */
    ASSET_WITHOUT_PROFILE,
    /** The date of the notice falls in no fiscal period (DEP-BR-037). */
    PERIOD_MISSING,
    /** A disposal of a pending profile (DEP-BR-096). */
    PROFILE_PENDING,
    /** A change that waits for a released run to be posted (DEP-BR-057). */
    PROFILE_LOCKED_BY_RUN
}
