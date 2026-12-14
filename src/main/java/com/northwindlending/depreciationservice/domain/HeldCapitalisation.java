package com.northwindlending.depreciationservice.domain;

import java.util.Objects;
import java.util.UUID;

/**
 * A capitalisation notice held until the fiscal period of its in-service date exists (DEP-BR-037), with what it needs
 * to be applied later, in order of receipt.
 *
 * @param id the position of the notice in the order of receipt
 * @param eventId the {@code eventId} of the notice
 * @param capitalisation the data of the notice
 * @param correlationId the correlation identifier of the notice, carried into what it causes (INT-007)
 */
public record HeldCapitalisation(long id, UUID eventId, Capitalisation capitalisation, String correlationId) {

    /** Checks the members. */
    public HeldCapitalisation {
        Objects.requireNonNull(eventId, "eventId");
        Objects.requireNonNull(capitalisation, "capitalisation");
        Objects.requireNonNull(correlationId, "correlationId");
    }
}
