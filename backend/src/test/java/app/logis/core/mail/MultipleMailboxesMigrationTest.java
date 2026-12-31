package app.logis.core.mail;

import app.logis.TestPostgres;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;

import static org.assertj.core.api.Assertions.assertThat;

/** Mailboxes get an own ID: settings, folders, mails, consent and export log of existing ones stay. */
class MultipleMailboxesMigrationTest {

    @Test
    void existingMailboxesMailsAndConsentsSurvive() {
        var name = "mig_" + System.nanoTime();
        var server = new JdbcTemplate(new DriverManagerDataSource(TestPostgres.url(), TestPostgres.username(),
                TestPostgres.password()));
        server.execute("CREATE DATABASE " + name);
        try {
            var base = TestPostgres.url();
            var query = base.contains("?") ? base.substring(base.indexOf('?')) : "";
            var path = base.contains("?") ? base.substring(0, base.indexOf('?')) : base;
            var url = path.substring(0, path.lastIndexOf('/') + 1) + name + query;
            var ds = new DriverManagerDataSource(url, TestPostgres.username(), TestPostgres.password());
            var config = Flyway.configure().dataSource(ds).schemas("core", "vacationrental").defaultSchema("core")
                    .locations("classpath:db/migration/core", "classpath:db/migration/vacationrental");
            config.target("20261224.2100").load().migrate();
            var db = new JdbcTemplate(ds);
            var erika = user(db, "erika");
            var max = user(db, "max");
            // Max removed their mailbox earlier; their mails are still there.
            db.update("INSERT INTO core.mailboxes (owner_user_id, host, port, username, password_enc, cutoff_date, "
                    + "last_poll_at, admin_export_allowed) VALUES (?, 'imap.example.org', 993, 'erika@example.org', 'enc', "
                    + "DATE '2026-11-01', TIMESTAMPTZ '2026-12-01 10:00:00Z', true)", erika);
            db.update("INSERT INTO core.mailbox_folders VALUES (?, 'INBOX', TIMESTAMPTZ '2026-12-01 10:00:00Z'), "
                    + "(?, 'Buchungen', NULL)", erika, erika);
            for (var owner : new Long[] {erika, max}) {
                db.update("INSERT INTO core.mails (owner_user_id, message_id, received_at, raw, result) "
                        + "VALUES (?, '<a@example.org>', now(), 'x'::bytea, 'IGNORED')", owner);
                db.update("INSERT INTO core.mail_exports (admin_user_id, owner_user_id, mail_count, filters) "
                        + "VALUES (?, ?, 1, '{}')", max, owner);
            }
            var before = db.queryForMap("SELECT * FROM core.mailboxes");
            var mails = db.queryForList("SELECT * FROM core.mails ORDER BY id");

            config.target("latest").load().migrate();

            var after = db.queryForMap("SELECT * FROM core.mailboxes");
            var id = after.remove("id");
            assertThat(after.remove("name")).isEqualTo("erika@example.org");
            assertThat(after).isEqualTo(before);
            assertThat(db.queryForList("SELECT name || coalesce(' ' || extract(day FROM last_poll_at), '') "
                    + "FROM core.mailbox_folders WHERE mailbox_id = ? ORDER BY name", String.class, id))
                    .containsExactly("Buchungen", "INBOX 1");
            var mailsAfter = db.queryForList("SELECT * FROM core.mails ORDER BY id");
            assertThat(mailsAfter.stream().map(m -> m.remove("mailbox_id"))).containsExactly(id, null);
            assertThat(mailsAfter).usingRecursiveComparison().isEqualTo(mails);
            assertThat(db.queryForList("SELECT mailbox_id FROM core.mail_exports ORDER BY id", Long.class))
                    .containsExactly((Long) id, null);
            assertThat(db.queryForMap("SELECT object_type, object_id, user_id, role FROM core.object_shares"))
                    .containsEntry("object_type", "mailbox").containsEntry("object_id", id)
                    .containsEntry("user_id", erika).containsEntry("role", "OWNER");
        } finally {
            server.execute("DROP DATABASE IF EXISTS " + name + " WITH (FORCE)");
        }
    }

    private static Long user(JdbcTemplate db, String username) {
        return db.queryForObject("INSERT INTO core.users (username, display_name, role, password_hash) "
                + "VALUES (?, 'Erika Musterfrau', 'USER', '{noop}x') RETURNING id", Long.class, username);
    }
}
