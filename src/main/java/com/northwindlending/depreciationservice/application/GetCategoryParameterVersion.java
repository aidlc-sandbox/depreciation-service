package com.northwindlending.depreciationservice.application;

import com.northwindlending.depreciationservice.domain.CategoryParametersRepository;
import com.northwindlending.depreciationservice.domain.CategoryParametersVersion;
import com.northwindlending.depreciationservice.domain.CategoryParametersVersionNotFoundException;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.transaction.Transactional;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/** The query that views one version of category parameters with its validity (DEP-18.1.2). */
@ApplicationScoped
public class GetCategoryParameterVersion {

    private final CategoryParametersRepository versions;

    /** Creates the query over the versions. */
    public GetCategoryParameterVersion(CategoryParametersRepository versions) {
        this.versions = versions;
    }

    /**
     * Returns the version.
     *
     * @throws CategoryParametersVersionNotFoundException when there is none, or it is of a legal entity the user is not
     *     authorised for, which is not disclosed (DEP-BR-002, SEC-014)
     */
    @Transactional
    public CategoryParametersView get(Caller caller, UUID versionId) {
        CategoryParametersVersion version = versions.find(versionId)
                .filter(found -> caller.holds(found.legalEntityId()))
                .orElseThrow(() -> new CategoryParametersVersionNotFoundException(versionId));
        List<java.time.LocalDate> approved = versions.approvedValidFromDates(
                        version.legalEntityId(), Set.of(version.categoryCode()))
                .getOrDefault(version.categoryCode(), List.of());
        return new CategoryParametersView(version, version.validTo(approved));
    }
}
