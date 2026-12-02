-- Links a user requests for a forgotten password (change password-forgotten). Existing links stay as they are.
ALTER TABLE core.password_links DROP CONSTRAINT password_links_purpose_check;
ALTER TABLE core.password_links ADD CONSTRAINT password_links_purpose_check
    CHECK (purpose IN ('INVITE', 'RESET', 'FORGOT'));
