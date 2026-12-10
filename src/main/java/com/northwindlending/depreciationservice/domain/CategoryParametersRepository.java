package com.northwindlending.depreciationservice.domain;

import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/** Where the versions of category parameters are kept; the persistence adapter implements it (COD-002, COD-005). */
public interface CategoryParametersRepository {

    /** One page of versions and the number of versions that match, whatever the page. */
    record VersionPage(List<CategoryParametersVersion> items, long totalItems) {}

    /**
     * Takes the lock of a legal entity and category until the end of the transaction, so that two commands on the same
     * category (a proposal taking the next number, two approvals of one valid-from date) follow one another.
     */
    void lockCategory(String legalEntityId, String categoryCode);

    /** The number the next version of the legal entity and category takes, whatever the state of the others. */
    int nextNumber(String legalEntityId, String categoryCode);

    /** Stores a new version, or the new state of a stored one. */
    void save(CategoryParametersVersion version);

    /** The version with the identifier. */
    Optional<CategoryParametersVersion> find(UUID versionId);

    /** The version with the identifier, locked until the end of the transaction so that it is decided once. */
    Optional<CategoryParametersVersion> findForDecision(UUID versionId);

    /** The approved version of the legal entity and category that is valid from the date. */
    Optional<CategoryParametersVersion> findApproved(String legalEntityId, String categoryCode, LocalDate validFrom);

    /**
     * The approved version of the legal entity and category in force on the day: the one with the latest valid-from date
     * that is not after it (DEP-BR-033).
     */
    Optional<CategoryParametersVersion> findInForce(String legalEntityId, String categoryCode, LocalDate day);

    /** The versions of a legal entity, by category and number, filtered by category and state when given. */
    VersionPage page(
            String legalEntityId, Optional<String> categoryCode, Optional<VersionState> state, int page, int size);

    /** The valid-from dates of the approved versions of each category, in ascending order. */
    Map<String, List<LocalDate>> approvedValidFromDates(String legalEntityId, Collection<String> categoryCodes);
}
