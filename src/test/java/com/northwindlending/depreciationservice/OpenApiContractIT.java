package com.northwindlending.depreciationservice;

import static io.restassured.RestAssured.given;
import static org.junit.jupiter.api.Assertions.assertEquals;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.dataformat.yaml.YAMLFactory;
import io.quarkus.test.junit.QuarkusTest;
import java.io.IOException;
import java.nio.file.Path;
import java.util.List;
import java.util.Locale;
import java.util.SortedMap;
import java.util.SortedSet;
import java.util.TreeMap;
import java.util.TreeSet;
import org.junit.jupiter.api.Test;

/**
 * The OpenAPI match (INT-001): every operation the running service serves at {@code /q/openapi} is an operation of the
 * approved Contract in {@code src/main/contracts/openapi.yaml}, with the same path, method, {@code operationId} and
 * response status codes. Declare each response with {@code @APIResponse} to match it. A service is built story by
 * story, so an operation of the Contract that no story has implemented yet is not served, and that is not a failure.
 */
@QuarkusTest
class OpenApiContractIT {

    private static final Path CONTRACT = Path.of("src/main/contracts/openapi.yaml");
    private static final List<String> METHODS =
            List.of("get", "put", "post", "delete", "options", "head", "patch", "trace");

    @Test
    void shouldServeOnlyOperationsOfTheContractAsTheContractDeclaresThem() throws IOException {
        SortedMap<String, String> contract =
                operations(new ObjectMapper(new YAMLFactory()).readTree(CONTRACT.toFile()));
        String served = given().queryParam("format", "json")
                .when()
                .get("/q/openapi")
                .then()
                .statusCode(200)
                .extract()
                .asString();

        SortedMap<String, String> expected = new TreeMap<>();
        SortedMap<String, String> actual = operations(new ObjectMapper().readTree(served));
        actual.keySet().forEach(operation -> expected.put(operation, contract.get(operation)));
        assertEquals(expected, actual);
    }

    /** Each operation, as its method and path, with its {@code operationId} and response status codes. */
    private static SortedMap<String, String> operations(JsonNode document) {
        SortedMap<String, String> operations = new TreeMap<>();
        document.path("paths").properties().forEach(path -> {
            for (String method : METHODS) {
                JsonNode operation = path.getValue().path(method);
                if (operation.isMissingNode()) {
                    continue;
                }
                SortedSet<String> statuses = new TreeSet<>();
                operation.path("responses").fieldNames().forEachRemaining(statuses::add);
                String key = method.toUpperCase(Locale.ROOT) + " " + path.getKey();
                operations.put(key, operation.path("operationId").asText() + " " + statuses);
            }
        });
        return operations;
    }
}
