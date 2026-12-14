package com.northwindlending.depreciationservice.domain;

/** The notices of the Asset Register that Depreciation keeps (DEP-19.1); this story handles the capitalisation. */
public enum NoticeType {
    /** An asset is capitalised (DEP-BR-006). */
    ASSET_CAPITALISED,
    /** The cost of an asset is adjusted (DEP-BR-075). */
    ASSET_COST_ADJUSTED,
    /** An asset is taken out of use (DEP-BR-084). */
    ASSET_TAKEN_OUT_OF_USE,
    /** An asset is returned to use (DEP-BR-087). */
    ASSET_RETURNED_TO_USE,
    /** An asset is disposed of (DEP-BR-089). */
    ASSET_DISPOSED,
    /** An asset is transferred (DEP-BR-081). */
    ASSET_TRANSFERRED
}
