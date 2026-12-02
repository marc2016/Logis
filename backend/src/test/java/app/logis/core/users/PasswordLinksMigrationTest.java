package app.logis.core.users;

import app.logis.TestPostgres;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;

import static org.assertj.core.api.Assertions.assertThat;

/** Users created before user-invitations keep their password and flags. */
class PasswordLinksMigrationTest {

    @Test
    void existingDataIsUnchanged() {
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
            var config = Flyway.configure().dataSource(ds).schemas("core", "vacationrental", "longtermrental")
                    .defaultSchema("core").locations("classpath:db/migration/core",
                            "classpath:db/migration/vacationrental", "classpath:db/migration/longtermrental");
            config.target("20261201.1200").load().migrate();
            var db = new JdbcTemplate(ds);
            var user = db.queryForObject("INSERT INTO core.users (username, display_name, role, password_hash, "
                    + "password_change_required) VALUES ('anna', 'Anna', 'USER', 'hash-1', true) RETURNING id", Long.class);

            var result = config.target("20261202.1200").load().migrate();

            assertThat(result.migrationsExecuted).isEqualTo(1);
            assertThat(db.queryForObject("SELECT password_hash FROM core.users WHERE id = ?", String.class, user))
                    .isEqualTo("hash-1");
            assertThat(db.queryForObject("SELECT password_change_required FROM core.users WHERE id = ?",
                    Boolean.class, user)).isTrue();
            assertThat(db.queryForObject("SELECT count(*) FROM core.password_links", Integer.class)).isZero();
        } finally {
            server.execute("DROP DATABASE IF EXISTS " + name + " WITH (FORCE)");
        }
    }
}
