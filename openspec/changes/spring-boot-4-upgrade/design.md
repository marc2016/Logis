# Design

## Context

The backend uses Spring Boot 3.5.16 with Spring Modulith 1.4, Jackson 2 (`com.fasterxml.jackson.databind` in about 30 files), Testcontainers 1.x, Flyway via `flyway-core`, actuator health on a separate management port, and a manual `tomcat.version` pin. Java is 21.

## Goals / Non-Goals

**Goals:** Spring Boot 4.2 and Spring Modulith 2.2, all tests green, identical API JSON, existing data untouched.

**Non-Goals:** Java 25, new features, refactoring beyond what the upgrade needs, the other open dependency PRs.

## Decisions

- **Target 4.2.x, not 4.0/4.1.** 4.0 support ends 2026-12-31; 4.2 is the current line. Spring Modulith 2.2 is the matching release.
- **Jackson 3, not the Jackson 2 compatibility module.** The compatibility module is deprecated and would only defer the work. Code moves to `tools.jackson.*` (`JsonMapper`, `JsonNode`, `JacksonException`); annotations stay in `com.fasterxml.jackson.annotation`. Libraries that bring Jackson 2 themselves (e.g. the Anthropic SDK) keep it on the classpath; Logis code must not import it.
- **JSON stays the same.** Jackson 3 and Spring Boot 4 defaults (dates as ISO strings, unknown properties) are checked against the existing controller tests and the frontend's expectations; where a default differs, it is set back in configuration.
- **Modular starters.** `spring-boot-starter-web` becomes `spring-boot-starter-webmvc`; Flyway gets `spring-boot-starter-flyway`, because `flyway-core` alone no longer triggers auto-configuration. Test starters per technology where tests need them (MockMvc, data JPA).
- **Testcontainers 2.** Artifacts `testcontainers-junit-jupiter` and `testcontainers-postgresql`; `PostgreSQLContainer` moves to `org.testcontainers.postgresql`.
- **No schema change.** Hibernate 7 must still validate the existing schema (`ddl-auto: validate`); no Flyway migration is added.

## Risks / Trade-offs

- Hibernate 7 type mapping (JSON columns via `@JdbcTypeCode`) could validate differently → covered by the migration and integration tests against PostgreSQL.
- Security DSL changes in Spring Security 7 could alter access rules → covered by the existing security and integration tests.
- Behavior changes not covered by tests → the e2e suite in CI runs on the PR branch's merge to `main`; check it before release.

## Migration Plan

Deploy as usual; Flyway finds no new migration. Rollback is redeploying the previous image, as the database is not changed.
