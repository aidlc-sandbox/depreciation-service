package com.northwindlending.depreciationservice.support;

import io.smallrye.jwt.build.Jwt;
import java.time.Duration;
import java.util.List;
import java.util.Set;

/** Tokens of invented users, signed with the key of {@link TestEnvironment}, as the identity provider would issue. */
public final class TestTokens {

    /** The role of a fixed asset accountant (DEP-AD-007). */
    public static final String ACCOUNTANT = "depreciation-accountant";

    /** The role of an accounting supervisor (DEP-AD-007). */
    public static final String SUPERVISOR = "depreciation-supervisor";

    /** The role of an auditor (DEP-AD-007). */
    public static final String AUDITOR = "depreciation-auditor";

    private TestTokens() {}

    /** A token for the audience of the service, with the roles in {@code groups} and the legal entities of the user. */
    public static String of(String role, String... legalEntities) {
        return Jwt.issuer(TestEnvironment.ISSUER)
                .audience("depreciation-service")
                .subject("user-4711")
                .groups(Set.of(role))
                .claim("legalEntities", List.of(legalEntities))
                .expiresIn(Duration.ofMinutes(5))
                .sign();
    }
}
