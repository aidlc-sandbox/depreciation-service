package com.northwindlending.depreciationservice.domain;

/** The append-only audit trail (DEP-BR-118): records can be added, and no operation changes or deletes one. */
public interface AuditTrail {

    /** Adds the record, in the transaction of the change it describes. */
    void append(AuditEntry entry);
}
