package com.northwindlending.depreciationservice.adapters.rest;

import com.northwindlending.depreciationservice.application.Percentages;
import java.math.BigDecimal;

/** How decimals are written in responses: strings, so that no consumer reads them as floating point (DEP-AD-010). */
final class DecimalText {

    private DecimalText() {}

    /** An amount with its two decimals, such as {@code 4216.67}. */
    static String amount(BigDecimal value) {
        return value.toPlainString();
    }

    /** A percentage with up to two decimals and no trailing zeros, such as {@code 40} or {@code 5.25}. */
    static String percentage(BigDecimal value) {
        return Percentages.text(value);
    }
}
