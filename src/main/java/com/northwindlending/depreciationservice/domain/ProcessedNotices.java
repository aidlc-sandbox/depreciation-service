package com.northwindlending.depreciationservice.domain;

import java.util.UUID;

/** The identifiers of the notices already processed, kept with their effect (INT-014). */
public interface ProcessedNotices {

    /** Marks the notice as processed; returns false, and changes nothing, when it was processed before. */
    boolean markProcessed(UUID eventId);
}
