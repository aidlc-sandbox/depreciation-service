package com.northwindlending.depreciationservice.adapters.rest;

import com.northwindlending.devkit.errormodel.FieldError;
import com.northwindlending.devkit.errormodel.Problem;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.ConstraintViolationException;
import jakarta.validation.Path;
import jakarta.ws.rs.core.Context;
import jakarta.ws.rs.core.Response;
import jakarta.ws.rs.core.UriInfo;
import jakarta.ws.rs.ext.ExceptionMapper;
import jakarta.ws.rs.ext.Provider;
import java.net.URI;
import java.util.Comparator;
import java.util.List;

/** Answers the violations of the Bean Validation constraints of a request with a validation problem (SEC-007). */
@Provider
public class ConstraintViolationMapper implements ExceptionMapper<ConstraintViolationException> {

    @Context
    UriInfo uri;

    @Override
    public Response toResponse(ConstraintViolationException exception) {
        List<FieldError> errors = exception.getConstraintViolations().stream()
                .sorted(Comparator.comparing(
                        violation -> violation.getPropertyPath().toString()))
                .map(ConstraintViolationMapper::fieldErrorOf)
                .toList();
        Problem problem = Problem.validation("The request is not valid.", errors)
                .withInstance(URI.create(uri.getRequestUri().getRawPath()));
        return Response.status(problem.status())
                .type(Problem.MEDIA_TYPE)
                .entity(problem)
                .build();
    }

    private static FieldError fieldErrorOf(ConstraintViolation<?> violation) {
        String field = "request";
        for (Path.Node node : violation.getPropertyPath()) {
            field = node.getName();
        }
        return new FieldError(field, violation.getMessage());
    }
}
