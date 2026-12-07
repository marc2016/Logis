package app.logis.modules.vacationrental;

import app.logis.TestPostgres;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;

import java.math.BigDecimal;

import static org.assertj.core.api.Assertions.assertThat;

/** Bookings without rent that are already on a statement take the gross of their line (change statement-rent-adoption). */
class StatementRentMigrationTest {

    @Test
    void settledBookingsWithoutRentTakeTheirGross() {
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
            config.target("20261206.1200").load().migrate();
            var db = new JdbcTemplate(ds);
            var statement = db.queryForObject("INSERT INTO vacationrental.statements "
                    + "(unit_id, provider, period_from, period_to, statement_date) "
                    + "VALUES (1, 'Nord', DATE '2027-03-01', DATE '2027-03-31', DATE '2027-04-03') RETURNING id",
                    Long.class);
            var lastMinute = booking(db, "2027-03-01", null, false, "GUEST");
            var withRent = booking(db, "2027-03-05", "760.00", false, "GUEST");
            var cancelled = booking(db, "2027-03-10", null, true, "GUEST");
            var unsettled = booking(db, "2027-03-15", null, false, "GUEST");
            line(db, lastMinute, statement, "312.00");
            line(db, withRent, statement, "790.00");
            line(db, cancelled, statement, "80.00");

            config.target("latest").load().migrate();

            assertThat(rent(db, lastMinute)).isEqualByComparingTo("312.00");
            assertThat(version(db, lastMinute)).isEqualTo(1);
            assertThat(rent(db, withRent)).isEqualByComparingTo("760.00");
            assertThat(version(db, withRent)).isZero();
            assertThat(rent(db, cancelled)).isNull();
            assertThat(rent(db, unsettled)).isNull();
            assertThat(version(db, unsettled)).isZero();
        } finally {
            server.execute("DROP DATABASE IF EXISTS " + name + " WITH (FORCE)");
        }
    }

    private static Long booking(JdbcTemplate db, String arrival, String rent, boolean cancelled, String kind) {
        return db.queryForObject("INSERT INTO vacationrental.bookings "
                + "(unit_id, arrival, departure, adults, expected_rent, cancelled, kind) "
                + "VALUES (1, CAST(? AS DATE), CAST(? AS DATE) + 2, 1, CAST(? AS NUMERIC), ?, ?) RETURNING id",
                Long.class, arrival, arrival, rent, cancelled, kind);
    }

    private static void line(JdbcTemplate db, Long booking, Long statement, String gross) {
        db.update("INSERT INTO vacationrental.statement_lines (booking_id, statement_id, gross) "
                + "VALUES (?, ?, CAST(? AS NUMERIC))", booking, statement, gross);
    }

    private static BigDecimal rent(JdbcTemplate db, Long booking) {
        return db.queryForObject("SELECT expected_rent FROM vacationrental.bookings WHERE id = ?", BigDecimal.class,
                booking);
    }

    private static long version(JdbcTemplate db, Long booking) {
        return db.queryForObject("SELECT version FROM vacationrental.bookings WHERE id = ?", Long.class, booking);
    }
}
