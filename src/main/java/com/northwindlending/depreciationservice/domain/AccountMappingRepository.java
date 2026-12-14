package com.northwindlending.depreciationservice.domain;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** Where the versions of the account mapping are kept; the persistence adapter implements it (COD-002, COD-005). */
public interface AccountMappingRepository {

    /** One page of versions and the number of versions that match, whatever the page. */
    record VersionPage(List<AccountMappingVersion> items, long totalItems) {}

    /**
     * Takes the lock of a legal entity and category until the end of the transaction, so that two commands on the same
     * category (a proposal taking the next number, two approvals of one valid-from period) follow one another.
     */
    void lockCategory(String legalEntityId, String categoryCode);

    /** The number the next version of the legal entity and category takes, whatever the state of the others. */
    int nextNumber(String legalEntityId, String categoryCode);

    /** Stores a new version, or the new state of a stored one. */
    void save(AccountMappingVersion version);

    /** The version with the identifier. */
    Optional<AccountMappingVersion> find(UUID versionId);

    /** The version with the identifier, locked until the end of the transaction so that it is decided once. */
    Optional<AccountMappingVersion> findForDecision(UUID versionId);

    /** The approved version of the legal entity and category that is valid from the period. */
    Optional<AccountMappingVersion> findApproved(String legalEntityId, String categoryCode, PeriodRef validFrom);

    /**
     * Whether an approved version of the legal entity and category is valid in the period: its valid-from period is not
     * after it (DEP-BR-008).
     */
    boolean hasApprovedInForce(String legalEntityId, String categoryCode, PeriodRef period);

    /** The versions of a legal entity, by category and number, filtered by category and state when given. */
    VersionPage page(
            String legalEntityId, Optional<String> categoryCode, Optional<VersionState> state, int page, int size);
}
