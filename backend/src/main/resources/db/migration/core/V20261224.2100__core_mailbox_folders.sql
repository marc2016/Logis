-- A mailbox reads several folders, each with its own time of the last successful poll. core.mailboxes.folder is no
-- longer used but stays, so nothing is lost and the previous version still runs.
CREATE TABLE core.mailbox_folders
(
    owner_user_id BIGINT       NOT NULL REFERENCES core.mailboxes (owner_user_id) ON DELETE CASCADE,
    name          VARCHAR(255) NOT NULL,
    last_poll_at  TIMESTAMPTZ,
    PRIMARY KEY (owner_user_id, name)
);

INSERT INTO core.mailbox_folders (owner_user_id, name, last_poll_at)
SELECT owner_user_id, CASE WHEN upper(folder) = 'INBOX' THEN 'INBOX' ELSE folder END, last_poll_at
FROM core.mailboxes;
