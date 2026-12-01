package app.logis.modules.vacationrental;

import app.logis.TestPostgres;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;

import static org.assertj.core.api.Assertions.assertThat;

/** Bookings recorded before booking-notes-labels keep their data and get no note and no labels. */
class BookingNotesLabelsMigrationTest {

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
            config.target("20261129.1300").load().migrate();
            var db = new JdbcTemplate(ds);
            var user = db.queryForObject("INSERT INTO core.users (username, display_name, role, password_hash) "
                    + "VALUES ('anna', 'Anna', 'USER', 'x') RETURNING id", Long.class);
            var entity = db.queryForObject("INSERT INTO core.legal_entities (name, kind, manager_user_id) "
                    + "VALUES ('Beispiel GbR', 'GBR', ?) RETURNING id", Long.class, user);
            var property = db.queryForObject("INSERT INTO core.properties (legal_entity_id, name, multi_unit) "
                    + "VALUES (?, 'Haus Waldeck', false) RETURNING id", Long.class, entity);
            var unit = db.queryForObject("INSERT INTO core.units (property_id, name, usage) "
                    + "VALUES (?, 'Haus Waldeck', 'VACATION_RENTAL') RETURNING id", Long.class, property);
            var booking = db.queryForObject("INSERT INTO vacationrental.bookings (unit_id, arrival, departure, adults, "
                    + "guest_name, kind) VALUES (?, DATE '2027-03-05', DATE '2027-03-12', 2, 'Erika Musterfrau', 'GUEST') "
                    + "RETURNING id", Long.class, unit);

            var result = config.target("20261201.1200").load().migrate();

            assertThat(result.migrationsExecuted).isEqualTo(1);
            assertThat(db.queryForObject("SELECT note FROM vacationrental.bookings WHERE id = ?", Object.class,
                    booking)).isNull();
            assertThat(db.queryForObject("SELECT guest_name FROM vacationrental.bookings WHERE id = ?", String.class,
                    booking)).isEqualTo("Erika Musterfrau");
            assertThat(db.queryForObject("SELECT count(*) FROM vacationrental.booking_labels", Integer.class)).isZero();
        } finally {
            server.execute("DROP DATABASE IF EXISTS " + name + " WITH (FORCE)");
        }
    }
}
