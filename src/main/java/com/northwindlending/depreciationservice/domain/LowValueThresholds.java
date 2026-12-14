package com.northwindlending.depreciationservice.domain;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Optional;

/** The low-value threshold, a system parameter with a valid-from date (DEP-BR-097, DEP-BR-099). */
public interface LowValueThresholds {

    /** The threshold in force on the day: the latest one valid from that day or before; none if there is none. */
    Optional<BigDecimal> inForce(LocalDate day);
}
