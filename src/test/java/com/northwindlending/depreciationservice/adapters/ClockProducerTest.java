package com.northwindlending.depreciationservice.adapters;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.time.ZoneOffset;
import org.junit.jupiter.api.Test;

class ClockProducerTest {

    @Test
    void shouldProduceTheSystemClockInUtc() {
        assertEquals(ZoneOffset.UTC, new ClockProducer().clock().getZone());
    }
}
