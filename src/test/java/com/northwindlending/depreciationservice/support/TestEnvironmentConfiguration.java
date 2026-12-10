package com.northwindlending.depreciationservice.support;

import io.quarkus.test.common.QuarkusTestResource;

/** Applies {@link TestEnvironment} to every {@code @QuarkusTest} of the module. */
@QuarkusTestResource(TestEnvironment.class)
public class TestEnvironmentConfiguration {}
