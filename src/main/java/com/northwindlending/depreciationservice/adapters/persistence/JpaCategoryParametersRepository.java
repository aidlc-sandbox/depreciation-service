package com.northwindlending.depreciationservice.adapters.persistence;

import com.northwindlending.depreciationservice.domain.CategoryParametersRepository;
import com.northwindlending.depreciationservice.domain.CategoryParametersVersion;
import com.northwindlending.depreciationservice.domain.VersionState;
import io.quarkus.hibernate.orm.panache.PanacheRepositoryBase;
import io.quarkus.panache.common.Page;
import io.quarkus.panache.common.Sort;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.persistence.LockModeType;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/** Keeps the versions of category parameters in PostgreSQL through Hibernate ORM with Panache (TEC-007). */
@ApplicationScoped
public class JpaCategoryParametersRepository
        implements CategoryParametersRepository, PanacheRepositoryBase<CategoryParametersVersionEntity, UUID> {

    @Override
    public void lockCategory(String legalEntityId, String categoryCode) {
        getEntityManager()
                .createNativeQuery("SELECT pg_advisory_xact_lock(hashtext(?1))")
                .setParameter(1, "category-parameters:" + legalEntityId + "." + categoryCode)
                .getSingleResult();
    }

    @Override
    public int nextNumber(String legalEntityId, String categoryCode) {
        Number highest = (Number) getEntityManager()
                .createNativeQuery("SELECT COALESCE(MAX(version_number), 0) FROM category_parameter_version"
                        + " WHERE legal_entity_id = ?1 AND category_code = ?2")
                .setParameter(1, legalEntityId)
                .setParameter(2, categoryCode)
                .getSingleResult();
        return highest.intValue() + 1;
    }

    @Override
    public void save(CategoryParametersVersion version) {
        CategoryParametersVersionEntity entity = findById(version.id());
        if (entity == null) {
            entity = new CategoryParametersVersionEntity();
            entity.copyFrom(version);
            persist(entity);
        } else {
            entity.copyFrom(version);
        }
        flush();
    }

    @Override
    public Optional<CategoryParametersVersion> find(UUID versionId) {
        return findByIdOptional(versionId).map(CategoryParametersVersionEntity::toDomain);
    }

    @Override
    public Optional<CategoryParametersVersion> findForDecision(UUID versionId) {
        return Optional.ofNullable(findById(versionId, LockModeType.PESSIMISTIC_WRITE))
                .map(CategoryParametersVersionEntity::toDomain);
    }

    @Override
    public Optional<CategoryParametersVersion> findApproved(
            String legalEntityId, String categoryCode, LocalDate validFrom) {
        return find(
                        "legalEntityId = ?1 and categoryCode = ?2 and validFrom = ?3 and versionState = 'APPROVED'",
                        legalEntityId,
                        categoryCode,
                        validFrom)
                .firstResultOptional()
                .map(CategoryParametersVersionEntity::toDomain);
    }

    @Override
    public Optional<CategoryParametersVersion> findInForce(String legalEntityId, String categoryCode, LocalDate day) {
        return find(
                        "legalEntityId = ?1 and categoryCode = ?2 and validFrom <= ?3 and versionState = 'APPROVED'",
                        Sort.by("validFrom", Sort.Direction.Descending),
                        legalEntityId,
                        categoryCode,
                        day)
                .firstResultOptional()
                .map(CategoryParametersVersionEntity::toDomain);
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
        List<CategoryParametersVersion> items = matching.page(Page.of(page, size)).list().stream()
                .map(CategoryParametersVersionEntity::toDomain)
                .toList();
        return new VersionPage(items, total);
    }

    @Override
    public Map<String, List<LocalDate>> approvedValidFromDates(String legalEntityId, Collection<String> categoryCodes) {
        Map<String, List<LocalDate>> dates = new HashMap<>();
        if (categoryCodes.isEmpty()) {
            return dates;
        }
        List<Object[]> rows = getEntityManager()
                .createQuery(
                        "select v.categoryCode, v.validFrom from CategoryParametersVersionEntity v"
                                + " where v.legalEntityId = :legalEntityId and v.categoryCode in :categoryCodes"
                                + " and v.versionState = 'APPROVED' order by v.categoryCode, v.validFrom",
                        Object[].class)
                .setParameter("legalEntityId", legalEntityId)
                .setParameter("categoryCodes", categoryCodes)
                .getResultList();
        for (Object[] columns : rows) {
            dates.computeIfAbsent((String) columns[0], code -> new ArrayList<>())
                    .add((LocalDate) columns[1]);
        }
        return dates;
    }
}
