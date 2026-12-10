package com.northwindlending.depreciationservice.adapters.rest;

import com.northwindlending.depreciationservice.application.Caller;
import jakarta.json.JsonArray;
import jakarta.json.JsonString;
import java.util.Collection;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import org.eclipse.microprofile.jwt.JsonWebToken;

/** What every operation takes from its request: the correlation identifier (INT-007) and the user of the token. */
final class RequestContext {

    /** The header that carries the identifier of the business operation (INT-007). */
    static final String CORRELATION_ID = "X-Correlation-Id";

    /** The claim of the token that lists the legal entities of the user (SEC-006). */
    static final String LEGAL_ENTITIES_CLAIM = "legalEntities";

    private RequestContext() {}

    /** The identifier the request carries, or a new one when it carries none. */
    static String correlationId(String header) {
        return header == null || header.isBlank() ? UUID.randomUUID().toString() : header;
    }

    /** The user of the token: the subject, and the legal entities of the claim. */
    static Caller callerOf(JsonWebToken token) {
        return new Caller(token.getSubject(), legalEntitiesOf(token));
    }

    private static Set<String> legalEntitiesOf(JsonWebToken token) {
        Object claim = token.getClaim(LEGAL_ENTITIES_CLAIM);
        if (claim instanceof JsonArray array) {
            return array.getValuesAs(JsonString.class).stream()
                    .map(JsonString::getString)
                    .collect(Collectors.toUnmodifiableSet());
        }
        if (claim instanceof Collection<?> values) {
            return values.stream().map(String::valueOf).collect(Collectors.toUnmodifiableSet());
        }
        return Set.of();
    }
}
