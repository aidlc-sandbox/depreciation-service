-- The versions of the category account mapping of each legal entity and depreciated category (DEP-BR-058, DEP-BR-059,
-- DEP-18.1.3). Times are instants in UTC, dates are calendar dates (DEP-BR-123). Users are held by identifier, never by
-- name (SEC-009). A period is held as its fiscal year and number.
CREATE TABLE account_mapping_version (
    version_id                         UUID PRIMARY KEY,
    legal_entity_id                    VARCHAR(4)   NOT NULL,
    category_code                      VARCHAR(10)  NOT NULL,
    version_number                     INTEGER      NOT NULL CHECK (version_number >= 1),
    valid_from_year                    INTEGER      NOT NULL CHECK (valid_from_year BETWEEN 1000 AND 9999),
    valid_from_period                  INTEGER      NOT NULL CHECK (valid_from_period BETWEEN 1 AND 13),
    depreciation_expense_account       VARCHAR(30)  NOT NULL,
    accumulated_depreciation_account   VARCHAR(30)  NOT NULL,
    disposal_clearing_account          VARCHAR(30)  NOT NULL,
    -- The day the general ledger confirmed each account (DEP-BR-059); empty for a version taken over at cut-over.
    depreciation_expense_confirmed_on  DATE,
    accumulated_depreciation_confirmed_on DATE,
    disposal_clearing_confirmed_on     DATE,
    version_state                      VARCHAR(8)   NOT NULL CHECK (version_state IN ('PROPOSED', 'APPROVED', 'REJECTED')),
    proposed_by                        VARCHAR(100) NOT NULL,
    proposed_at                        TIMESTAMP WITH TIME ZONE NOT NULL,
    reason                             VARCHAR(500) NOT NULL,
    decided_by                         VARCHAR(100),
    decided_at                         TIMESTAMP WITH TIME ZONE,
    rejection_reason                   VARCHAR(500),
    migrated                           BOOLEAN      NOT NULL DEFAULT FALSE,
    UNIQUE (legal_entity_id, category_code, version_number),
    -- Proposer and approver differ, whatever roles they hold (DEP-BR-003); the cut-over load is both.
    CHECK (decided_by IS NULL OR decided_by <> proposed_by OR migrated),
    CHECK ((version_state = 'PROPOSED') = (decided_by IS NULL)),
    -- Every version proposed by a user has its three accounts confirmed (DEP-BR-059).
    CHECK (migrated OR (depreciation_expense_confirmed_on IS NOT NULL
        AND accumulated_depreciation_confirmed_on IS NOT NULL
        AND disposal_clearing_confirmed_on IS NOT NULL))
);

-- Approved versions of one legal entity and category have distinct valid-from periods (DEP-18.1.3).
CREATE UNIQUE INDEX account_mapping_version_valid_from
    ON account_mapping_version (legal_entity_id, category_code, valid_from_year, valid_from_period)
    WHERE version_state = 'APPROVED';

CREATE INDEX account_mapping_version_list
    ON account_mapping_version (legal_entity_id, category_code, version_number);

-- Versions are never deleted, and a decided version is never overwritten (DEP-BR-058).
CREATE FUNCTION refuse_change_of_decided_mapping_version() RETURNS trigger AS $$
BEGIN
    IF TG_OP = 'DELETE' OR OLD.version_state <> 'PROPOSED' THEN
        RAISE EXCEPTION 'A version of the account mapping is never deleted, and a decided one is never changed';
    END IF;
    RETURN NEW;
END;
$$ LANGUAGE plpgsql;

CREATE TRIGGER account_mapping_version_history
    BEFORE UPDATE OR DELETE ON account_mapping_version
    FOR EACH ROW EXECUTE FUNCTION refuse_change_of_decided_mapping_version();
