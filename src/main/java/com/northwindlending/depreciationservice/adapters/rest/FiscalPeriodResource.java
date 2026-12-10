package com.northwindlending.depreciationservice.adapters.rest;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.northwindlending.depreciationservice.application.ListFiscalPeriods;
import com.northwindlending.depreciationservice.domain.FiscalPeriod;
import jakarta.annotation.security.RolesAllowed;
import jakarta.json.JsonArray;
import jakarta.json.JsonString;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.HeaderParam;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.QueryParam;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;
import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import org.eclipse.microprofile.jwt.JsonWebToken;
import org.eclipse.microprofile.openapi.annotations.Operation;
import org.eclipse.microprofile.openapi.annotations.responses.APIResponse;

/** The REST interface of the fiscal periods (INT-003, INT-004), matching {@code src/main/contracts/openapi.yaml}. */
@Path("/v1/fiscal-periods")
@Produces(MediaType.APPLICATION_JSON)
public class FiscalPeriodResource {

    /** The header that carries the identifier of the business operation (INT-007). */
    static final String CORRELATION_ID = "X-Correlation-Id";

    /** The claim of the token that lists the legal entities of the user (SEC-006). */
    static final String LEGAL_ENTITIES_CLAIM = "legalEntities";

    /** A period as the interface returns it: a calendar date has no time, and period 13 has no start date. */
    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record FiscalPeriodView(
            String legalEntityId, int fiscalYear, int period, LocalDate startDate, LocalDate endDate, String status) {

        static FiscalPeriodView of(FiscalPeriod period) {
            return new FiscalPeriodView(
                    period.legalEntityId(),
                    period.fiscalYear(),
                    period.number(),
                    period.startDate().orElse(null),
                    period.endDate(),
                    period.status().name());
        }
    }

    private final ListFiscalPeriods listFiscalPeriods;
    private final JsonWebToken token;

    FiscalPeriodResource(ListFiscalPeriods listFiscalPeriods, JsonWebToken token) {
        this.listFiscalPeriods = listFiscalPeriods;
        this.token = token;
    }

    @GET
    @RolesAllowed({"depreciation-accountant", "depreciation-supervisor", "depreciation-auditor"})
    @Operation(operationId = "listFiscalPeriods", summary = "View the fiscal periods of a legal entity")
    @APIResponse(responseCode = "200", description = "The periods of the fiscal year.")
    @APIResponse(responseCode = "400", description = "The request is invalid.")
    @APIResponse(responseCode = "401", description = "The bearer token is missing or invalid.")
    @APIResponse(responseCode = "403", description = "The caller lacks the role, or the legal entity.")
    public Response list(
            @QueryParam("legalEntityId") @NotNull @Pattern(regexp = "^LE[0-9]{2}$") String legalEntityId,
            @QueryParam("fiscalYear") @NotNull @Min(1900) @Max(9999) Integer fiscalYear,
            @HeaderParam(CORRELATION_ID) String correlationId) {
        // Assumption Q7: the 401 of a missing or invalid token keeps the body Quarkus gives it (empty), and a
        // calendar that cannot be reached answers 500: the Contract lists neither as a problem document, and no story
        // asks for more.
        String correlation = correlationId == null || correlationId.isBlank()
                ? UUID.randomUUID().toString()
                : correlationId;
        List<FiscalPeriodView> periods =
                listFiscalPeriods.list(legalEntityId, fiscalYear, legalEntitiesOfUser(), correlation).stream()
                        .map(FiscalPeriodView::of)
                        .toList();
        return Response.ok(periods).header(CORRELATION_ID, correlation).build();
    }

    private Set<String> legalEntitiesOfUser() {
        Object claim = token.getClaim(LEGAL_ENTITIES_CLAIM);
        if (claim instanceof JsonArray array) {
            return array.getValuesAs(JsonString.class).stream()
                    .map(JsonString::getString)
                    .collect(Collectors.toUnmodifiableSet());
        }
        if (claim instanceof Collection<?> values) {
            return values.stream().map(String::valueOf).collect(Collectors.toUnmodifiableSet());
        }
        return Set.of();
    }
}
