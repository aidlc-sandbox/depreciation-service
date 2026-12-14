package com.northwindlending.depreciationservice.adapters.persistence;

import com.northwindlending.depreciationservice.domain.DepreciationProfile;
import com.northwindlending.depreciationservice.domain.ProfileRepository;
import io.quarkus.hibernate.orm.panache.PanacheRepositoryBase;
import io.quarkus.panache.common.Page;
import io.quarkus.panache.common.Sort;
import jakarta.enterprise.context.ApplicationScoped;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/** Keeps the depreciation profiles in PostgreSQL through Hibernate ORM with Panache (TEC-007). */
@ApplicationScoped
public class JpaProfileRepository implements ProfileRepository, PanacheRepositoryBase<ProfileEntity, String> {

    @Override
    public void lockAsset(String assetId) {
        getEntityManager()
                .createNativeQuery("SELECT pg_advisory_xact_lock(hashtext(?1))")
                .setParameter(1, "asset-notices:" + assetId)
                .getSingleResult();
    }

    @Override
    public Optional<DepreciationProfile> find(String assetId) {
        return findByIdOptional(assetId).map(ProfileEntity::toDomain);
    }

    @Override
    public void save(DepreciationProfile profile) {
        ProfileEntity entity = new ProfileEntity();
        entity.copyFrom(profile);
        persist(entity);
        flush();
    }

    @Override
    public ProfilePage page(String legalEntityId, Filter filter, int page, int size) {
        StringBuilder query = new StringBuilder("legalEntityId = ?1");
        List<Object> parameters = new ArrayList<>(List.of(legalEntityId));
        filter.categoryCode().ifPresent(value -> and(query, parameters, "categoryCode = ", value));
        filter.costCentre().ifPresent(value -> and(query, parameters, "costCentre = ", value));
        filter.method().ifPresent(value -> and(query, parameters, "method = ", value.name()));
        filter.inServicePeriod().ifPresent(value -> {
            and(query, parameters, "inServiceYear = ", value.fiscalYear());
            and(query, parameters, "inServicePeriod = ", value.number());
        });
        filter.assetIdPrefix().ifPresent(value -> and(query, parameters, "assetId like ", value + "%"));
        if (!filter.states().isEmpty()) {
            parameters.add(filter.states().stream().map(Enum::name).toList());
            query.append(" and state in ?").append(parameters.size());
        }
        var matching = find(query.toString(), Sort.by("assetId"), parameters.toArray());
        long total = matching.count();
        List<DepreciationProfile> items = matching.page(Page.of(page, size)).list().stream()
                .map(ProfileEntity::toDomain)
                .toList();
        return new ProfilePage(items, total);
    }

    private static void and(StringBuilder query, List<Object> parameters, String condition, Object value) {
        parameters.add(value);
        query.append(" and ").append(condition).append('?').append(parameters.size());
    }
}
