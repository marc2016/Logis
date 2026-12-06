-- Optional contact address of an agency for mails from owners (change owner-use-request).
-- Additive only: existing agencies keep all their data and have no contact address.
ALTER TABLE vacationrental.agencies
    ADD COLUMN contact_email VARCHAR(254);
