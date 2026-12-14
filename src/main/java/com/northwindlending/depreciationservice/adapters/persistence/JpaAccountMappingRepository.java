package com.northwindlending.depreciationservice.adapters.persistence;

import com.northwindlending.depreciationservice.domain.AccountMappingRepository;
import com.northwindlending.depreciationservice.domain.AccountMappingVersion;
import com.northwindlending.depreciationservice.domain.PeriodRef;
import com.northwindlending.depreciationservice.domain.VersionState;
import io.quarkus.hibernate.orm.panache.PanacheRepositoryBase;
import io.quarkus.panache.common.Page;
import io.quarkus.panache.common.Sort;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.persistence.LockModeType;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** Keeps the versions of the account mapping in PostgreSQL through Hibernate ORM with Panache (TEC-007). */
@ApplicationScoped
public class JpaAccountMappingRepository
        implements AccountMappingRepository, PanacheRepositoryBase<AccountMappingVersionEntity, UUID> {

    @Override
    public void lockCategory(String legalEntityId, String categoryCode) {
        getEntityManager()
                .createNativeQuery("SELECT pg_advisory_xact_lock(hashtext(?1))")
                .setParameter(1, "account-mapping:" + legalEntityId + "." + categoryCode)
                .getSingleResult();
    }

    @Override
    public int nextNumber(String legalEntityId, String categoryCode) {
        Number highest = (Number) getEntityManager()
                .createNativeQuery("SELECT COALESCE(MAX(version_number), 0) FROM account_mapping_version"
                        + " WHERE legal_entity_id = ?1 AND category_code = ?2")
                .setParameter(1, legalEntityId)
                .setParameter(2, categoryCode)
                .getSingleResult();
        return highest.intValue() + 1;
    }

    @Override
    public void save(AccountMappingVersion version) {
        AccountMappingVersionEntity entity = findById(version.id());
        if (entity == null) {
            entity = new AccountMappingVersionEntity();
            entity.copyFrom(version);
            persist(entity);
        } else {
            entity.copyFrom(version);
        }
        flush();
    }

    @Override
    public Optional<AccountMappingVersion> find(UUID versionId) {
        return findByIdOptional(versionId).map(AccountMappingVersionEntity::toDomain);
    }

    @Override
    public Optional<AccountMappingVersion> findForDecision(UUID versionId) {
        return Optional.ofNullable(findById(versionId, LockModeType.PESSIMISTIC_WRITE))
                .map(AccountMappingVersionEntity::toDomain);
    }

    @Override
    public Optional<AccountMappingVersion> findApproved(
            String legalEntityId, String categoryCode, PeriodRef validFrom) {
        return find(
                        "legalEntityId = ?1 and categoryCode = ?2 and validFromYear = ?3 and validFromPeriod = ?4"
                                + " and versionState = 'APPROVED'",
                        legalEntityId,
                        categoryCode,
                        validFrom.fiscalYear(),
                        validFrom.number())
                .firstResultOptional()
                .map(AccountMappingVersionEntity::toDomain);
    }

    @Override
    public boolean hasApprovedInForce(String legalEntityId, String categoryCode, PeriodRef period) {
        return count(
                        "legalEntityId = ?1 and categoryCode = ?2 and versionState = 'APPROVED'"
                                + " and (validFromYear < ?3 or (validFromYear = ?3 and validFromPeriod <= ?4))",
                        legalEntityId,
                        categoryCode,
                        period.fiscalYear(),
                        period.number())
                > 0;
    }

    @Override
    public VersionPage page(
            String legalEntityId, Optional<String> categoryCode, Optional<VersionState> state, int page, int size) {
        StringBuilder query = new StringBuilder("legalEntityId = ?1");
        List<Object> parameters = new ArrayList<>(List.of(legalEntityId));
        categoryCode.ifPresent(code -> {
            parameters.add(code);
            query.append(" and categoryCode = ?").append(parameters.size());
        });
        state.ifPresent(wanted -> {
            parameters.add(wanted.name());
            query.append(" and versionState = ?").append(parameters.size());
        });
        var matching = find(query.toString(), Sort.by("categoryCode").and("versionNumber"), parameters.toArray());
        long total = matching.count();
        List<AccountMappingVersion> items = matching.page(Page.of(page, size)).list().stream()
                .map(AccountMappingVersionEntity::toDomain)
                .toList();
        return new VersionPage(items, total);
    }
}
