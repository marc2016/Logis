package app.logis.modules.longtermrental;

import app.logis.TestPostgres;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;

import static org.assertj.core.api.Assertions.assertThat;

/** Documents attached before tenancy-unit-documents: utility statement PDFs get their category, others none. */
class DocumentCategoryMigrationTest {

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
            config.target("20261202.1400").load().migrate();
            var db = new JdbcTemplate(ds);
            var unit = 4711L;
            var tenancy = db.queryForObject("INSERT INTO longtermrental.tenancies (unit_id, start_date) "
                    + "VALUES (?, DATE '2026-01-01') RETURNING id", Long.class, unit);
            var pdfBytes = "%PDF".getBytes(java.nio.charset.StandardCharsets.US_ASCII);
            var contract = db.queryForObject("INSERT INTO core.documents (owner_type, owner_id, file_name, content_type, "
                    + "size_bytes, content, created_at) VALUES ('longtermrental.tenancy', ?, 'Mietvertrag.pdf', "
                    + "'application/pdf', 4, ?, now()) RETURNING id", Long.class, tenancy, pdfBytes);
            var pdf = db.queryForObject("INSERT INTO core.documents (owner_type, owner_id, file_name, content_type, "
                    + "size_bytes, content, created_at) VALUES ('longtermrental.tenancy', ?, 'Nebenkostenabrechnung 2026.pdf', "
                    + "'application/pdf', 4, ?, now()) RETURNING id", Long.class, tenancy, pdfBytes);
            var statement = db.queryForObject("INSERT INTO longtermrental.utility_statements (property_id, period_from, "
                    + "period_to, state, settled_on) VALUES (1, DATE '2026-01-01', DATE '2026-12-31', 'SETTLED', "
                    + "DATE '2027-03-01') RETURNING id", Long.class);
            db.update("INSERT INTO longtermrental.utility_statement_results (statement_id, tenancy_id, unit_id, days, "
                    + "share, advances, result, document_id) VALUES (?, ?, ?, 365, 100, 100, 0, ?)", statement, tenancy,
                    unit, pdf);

            var result = config.target("20261203.1210").load().migrate();

            assertThat(result.migrationsExecuted).isEqualTo(2);
            assertThat(db.queryForObject("SELECT category FROM core.documents WHERE id = ?", String.class, contract))
                    .isNull();
            assertThat(db.queryForObject("SELECT category FROM core.documents WHERE id = ?", String.class, pdf))
                    .isEqualTo("UTILITY_STATEMENT");
            assertThat(db.queryForObject("SELECT file_name FROM core.documents WHERE id = ?", String.class, contract))
                    .isEqualTo("Mietvertrag.pdf");
        } finally {
            server.execute("DROP DATABASE IF EXISTS " + name + " WITH (FORCE)");
        }
    }
}
