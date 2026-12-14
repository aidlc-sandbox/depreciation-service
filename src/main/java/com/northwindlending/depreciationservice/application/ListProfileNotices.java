package com.northwindlending.depreciationservice.application;

import com.northwindlending.depreciationservice.domain.NoticeRepository;
import com.northwindlending.depreciationservice.domain.NoticeRepository.NoticePage;
import com.northwindlending.depreciationservice.domain.ProfileNotFoundException;
import com.northwindlending.depreciationservice.domain.ProfileRepository;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.transaction.Transactional;

/** The query for the notices received for a profile, with their outcome (DEP-3.2 Profile detail, DEP-BR-114). */
@ApplicationScoped
public class ListProfileNotices {

    private final ProfileRepository profiles;
    private final NoticeRepository notices;

    /** Creates the query over the profiles and the notices. */
    public ListProfileNotices(ProfileRepository profiles, NoticeRepository notices) {
        this.profiles = profiles;
        this.notices = notices;
    }

    /**
     * Lists a page of the notices of the asset, latest first.
     *
     * @throws ProfileNotFoundException when the asset has no profile, or its legal entity is not the user's (SEC-014)
     */
    @Transactional
    public NoticePage list(Caller caller, String assetId, int page, int size) {
        profiles.find(assetId)
                .filter(profile -> caller.holds(profile.legalEntityId()))
                .orElseThrow(() -> new ProfileNotFoundException(assetId));
        return notices.ofAsset(assetId, page, size);
    }
}
