package com.northwindlending.depreciationservice.adapters.rest;

import com.northwindlending.depreciationservice.application.ListAuditRecords;
import com.northwindlending.depreciationservice.domain.AuditRecords;
import com.northwindlending.depreciationservice.domain.AuditRecords.RecordPage;
import com.northwindlending.depreciationservice.domain.InvalidAuditFilterException;
import jakarta.annotation.security.RolesAllowed;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import jakarta.ws.rs.DefaultValue;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.HeaderParam;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.QueryParam;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.format.DateTimeParseException;
import java.util.List;
import java.util.Optional;
import org.eclipse.microprofile.jwt.JsonWebToken;
import org.eclipse.microprofile.openapi.annotations.Operation;
import org.eclipse.microprofile.openapi.annotations.responses.APIResponse;

/**
 * The REST interface of the audit trail (INT-003, INT-004), matching src/main/contracts/openapi.yaml. It is read only:
 * no operation adds, changes or deletes a record (DEP-BR-118, DEP-BR-004). Every role may read it (DEP-UF-12), for its
 * own legal entities (SEC-006).
 */
// Assumption Q1: only the JSON answer is served; the CSV and PDF answers the Contract lists belong to the export of
// DEP-BR-110, which the story leaves to DEP-E07.
@Path("/v1/audit-records")
@Produces(MediaType.APPLICATION_JSON)
public class AuditRecordResource {

    private static final String ACCOUNTANT = "depreciation-accountant";
    private static final String SUPERVISOR = "depreciation-supervisor";
    private static final String AUDITOR = "depreciation-auditor";
    private static final String OBJECT_TYPES =
            "^(PROFILE|CATEGORY_PARAMETERS|ACCOUNT_MAPPING|CHANGE_IN_ESTIMATE|RUN|NOTICE|PROJECTION|EXPORT)$";

    /** A page of records as the Contract's AuditRecordPage has it. */
    public record RecordPageResponse(List<AuditRecordResponse> items, int page, int size, long totalItems) {}

    private final ListAuditRecords listRecords;
    private final JsonWebToken token;

    AuditRecordResource(ListAuditRecords listRecords, JsonWebToken token) {
        this.listRecords = listRecords;
        this.token = token;
    }

    @GET
    @RolesAllowed({ACCOUNTANT, SUPERVISOR, AUDITOR})
    @Operation(operationId = "listAuditRecords", summary = "View the audit trail")
    @APIResponse(responseCode = "200", description = "A page of audit records, latest first.")
    @APIResponse(responseCode = "400", description = "The request is invalid.")
    @APIResponse(responseCode = "401", description = "The bearer token is missing or invalid.")
    @APIResponse(responseCode = "403", description = "The caller lacks the role, or the legal entity.")
    public Response list(
            @QueryParam("legalEntityId") @NotNull @Pattern(regexp = "^LE[0-9]{2}$") String legalEntityId,
            @QueryParam("objectType") @Pattern(regexp = OBJECT_TYPES) String objectType,
            @QueryParam("objectId") @Size(min = 1, max = 100) String objectId,
            @QueryParam("userId") @Size(min = 1, max = 100) String userId,
            @QueryParam("function") @Size(min = 1, max = 100) String function,
            @QueryParam("from") String from,
            @QueryParam("to") String to,
            @QueryParam("page") @DefaultValue("0") @Min(0) int page,
            @QueryParam("size") @DefaultValue("50") @Min(1) @Max(500) int size,
            @HeaderParam(RequestContext.CORRELATION_ID) String correlationId) {
        String correlation = RequestContext.correlationId(correlationId);
        RecordPage found = listRecords.list(
                RequestContext.callerOf(token),
                legalEntityId,
                new AuditRecords.Filter(
                        Optional.ofNullable(objectType),
                        Optional.ofNullable(objectId),
                        Optional.ofNullable(userId),
                        Optional.ofNullable(function),
                        instant("from", from),
                        instant("to", to)),
                page,
                size);
        List<AuditRecordResponse> items =
                found.items().stream().map(AuditRecordResponse::of).toList();
        return Response.ok(new RecordPageResponse(items, page, size, found.totalItems()))
                .header(RequestContext.CORRELATION_ID, correlation)
                .build();
    }

    /** A date-time with its offset, as the user's local time reaches the service (DEP-BR-123), as an instant. */
    private static Optional<Instant> instant(String field, String value) {
        if (value == null) {
            return Optional.empty();
        }
        try {
            return Optional.of(OffsetDateTime.parse(value).toInstant());
        } catch (DateTimeParseException e) {
            throw new InvalidAuditFilterException(
                    field, "Not a date-time with an offset, such as 2024-05-01T00:00:00Z");
        }
    }
}
