package com.northwindlending.depreciationservice.adapters.persistence;

import com.northwindlending.depreciationservice.domain.LowValueThresholds;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.persistence.EntityManager;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Optional;

/** Reads the low-value threshold from the service's schema, where a reviewed migration sets it (DEP-AD-001). */
@ApplicationScoped
public class JpaLowValueThresholds implements LowValueThresholds {

    private final EntityManager entityManager;

    JpaLowValueThresholds(EntityManager entityManager) {
        this.entityManager = entityManager;
    }

    @Override
    public Optional<BigDecimal> inForce(LocalDate day) {
        return entityManager
                .createNativeQuery("SELECT amount FROM low_value_threshold WHERE valid_from <= ?1"
                        + " ORDER BY valid_from DESC LIMIT 1")
                .setParameter(1, day)
                .getResultStream()
                .map(BigDecimal.class::cast)
                .findFirst();
    }
}
