package com.northwindlending.depreciationservice.application;

import java.util.Set;

/** The port to the Asset Register, which owns the list of asset categories (DEP-19.1); queries only (INT-002). */
public interface AssetCategories {

    /**
     * The codes of the asset categories of the register's list (`asset-register` CAP-7).
     *
     * @param correlationId the identifier of the business operation, passed on to the register (INT-007)
     */
    Set<String> categoryCodes(String correlationId);
}
