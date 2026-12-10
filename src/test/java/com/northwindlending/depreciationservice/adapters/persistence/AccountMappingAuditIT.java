package com.northwindlending.depreciationservice.adapters.persistence;

import static com.northwindlending.depreciationservice.support.AccountMappingApi.VERSIONS;
import static com.northwindlending.depreciationservice.support.AccountMappingApi.approve;
import static com.northwindlending.depreciationservice.support.AccountMappingApi.list;
import static com.northwindlending.depreciationservice.support.AccountMappingApi.load;
import static com.northwindlending.depreciationservice.support.AccountMappingApi.migratedRecord;
import static com.northwindlending.depreciationservice.support.AccountMappingApi.proposal;
import static com.northwindlending.depreciationservice.support.AccountMappingApi.propose;
import static com.northwindlending.depreciationservice.support.AccountMappingApi.proposed;
import static com.northwindlending.depreciationservice.support.AccountMappingApi.reject;
import static com.northwindlending.depreciationservice.support.CategoryParametersApi.clockAt;
import static com.northwindlending.depreciationservice.support.CategoryParametersApi.supervisor;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.northwindlending.depreciationservice.support.AccountMappingApi;
import com.northwindlending.depreciationservice.support.TestTokens;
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
 * The audit trail of the account mapping (DEP-BR-118) and the history it keeps (DEP-BR-058). The service has no
 * operation that lists audit records yet (the audit trail screen is story DEP-E01-S04), so these tests read the tables
 * through JDBC.
 */
@QuarkusTest
class AccountMappingAuditIT {

    private static final ObjectMapper JSON = new ObjectMapper();
    private static final String LE = "LE12";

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
            "proposeAccountMapping DEP-BR-118 records what changed, the user, the function and the time (DEP-E01-S03 AC11)")
    void aProposalWritesAnAuditRecord_DEP_BR_118() throws Exception {
        String versionId = proposed("accountant-1", LE, "MACH", "2027-P01");

        List<Audit> records = auditOf(versionId);

        assertEquals(1, records.size());
        Audit audit = records.get(0);
        assertEquals("accountant-1", audit.userId());
        assertEquals("proposeAccountMapping", audit.function());
        assertEquals("ACCOUNT_MAPPING", audit.objectType());
        assertEquals(LE, audit.legalEntityId());
        assertNull(audit.before());
        assertEquals("PROPOSED", audit.after().get("versionState"));
        assertEquals("2027-P01", audit.after().get("validFromPeriod"));
        assertEquals("681200", audit.after().get("depreciationExpenseAccount"));
        assertEquals("2024-05-02", audit.after().get("depreciationExpenseConfirmedOn"));
        assertEquals(Instant.parse("2024-05-02T08:15:00Z"), audit.recordedAt());
    }

    @Test
    @DisplayName(
            "approveAccountMapping DEP-BR-118 records the state before and after, the approver and the correlation identifier (AC11)")
    void anApprovalWritesAnAuditRecordWithBeforeAndAfter_DEP_BR_118() throws Exception {
        String versionId = proposed("accountant-1", LE, "VEHI", "2027-P02");

        supervisor("supervisor-B", LE)
                .header("X-Correlation-Id", "c-audit-1")
                .post(VERSIONS + "/" + versionId + "/approve")
                .then()
                .statusCode(200);

        List<Audit> records = auditOf(versionId);
        assertEquals(2, records.size());
        Audit audit = records.get(1);
        assertEquals("supervisor-B", audit.userId());
        assertEquals("approveAccountMapping", audit.function());
        assertEquals("PROPOSED", audit.before().get("versionState"));
        assertEquals("APPROVED", audit.after().get("versionState"));
        assertEquals("supervisor-B", audit.after().get("decidedBy"));
        assertEquals("c-audit-1", audit.correlationId());
    }

    @Test
    @DisplayName("rejectAccountMapping DEP-BR-118 records the rejection with its reason (AC11)")
    void aRejectionWritesAnAuditRecord_DEP_BR_118() throws Exception {
        String versionId = proposed("accountant-1", LE, "ITHW", "2027-P03");

        reject("supervisor-B", LE, versionId, "Wrong clearing account").statusCode(200);

        Audit audit = auditOf(versionId).get(1);
        assertEquals("rejectAccountMapping", audit.function());
        assertEquals("PROPOSED", audit.before().get("versionState"));
        assertEquals("REJECTED", audit.after().get("versionState"));
        assertEquals("Wrong clearing account", audit.after().get("rejectionReason"));
    }

    @Test
    @DisplayName(
            "importMigratedAccountMappings DEP-BR-118 records each loaded version with the migration account (AC11)")
    void aLoadWritesAnAuditRecordPerVersion_DEP_BR_118() throws Exception {
        load(List.of(migratedRecord("LE01", "SOFT", "2014-P01", "684900", "126900", "129900")))
                .statusCode(200)
                .body("accepted", org.hamcrest.Matchers.equalTo(1));
        String id = list(TestTokens.SUPERVISOR, "LE01", "&categoryCode=SOFT")
                .extract()
                .path("items.find { it.validFromPeriod == '2014-P01' }.versionId");

        List<Audit> records = auditOf(id);

        assertEquals(1, records.size());
        assertEquals("migration-account", records.get(0).userId());
        assertEquals("importMigratedAccountMappings", records.get(0).function());
        assertNull(records.get(0).before());
        assertEquals("APPROVED", records.get(0).after().get("versionState"));
        assertEquals(true, records.get(0).after().get("migrated"));
    }

    @Test
    @DisplayName("approveAccountMapping DEP-BR-118 writes no audit record for a refused approval (AC11)")
    void aRefusedApprovalWritesNoAuditRecord_DEP_BR_118() throws Exception {
        String versionId = proposed("supervisor-A", LE, "FURN", "2027-P04");

        approve("supervisor-A", LE, versionId).statusCode(409);

        assertEquals(1, auditOf(versionId).size());
    }

    @Test
    @DisplayName(
            "proposeAccountMapping DEP-BR-118 writes no audit record, and no version, for a refused proposal (AC11)")
    void aRefusedProposalWritesNoAuditRecord_DEP_BR_118() throws Exception {
        AccountMappingApi.depreciated(LE, "OFFC");
        int before = auditCount();

        propose("accountant-1", proposal(LE, "OFFC", "2027-P05", "684500", "126500", "999999"))
                .statusCode(409);

        assertEquals(before, auditCount());
    }

    @Test
    @DisplayName("DEP-BR-118 the database refuses to update or delete an audit record, whoever asks (AC11)")
    void noOneCanChangeAnAuditRecord_DEP_BR_118() throws Exception {
        String versionId = proposed("accountant-1", LE, "OFFC", "2027-P06");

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

        assertEquals("proposeAccountMapping", auditOf(versionId).get(0).function());
    }

    @Test
    @DisplayName(
            "approveAccountMapping DEP-BR-058, DEP-18.1.3 the database refuses to change or delete an approved version, or to give two of them one period")
    void anApprovedVersionIsNeverChangedOrDeleted_DEP_BR_058_DEP_18_1_3() throws Exception {
        String versionId = proposed("accountant-1", LE, "MACH", "2027-P07");
        approve("supervisor-B", LE, versionId).statusCode(200);

        try (Connection connection = dataSource.getConnection();
                Statement statement = connection.createStatement()) {
            assertThrows(
                    SQLException.class,
                    () -> statement.executeUpdate("update account_mapping_version set reason = 'changed'"
                            + " where version_id = '" + versionId + "'"));
            assertThrows(
                    SQLException.class,
                    () -> statement.executeUpdate(
                            "delete from account_mapping_version where version_id = '" + versionId + "'"));
        }

        supervisor("viewer-1", LE)
                .get(VERSIONS + "/" + versionId)
                .then()
                .statusCode(200)
                .body("reason", org.hamcrest.Matchers.not("changed"));
    }

    private int auditCount() throws Exception {
        try (Connection connection = dataSource.getConnection();
                Statement statement = connection.createStatement();
                ResultSet rows = statement.executeQuery(
                        "select count(*) from audit_record where object_type = 'ACCOUNT_MAPPING'")) {
            rows.next();
            return rows.getInt(1);
        }
    }
}
