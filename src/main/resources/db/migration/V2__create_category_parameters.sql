-- The versions of the category parameters of each legal entity and category (DEP-BR-031, DEP-BR-033, DEP-18.1.2).
-- Times are instants in UTC, dates are calendar dates (DEP-BR-123). Users are held by identifier, never by name (SEC-009).
CREATE TABLE category_parameter_version (
    version_id                UUID PRIMARY KEY,
    legal_entity_id           VARCHAR(4)   NOT NULL,
    category_code             VARCHAR(10)  NOT NULL,
    version_number            INTEGER      NOT NULL CHECK (version_number >= 1),
    valid_from                DATE         NOT NULL,
    method                    VARCHAR(4)   NOT NULL CHECK (method IN ('SL', 'DB', 'NONE')),
    useful_life               INTEGER      CHECK (useful_life BETWEEN 1 AND 50),
    declining_balance_rate    NUMERIC(5, 2) CHECK (declining_balance_rate > 0 AND declining_balance_rate <= 100),
    residual_value_percentage NUMERIC(5, 2) NOT NULL CHECK (residual_value_percentage BETWEEN 0 AND 50),
    low_value_eligible        BOOLEAN      NOT NULL,
    version_state             VARCHAR(8)   NOT NULL CHECK (version_state IN ('PROPOSED', 'APPROVED', 'REJECTED')),
    proposed_by               VARCHAR(100) NOT NULL,
    proposed_at               TIMESTAMP WITH TIME ZONE NOT NULL,
    reason                    VARCHAR(500) NOT NULL,
    decided_by                VARCHAR(100),
    decided_at                TIMESTAMP WITH TIME ZONE,
    rejection_reason          VARCHAR(500),
    migrated                  BOOLEAN      NOT NULL DEFAULT FALSE,
    UNIQUE (legal_entity_id, category_code, version_number),
    -- Proposer and approver differ, whatever roles they hold (DEP-BR-003); the cut-over load is both.
    CHECK (decided_by IS NULL OR decided_by <> proposed_by OR migrated),
    CHECK ((version_state = 'PROPOSED') = (decided_by IS NULL))
);

-- Approved versions of one legal entity and category have distinct valid-from dates (DEP-18.1.2).
CREATE UNIQUE INDEX category_parameter_version_valid_from
    ON category_parameter_version (legal_entity_id, category_code, valid_from)
    WHERE version_state = 'APPROVED';

CREATE INDEX category_parameter_version_list
    ON category_parameter_version (legal_entity_id, category_code, version_number);

-- Versions are never deleted, and a decided version is never overwritten (DEP-BR-033).
CREATE FUNCTION refuse_change_of_decided_version() RETURNS trigger AS $$
BEGIN
    IF TG_OP = 'DELETE' OR OLD.version_state <> 'PROPOSED' THEN
        RAISE EXCEPTION 'A version of category parameters is never deleted, and a decided one is never changed';
    END IF;
    RETURN NEW;
END;
$$ LANGUAGE plpgsql;

CREATE TRIGGER category_parameter_version_history
    BEFORE UPDATE OR DELETE ON category_parameter_version
    FOR EACH ROW EXECUTE FUNCTION refuse_change_of_decided_version();

-- The audit trail (DEP-BR-118, SEC-013): append-only, kept for the retention of DEP-BR-119.
CREATE TABLE audit_record (
    id              BIGSERIAL PRIMARY KEY,
    record_id       UUID         NOT NULL UNIQUE,
    recorded_at     TIMESTAMP WITH TIME ZONE NOT NULL,
    user_id         VARCHAR(100),
    notice_id       UUID,
    function        VARCHAR(100) NOT NULL,
    object_type     VARCHAR(30)  NOT NULL,
    object_id       VARCHAR(100) NOT NULL,
    legal_entity_id VARCHAR(4)   NOT NULL,
    before_values   JSONB,
    after_values    JSONB        NOT NULL,
    correlation_id  VARCHAR(100) NOT NULL,
    CHECK ((user_id IS NULL) <> (notice_id IS NULL))
);

CREATE INDEX audit_record_object ON audit_record (object_type, object_id);
CREATE INDEX audit_record_time ON audit_record (legal_entity_id, recorded_at);

CREATE FUNCTION refuse_change_of_audit_record() RETURNS trigger AS $$
BEGIN
    RAISE EXCEPTION 'An audit record is never changed or deleted';
END;
$$ LANGUAGE plpgsql;

CREATE TRIGGER audit_record_append_only
    BEFORE UPDATE OR DELETE ON audit_record
    FOR EACH ROW EXECUTE FUNCTION refuse_change_of_audit_record();

-- The outbox (DEP-AD-006): an event is written in the transaction of the change it reports, and a relay publishes the
-- rows in order, once, with the same event identifier if it has to try again.
CREATE TABLE outbox_event (
    id           BIGSERIAL PRIMARY KEY,
    event_id     UUID         NOT NULL UNIQUE,
    topic        VARCHAR(100) NOT NULL,
    message_key  VARCHAR(100) NOT NULL,
    message      TEXT         NOT NULL,
    created_at   TIMESTAMP WITH TIME ZONE NOT NULL,
    published_at TIMESTAMP WITH TIME ZONE
);

CREATE INDEX outbox_event_pending ON outbox_event (id) WHERE published_at IS NULL;
