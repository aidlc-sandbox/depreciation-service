package com.northwindlending.depreciationservice.adapters.client;

import com.fasterxml.jackson.annotation.JsonAlias;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.HeaderParam;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.PathParam;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.QueryParam;
import jakarta.ws.rs.core.MediaType;
import java.time.LocalDate;
import java.util.List;
import org.eclipse.microprofile.config.ConfigProvider;
import org.eclipse.microprofile.rest.client.annotation.ClientHeaderParam;
import org.eclipse.microprofile.rest.client.inject.RegisterRestClient;

/** The operation of the Fiscal Calendar's integration specification that returns a fiscal year with its periods. */
@RegisterRestClient(configKey = "fiscal-calendar")
@Path("/v1/legal-entities")
@ClientHeaderParam(name = "Authorization", value = "{bearer}")
public interface FiscalCalendarApi {

    /** The fiscal year of a legal entity, with its periods in ascending number (`fiscal-calendar` CAP-1). */
    @GET
    @Path("/{legalEntityId}/fiscal-years/{fiscalYear}")
    @Produces(MediaType.APPLICATION_JSON)
    FiscalYearResponse fiscalYear(
            @PathParam("legalEntityId") String legalEntityId,
            @PathParam("fiscalYear") int fiscalYear,
            @HeaderParam("X-Correlation-Id") String correlationId);

    /**
     * The periods of a legal entity that have one of the statuses, over every generated fiscal year, period 13 included
     * (`fiscal-calendar` integration specification 3.2, "periods by status").
     */
    @GET
    @Path("/{legalEntityId}/fiscal-periods")
    @Produces(MediaType.APPLICATION_JSON)
    PeriodsResponse periodsByStatus(
            @PathParam("legalEntityId") String legalEntityId,
            @QueryParam("status") List<String> statuses,
            @HeaderParam("X-Correlation-Id") String correlationId);

    /** The read-only token of the service for the calendar, injected from a Kubernetes secret (SEC-002, SEC-008). */
    // Assumption Q3: the token is read from configuration (a secret), not obtained by the client-credentials flow,
    // which needs an OIDC client extension and an identity provider the Standards leave to the platform.
    default String bearer() {
        return "Bearer "
                + ConfigProvider.getConfig()
                        .getOptionalValue("depreciation.fiscal-calendar.token", String.class)
                        .orElse("");
    }

    /** The fiscal year as the calendar answers it; fields the service does not need are ignored. */
    record FiscalYearResponse(String legalEntityId, int fiscalYear, List<PeriodResponse> periods) {}

    /** The periods of a query by status. */
    record PeriodsResponse(List<PeriodByStatus> items) {}

    /** One period of a query by status; fields the service does not need are ignored. */
    record PeriodByStatus(int fiscalYear, int periodNumber, LocalDate startDate, LocalDate endDate, String status) {}

    /** One period of the fiscal year as the calendar answers it. */
    record PeriodResponse(
            @JsonAlias("period") int periodNumber, LocalDate startDate, LocalDate endDate, String status) {}
}
