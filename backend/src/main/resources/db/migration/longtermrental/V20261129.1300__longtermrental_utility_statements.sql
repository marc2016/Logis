-- Utility statements (change utility-statements, design D2). Only new tables; nothing existing changes.
-- property_id refers to core.properties without a foreign key, as modules own their schemas.
CREATE TABLE longtermrental.utility_statements
(
    id          BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    property_id BIGINT      NOT NULL,
    period_from DATE        NOT NULL,
    period_to   DATE        NOT NULL,
    state       VARCHAR(16) NOT NULL DEFAULT 'DRAFT' CHECK (state IN ('DRAFT', 'SETTLED')),
    settled_on  DATE,
    version     BIGINT      NOT NULL DEFAULT 0,
    created_at  TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT utility_statements_period CHECK (period_to >= period_from),
    CONSTRAINT utility_statements_settled CHECK ((state = 'SETTLED') = (settled_on IS NOT NULL)),
    -- Only one statement per property covers a given day.
    CONSTRAINT utility_statements_no_overlap
        EXCLUDE USING gist (property_id WITH =, daterange(period_from, period_to, '[]') WITH &&)
);

-- Frozen cost lines of a settled statement; a draft has none.
CREATE TABLE longtermrental.utility_statement_costs
(
    id           BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    statement_id BIGINT         NOT NULL REFERENCES longtermrental.utility_statements (id) ON DELETE CASCADE,
    position     INTEGER        NOT NULL,
    cost_id      BIGINT         NOT NULL,
    cost_date    DATE           NOT NULL,
    label        VARCHAR(200)   NOT NULL,
    amount       NUMERIC(12, 2) NOT NULL,
    allocation   VARCHAR(16)    NOT NULL CHECK (allocation IN ('AREA', 'OCCUPANTS', 'UNITS', 'DIRECT')),
    unit_id      BIGINT,
    owner_share  NUMERIC(12, 2) NOT NULL
);

CREATE INDEX utility_statement_costs_statement_idx ON longtermrental.utility_statement_costs (statement_id);

-- Frozen results per tenancy of a settled statement. A tenancy with results cannot be deleted.
CREATE TABLE longtermrental.utility_statement_results
(
    id           BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    statement_id BIGINT         NOT NULL REFERENCES longtermrental.utility_statements (id) ON DELETE CASCADE,
    tenancy_id   BIGINT         NOT NULL REFERENCES longtermrental.tenancies (id) ON DELETE RESTRICT,
    unit_id      BIGINT         NOT NULL,
    days         INTEGER        NOT NULL,
    share        NUMERIC(12, 2) NOT NULL,
    advances     NUMERIC(12, 2) NOT NULL,
    -- share - advances: positive is an additional payment, negative a credit.
    result       NUMERIC(12, 2) NOT NULL,
    document_id  BIGINT,
    CONSTRAINT utility_statement_results_uq UNIQUE (statement_id, tenancy_id)
);

CREATE INDEX utility_statement_results_tenancy_idx ON longtermrental.utility_statement_results (tenancy_id);

-- The share of each tenancy in each frozen cost line.
CREATE TABLE longtermrental.utility_statement_shares
(
    result_id    BIGINT         NOT NULL REFERENCES longtermrental.utility_statement_results (id) ON DELETE CASCADE,
    cost_line_id BIGINT         NOT NULL REFERENCES longtermrental.utility_statement_costs (id) ON DELETE CASCADE,
    amount       NUMERIC(12, 2) NOT NULL,
    PRIMARY KEY (result_id, cost_line_id)
);
