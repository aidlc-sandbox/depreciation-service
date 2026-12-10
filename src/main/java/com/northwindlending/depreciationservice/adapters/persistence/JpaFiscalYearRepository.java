package com.northwindlending.depreciationservice.adapters.persistence;

import com.northwindlending.depreciationservice.domain.FiscalPeriod;
import com.northwindlending.depreciationservice.domain.FiscalYear;
import com.northwindlending.depreciationservice.domain.FiscalYearRepository;
import io.quarkus.hibernate.orm.panache.PanacheRepositoryBase;
import jakarta.enterprise.context.ApplicationScoped;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

/** Keeps the read model of the fiscal calendar in PostgreSQL through Hibernate ORM with Panache (TEC-007). */
@ApplicationScoped
public class JpaFiscalYearRepository
        implements FiscalYearRepository, PanacheRepositoryBase<FiscalPeriodEntity, FiscalPeriodKey> {

    @Override
    public Optional<FiscalYear> find(String legalEntityId, int year) {
        List<FiscalPeriod> periods =
                list("key.legalEntityId = ?1 and key.fiscalYear = ?2", legalEntityId, year).stream()
                        .map(FiscalPeriodEntity::toDomain)
                        .toList();
        return periods.isEmpty() ? Optional.empty() : Optional.of(new FiscalYear(legalEntityId, year, periods));
    }

    @Override
    public void save(FiscalYear fiscalYear) {
        for (FiscalPeriod period : fiscalYear.periods()) {
            FiscalPeriodEntity entity = findById(FiscalPeriodEntity.keyOf(period));
            if (entity == null) {
                entity = new FiscalPeriodEntity();
                entity.copyFrom(period);
                persist(entity);
            } else {
                entity.copyFrom(period);
            }
        }
    }

    @Override
    public Optional<FiscalPeriod> findPeriodContaining(String legalEntityId, LocalDate date) {
        return find(
                        "key.legalEntityId = ?1 and key.periodNumber <= 12 and startDate <= ?2 and endDate >= ?2",
                        legalEntityId,
                        date)
                .firstResultOptional()
                .map(FiscalPeriodEntity::toDomain);
    }
}
