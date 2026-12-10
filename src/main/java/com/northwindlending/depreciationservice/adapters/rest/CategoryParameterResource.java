package com.northwindlending.depreciationservice.adapters.rest;

import com.northwindlending.depreciationservice.application.ApproveCategoryParameters;
import com.northwindlending.depreciationservice.application.Caller;
import com.northwindlending.depreciationservice.application.GetCategoryParameterVersion;
import com.northwindlending.depreciationservice.application.ListCategoryParameterVersions;
import com.northwindlending.depreciationservice.application.ProposeCategoryParameters;
import com.northwindlending.depreciationservice.application.RejectCategoryParameters;
import com.northwindlending.depreciationservice.domain.CategoryParameters;
import com.northwindlending.depreciationservice.domain.CategoryParametersVersion;
import com.northwindlending.depreciationservice.domain.VersionState;
import jakarta.annotation.security.RolesAllowed;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import jakarta.ws.rs.Consumes;
import jakarta.ws.rs.DefaultValue;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.HeaderParam;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.PathParam;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.QueryParam;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.eclipse.microprofile.jwt.JsonWebToken;
import org.eclipse.microprofile.openapi.annotations.Operation;
import org.eclipse.microprofile.openapi.annotations.responses.APIResponse;

/**
 * The REST interface of the category parameters (INT-003, INT-004), matching {@code src/main/contracts/openapi.yaml}.
 * Each operation declares its roles (SEC-003, DEP-AD-007); the legal entity of each record is checked by the use case
 * (SEC-006).
 */
@Path("/v1/category-parameter-versions")
@Produces(MediaType.APPLICATION_JSON)
public class CategoryParameterResource {

    private static final String ACCOUNTANT = "depreciation-accountant";
    private static final String SUPERVISOR = "depreciation-supervisor";
    private static final String AUDITOR = "depreciation-auditor";

    /** A page of versions as the Contract's {@code CategoryParametersVersionPage} has it. */
    public record VersionPageResponse(
            List<CategoryParametersVersionResponse> items, int page, int size, long totalItems) {}

    private final ListCategoryParameterVersions listVersions;
    private final GetCategoryParameterVersion getVersion;
    private final ProposeCategoryParameters proposeParameters;
    private final ApproveCategoryParameters approveParameters;
    private final RejectCategoryParameters rejectParameters;
    private final JsonWebToken token;

    CategoryParameterResource(
            ListCategoryParameterVersions listVersions,
            GetCategoryParameterVersion getVersion,
            ProposeCategoryParameters proposeParameters,
            ApproveCategoryParameters approveParameters,
            RejectCategoryParameters rejectParameters,
            JsonWebToken token) {
        this.listVersions = listVersions;
        this.getVersion = getVersion;
        this.proposeParameters = proposeParameters;
        this.approveParameters = approveParameters;
        this.rejectParameters = rejectParameters;
        this.token = token;
    }

    @GET
    @RolesAllowed({ACCOUNTANT, SUPERVISOR, AUDITOR})
    @Operation(
            operationId = "listCategoryParameterVersions",
            summary = "List the category parameters of a legal entity with their versions")
    @APIResponse(responseCode = "200", description = "A page of versions.")
    @APIResponse(responseCode = "400", description = "The request is invalid.")
    @APIResponse(responseCode = "401", description = "The bearer token is missing or invalid.")
    @APIResponse(responseCode = "403", description = "The caller lacks the role, or the legal entity.")
    public Response list(
            @QueryParam("legalEntityId") @NotNull @Pattern(regexp = "^LE[0-9]{2}$") String legalEntityId,
            @QueryParam("categoryCode") @Size(min = 1, max = 10) String categoryCode,
            @QueryParam("versionState") @Pattern(regexp = "^(PROPOSED|APPROVED|REJECTED)$") String versionState,
            @QueryParam("page") @DefaultValue("0") @Min(0) int page,
            @QueryParam("size") @DefaultValue("50") @Min(1) @Max(500) int size,
            @HeaderParam(RequestContext.CORRELATION_ID) String correlationId) {
        String correlation = RequestContext.correlationId(correlationId);
        ListCategoryParameterVersions.Versions found = listVersions.list(
                RequestContext.callerOf(token),
                legalEntityId,
                Optional.ofNullable(categoryCode),
                Optional.ofNullable(versionState).map(VersionState::valueOf),
                page,
                size);
        List<CategoryParametersVersionResponse> items = found.items().stream()
                .map(CategoryParametersVersionResponse::of)
                .toList();
        return Response.ok(new VersionPageResponse(items, page, size, found.totalItems()))
                .header(RequestContext.CORRELATION_ID, correlation)
                .build();
    }

    @POST
    @Consumes(MediaType.APPLICATION_JSON)
    @RolesAllowed({ACCOUNTANT, SUPERVISOR})
    @Operation(operationId = "proposeCategoryParameters", summary = "Propose a version of category parameters")
    @APIResponse(responseCode = "201", description = "The proposed version.")
    @APIResponse(responseCode = "400", description = "The request is invalid.")
    @APIResponse(responseCode = "401", description = "The bearer token is missing or invalid.")
    @APIResponse(responseCode = "403", description = "The caller lacks the role, or the legal entity.")
    @APIResponse(responseCode = "409", description = "A business rule refuses the proposal.")
    public Response propose(
            @Valid @NotNull CategoryParametersProposalRequest request,
            @HeaderParam(RequestContext.CORRELATION_ID) String correlationId) {
        String correlation = RequestContext.correlationId(correlationId);
        CategoryParameters parameters = CategoryParameters.ofText(
                request.method(),
                request.usefulLife(),
                request.decliningBalanceRate(),
                request.residualValuePercentage(),
                request.lowValueEligible());
        CategoryParametersVersion version = proposeParameters.propose(
                RequestContext.callerOf(token),
                new ProposeCategoryParameters.Proposal(
                        request.legalEntityId(),
                        request.categoryCode(),
                        request.validFrom(),
                        parameters,
                        request.reason()),
                correlation);
        return Response.status(Response.Status.CREATED)
                .entity(CategoryParametersVersionResponse.of(version))
                .header(RequestContext.CORRELATION_ID, correlation)
                .build();
    }

    @GET
    @Path("/{versionId}")
    @RolesAllowed({ACCOUNTANT, SUPERVISOR, AUDITOR})
    @Operation(operationId = "getCategoryParameterVersion", summary = "View one version of category parameters")
    @APIResponse(responseCode = "200", description = "The version.")
    @APIResponse(responseCode = "401", description = "The bearer token is missing or invalid.")
    @APIResponse(responseCode = "403", description = "The caller lacks the role.")
    @APIResponse(responseCode = "404", description = "No such version, or of a legal entity the caller may not see.")
    public Response get(
            @PathParam("versionId") UUID versionId, @HeaderParam(RequestContext.CORRELATION_ID) String correlationId) {
        String correlation = RequestContext.correlationId(correlationId);
        Caller caller = RequestContext.callerOf(token);
        return Response.ok(CategoryParametersVersionResponse.of(getVersion.get(caller, versionId)))
                .header(RequestContext.CORRELATION_ID, correlation)
                .build();
    }

    @POST
    @Path("/{versionId}/approve")
    @RolesAllowed(SUPERVISOR)
    @Operation(operationId = "approveCategoryParameters", summary = "Approve a proposed version of category parameters")
    @APIResponse(responseCode = "200", description = "The approved version.")
    @APIResponse(responseCode = "401", description = "The bearer token is missing or invalid.")
    @APIResponse(responseCode = "403", description = "The caller lacks the role.")
    @APIResponse(responseCode = "404", description = "No such version, or of a legal entity the caller may not see.")
    @APIResponse(responseCode = "409", description = "A business rule refuses the approval.")
    public Response approve(
            @PathParam("versionId") UUID versionId, @HeaderParam(RequestContext.CORRELATION_ID) String correlationId) {
        String correlation = RequestContext.correlationId(correlationId);
        CategoryParametersVersion approved =
                approveParameters.approve(RequestContext.callerOf(token), versionId, correlation);
        return Response.ok(CategoryParametersVersionResponse.of(approved))
                .header(RequestContext.CORRELATION_ID, correlation)
                .build();
    }

    @POST
    @Path("/{versionId}/reject")
    @Consumes(MediaType.APPLICATION_JSON)
    @RolesAllowed(SUPERVISOR)
    @Operation(operationId = "rejectCategoryParameters", summary = "Reject a proposed version of category parameters")
    @APIResponse(responseCode = "200", description = "The rejected version.")
    @APIResponse(responseCode = "400", description = "The request is invalid.")
    @APIResponse(responseCode = "401", description = "The bearer token is missing or invalid.")
    @APIResponse(responseCode = "403", description = "The caller lacks the role.")
    @APIResponse(responseCode = "404", description = "No such version, or of a legal entity the caller may not see.")
    @APIResponse(responseCode = "409", description = "A business rule refuses the rejection.")
    public Response reject(
            @PathParam("versionId") UUID versionId,
            @Valid @NotNull RejectionRequest request,
            @HeaderParam(RequestContext.CORRELATION_ID) String correlationId) {
        String correlation = RequestContext.correlationId(correlationId);
        CategoryParametersVersion rejected =
                rejectParameters.reject(RequestContext.callerOf(token), versionId, request.reason(), correlation);
        return Response.ok(CategoryParametersVersionResponse.of(rejected))
                .header(RequestContext.CORRELATION_ID, correlation)
                .build();
    }
}
