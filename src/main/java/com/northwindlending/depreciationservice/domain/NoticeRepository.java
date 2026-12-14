package com.northwindlending.depreciationservice.domain;

import java.util.List;
import java.util.Optional;

/** Where the notices of the Asset Register that reached Depreciation are kept; the persistence adapter implements it. */
public interface NoticeRepository {

    /** One page of notices and the number of notices that match, whatever the page. */
    record NoticePage(List<ProfileNotice> items, long totalItems) {}

    /** Keeps a notice that took effect, was reported or was received again. */
    void add(ProfileNotice notice, String correlationId);

    /** Keeps a notice that is held, with the data it needs to be applied later. */
    void addHeld(ProfileNotice notice, Capitalisation capitalisation, String correlationId);

    /** Whether a notice of the asset is held, so that a later one must wait behind it (DEP-BR-122). */
    boolean hasHeld(String assetId);

    /** Whether the notice with this position in the order of receipt is still held. */
    boolean isHeld(long id);

    /** The held capitalisations, in order of receipt. */
    List<HeldCapitalisation> held();

    /** Records what became of a held notice once it has been dealt with. */
    void release(long id, NoticeOutcome outcome, NoticeReason reason, ExceptionStatus status);

    /** The notices of an asset, latest first. */
    NoticePage ofAsset(String assetId, int page, int size);

    /** The notices of a legal entity that are exceptions, oldest first, filtered by status when given. */
    NoticePage exceptions(String legalEntityId, Optional<ExceptionStatus> status, int page, int size);
}
