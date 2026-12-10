package com.northwindlending.depreciationservice.adapters.rest;

import com.northwindlending.depreciationservice.application.ImportMigratedCategoryParameters;
import jakarta.annotation.security.RolesAllowed;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import jakarta.ws.rs.Consumes;
import jakarta.ws.rs.HeaderParam;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import org.eclipse.microprofile.jwt.JsonWebToken;
import org.eclipse.microprofile.openapi.annotations.Operation;
import org.eclipse.microprofile.openapi.annotations.responses.APIResponse;

/**
 * The cut-over load of the category parameters (DEP-AD-012), matching {@code src/main/contracts/openapi.yaml}. Only the
 * technical role of the migration reaches it (SEC-003, SEC-004).
 */
@Path("/v1/migrated-category-parameter-versions")
@Produces(MediaType.APPLICATION_JSON)
public class MigratedCategoryParametersResource {

    /** A record of the load, as the Contract's {@code MigratedCategoryParameters} has it. */
    public record MigratedRecordRequest(
            @NotNull @Pattern(regexp = "^LE[0-9]{2}$") String legalEntityId,
            @NotNull @Size(min = 1, max = 10) String categoryCode,
            @NotNull LocalDate validFrom,
            @NotNull String method,
            BigDecimal usefulLife,
            String decliningBalanceRate,
            @NotNull String residualValuePercentage,
            @NotNull Boolean lowValueEligible) {}

    /** The result per chunk, as the Contract's {@code ImportResult} has it. */
    public record ImportResultResponse(int accepted, List<RefusalResponse> refused) {}

    /** A record that was refused: its position, its key and the reason. */
    public record RefusalResponse(int index, String key, String reason) {}

    private final ImportMigratedCategoryParameters importParameters;
    private final JsonWebToken token;

    MigratedCategoryParametersResource(ImportMigratedCategoryParameters importParameters, JsonWebToken token) {
        this.importParameters = importParameters;
        this.token = token;
    }

    @POST
    @Consumes(MediaType.APPLICATION_JSON)
    @RolesAllowed("depreciation-migrator")
    @Operation(
            operationId = "importMigratedCategoryParameters",
            summary = "Import the category parameters in force at cut-over")
    @APIResponse(responseCode = "200", description = "The result per record.")
    @APIResponse(responseCode = "400", description = "The request is invalid.")
    @APIResponse(responseCode = "401", description = "The bearer token is missing or invalid.")
    @APIResponse(responseCode = "403", description = "The caller lacks the role.")
    public Response load(
            @NotNull @Size(min = 1, max = 1000) List<@Valid @NotNull MigratedRecordRequest> records,
            @HeaderParam(RequestContext.CORRELATION_ID) String correlationId) {
        String correlation = RequestContext.correlationId(correlationId);
        List<ImportMigratedCategoryParameters.Record> loaded = records.stream()
                .map(record -> new ImportMigratedCategoryParameters.Record(
                        record.legalEntityId(),
                        record.categoryCode(),
                        record.validFrom(),
                        record.method(),
                        record.usefulLife(),
                        record.decliningBalanceRate(),
                        record.residualValuePercentage(),
                        record.lowValueEligible()))
                .toList();
        ImportMigratedCategoryParameters.Result result = importParameters.load(token.getSubject(), loaded, correlation);
        return Response.ok(new ImportResultResponse(
                        result.accepted(),
                        result.refused().stream()
                                .map(refusal -> new RefusalResponse(refusal.index(), refusal.key(), refusal.reason()))
                                .toList()))
                .header(RequestContext.CORRELATION_ID, correlation)
                .build();
    }
}
