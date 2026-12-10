package com.northwindlending.depreciationservice.domain;

import java.util.Objects;

/**
 * The three general ledger accounts of a depreciated category (DEP-BR-058): the depreciation expense account, the
 * accumulated depreciation account and the disposal clearing account.
 *
 * @param depreciationExpense debited with the depreciation of the period
 * @param accumulatedDepreciation credited with the depreciation of the period, debited on disposal
 * @param disposalClearing credited with the accumulated depreciation derecognised on disposal
 */
public record MappedAccounts(String depreciationExpense, String accumulatedDepreciation, String disposalClearing) {

    /** Checks that each account is there. */
    public MappedAccounts {
        requireAccount(depreciationExpense, "depreciationExpenseAccount");
        requireAccount(accumulatedDepreciation, "accumulatedDepreciationAccount");
        requireAccount(disposalClearing, "disposalClearingAccount");
    }

    private static void requireAccount(String account, String field) {
        Objects.requireNonNull(field);
        if (account == null || account.isBlank()) {
            throw new InvalidAccountException(field, "The account is required.");
        }
    }
}
