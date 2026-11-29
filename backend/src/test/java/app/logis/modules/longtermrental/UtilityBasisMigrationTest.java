package app.logis.modules.longtermrental;

import app.logis.TestPostgres;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;

import static org.assertj.core.api.Assertions.assertThat;

/** Units, costs and tenancies recorded before utility-cost-basis keep their data: no area, „nicht umlagefähig“. */
class UtilityBasisMigrationTest {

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
            config.target("20261128.1300").load().migrate();
            var db = new JdbcTemplate(ds);
            var user = db.queryForObject("INSERT INTO core.users (username, display_name, role, password_hash) "
                    + "VALUES ('anna', 'Anna', 'USER', 'x') RETURNING id", Long.class);
            var entity = db.queryForObject("INSERT INTO core.legal_entities (name, kind, manager_user_id) "
                    + "VALUES ('Beispiel GbR', 'GBR', ?) RETURNING id", Long.class, user);
            var property = db.queryForObject("INSERT INTO core.properties (legal_entity_id, name, multi_unit) "
                    + "VALUES (?, 'Haus Talblick', true) RETURNING id", Long.class, entity);
            var unit = db.queryForObject("INSERT INTO core.units (property_id, name, usage) "
                    + "VALUES (?, 'Whg. 1', 'LONG_TERM_RENTAL') RETURNING id", Long.class, property);
            var cost = db.queryForObject("INSERT INTO core.property_costs (property_id, unit_id, cost_date, amount) "
                    + "VALUES (?, ?, DATE '2026-05-01', 120.00) RETURNING id", Long.class, property, unit);
            var tenancy = db.queryForObject("INSERT INTO longtermrental.tenancies (unit_id, start_date) "
                    + "VALUES (?, DATE '2026-01-01') RETURNING id", Long.class, unit);

            var result = config.target("20261129.1210").load().migrate();

            assertThat(result.migrationsExecuted).isEqualTo(2);
            assertThat(db.queryForObject("SELECT living_area FROM core.units WHERE id = ?", Object.class, unit))
                    .isNull();
            assertThat(db.queryForObject("SELECT allocation FROM core.property_costs WHERE id = ?", String.class,
                    cost)).isEqualTo("NONE");
            assertThat(db.queryForObject("SELECT amount FROM core.property_costs WHERE id = ?", String.class, cost))
                    .isEqualTo("120.00");
            assertThat(db.queryForObject("SELECT occupants FROM longtermrental.tenancies WHERE id = ?", Object.class,
                    tenancy)).isNull();
        } finally {
            server.execute("DROP DATABASE IF EXISTS " + name + " WITH (FORCE)");
        }
    }
}
