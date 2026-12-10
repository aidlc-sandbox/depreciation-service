package com.northwindlending.depreciationservice.adapters.rest;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.northwindlending.depreciationservice.domain.DomainException;
import com.northwindlending.depreciationservice.domain.FourEyesException;
import com.northwindlending.depreciationservice.domain.InvalidValueException;
import com.northwindlending.depreciationservice.domain.LegalEntityNotAuthorisedException;
import com.northwindlending.depreciationservice.domain.NotFoundException;
import com.northwindlending.devkit.errormodel.FieldError;
import com.northwindlending.devkit.errormodel.Problem;
import jakarta.ws.rs.core.Response;
import jakarta.ws.rs.core.UriInfo;
import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Proxy;
import java.net.URI;
import java.util.List;
import org.junit.jupiter.api.Test;

class DomainExceptionMapperTest {

    static class LimitExceeded extends DomainException {
        LimitExceeded() {
            super("LIMIT_EXCEEDED", "The limit is exceeded.");
        }
    }

    static class AssetNotFound extends NotFoundException {
        AssetNotFound() {
            super("ASSET_NOT_FOUND", "No asset has the identifier 7.");
        }
    }

    static class InvalidLife extends InvalidValueException {
        InvalidLife() {
            super("LIFE_INVALID", "usefulLife", "The useful life is not positive.");
        }
    }

    @Test
    void shouldAnswer422WithTheErrorCodeWhenARuleHasNoMappingOfItsOwn() {
        Problem problem = DomainExceptionMapper.problemOf(new LimitExceeded());

        assertEquals(422, problem.status());
        assertEquals(
                "https://problems.northwind-lending.example/limit-exceeded",
                problem.type().toString());
        assertEquals("The limit is exceeded.", problem.detail());
    }

    @Test
    void shouldAnswer404WithTheErrorCodeWhenSomethingIsNotFound() {
        Problem problem = DomainExceptionMapper.problemOf(new AssetNotFound());

        assertEquals(404, problem.status());
        assertEquals(
                "https://problems.northwind-lending.example/asset-not-found",
                problem.type().toString());
        assertEquals("No asset has the identifier 7.", problem.detail());
    }

    @Test
    void shouldAnswer400NamingTheFailingFieldWhenAValueIsInvalid() {
        Problem problem = DomainExceptionMapper.problemOf(new InvalidLife());
        FieldError error = new FieldError("usefulLife", "The useful life is not positive.");

        assertEquals(400, problem.status());
        assertEquals(List.of(error), problem.errors());
    }

    @Test
    void shouldAnswer403WithTheErrorCodeWhenAccessIsDenied_DEP_BR_002() {
        Problem problem = DomainExceptionMapper.problemOf(new LegalEntityNotAuthorisedException("LE02"));

        assertEquals(403, problem.status());
        assertEquals(
                "https://problems.northwind-lending.example/legal-entity-not-authorised",
                problem.type().toString());
    }

    @Test
    void shouldAnswer409WithTheRuleKindInTheTypeWhenTheStateOfTheObjectRefusesTheCommand_DEP_BR_003() {
        Problem problem = DomainExceptionMapper.problemOf(new FourEyesException());

        assertEquals(409, problem.status());
        assertEquals(
                "https://problems.northwind-lending.example/four-eyes",
                problem.type().toString());
    }

    @Test
    void shouldAnswerWithTheProblemAsEntityAndTheRequestPathAsInstance() {
        DomainExceptionMapper mapper = new DomainExceptionMapper();
        mapper.uri = requestTo("https://service.example/v1/assets/7?full=true");

        Response response = mapper.toResponse(new AssetNotFound());

        assertEquals(404, response.getStatus());
        assertEquals(Problem.MEDIA_TYPE, response.getMediaType().toString());
        assertEquals(URI.create("/v1/assets/7"), ((Problem) response.getEntity()).instance());
    }

    private static UriInfo requestTo(String uri) {
        InvocationHandler handler = (proxy, method, args) -> {
            if (method.getName().equals("getRequestUri")) {
                return URI.create(uri);
            }
            throw new UnsupportedOperationException(method.getName());
        };
        ClassLoader loader = UriInfo.class.getClassLoader();
        return (UriInfo) Proxy.newProxyInstance(loader, new Class<?>[] {UriInfo.class}, handler);
    }
}
