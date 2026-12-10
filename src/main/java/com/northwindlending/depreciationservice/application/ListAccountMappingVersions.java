package com.northwindlending.depreciationservice.application;

import com.northwindlending.depreciationservice.domain.AccountMappingRepository;
import com.northwindlending.depreciationservice.domain.AccountMappingRepository.VersionPage;
import com.northwindlending.depreciationservice.domain.AccountMappingVersion;
import com.northwindlending.depreciationservice.domain.LegalEntityNotAuthorisedException;
import com.northwindlending.depreciationservice.domain.VersionState;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.transaction.Transactional;
import java.util.List;
import java.util.Optional;

/**
 * The query behind the Account mapping screen (DEP-3.2): the versions of a legal entity with their accounts,
 * confirmations, state, people, times and reasons (DEP-BR-058).
 */
@ApplicationScoped
public class ListAccountMappingVersions {

    /** A page of versions and the number of versions that match. */
    public record Versions(List<AccountMappingVersion> items, long totalItems) {}

    private final AccountMappingRepository versions;

    /** Creates the query over the versions. */
    public ListAccountMappingVersions(AccountMappingRepository versions) {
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
        return new Versions(found.items(), found.totalItems());
    }
}
