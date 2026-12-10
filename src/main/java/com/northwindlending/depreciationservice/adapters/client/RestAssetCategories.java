package com.northwindlending.depreciationservice.adapters.client;

import com.northwindlending.depreciationservice.application.AssetCategories;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.ws.rs.ProcessingException;
import jakarta.ws.rs.WebApplicationException;
import java.util.Set;
import java.util.stream.Collectors;
import org.eclipse.microprofile.faulttolerance.CircuitBreaker;
import org.eclipse.microprofile.faulttolerance.Retry;
import org.eclipse.microprofile.faulttolerance.Timeout;
import org.eclipse.microprofile.rest.client.inject.RestClient;

/**
 * Reads the list of asset categories of the Asset Register over its REST interface, with timeout, retry and circuit
 * breaker (INT-008). It makes queries only (INT-002).
 */
@ApplicationScoped
public class RestAssetCategories implements AssetCategories {

    private final AssetRegisterApi api;

    RestAssetCategories(@RestClient AssetRegisterApi api) {
        this.api = api;
    }

    @Override
    @Timeout(2000)
    @Retry(maxRetries = 2, delay = 200, jitter = 100, retryOn = AssetRegisterUnavailableException.class)
    @CircuitBreaker
    public Set<String> categoryCodes(String correlationId) {
        try {
            return api.categories(correlationId).items().stream()
                    .map(AssetRegisterApi.CategoryResponse::categoryCode)
                    .collect(Collectors.toUnmodifiableSet());
        } catch (WebApplicationException e) {
            throw new AssetRegisterUnavailableException("The Asset Register answered an error", e);
        } catch (ProcessingException e) {
            throw new AssetRegisterUnavailableException("The Asset Register could not be reached", e);
        }
    }
}
