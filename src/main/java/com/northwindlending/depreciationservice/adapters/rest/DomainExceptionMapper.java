package com.northwindlending.depreciationservice.adapters.rest;

import com.northwindlending.depreciationservice.domain.AccessDeniedException;
import com.northwindlending.depreciationservice.domain.ConflictException;
import com.northwindlending.depreciationservice.domain.DomainException;
import com.northwindlending.depreciationservice.domain.InvalidValueException;
import com.northwindlending.depreciationservice.domain.NotFoundException;
import com.northwindlending.devkit.errormodel.FieldError;
import com.northwindlending.devkit.errormodel.Problem;
import jakarta.ws.rs.core.Context;
import jakarta.ws.rs.core.Response;
import jakarta.ws.rs.core.UriInfo;
import jakarta.ws.rs.ext.ExceptionMapper;
import jakarta.ws.rs.ext.Provider;
import java.net.URI;
import java.util.List;

/** Turns every business rule violation into a problem details response of {@code error-model} (INT-006, COD-010). */
@Provider
public class DomainExceptionMapper implements ExceptionMapper<DomainException> {

    @Context
    UriInfo uri;

    @Override
    public Response toResponse(DomainException exception) {
        Problem problem =
                problemOf(exception).withInstance(URI.create(uri.getRequestUri().getRawPath()));
        return Response.status(problem.status())
                .type(Problem.MEDIA_TYPE)
                .entity(problem)
                .build();
    }

    static Problem problemOf(DomainException exception) {
        if (exception instanceof InvalidValueException invalid) {
            return Problem.validation(
                    "The request is not valid.", List.of(new FieldError(invalid.field(), invalid.getMessage())));
        }
        if (exception instanceof NotFoundException) {
            return Problem.of(exception.code(), "Not found", 404, exception.getMessage());
        }
        if (exception instanceof AccessDeniedException) {
            return Problem.of(exception.code(), "Forbidden", 403, exception.getMessage());
        }
        if (exception instanceof ConflictException) {
            return Problem.of(exception.code(), "Conflict", 409, exception.getMessage());
        }
        return Problem.of(exception.code(), "Business rule violated", 422, exception.getMessage());
    }
}
