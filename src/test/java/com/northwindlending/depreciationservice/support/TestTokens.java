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

    /** The technical role of the cut-over load (DEP-AD-012). */
    public static final String MIGRATOR = "depreciation-migrator";

    private static final String DEFAULT_SUBJECT = "user-4711";

    private TestTokens() {}

    /** A token for the audience of the service, with the roles in {@code groups} and the legal entities of the user. */
    public static String of(String role, String... legalEntities) {
        return of(DEFAULT_SUBJECT, Set.of(role), legalEntities);
    }

    /** A token of the user with the given identifier (the subject), who may hold several roles. */
    public static String of(String subject, Set<String> roles, String... legalEntities) {
        return Jwt.issuer(TestEnvironment.ISSUER)
                .audience("depreciation-service")
                .subject(subject)
                .groups(roles)
                .claim("legalEntities", List.of(legalEntities))
                .expiresIn(Duration.ofMinutes(5))
                .sign();
    }
}
