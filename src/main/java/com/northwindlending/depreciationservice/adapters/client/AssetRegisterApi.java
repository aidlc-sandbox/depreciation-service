package com.northwindlending.depreciationservice.adapters.client;

import jakarta.ws.rs.GET;
import jakarta.ws.rs.HeaderParam;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.MediaType;
import java.util.List;
import org.eclipse.microprofile.config.ConfigProvider;
import org.eclipse.microprofile.rest.client.annotation.ClientHeaderParam;
import org.eclipse.microprofile.rest.client.inject.RegisterRestClient;

/** The operation of the Asset Register's integration specification that lists the asset categories (3.3). */
@RegisterRestClient(configKey = "asset-register")
@Path("/v1")
@ClientHeaderParam(name = "Authorization", value = "{bearer}")
public interface AssetRegisterApi {

    /** The list of categories, the same for every legal entity (`asset-register` CAP-7). */
    @GET
    @Path("/asset-categories")
    @Produces(MediaType.APPLICATION_JSON)
    CategoriesResponse categories(@HeaderParam("X-Correlation-Id") String correlationId);

    /** The read-only token of the service for the register, injected from a Kubernetes secret (SEC-002, SEC-008). */
    // Assumption Q6: the token is read from configuration (a secret) as for the Fiscal Calendar, not obtained by the
    // client-credentials flow, which needs an OIDC client extension the Standards leave to the platform.
    default String bearer() {
        return "Bearer "
                + ConfigProvider.getConfig()
                        .getOptionalValue("depreciation.asset-register.token", String.class)
                        .orElse("");
    }

    /** The categories as the register answers them. */
    record CategoriesResponse(List<CategoryResponse> items) {}

    /** One category; the name is not needed. */
    record CategoryResponse(String categoryCode) {}
}
