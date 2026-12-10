-- The read model of the fiscal calendar (DEP-AD-004): the periods of each fiscal year of each legal entity, with
-- their dates and status. Dates are calendar dates, instants are UTC (DEP-BR-123).
CREATE TABLE fiscal_period (
    legal_entity_id   VARCHAR(4)  NOT NULL,
    fiscal_year       INTEGER     NOT NULL,
    period_number     INTEGER     NOT NULL,
    start_date        DATE,
    end_date          DATE        NOT NULL,
    status            VARCHAR(10) NOT NULL,
    status_changed_at TIMESTAMP WITH TIME ZONE,
    PRIMARY KEY (legal_entity_id, fiscal_year, period_number),
    CHECK (period_number BETWEEN 1 AND 13),
    CHECK (status IN ('OPEN', 'CLOSING', 'CLOSED'))
);

CREATE INDEX fiscal_period_dates ON fiscal_period (legal_entity_id, start_date, end_date);

-- The notices already processed, kept in the transaction of their effect (INT-014).
CREATE TABLE processed_notice (
    event_id     UUID PRIMARY KEY,
    processed_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT now()
);
