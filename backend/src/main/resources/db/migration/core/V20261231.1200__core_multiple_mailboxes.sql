-- Several mailboxes per user, each shareable on its own: mailboxes get an ID as primary key instead of the user's ID.
-- Existing mailboxes, folders, mails, consents and export log rows stay.
ALTER TABLE core.mailbox_folders DROP CONSTRAINT mailbox_folders_owner_user_id_fkey;
ALTER TABLE core.mailbox_folders DROP CONSTRAINT mailbox_folders_pkey;

ALTER TABLE core.mailboxes DROP CONSTRAINT mailboxes_pkey;
ALTER TABLE core.mailboxes ADD COLUMN id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY;
ALTER TABLE core.mailboxes ADD COLUMN name VARCHAR(100);
UPDATE core.mailboxes SET name = left(username, 100);
ALTER TABLE core.mailboxes ALTER COLUMN name SET NOT NULL;
CREATE INDEX mailboxes_owner_idx ON core.mailboxes (owner_user_id);

ALTER TABLE core.mailbox_folders ADD COLUMN mailbox_id BIGINT REFERENCES core.mailboxes (id) ON DELETE CASCADE;
UPDATE core.mailbox_folders f SET mailbox_id = m.id FROM core.mailboxes m WHERE m.owner_user_id = f.owner_user_id;
ALTER TABLE core.mailbox_folders DROP COLUMN owner_user_id;
ALTER TABLE core.mailbox_folders ADD PRIMARY KEY (mailbox_id, name);

-- Empty for mails whose mailbox was removed: only their owner sees them.
ALTER TABLE core.mails ADD COLUMN mailbox_id BIGINT REFERENCES core.mailboxes (id) ON DELETE SET NULL;
UPDATE core.mails t SET mailbox_id = m.id FROM core.mailboxes m WHERE m.owner_user_id = t.owner_user_id;
CREATE INDEX mails_mailbox_idx ON core.mails (mailbox_id, received_at DESC);

INSERT INTO core.object_shares (object_type, object_id, user_id, role)
SELECT 'mailbox', id, owner_user_id, 'OWNER' FROM core.mailboxes;

-- The name at the time of the export; earlier rows have none, there was one mailbox per user.
ALTER TABLE core.mail_exports ADD COLUMN mailbox_id BIGINT REFERENCES core.mailboxes (id) ON DELETE SET NULL;
ALTER TABLE core.mail_exports ADD COLUMN mailbox_name VARCHAR(100);
UPDATE core.mail_exports e SET mailbox_id = m.id FROM core.mailboxes m WHERE m.owner_user_id = e.owner_user_id;
CREATE INDEX mail_exports_mailbox_idx ON core.mail_exports (mailbox_id, created_at DESC);
