package com.northwindlending.depreciationservice.application;

import com.northwindlending.depreciationservice.domain.LegalEntityNotAuthorisedException;
import com.northwindlending.depreciationservice.domain.ProfileRepository;
import com.northwindlending.depreciationservice.domain.ProfileRepository.Filter;
import com.northwindlending.depreciationservice.domain.ProfileRepository.ProfilePage;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.transaction.Transactional;

/** The query behind the Profile list screen (DEP-3.2, DEP-UF-01): the profiles of a legal entity, filtered. */
@ApplicationScoped
public class ListProfiles {

    private final ProfileRepository profiles;

    /** Creates the query over the profiles. */
    public ListProfiles(ProfileRepository profiles) {
        this.profiles = profiles;
    }

    /**
     * Lists a page of the profiles of the legal entity in the order of the asset identifiers.
     *
     * @throws LegalEntityNotAuthorisedException when the user is not authorised for the legal entity (DEP-BR-002)
     */
    @Transactional
    public ProfilePage list(Caller caller, String legalEntityId, Filter filter, int page, int size) {
        caller.requireLegalEntity(legalEntityId);
        return profiles.page(legalEntityId, filter, page, size);
    }
}
