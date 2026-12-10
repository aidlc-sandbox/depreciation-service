package com.northwindlending.depreciationservice.adapters.persistence;

import static com.northwindlending.depreciationservice.support.CategoryParametersApi.VERSIONS;
import static com.northwindlending.depreciationservice.support.CategoryParametersApi.approve;
import static com.northwindlending.depreciationservice.support.CategoryParametersApi.clockAt;
import static com.northwindlending.depreciationservice.support.CategoryParametersApi.importAll;
import static com.northwindlending.depreciationservice.support.CategoryParametersApi.migrated;
import static com.northwindlending.depreciationservice.support.CategoryParametersApi.proposed;
import static com.northwindlending.depreciationservice.support.CategoryParametersApi.reject;
import static com.northwindlending.depreciationservice.support.CategoryParametersApi.supervisor;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.agroal.api.AgroalDataSource;
import io.quarkus.test.junit.QuarkusTest;
import jakarta.inject.Inject;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * The audit trail of the category parameters (DEP-BR-118). The service has no operation that lists audit records yet
 * (the audit trail screen is story DEP-E01-S04), so these tests read the table through JDBC.
 */
@QuarkusTest
class CategoryParametersAuditIT {

    private static final ObjectMapper JSON = new ObjectMapper();

    /** One audit record as the table holds it. */
    private record Audit(
            String userId,
            String function,
            String objectType,
            String legalEntityId,
            Map<String, Object> before,
            Map<String, Object> after,
            Instant recordedAt,
            String correlationId) {}

    @Inject
    AgroalDataSource dataSource;

    @BeforeEach
    void fixTheClock() throws Exception {
        clockAt("2024-05-02T08:15:00Z");
    }

    private List<Audit> auditOf(String objectId) throws Exception {
        List<Audit> records = new ArrayList<>();
        try (Connection connection = dataSource.getConnection();
                PreparedStatement statement = connection.prepareStatement(
                        "select user_id, function, object_type, legal_entity_id, before_values::text, after_values::text,"
                                + " recorded_at, correlation_id from audit_record where object_id = ? order by id")) {
            statement.setString(1, objectId);
            try (ResultSet rows = statement.executeQuery()) {
                while (rows.next()) {
                    records.add(new Audit(
                            rows.getString(1),
                            rows.getString(2),
                            rows.getString(3),
                            rows.getString(4),
                            map(rows.getString(5)),
                            map(rows.getString(6)),
                            rows.getTimestamp(7).toInstant(),
                            rows.getString(8)));
                }
            }
        }
        return records;
    }

    private static Map<String, Object> map(String json) throws Exception {
        return json == null ? null : JSON.readValue(json, new TypeReference<>() {});
    }

    @Test
    @DisplayName(
            "proposeCategoryParameters DEP-BR-118 records what changed, the user, the function and the time (DEP-E01-S02 AC14)")
    void aProposalWritesAnAuditRecord_DEP_BR_118() throws Exception {
        String versionId = proposed("accountant-1", "LE11", "BLDG", "2025-01-01");

        List<Audit> records = auditOf(versionId);

        assertEquals(1, records.size());
        Audit audit = records.get(0);
        assertEquals("accountant-1", audit.userId());
        assertEquals("proposeCategoryParameters", audit.function());
        assertEquals("CATEGORY_PARAMETERS", audit.objectType());
        assertEquals("LE11", audit.legalEntityId());
        assertNull(audit.before());
        assertEquals("PROPOSED", audit.after().get("versionState"));
        assertEquals("2025-01-01", audit.after().get("validFrom"));
        assertEquals("SL", audit.after().get("method"));
        assertEquals(Instant.parse("2024-05-02T08:15:00Z"), audit.recordedAt());
    }

    @Test
    @DisplayName(
            "approveCategoryParameters DEP-BR-118 records the state before and after, the approver and the correlation identifier (AC14)")
    void anApprovalWritesAnAuditRecordWithBeforeAndAfter_DEP_BR_118() throws Exception {
        String versionId = proposed("accountant-1", "LE11", "MACH", "2025-01-01");

        supervisor("supervisor-B", "LE11")
                .header("X-Correlation-Id", "c-audit-1")
                .post(VERSIONS + "/" + versionId + "/approve")
                .then()
                .statusCode(200);

        List<Audit> records = auditOf(versionId);
        assertEquals(2, records.size());
        Audit audit = records.get(1);
        assertEquals("supervisor-B", audit.userId());
        assertEquals("approveCategoryParameters", audit.function());
        assertEquals("PROPOSED", audit.before().get("versionState"));
        assertEquals("APPROVED", audit.after().get("versionState"));
        assertEquals("supervisor-B", audit.after().get("decidedBy"));
        assertEquals("c-audit-1", audit.correlationId());
    }

    @Test
    @DisplayName("rejectCategoryParameters DEP-BR-118 records the rejection with its reason (AC14)")
    void aRejectionWritesAnAuditRecord_DEP_BR_118() throws Exception {
        String versionId = proposed("accountant-1", "LE11", "VEHI", "2025-01-01");

        reject("supervisor-B", "LE11", versionId, "Too short").statusCode(200);

        Audit audit = auditOf(versionId).get(1);
        assertEquals("rejectCategoryParameters", audit.function());
        assertEquals("PROPOSED", audit.before().get("versionState"));
        assertEquals("REJECTED", audit.after().get("versionState"));
        assertEquals("Too short", audit.after().get("rejectionReason"));
    }

    @Test
    @DisplayName(
            "importMigratedCategoryParameters DEP-BR-118 records each loaded version with the migration account (AC14)")
    void aLoadWritesAnAuditRecordPerVersion_DEP_BR_118() throws Exception {
        importAll(List.of(migrated("LE11", "LAND", "2023-01-01", "NONE", null, null, "0", false)))
                .statusCode(200)
                .body("accepted", org.hamcrest.Matchers.equalTo(1));
        String id = supervisor("supervisor-B", "LE11")
                .get(VERSIONS + "?legalEntityId=LE11&categoryCode=LAND")
                .then()
                .extract()
                .path("items[0].versionId");

        List<Audit> records = auditOf(id);

        assertEquals(1, records.size());
        assertEquals("migration-account", records.get(0).userId());
        assertEquals("importMigratedCategoryParameters", records.get(0).function());
        assertNull(records.get(0).before());
        assertEquals("APPROVED", records.get(0).after().get("versionState"));
        assertEquals(true, records.get(0).after().get("migrated"));
    }

    @Test
    @DisplayName("approveCategoryParameters DEP-BR-118 writes no audit record for a refused approval (AC14)")
    void aRefusedApprovalWritesNoAuditRecord_DEP_BR_118() throws Exception {
        String versionId = proposed("supervisor-A", "LE11", "ITHW", "2025-01-01");

        approve("supervisor-A", "LE11", versionId).statusCode(409);

        assertEquals(1, auditOf(versionId).size());
    }

    @Test
    @DisplayName("DEP-BR-118 the database refuses to update or delete an audit record, whoever asks (AC14)")
    void noOneCanChangeAnAuditRecord_DEP_BR_118() throws Exception {
        String versionId = proposed("accountant-1", "LE11", "FURN", "2025-01-01");

        try (Connection connection = dataSource.getConnection();
                Statement statement = connection.createStatement()) {
            assertThrows(
                    SQLException.class,
                    () -> statement.executeUpdate(
                            "update audit_record set function = 'changed' where object_id = '" + versionId + "'"));
            assertThrows(
                    SQLException.class,
                    () -> statement.executeUpdate("delete from audit_record where object_id = '" + versionId + "'"));
        }

        assertEquals("proposeCategoryParameters", auditOf(versionId).get(0).function());
    }
}
