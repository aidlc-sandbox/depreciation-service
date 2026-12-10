package com.northwindlending.depreciationservice.application;

import com.northwindlending.depreciationservice.domain.CategoryParametersVersion;
import java.time.LocalDate;
import java.util.Objects;
import java.util.Optional;

/**
 * A version as it is shown: with the end of its validity, which depends on the next approved version (DEP-BR-033).
 *
 * @param version the version
 * @param validTo the last day it is valid; empty for a version that is not approved and for the latest approved one
 */
public record CategoryParametersView(CategoryParametersVersion version, Optional<LocalDate> validTo) {

    /** Checks the members. */
    public CategoryParametersView {
        Objects.requireNonNull(version, "version");
        Objects.requireNonNull(validTo, "validTo");
    }
}
