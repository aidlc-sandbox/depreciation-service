package com.northwindlending.depreciationservice.adapters.persistence;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.agroal.api.AgroalDataSource;
import io.quarkus.test.junit.QuarkusTest;
import jakarta.inject.Inject;
import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * The rows of the low-value threshold are its own record (DEP-AD-001, SEC-013): each holds the value, the valid-from
 * date, who set it and when, and they are only added.
 */
@QuarkusTest
class LowValueThresholdRecordIT {

    @Inject
    AgroalDataSource dataSource;

    @Test
    @DisplayName(
            "DEP-BR-097, DEP-AD-001 the seeded threshold row holds the value, the valid-from date, who set it and when")
    void theSeededRowIsItsOwnRecord_DEP_BR_097() throws Exception {
        try (Connection connection = dataSource.getConnection();
                Statement statement = connection.createStatement();
                ResultSet rows = statement.executeQuery(
                        "select amount, valid_from::text, set_by, set_at is not null from low_value_threshold"
                                + " where valid_from = date '2023-01-01'")) {
            assertTrue(rows.next());
            assertEquals("500.00", rows.getBigDecimal(1).toPlainString());
            assertEquals("2023-01-01", rows.getString(2));
            assertEquals("migration V4__create_profiles", rows.getString(3));
            assertTrue(rows.getBoolean(4));
        }
    }

    @Test
    @DisplayName("DEP-BR-099, DEP-AD-001 a row of the threshold is never updated or deleted, only added")
    void aRowIsNeverChanged_DEP_BR_099() throws Exception {
        try (Connection connection = dataSource.getConnection();
                Statement statement = connection.createStatement()) {
            assertThrows(
                    SQLException.class, () -> statement.executeUpdate("update low_value_threshold set amount = 1.00"));
            assertThrows(SQLException.class, () -> statement.executeUpdate("delete from low_value_threshold"));
        }
    }
}
