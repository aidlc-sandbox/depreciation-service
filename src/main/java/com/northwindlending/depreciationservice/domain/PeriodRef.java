package com.northwindlending.depreciationservice.domain;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * A fiscal period of a legal entity named by its year and number, written {@code YYYY-Pnn} as the Contract does, such
 * as {@code 2026-P05} (DEP-BR-036). Periods are ordered by year, then by number, so period 13 follows period 12.
 *
 * @param fiscalYear the fiscal year
 * @param number the period number, 1 to 13
 */
public record PeriodRef(int fiscalYear, int number) implements Comparable<PeriodRef> {

    private static final Pattern TEXT = Pattern.compile("^([0-9]{4})-P(0[1-9]|1[0-3])$");

    /** Checks the period number. */
    public PeriodRef {
        if (number < 1 || number > FiscalPeriod.ADJUSTMENT_PERIOD) {
            throw new InvalidPeriodException("validFromPeriod", "Period " + number + " is not between 1 and 13.");
        }
    }

    /**
     * Reads {@code YYYY-Pnn}.
     *
     * @throws InvalidPeriodException when the text has another form
     */
    public static PeriodRef parse(String text) {
        Matcher matcher = TEXT.matcher(text == null ? "" : text);
        if (!matcher.matches()) {
            throw new InvalidPeriodException("validFromPeriod", "A period is written YYYY-Pnn, such as 2026-P05.");
        }
        return new PeriodRef(Integer.parseInt(matcher.group(1)), Integer.parseInt(matcher.group(2)));
    }

    @Override
    public int compareTo(PeriodRef other) {
        int byYear = Integer.compare(fiscalYear, other.fiscalYear);
        return byYear != 0 ? byYear : Integer.compare(number, other.number);
    }

    /** The period as {@code YYYY-Pnn}. */
    @Override
    public String toString() {
        return String.format("%04d-P%02d", fiscalYear, number);
    }
}
