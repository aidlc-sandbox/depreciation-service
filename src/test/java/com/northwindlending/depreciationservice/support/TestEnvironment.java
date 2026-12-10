package com.northwindlending.depreciationservice.support;

import io.quarkus.test.common.QuarkusTestResourceLifecycleManager;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.Map;

/**
 * What the tests replace outside the service: the Fiscal Calendar, answered by {@link FiscalCalendarStub}, the Asset
 * Register, answered by {@link AssetRegisterStub}, Ledger Postings, answered by {@link LedgerPostingsStub} (INT-017), and the issuer of the tokens. The keys are the in-memory
 * pair that {@code smallrye-jwt} generates in tests, so no key is stored in the repository (SEC-008); the service still
 * validates signature, issuer, audience and expiry.
 */
public class TestEnvironment implements QuarkusTestResourceLifecycleManager {

    /** The issuer the service accepts in tests. */
    public static final String ISSUER = "https://identity.test.invalid";

    private FiscalCalendarStub calendar;
    private AssetRegisterStub register;
    private LedgerPostingsStub ledger;

    @Override
    public Map<String, String> start() {
        try {
            calendar = FiscalCalendarStub.start();
            register = AssetRegisterStub.start();
            ledger = LedgerPostingsStub.start();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        return Map.of(
                "mp.jwt.verify.issuer",
                ISSUER,
                "quarkus.rest-client.fiscal-calendar.url",
                calendar.url(),
                "quarkus.rest-client.asset-register.url",
                register.url(),
                "quarkus.rest-client.ledger-postings.url",
                ledger.url());
    }

    @Override
    public void stop() {
        if (calendar != null) {
            calendar.stop();
        }
        if (register != null) {
            register.stop();
        }
        if (ledger != null) {
            ledger.stop();
        }
    }
}
