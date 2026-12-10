package com.northwindlending.depreciationservice.application;

import java.math.BigDecimal;

/** How a percentage is written in responses, events and audit records: up to two decimals, no trailing zeros. */
public final class Percentages {

    private Percentages() {}

    /** The percentage as text, for example {@code 40}, {@code 5.25} and {@code 0}. */
    public static String text(BigDecimal percentage) {
        BigDecimal stripped = percentage.stripTrailingZeros();
        return (stripped.scale() < 0 ? stripped.setScale(0) : stripped).toPlainString();
    }
}
