package com.northwindlending.depreciationservice.application;

import com.northwindlending.depreciationservice.domain.CategoryParametersRepository;
import com.northwindlending.depreciationservice.domain.CategoryParametersRepository.VersionPage;
import com.northwindlending.depreciationservice.domain.CategoryParametersVersion;
import com.northwindlending.depreciationservice.domain.LegalEntityNotAuthorisedException;
import com.northwindlending.depreciationservice.domain.VersionState;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.transaction.Transactional;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * The query behind the Category parameters screen (DEP-3.2): the versions of a legal entity with their state, people,
 * times and reasons, and the validity each approved version has (DEP-BR-031, DEP-BR-033).
 */
@ApplicationScoped
public class ListCategoryParameterVersions {

    /** A page of versions as they are shown, and the number of versions that match. */
    public record Versions(List<CategoryParametersView> items, long totalItems) {}

    private final CategoryParametersRepository versions;

    /** Creates the query over the versions. */
    public ListCategoryParameterVersions(CategoryParametersRepository versions) {
        this.versions = versions;
    }

    /**
     * Lists the versions, by category and number.
     *
     * @throws LegalEntityNotAuthorisedException when the user is not authorised for the legal entity (DEP-BR-002)
     */
    @Transactional
    public Versions list(
            Caller caller,
            String legalEntityId,
            Optional<String> categoryCode,
            Optional<VersionState> state,
            int page,
            int size) {
        caller.requireLegalEntity(legalEntityId);
        VersionPage found = versions.page(legalEntityId, categoryCode, state, page, size);
        Set<String> categories = found.items().stream()
                .map(CategoryParametersVersion::categoryCode)
                .collect(Collectors.toSet());
        Map<String, List<LocalDate>> approved = versions.approvedValidFromDates(legalEntityId, categories);
        List<CategoryParametersView> items = found.items().stream()
                .map(version -> new CategoryParametersView(
                        version, version.validTo(approved.getOrDefault(version.categoryCode(), List.of()))))
                .toList();
        return new Versions(items, found.totalItems());
    }
}
