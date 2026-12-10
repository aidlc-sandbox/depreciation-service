package com.northwindlending.depreciationservice.adapters.client;

import com.northwindlending.depreciationservice.application.GeneralLedgerAccounts;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.ws.rs.ProcessingException;
import jakarta.ws.rs.WebApplicationException;
import java.time.LocalDate;
import org.eclipse.microprofile.faulttolerance.CircuitBreaker;
import org.eclipse.microprofile.faulttolerance.Retry;
import org.eclipse.microprofile.faulttolerance.Timeout;
import org.eclipse.microprofile.rest.client.inject.RestClient;

/**
 * Asks Ledger Postings over its REST interface whether an account is valid and postable, with timeout, retry and
 * circuit breaker (INT-008). It makes queries only (INT-002).
 */
@ApplicationScoped
public class RestGeneralLedgerAccounts implements GeneralLedgerAccounts {

    private static final int NOT_FOUND = 404;

    private final LedgerPostingsApi api;

    RestGeneralLedgerAccounts(@RestClient LedgerPostingsApi api) {
        this.api = api;
    }

    @Override
    @Timeout(2000)
    @Retry(maxRetries = 2, delay = 200, jitter = 100, retryOn = LedgerPostingsUnavailableException.class)
    @CircuitBreaker
    public boolean isValidAndPostable(String legalEntityId, String accountCode, LocalDate day, String correlationId) {
        try {
            LedgerPostingsApi.ValidationResponse answer = api.validate(
                    new LedgerPostingsApi.ValidationRequest(legalEntityId, accountCode, day), correlationId);
            return answer.valid() && answer.postable();
        } catch (WebApplicationException e) {
            if (e.getResponse().getStatus() == NOT_FOUND) {
                // `legal-entity-not-found`: the general ledger has no such legal entity, so it confirms nothing.
                return false;
            }
            throw new LedgerPostingsUnavailableException("Ledger Postings answered an error", e);
        } catch (ProcessingException e) {
            throw new LedgerPostingsUnavailableException("Ledger Postings could not be reached", e);
        }
    }
}
