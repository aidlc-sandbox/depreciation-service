package com.northwindlending.depreciationservice.adapters.persistence;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import java.io.Serializable;
import java.util.Objects;

/** The primary key of a stored fiscal period: legal entity, fiscal year and period number. */
@Embeddable
public class FiscalPeriodKey implements Serializable {

    @Column(name = "legal_entity_id")
    String legalEntityId;

    @Column(name = "fiscal_year")
    int fiscalYear;

    @Column(name = "period_number")
    int periodNumber;

    /** Required by Hibernate. */
    protected FiscalPeriodKey() {}

    FiscalPeriodKey(String legalEntityId, int fiscalYear, int periodNumber) {
        this.legalEntityId = legalEntityId;
        this.fiscalYear = fiscalYear;
        this.periodNumber = periodNumber;
    }

    @Override
    public boolean equals(Object other) {
        return other instanceof FiscalPeriodKey key
                && fiscalYear == key.fiscalYear
                && periodNumber == key.periodNumber
                && Objects.equals(legalEntityId, key.legalEntityId);
    }

    @Override
    public int hashCode() {
        return Objects.hash(legalEntityId, fiscalYear, periodNumber);
    }
}
