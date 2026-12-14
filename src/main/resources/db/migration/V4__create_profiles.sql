-- The depreciation profiles (DEP-18.1.1, DEP-BR-005): one per asset, identified by the asset identifier. Amounts have two
-- decimals (DEP-18.1.1), dates are calendar dates and instants are UTC (DEP-BR-123). A fiscal period is held as its year
-- and number, as the account mapping holds its valid-from period.
CREATE TABLE depreciation_profile (
    asset_id                        VARCHAR(11)   PRIMARY KEY CHECK (asset_id ~ '^FA-[0-9]{8}$'),
    legal_entity_id                 VARCHAR(4)    NOT NULL,
    description                     VARCHAR(200),
    category_code                   VARCHAR(10)   NOT NULL,
    cost_centre                     VARCHAR(50)   NOT NULL,
    location                        VARCHAR(50),
    quantity                        INTEGER       NOT NULL CHECK (quantity >= 0),
    currency                        CHAR(3)       NOT NULL,
    acquisition_cost                NUMERIC(17, 2) NOT NULL CHECK (acquisition_cost >= 0),
    in_service_date                 DATE          NOT NULL,
    in_service_year                 INTEGER       NOT NULL,
    in_service_period               INTEGER       NOT NULL CHECK (in_service_period BETWEEN 1 AND 12),
    method                          VARCHAR(4)    CHECK (method IN ('SL', 'DB', 'NONE')),
    useful_life                     INTEGER       CHECK (useful_life BETWEEN 1 AND 50),
    declining_balance_rate          NUMERIC(5, 2) CHECK (declining_balance_rate > 0 AND declining_balance_rate <= 100),
    residual_value_percentage       NUMERIC(5, 2) CHECK (residual_value_percentage BETWEEN 0 AND 50),
    -- Residual value, low-value treatment and depreciable base are absent while the profile is PENDING for want of
    -- category parameters (DEP-BR-008); they are set when it is resolved.
    residual_value                  NUMERIC(17, 2) CHECK (residual_value >= 0),
    residual_value_set_individually BOOLEAN       NOT NULL,
    low_value_treatment             BOOLEAN,
    depreciable_base                NUMERIC(17, 2) CHECK (depreciable_base >= 0),
    planned_end_year                INTEGER,
    planned_end_period              INTEGER       CHECK (planned_end_period BETWEEN 1 AND 12),
    state                           VARCHAR(20)   NOT NULL CHECK (state IN
        ('PENDING', 'ACTIVE', 'SUSPENDED', 'HELD', 'FULLY_DEPRECIATED', 'NOT_DEPRECIATED', 'CLOSED')),
    switched_to_straight_line       BOOLEAN       NOT NULL,
    accumulated_depreciation        NUMERIC(17, 2) NOT NULL CHECK (accumulated_depreciation >= 0),
    created_at                      TIMESTAMP WITH TIME ZONE NOT NULL,
    -- The residual value is never greater than the cost (DEP-18.1.1).
    CHECK (residual_value <= acquisition_cost),
    CHECK ((planned_end_year IS NULL) = (planned_end_period IS NULL))
);

-- The Profile list of a legal entity, in the order of the asset identifiers, filtered by state or category (DEP-3.2).
CREATE INDEX depreciation_profile_list ON depreciation_profile (legal_entity_id, asset_id);
CREATE INDEX depreciation_profile_state ON depreciation_profile (legal_entity_id, state, asset_id);

-- The notices of the Asset Register that reached a profile or were held or reported as exceptions (DEP-BR-114,
-- DEP-BR-005, DEP-BR-037). The identifiers of the notices processed are in processed_notice, kept for ever. A notice
-- received again is a row of its own with the outcome ALREADY_PROCESSED. A held notice keeps the data it needs to be
-- applied later, in order of receipt (the order of id).
CREATE TABLE asset_notice (
    id               BIGSERIAL    PRIMARY KEY,
    event_id         UUID         NOT NULL,
    asset_id         VARCHAR(11)  NOT NULL,
    legal_entity_id  VARCHAR(4)   NOT NULL,
    notice_type      VARCHAR(30)  NOT NULL CHECK (notice_type IN ('ASSET_CAPITALISED', 'ASSET_COST_ADJUSTED',
        'ASSET_TAKEN_OUT_OF_USE', 'ASSET_RETURNED_TO_USE', 'ASSET_DISPOSED', 'ASSET_TRANSFERRED')),
    effective_date   DATE,
    received_at      TIMESTAMP WITH TIME ZONE NOT NULL,
    outcome          VARCHAR(20)  NOT NULL CHECK (outcome IN ('APPLIED', 'HELD', 'ALREADY_PROCESSED', 'EXCEPTION')),
    reason           VARCHAR(30)  CHECK (reason IN ('SECOND_CAPITALISATION', 'ASSET_WITHOUT_PROFILE', 'PERIOD_MISSING',
        'PROFILE_PENDING', 'PROFILE_LOCKED_BY_RUN')),
    exception_status VARCHAR(10)  CHECK (exception_status IN ('HELD', 'APPLIED', 'REPORTED')),
    correlation_id   VARCHAR(100) NOT NULL,
    capitalisation   JSONB,
    CHECK ((reason IS NULL) = (exception_status IS NULL)),
    CHECK (exception_status IS DISTINCT FROM 'HELD' OR capitalisation IS NOT NULL)
);

CREATE INDEX asset_notice_of_asset ON asset_notice (asset_id, id);
CREATE INDEX asset_notice_exception_list ON asset_notice (legal_entity_id, id) WHERE exception_status IS NOT NULL;
CREATE INDEX asset_notice_held ON asset_notice (id) WHERE exception_status = 'HELD';

-- The low-value threshold of DEP-BR-097: a system parameter with a valid-from date, valid for every legal entity and
-- eligible category. One row per value; a new value is a new row with a later valid-from date, added by a migration
-- reviewed and approved in a pull request (DEP-AD-001, DEP-BR-099). The rows are the record of the threshold
-- (SEC-013): the value, the valid-from date, who set it and when, in UTC. They are only added, never changed or
-- deleted, and the deletion job never touches them (DEP-AD-011).
CREATE TABLE low_value_threshold (
    valid_from DATE          PRIMARY KEY,
    amount     NUMERIC(17, 2) NOT NULL CHECK (amount >= 0),
    set_by     VARCHAR(100)  NOT NULL,
    set_at     TIMESTAMP WITH TIME ZONE NOT NULL
);

CREATE FUNCTION refuse_change_of_low_value_threshold() RETURNS trigger AS $$
BEGIN
    RAISE EXCEPTION 'A row of the low-value threshold is never changed or deleted';
END;
$$ LANGUAGE plpgsql;

CREATE TRIGGER low_value_threshold_append_only
    BEFORE UPDATE OR DELETE ON low_value_threshold
    FOR EACH ROW EXECUTE FUNCTION refuse_change_of_low_value_threshold();

-- The threshold is seeded here with no audit record of DEP-AD-007: the row is its own record (DEP-AD-001).
-- Assumption Q12: the threshold is a table row, not a configuration property, and the limit is inclusive: a cost of
-- 500.00 is low value (DEP-BR-097). 500.00 from 2023-01-01 is the value the specification's examples use.
INSERT INTO low_value_threshold (valid_from, amount, set_by, set_at)
VALUES (DATE '2023-01-01', 500.00, 'migration V4__create_profiles', now());
