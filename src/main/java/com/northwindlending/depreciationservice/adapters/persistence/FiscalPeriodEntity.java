package com.northwindlending.depreciationservice.adapters.persistence;

import com.northwindlending.depreciationservice.domain.FiscalPeriod;
import com.northwindlending.depreciationservice.domain.PeriodStatus;
import jakarta.persistence.Column;
import jakarta.persistence.EmbeddedId;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import java.time.Instant;
import java.time.LocalDate;

/** The table row of a fiscal period; mapped to and from the domain object (COD-005). */
@Entity
@Table(name = "fiscal_period")
public class FiscalPeriodEntity {

    @EmbeddedId
    FiscalPeriodKey key;

    @Column(name = "start_date")
    LocalDate startDate;

    @Column(name = "end_date", nullable = false)
    LocalDate endDate;

    @Column(nullable = false, length = 10)
    String status;

    @Column(name = "status_changed_at")
    Instant statusChangedAt;

    static FiscalPeriodKey keyOf(FiscalPeriod period) {
        return new FiscalPeriodKey(period.legalEntityId(), period.fiscalYear(), period.number());
    }

    void copyFrom(FiscalPeriod period) {
        key = keyOf(period);
        startDate = period.startDate().orElse(null);
        endDate = period.endDate();
        status = period.status().name();
        statusChangedAt = period.statusChangedAt().orElse(null);
    }

    FiscalPeriod toDomain() {
        PeriodStatus periodStatus = PeriodStatus.valueOf(status);
        FiscalPeriod period = startDate == null
                ? FiscalPeriod.withoutStartDate(
                        key.legalEntityId, key.fiscalYear, key.periodNumber, endDate, periodStatus)
                : FiscalPeriod.of(
                        key.legalEntityId, key.fiscalYear, key.periodNumber, startDate, endDate, periodStatus);
        return statusChangedAt == null ? period : period.recordedAt(statusChangedAt);
    }
}
