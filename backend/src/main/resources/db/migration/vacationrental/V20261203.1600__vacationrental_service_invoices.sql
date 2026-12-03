-- Invoices of service providers of a holiday home read from mails (change service-invoices, design D2). New tables
-- only; existing data is not touched.
CREATE TABLE vacationrental.service_providers
(
    id            BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    owner_user_id BIGINT       NOT NULL,
    name          VARCHAR(128) NOT NULL,
    -- The unit chosen for the provider's invoices; empty until the first invoice is assigned.
    unit_id       BIGINT
);

CREATE UNIQUE INDEX service_providers_name_uq ON vacationrental.service_providers (owner_user_id, lower(name));

CREATE TABLE vacationrental.service_invoices
(
    id             BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    provider_id    BIGINT         NOT NULL REFERENCES vacationrental.service_providers (id),
    unit_id        BIGINT,
    invoice_number VARCHAR(64)    NOT NULL,
    invoice_date   DATE           NOT NULL,
    net            NUMERIC(12, 2) NOT NULL,
    vat_rate       NUMERIC(5, 2)  NOT NULL,
    vat            NUMERIC(12, 2),
    gross          NUMERIC(12, 2) NOT NULL,
    sum_differs    BOOLEAN        NOT NULL DEFAULT FALSE,
    state          VARCHAR(16)    NOT NULL DEFAULT 'OPEN' CHECK (state IN ('OPEN', 'CONFIRMED', 'DISCARDED')),
    created_at     TIMESTAMPTZ    NOT NULL,
    version        BIGINT         NOT NULL DEFAULT 0
);

CREATE UNIQUE INDEX service_invoices_number_uq ON vacationrental.service_invoices (provider_id, invoice_number);
CREATE INDEX service_invoices_unit_idx ON vacationrental.service_invoices (unit_id);

CREATE TABLE vacationrental.service_invoice_positions
(
    id          BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    invoice_id  BIGINT         NOT NULL REFERENCES vacationrental.service_invoices (id) ON DELETE CASCADE,
    line        INT            NOT NULL,
    position    INT            NOT NULL,
    quantity    NUMERIC(10, 2) NOT NULL,
    description VARCHAR(500)   NOT NULL,
    net         NUMERIC(12, 2) NOT NULL,
    stay_from   DATE,
    stay_to     DATE,
    category_id BIGINT,
    UNIQUE (invoice_id, line)
);

CREATE TABLE vacationrental.service_invoice_costs
(
    id         BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    invoice_id BIGINT         NOT NULL REFERENCES vacationrental.service_invoices (id) ON DELETE CASCADE,
    cost_id    BIGINT         NOT NULL,
    booking_id BIGINT REFERENCES vacationrental.bookings (id) ON DELETE SET NULL,
    amount     NUMERIC(12, 2) NOT NULL
);

CREATE INDEX service_invoice_costs_invoice_idx ON vacationrental.service_invoice_costs (invoice_id);
CREATE INDEX service_invoice_costs_booking_idx ON vacationrental.service_invoice_costs (booking_id);
