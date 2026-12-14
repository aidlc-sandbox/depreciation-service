package com.northwindlending.depreciationservice.adapters.rest;

import com.northwindlending.depreciationservice.application.ListNoticeExceptions;
import com.northwindlending.depreciationservice.domain.ExceptionStatus;
import com.northwindlending.depreciationservice.domain.NoticeRepository.NoticePage;
import jakarta.annotation.security.RolesAllowed;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.ws.rs.DefaultValue;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.HeaderParam;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.QueryParam;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;
import java.util.List;
import java.util.Optional;
import org.eclipse.microprofile.jwt.JsonWebToken;
import org.eclipse.microprofile.openapi.annotations.Operation;
import org.eclipse.microprofile.openapi.annotations.responses.APIResponse;

/** The REST interface of the notices held or reported as exceptions (INT-003), matching the Contract. */
@Path("/v1/notice-exceptions")
@Produces(MediaType.APPLICATION_JSON)
public class NoticeExceptionResource {

    private final ListNoticeExceptions listExceptions;
    private final JsonWebToken token;

    NoticeExceptionResource(ListNoticeExceptions listExceptions, JsonWebToken token) {
        this.listExceptions = listExceptions;
        this.token = token;
    }

    @GET
    @RolesAllowed({"depreciation-accountant", "depreciation-supervisor", "depreciation-auditor"})
    @Operation(operationId = "listNoticeExceptions", summary = "List the notices held or reported as exceptions")
    @APIResponse(responseCode = "200", description = "A page of notice exceptions, oldest first.")
    @APIResponse(responseCode = "400", description = "The request is invalid.")
    @APIResponse(responseCode = "401", description = "The bearer token is missing or invalid.")
    @APIResponse(responseCode = "403", description = "The caller lacks the role, or the legal entity.")
    public Response list(
            @QueryParam("legalEntityId") @NotNull @Pattern(regexp = "^LE[0-9]{2}$") String legalEntityId,
            @QueryParam("status") @Pattern(regexp = "^(HELD|APPLIED|REPORTED)$") String status,
            @QueryParam("page") @DefaultValue("0") @Min(0) int page,
            @QueryParam("size") @DefaultValue("50") @Min(1) @Max(500) int size,
            @HeaderParam(RequestContext.CORRELATION_ID) String correlationId) {
        String correlation = RequestContext.correlationId(correlationId);
        NoticePage found = listExceptions.list(
                RequestContext.callerOf(token),
                legalEntityId,
                Optional.ofNullable(status).map(ExceptionStatus::valueOf),
                page,
                size);
        List<NoticeExceptionResponse> items =
                found.items().stream().map(NoticeExceptionResponse::of).toList();
        return Response.ok(new NoticeExceptionResponse.Page(items, page, size, found.totalItems()))
                .header(RequestContext.CORRELATION_ID, correlation)
                .build();
    }
}
