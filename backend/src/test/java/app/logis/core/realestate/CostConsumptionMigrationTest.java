package app.logis.core.realestate;

import app.logis.TestPostgres;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;

import static org.assertj.core.api.Assertions.assertThat;

/** Costs recorded before consumption-costs keep their allocation and get no meter kind or base share. */
class CostConsumptionMigrationTest {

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
            config.target("20261203.1400").load().migrate();
            var db = new JdbcTemplate(ds);
            var user = db.queryForObject("INSERT INTO core.users (username, display_name, role, password_hash) "
                    + "VALUES ('anna', 'Anna', 'USER', 'x') RETURNING id", Long.class);
            var entity = db.queryForObject("INSERT INTO core.legal_entities (name, kind, manager_user_id) "
                    + "VALUES ('Beispiel GbR', 'GBR', ?) RETURNING id", Long.class, user);
            var property = db.queryForObject("INSERT INTO core.properties (legal_entity_id, name, multi_unit) "
                    + "VALUES (?, 'Haus Talblick', true) RETURNING id", Long.class, entity);
            var unit = db.queryForObject("INSERT INTO core.units (property_id, name, usage, living_area) "
                    + "VALUES (?, 'Whg. 1', 'LONG_TERM_RENTAL', 60.00) RETURNING id", Long.class, property);

            var cost = db.queryForObject("INSERT INTO core.property_costs (property_id, cost_date, amount, allocation) "
                    + "VALUES (?, DATE '2027-06-01', 1000.00, 'AREA') RETURNING id", Long.class, property);

            var result = config.target("20261203.1510").load().migrate();

            assertThat(result.migrationsExecuted).isEqualTo(2);
            assertThat(db.queryForObject("SELECT allocation FROM core.property_costs WHERE id = ?", String.class, cost))
                    .isEqualTo("AREA");
            assertThat(db.queryForObject("SELECT meter_kind FROM core.property_costs WHERE id = ?", Object.class, cost))
                    .isNull();
            assertThat(db.queryForObject("SELECT base_share FROM core.property_costs WHERE id = ?", Object.class, cost))
                    .isNull();
            assertThat(unit).isNotNull();
        } finally {
            server.execute("DROP DATABASE IF EXISTS " + name + " WITH (FORCE)");
        }
    }
}
