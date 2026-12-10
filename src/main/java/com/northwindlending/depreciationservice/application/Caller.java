package com.northwindlending.depreciationservice.application;

import com.northwindlending.depreciationservice.domain.LegalEntityNotAuthorisedException;
import java.util.Objects;
import java.util.Set;

/**
 * The user behind a request, as the token names them: the identifier (the subject, never a name, SEC-009) and the legal
 * entities they are authorised for (DEP-BR-002, SEC-006). The roles are checked on the operation (SEC-003).
 *
 * @param userId the subject of the token
 * @param legalEntities the codes of the legal entities of the user
 */
public record Caller(String userId, Set<String> legalEntities) {

    /** Checks the members and keeps an unmodifiable copy of the legal entities. */
    public Caller {
        Objects.requireNonNull(userId, "userId");
        legalEntities = Set.copyOf(Objects.requireNonNull(legalEntities, "legalEntities"));
    }

    /** Whether the user is authorised for the legal entity. */
    public boolean holds(String legalEntityId) {
        return legalEntities.contains(legalEntityId);
    }

    /**
     * Refuses a request that names a legal entity the user is not authorised for (DEP-BR-002).
     *
     * @throws LegalEntityNotAuthorisedException when the user does not hold it
     */
    public void requireLegalEntity(String legalEntityId) {
        if (!holds(legalEntityId)) {
            throw new LegalEntityNotAuthorisedException(legalEntityId);
        }
    }
}
