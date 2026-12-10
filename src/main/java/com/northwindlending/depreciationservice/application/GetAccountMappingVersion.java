package com.northwindlending.depreciationservice.application;

import com.northwindlending.depreciationservice.domain.AccountMappingRepository;
import com.northwindlending.depreciationservice.domain.AccountMappingVersion;
import com.northwindlending.depreciationservice.domain.AccountMappingVersionNotFoundException;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.transaction.Transactional;
import java.util.UUID;

/** The query that views one version of the account mapping (DEP-18.1.3). */
@ApplicationScoped
public class GetAccountMappingVersion {

    private final AccountMappingRepository versions;

    /** Creates the query over the versions. */
    public GetAccountMappingVersion(AccountMappingRepository versions) {
        this.versions = versions;
    }

    /**
     * Returns the version.
     *
     * @throws AccountMappingVersionNotFoundException when there is none, or it is of a legal entity the user is not
     *     authorised for, which is not disclosed (DEP-BR-002, SEC-014)
     */
    @Transactional
    public AccountMappingVersion get(Caller caller, UUID versionId) {
        return versions.find(versionId)
                .filter(found -> caller.holds(found.legalEntityId()))
                .orElseThrow(() -> new AccountMappingVersionNotFoundException(versionId));
    }
}
