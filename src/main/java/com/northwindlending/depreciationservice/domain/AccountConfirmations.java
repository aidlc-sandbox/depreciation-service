package com.northwindlending.depreciationservice.domain;

import java.time.LocalDate;
import java.util.Objects;

/**
 * The date the general ledger confirmed each account of a mapping as valid and postable (DEP-BR-059, DEP-18.1.3).
 *
 * @param depreciationExpense the date of the depreciation expense account
 * @param accumulatedDepreciation the date of the accumulated depreciation account
 * @param disposalClearing the date of the disposal clearing account
 */
public record AccountConfirmations(
        LocalDate depreciationExpense, LocalDate accumulatedDepreciation, LocalDate disposalClearing) {

    /** Checks that each date is there. */
    public AccountConfirmations {
        Objects.requireNonNull(depreciationExpense, "depreciationExpense");
        Objects.requireNonNull(accumulatedDepreciation, "accumulatedDepreciation");
        Objects.requireNonNull(disposalClearing, "disposalClearing");
    }

    /** All three accounts confirmed on the same day. */
    public static AccountConfirmations allOn(LocalDate day) {
        return new AccountConfirmations(day, day, day);
    }
}
