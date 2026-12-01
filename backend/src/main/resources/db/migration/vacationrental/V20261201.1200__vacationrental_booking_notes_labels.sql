-- Notes on bookings and labels of owner uses (change booking-notes-labels). Additive only: existing bookings
-- get no note and no labels.
ALTER TABLE vacationrental.bookings ADD COLUMN note VARCHAR(2000);

-- Labels belong to a unit; unit_id refers to core.units without a foreign key, like bookings.
CREATE TABLE vacationrental.owner_labels
(
    id      BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    unit_id BIGINT      NOT NULL,
    name    VARCHAR(64) NOT NULL
);

CREATE UNIQUE INDEX owner_labels_unit_name_uq ON vacationrental.owner_labels (unit_id, lower(name));

CREATE TABLE vacationrental.booking_labels
(
    booking_id BIGINT NOT NULL REFERENCES vacationrental.bookings (id) ON DELETE CASCADE,
    label_id   BIGINT NOT NULL REFERENCES vacationrental.owner_labels (id) ON DELETE CASCADE,
    PRIMARY KEY (booking_id, label_id)
);

CREATE INDEX booking_labels_label_idx ON vacationrental.booking_labels (label_id);
