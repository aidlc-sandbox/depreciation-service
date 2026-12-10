package com.northwindlending.depreciationservice.application;

import java.time.LocalDate;

/**
 * The port to the general ledger, reached through Ledger Postings, which confirms that an account is valid and postable
 * (DEP-BR-059, DEP-AD-005); queries only (INT-002).
 */
public interface GeneralLedgerAccounts {

    /**
     * Whether the general ledger of the legal entity has the account as valid and postable on the day (`ledger-postings`
     * CAP-7).
     *
     * @param correlationId the identifier of the business operation, passed on to Ledger Postings (INT-007)
     */
    boolean isValidAndPostable(String legalEntityId, String accountCode, LocalDate day, String correlationId);
}
