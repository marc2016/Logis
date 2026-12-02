-- Links to choose a password after an invitation or a reset by an admin (change user-invitations).
-- Only the SHA-256 hash of a token is stored; the token itself exists only in the mail.
CREATE TABLE core.password_links
(
    id         BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    user_id    BIGINT      NOT NULL REFERENCES core.users (id) ON DELETE CASCADE,
    token_hash VARCHAR(64) NOT NULL UNIQUE,
    purpose    VARCHAR(8)  NOT NULL CHECK (purpose IN ('INVITE', 'RESET')),
    expires_at TIMESTAMPTZ NOT NULL,
    used_at    TIMESTAMPTZ,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE INDEX password_links_user_idx ON core.password_links (user_id);
