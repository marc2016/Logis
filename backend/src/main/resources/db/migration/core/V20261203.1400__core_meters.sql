-- Meters of properties and units with dated readings (change meters). New tables only.
CREATE TABLE core.meters
(
    id          BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    property_id BIGINT      NOT NULL REFERENCES core.properties (id) ON DELETE CASCADE,
    -- NULL: a meter of the whole property, e.g. „Allgemeinstrom“.
    unit_id     BIGINT REFERENCES core.units (id) ON DELETE CASCADE,
    kind        VARCHAR(16) NOT NULL CHECK (kind IN ('HEAT', 'HOT_WATER', 'COLD_WATER', 'ELECTRICITY')),
    number      VARCHAR(64) NOT NULL,
    measure     VARCHAR(16) NOT NULL CHECK (measure IN ('KWH', 'CUBIC_METRES', 'UNITS')),
    note        VARCHAR(500),
    archived    BOOLEAN     NOT NULL DEFAULT FALSE,
    version     BIGINT      NOT NULL DEFAULT 0,
    created_at  TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE INDEX meters_property_idx ON core.meters (property_id);

CREATE TABLE core.meter_readings
(
    id           BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    meter_id     BIGINT         NOT NULL REFERENCES core.meters (id) ON DELETE CASCADE,
    reading_date DATE           NOT NULL,
    value        NUMERIC(14, 3) NOT NULL CHECK (value >= 0),
    created_at   TIMESTAMPTZ    NOT NULL DEFAULT now(),
    CONSTRAINT meter_readings_day_uq UNIQUE (meter_id, reading_date)
);
