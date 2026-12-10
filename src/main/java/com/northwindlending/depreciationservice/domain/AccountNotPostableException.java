package com.northwindlending.depreciationservice.domain;

import java.time.LocalDate;
import java.util.List;

/** The general ledger does not confirm an account as valid and postable for the legal entity (DEP-BR-059). */
public class AccountNotPostableException extends ConflictException {

    /** Creates the exception for the accounts that were not confirmed, the legal entity and the day of the proposal. */
    public AccountNotPostableException(List<String> accounts, String legalEntityId, LocalDate day) {
        super(
                "ACCOUNT_NOT_POSTABLE",
                "The general ledger does not confirm the account " + String.join(", ", accounts)
                        + " as valid and postable for " + legalEntityId + " on " + day + ".");
    }
}
