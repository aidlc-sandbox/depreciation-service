package com.northwindlending.depreciationservice.adapters.rest;

import com.northwindlending.depreciationservice.application.GetProfile;
import com.northwindlending.depreciationservice.application.GetProfileSchedule;
import com.northwindlending.depreciationservice.application.ListProfileNotices;
import com.northwindlending.depreciationservice.application.ListProfiles;
import com.northwindlending.depreciationservice.domain.DepreciationMethod;
import com.northwindlending.depreciationservice.domain.NoticeRepository.NoticePage;
import com.northwindlending.depreciationservice.domain.PeriodRef;
import com.northwindlending.depreciationservice.domain.ProfileRepository.Filter;
import com.northwindlending.depreciationservice.domain.ProfileRepository.ProfilePage;
import com.northwindlending.depreciationservice.domain.ProfileState;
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
import jakarta.ws.rs.PathParam;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.QueryParam;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;
import java.util.EnumSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import org.eclipse.microprofile.jwt.JsonWebToken;
import org.eclipse.microprofile.openapi.annotations.Operation;
import org.eclipse.microprofile.openapi.annotations.responses.APIResponse;

/**
 * The REST interface of the depreciation profiles (INT-003, INT-004), matching {@code src/main/contracts/openapi.yaml}.
 * Every role of DEP-3.1 may read (DEP-UF-01, DEP-BR-001, DEP-BR-004); the legal entity of each record is checked by the
 * use case (DEP-BR-002, SEC-006).
 */
@Path("/v1/profiles")
@Produces(MediaType.APPLICATION_JSON)
public class ProfileResource {

    private static final String ACCOUNTANT = "depreciation-accountant";
    private static final String SUPERVISOR = "depreciation-supervisor";
    private static final String AUDITOR = "depreciation-auditor";
    private static final String PERIOD = "^[0-9]{4}-P(0[1-9]|1[0-3])$";

    private final ListProfiles listProfiles;
    private final GetProfile getProfile;
    private final GetProfileSchedule getSchedule;
    private final ListProfileNotices listNotices;
    private final JsonWebToken token;

    ProfileResource(
            ListProfiles listProfiles,
            GetProfile getProfile,
            GetProfileSchedule getSchedule,
            ListProfileNotices listNotices,
            JsonWebToken token) {
        this.listProfiles = listProfiles;
        this.getProfile = getProfile;
        this.getSchedule = getSchedule;
        this.listNotices = listNotices;
        this.token = token;
    }

    // Assumption Q13: only the JSON answer is served; the CSV and PDF exports of the profile list belong to the story
    // of
    // the export, as the audit trail's do.
    @GET
    @RolesAllowed({ACCOUNTANT, SUPERVISOR, AUDITOR})
    @Operation(operationId = "listProfiles", summary = "List the profiles of a legal entity")
    @APIResponse(responseCode = "200", description = "A page of profiles.")
    @APIResponse(responseCode = "400", description = "The request is invalid.")
    @APIResponse(responseCode = "401", description = "The bearer token is missing or invalid.")
    @APIResponse(responseCode = "403", description = "The caller lacks the role, or the legal entity.")
    public Response list(
            @QueryParam("legalEntityId") @NotNull @Pattern(regexp = "^LE[0-9]{2}$") String legalEntityId,
            @QueryParam("categoryCode") @Size(min = 1, max = 10) String categoryCode,
            @QueryParam("costCentre") @Size(min = 1, max = 50) String costCentre,
            @QueryParam("state")
                    List<
                                    @Pattern(
                                            regexp =
                                                    "^(PENDING|ACTIVE|SUSPENDED|HELD|FULLY_DEPRECIATED|NOT_DEPRECIATED|CLOSED)$")
                                    String>
                            states,
            @QueryParam("method") @Pattern(regexp = "^(SL|DB|NONE)$") String method,
            @QueryParam("inServicePeriod") @Pattern(regexp = PERIOD) String inServicePeriod,
            @QueryParam("assetId") @Pattern(regexp = "^FA-?[0-9]{0,8}$") String assetId,
            @QueryParam("page") @DefaultValue("0") @Min(0) int page,
            @QueryParam("size") @DefaultValue("50") @Min(1) @Max(500) int size,
            @HeaderParam(RequestContext.CORRELATION_ID) String correlationId) {
        String correlation = RequestContext.correlationId(correlationId);
        Set<ProfileState> wanted = EnumSet.noneOf(ProfileState.class);
        if (states != null) {
            states.forEach(state -> wanted.add(ProfileState.valueOf(state)));
        }
        Filter filter = new Filter(
                Optional.ofNullable(categoryCode),
                Optional.ofNullable(costCentre),
                wanted,
                Optional.ofNullable(method).map(DepreciationMethod::valueOf),
                Optional.ofNullable(inServicePeriod).map(PeriodRef::parse),
                Optional.ofNullable(assetId).map(ProfileResource::leadingPartOfAssetId));
        ProfilePage found = listProfiles.list(RequestContext.callerOf(token), legalEntityId, filter, page, size);
        List<ProfileResponse> items = found.items().stream()
                .map(profile -> ProfileResponse.of(profile, null))
                .toList();
        return Response.ok(new ProfilePageResponse(items, page, size, found.totalItems()))
                .header(RequestContext.CORRELATION_ID, correlation)
                .build();
    }

    @GET
    @Path("/{assetId}")
    @RolesAllowed({ACCOUNTANT, SUPERVISOR, AUDITOR})
    @Operation(operationId = "getProfile", summary = "View one profile, now or as at the end of a past period")
    @APIResponse(responseCode = "200", description = "The profile.")
    @APIResponse(responseCode = "401", description = "The bearer token is missing or invalid.")
    @APIResponse(responseCode = "403", description = "The caller lacks the role.")
    @APIResponse(responseCode = "404", description = "No such profile, or not of a legal entity of the caller.")
    public Response get(
            @PathParam("assetId") String assetId,
            @QueryParam("asAtPeriod") String asAtPeriod,
            @HeaderParam(RequestContext.CORRELATION_ID) String correlationId) {
        // Assumption Q7: no run has posted yet in this story, so a profile as after the run of a past period has the
        // same values as now; a well-formed asAtPeriod is echoed and a malformed one is ignored, since the Contract of
        // getProfile has no 400.
        String asAt = asAtPeriod != null && asAtPeriod.matches(PERIOD) ? asAtPeriod : null;
        String correlation = RequestContext.correlationId(correlationId);
        return Response.ok(ProfileResponse.of(getProfile.get(RequestContext.callerOf(token), assetId), asAt))
                .header(RequestContext.CORRELATION_ID, correlation)
                .build();
    }

    // Assumption Q2: only the JSON answer is served; the CSV and PDF exports of the schedule belong to the story of the
    // export (DEP-BR-110), as those of the profile list do.
    @GET
    @Path("/{assetId}/schedule")
    @RolesAllowed({ACCOUNTANT, SUPERVISOR, AUDITOR})
    @Operation(operationId = "getProfileSchedule", summary = "View the schedule of a profile")
    @APIResponse(responseCode = "200", description = "The schedule, year by year.")
    @APIResponse(responseCode = "401", description = "The bearer token is missing or invalid.")
    @APIResponse(responseCode = "403", description = "The caller lacks the role.")
    @APIResponse(responseCode = "404", description = "No such profile, or not of a legal entity of the caller.")
    public Response schedule(
            @PathParam("assetId") String assetId, @HeaderParam(RequestContext.CORRELATION_ID) String correlationId) {
        String correlation = RequestContext.correlationId(correlationId);
        GetProfileSchedule.Result found = getSchedule.get(RequestContext.callerOf(token), assetId);
        return Response.ok(ScheduleResponse.of(
                        found.profile().assetId(), found.profile().currency(), found.schedule()))
                .header(RequestContext.CORRELATION_ID, correlation)
                .build();
    }

    @GET
    @Path("/{assetId}/notices")
    @RolesAllowed({ACCOUNTANT, SUPERVISOR, AUDITOR})
    @Operation(operationId = "listProfileNotices", summary = "View the notices received for a profile")
    @APIResponse(responseCode = "200", description = "A page of notices, latest first.")
    @APIResponse(responseCode = "401", description = "The bearer token is missing or invalid.")
    @APIResponse(responseCode = "403", description = "The caller lacks the role.")
    @APIResponse(responseCode = "404", description = "No such profile, or not of a legal entity of the caller.")
    public Response notices(
            @PathParam("assetId") String assetId,
            @QueryParam("page") @DefaultValue("0") @Min(0) int page,
            @QueryParam("size") @DefaultValue("50") @Min(1) @Max(500) int size,
            @HeaderParam(RequestContext.CORRELATION_ID) String correlationId) {
        String correlation = RequestContext.correlationId(correlationId);
        NoticePage found = listNotices.list(RequestContext.callerOf(token), assetId, page, size);
        List<NoticeResponse> items =
                found.items().stream().map(NoticeResponse::of).toList();
        return Response.ok(new NoticeResponse.Page(items, page, size, found.totalItems()))
                .header(RequestContext.CORRELATION_ID, correlation)
                .build();
    }

    /** The leading part of an asset identifier, which may be written without its dash (DEP-3.2 search). */
    private static String leadingPartOfAssetId(String text) {
        if (text.startsWith("FA") && text.length() > 2 && text.charAt(2) != '-') {
            return "FA-" + text.substring(2);
        }
        return text;
    }
}
