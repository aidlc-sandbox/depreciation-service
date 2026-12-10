package com.northwindlending.depreciationservice.adapters.client;

import jakarta.ws.rs.Consumes;
import jakarta.ws.rs.HeaderParam;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.MediaType;
import java.time.LocalDate;
import org.eclipse.microprofile.config.ConfigProvider;
import org.eclipse.microprofile.rest.client.annotation.ClientHeaderParam;
import org.eclipse.microprofile.rest.client.inject.RegisterRestClient;

/** The operation of the Ledger Postings integration specification that validates an account code (3.2, CAP-7). */
@RegisterRestClient(configKey = "ledger-postings")
@Path("/v1")
@ClientHeaderParam(name = "Authorization", value = "{bearer}")
public interface LedgerPostingsApi {

    /** Validates the account for the legal entity at the posting date; the answer is {@code 200} also when invalid. */
    @POST
    @Path("/account-validations")
    @Consumes(MediaType.APPLICATION_JSON)
    @Produces(MediaType.APPLICATION_JSON)
    ValidationResponse validate(ValidationRequest request, @HeaderParam("X-Correlation-Id") String correlationId);

    /** The read-only token of the service for Ledger Postings, injected from a Kubernetes secret (SEC-002, SEC-008). */
    // Assumption Q5: the token is read from configuration (a secret) as for the Fiscal Calendar and the Asset Register,
    // not obtained by the client-credentials flow, which needs an OIDC client extension the Standards leave to the
    // platform. It is the token of a technical account that holds the role `ledger-postings-validator` only.
    default String bearer() {
        return "Bearer "
                + ConfigProvider.getConfig()
                        .getOptionalValue("depreciation.ledger-postings.token", String.class)
                        .orElse("");
    }

    /** What the validation asks: no cost centre, since the mapping holds accounts only. */
    record ValidationRequest(String legalEntityId, String accountCode, LocalDate postingDate) {}

    /** What the validation answers; fields the service does not need are ignored. */
    record ValidationResponse(boolean valid, boolean postable) {}
}
