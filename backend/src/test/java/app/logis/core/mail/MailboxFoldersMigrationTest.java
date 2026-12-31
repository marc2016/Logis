package app.logis.core.mail;

import app.logis.TestPostgres;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;

import static org.assertj.core.api.Assertions.assertThat;

/** Existing mailboxes keep their folder and continue from their last poll. */
class MailboxFoldersMigrationTest {

    @Test
    void existingMailboxesKeepFolderAndLastPoll() {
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
            config.target("20261220.0600").load().migrate();
            var db = new JdbcTemplate(ds);
            for (var folder : new String[] {"Buchungen", "inbox"}) {
                var userId = db.queryForObject("INSERT INTO core.users (username, display_name, role, password_hash) "
                        + "VALUES (?, 'Erika Musterfrau', 'USER', '{noop}x') RETURNING id", Long.class, folder);
                db.update("INSERT INTO core.mailboxes (owner_user_id, host, port, username, password_enc, folder, "
                        + "cutoff_date, last_poll_at) VALUES (?, 'imap.example.org', 993, 'erika@example.org', 'enc', ?, "
                        + "DATE '2026-11-01', TIMESTAMPTZ '2026-12-01 10:00:00Z')", userId, folder);
            }
            var before = db.queryForList("SELECT * FROM core.mailboxes ORDER BY owner_user_id");

            config.target("20261224.2100").load().migrate();

            assertThat(db.queryForList("SELECT * FROM core.mailboxes ORDER BY owner_user_id")).isEqualTo(before);
            assertThat(db.queryForList("SELECT name FROM core.mailbox_folders ORDER BY owner_user_id", String.class))
                    .containsExactly("Buchungen", "INBOX");
            assertThat(db.queryForObject("SELECT count(*) FROM core.mailbox_folders f JOIN core.mailboxes m "
                    + "USING (owner_user_id) WHERE f.last_poll_at = m.last_poll_at", Integer.class)).isEqualTo(2);
        } finally {
            server.execute("DROP DATABASE IF EXISTS " + name + " WITH (FORCE)");
        }
    }
}
