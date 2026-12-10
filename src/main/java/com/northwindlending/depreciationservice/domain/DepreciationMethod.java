package com.northwindlending.depreciationservice.domain;

/** The depreciation methods a category may use (DEP-BR-015, DEP-BR-032). */
public enum DepreciationMethod {
    /** Straight-line. */
    SL,
    /** Declining balance with switch to straight-line. */
    DB,
    /** The category is not depreciated (DEP-BR-035). */
    NONE
}
