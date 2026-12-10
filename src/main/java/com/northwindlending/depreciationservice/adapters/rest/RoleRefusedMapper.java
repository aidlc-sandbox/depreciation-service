package com.northwindlending.depreciationservice.adapters.rest;

import com.northwindlending.devkit.errormodel.Problem;
import io.quarkus.security.ForbiddenException;
import jakarta.ws.rs.core.Context;
import jakarta.ws.rs.core.Response;
import jakarta.ws.rs.core.UriInfo;
import jakarta.ws.rs.ext.ExceptionMapper;
import jakarta.ws.rs.ext.Provider;
import java.net.URI;

/** Answers a caller who holds none of the roles of an operation with a 403 problem (SEC-003, INT-006). */
@Provider
public class RoleRefusedMapper implements ExceptionMapper<ForbiddenException> {

    @Context
    UriInfo uri;

    @Override
    public Response toResponse(ForbiddenException exception) {
        Problem problem = Problem.of("ROLE_NOT_HELD", "Forbidden", 403, "Your roles do not allow this operation.")
                .withInstance(URI.create(uri.getRequestUri().getRawPath()));
        return Response.status(problem.status())
                .type(Problem.MEDIA_TYPE)
                .entity(problem)
                .build();
    }
}
