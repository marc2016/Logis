# Design

## Context

The backend uses Spring Boot 3.5.16 with Spring Modulith 1.4, Jackson 2 (`com.fasterxml.jackson.databind` in about 30 files), Testcontainers 1.x, Flyway via `flyway-core`, actuator health on a separate management port, and a manual `tomcat.version` pin. Java is 21.

## Goals / Non-Goals

**Goals:** Spring Boot 4.2 and Spring Modulith 2.2, all tests green, identical API JSON, existing data untouched.

**Non-Goals:** Java 25, new features, refactoring beyond what the upgrade needs, the other open dependency PRs.

## Decisions

- **Target 4.2.x, not 4.0/4.1.** 4.0 support ends 2026-12-31; 4.2 is the current line. Spring Modulith 2.2 is the matching release.
- **Jackson 3, not the Jackson 2 compatibility module.** The compatibility module is deprecated and would only defer the work. Code moves to `tools.jackson.*` (`JsonMapper`, `JsonNode`, `JacksonException`); annotations stay in `com.fasterxml.jackson.annotation`. Libraries that bring Jackson 2 themselves (e.g. the Anthropic SDK) keep it on the classpath; Logis code must not import it, except where such a library's API throws a Jackson 2 exception (WebAuthn options).
- **JSON stays the same.** Jackson 3 changed several defaults (alphabetical property order, failing on `null` for primitives, enums via `toString`, failing on trailing tokens). `spring.jackson.use-jackson2-defaults: true` restores the Jackson 2 defaults, so requests and responses keep their exact form. Dropping it later is a separate change that needs the frontend checked.
- **Error bodies lose two redundant fields.** With Spring Framework 7, problem responses no longer contain `"type":"about:blank"` (absent `type` means the same per RFC 9457) or `"instance"` with the request path. The frontend reads only `detail` and a non-default `type`, which are unchanged; the difference is accepted rather than patched back.
- **Modular starters.** `spring-boot-starter-web` becomes `spring-boot-starter-webmvc`; Flyway gets `spring-boot-starter-flyway`, because `flyway-core` alone no longer triggers auto-configuration. Test starters per technology where tests need them (MockMvc, data JPA).
- **Testcontainers 2.** Artifacts `testcontainers-junit-jupiter` and `testcontainers-postgresql`; `PostgreSQLContainer` moves to `org.testcontainers.postgresql`.
- **No schema change.** Hibernate 7 must still validate the existing schema (`ddl-auto: validate`); no Flyway migration is added.

## Verification

The dev stack was started twice against the same database, once from `main` and once from this branch, and 47 GET endpoints were compared byte for byte as user `anna`: all successful responses and the sign-in headers and cookies are identical; only error bodies differ as described above.

## Risks / Trade-offs

- Hibernate 7 type mapping (JSON columns via `@JdbcTypeCode`) could validate differently → covered by the migration and integration tests against PostgreSQL.
- Security DSL changes in Spring Security 7 could alter access rules → covered by the existing security and integration tests.
- Behavior changes not covered by tests → the e2e suite in CI runs on the PR branch's merge to `main`; check it before release.

## Migration Plan

Deploy as usual; Flyway finds no new migration. Rollback is redeploying the previous image, as the database is not changed.
