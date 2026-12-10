package com.northwindlending.depreciationservice.adapters.rest;

import com.northwindlending.depreciationservice.application.ApproveAccountMapping;
import com.northwindlending.depreciationservice.application.GetAccountMappingVersion;
import com.northwindlending.depreciationservice.application.ListAccountMappingVersions;
import com.northwindlending.depreciationservice.application.ProposeAccountMapping;
import com.northwindlending.depreciationservice.application.RejectAccountMapping;
import com.northwindlending.depreciationservice.domain.AccountMappingVersion;
import com.northwindlending.depreciationservice.domain.MappedAccounts;
import com.northwindlending.depreciationservice.domain.PeriodRef;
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
 * The REST interface of the account mapping (INT-003, INT-004), matching {@code src/main/contracts/openapi.yaml}. Each
 * operation declares its roles (SEC-003, DEP-AD-007); the legal entity of each record is checked by the use case
 * (SEC-006).
 */
@Path("/v1/account-mapping-versions")
@Produces(MediaType.APPLICATION_JSON)
public class AccountMappingResource {

    private static final String ACCOUNTANT = "depreciation-accountant";
    private static final String SUPERVISOR = "depreciation-supervisor";
    private static final String AUDITOR = "depreciation-auditor";

    /** A page of versions as the Contract's {@code AccountMappingVersionPage} has it. */
    public record VersionPageResponse(List<AccountMappingVersionResponse> items, int page, int size, long totalItems) {}

    private final ListAccountMappingVersions listVersions;
    private final GetAccountMappingVersion getVersion;
    private final ProposeAccountMapping proposeMapping;
    private final ApproveAccountMapping approveMapping;
    private final RejectAccountMapping rejectMapping;
    private final JsonWebToken token;

    AccountMappingResource(
            ListAccountMappingVersions listVersions,
            GetAccountMappingVersion getVersion,
            ProposeAccountMapping proposeMapping,
            ApproveAccountMapping approveMapping,
            RejectAccountMapping rejectMapping,
            JsonWebToken token) {
        this.listVersions = listVersions;
        this.getVersion = getVersion;
        this.proposeMapping = proposeMapping;
        this.approveMapping = approveMapping;
        this.rejectMapping = rejectMapping;
        this.token = token;
    }

    @GET
    @RolesAllowed({ACCOUNTANT, SUPERVISOR, AUDITOR})
    @Operation(
            operationId = "listAccountMappingVersions",
            summary = "List the category account mapping of a legal entity with its versions")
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
        ListAccountMappingVersions.Versions found = listVersions.list(
                RequestContext.callerOf(token),
                legalEntityId,
                Optional.ofNullable(categoryCode),
                Optional.ofNullable(versionState).map(VersionState::valueOf),
                page,
                size);
        List<AccountMappingVersionResponse> items =
                found.items().stream().map(AccountMappingVersionResponse::of).toList();
        return Response.ok(new VersionPageResponse(items, page, size, found.totalItems()))
                .header(RequestContext.CORRELATION_ID, correlation)
                .build();
    }

    @POST
    @Consumes(MediaType.APPLICATION_JSON)
    @RolesAllowed({ACCOUNTANT, SUPERVISOR})
    @Operation(
            operationId = "proposeAccountMapping",
            summary = "Propose a version of the account mapping of a category")
    @APIResponse(responseCode = "201", description = "The proposed version.")
    @APIResponse(responseCode = "400", description = "The request is invalid.")
    @APIResponse(responseCode = "401", description = "The bearer token is missing or invalid.")
    @APIResponse(responseCode = "403", description = "The caller lacks the role, or the legal entity.")
    @APIResponse(responseCode = "409", description = "A business rule refuses the proposal.")
    public Response propose(
            @Valid @NotNull AccountMappingProposalRequest request,
            @HeaderParam(RequestContext.CORRELATION_ID) String correlationId) {
        String correlation = RequestContext.correlationId(correlationId);
        AccountMappingVersion version = proposeMapping.propose(
                RequestContext.callerOf(token),
                new ProposeAccountMapping.Proposal(
                        request.legalEntityId(),
                        request.categoryCode(),
                        PeriodRef.parse(request.validFromPeriod()),
                        new MappedAccounts(
                                request.depreciationExpenseAccount(),
                                request.accumulatedDepreciationAccount(),
                                request.disposalClearingAccount()),
                        request.reason()),
                correlation);
        return Response.status(Response.Status.CREATED)
                .entity(AccountMappingVersionResponse.of(version))
                .header(RequestContext.CORRELATION_ID, correlation)
                .build();
    }

    @GET
    @Path("/{versionId}")
    @RolesAllowed({ACCOUNTANT, SUPERVISOR, AUDITOR})
    @Operation(operationId = "getAccountMappingVersion", summary = "View one version of the account mapping")
    @APIResponse(responseCode = "200", description = "The version.")
    @APIResponse(responseCode = "401", description = "The bearer token is missing or invalid.")
    @APIResponse(responseCode = "403", description = "The caller lacks the role.")
    @APIResponse(responseCode = "404", description = "No such version, or of a legal entity the caller may not see.")
    public Response get(
            @PathParam("versionId") UUID versionId, @HeaderParam(RequestContext.CORRELATION_ID) String correlationId) {
        String correlation = RequestContext.correlationId(correlationId);
        AccountMappingVersion version = getVersion.get(RequestContext.callerOf(token), versionId);
        return Response.ok(AccountMappingVersionResponse.of(version))
                .header(RequestContext.CORRELATION_ID, correlation)
                .build();
    }

    @POST
    @Path("/{versionId}/approve")
    @RolesAllowed(SUPERVISOR)
    @Operation(operationId = "approveAccountMapping", summary = "Approve a proposed version of the account mapping")
    @APIResponse(responseCode = "200", description = "The approved version.")
    @APIResponse(responseCode = "401", description = "The bearer token is missing or invalid.")
    @APIResponse(responseCode = "403", description = "The caller lacks the role.")
    @APIResponse(responseCode = "404", description = "No such version, or of a legal entity the caller may not see.")
    @APIResponse(responseCode = "409", description = "A business rule refuses the approval.")
    public Response approve(
            @PathParam("versionId") UUID versionId, @HeaderParam(RequestContext.CORRELATION_ID) String correlationId) {
        String correlation = RequestContext.correlationId(correlationId);
        AccountMappingVersion approved = approveMapping.approve(RequestContext.callerOf(token), versionId, correlation);
        return Response.ok(AccountMappingVersionResponse.of(approved))
                .header(RequestContext.CORRELATION_ID, correlation)
                .build();
    }

    @POST
    @Path("/{versionId}/reject")
    @Consumes(MediaType.APPLICATION_JSON)
    @RolesAllowed(SUPERVISOR)
    @Operation(operationId = "rejectAccountMapping", summary = "Reject a proposed version of the account mapping")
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
        AccountMappingVersion rejected =
                rejectMapping.reject(RequestContext.callerOf(token), versionId, request.reason(), correlation);
        return Response.ok(AccountMappingVersionResponse.of(rejected))
                .header(RequestContext.CORRELATION_ID, correlation)
                .build();
    }
}
