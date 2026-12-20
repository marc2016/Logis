# Proposal

Issue: #49

## Why

Logis runs on Spring Boot 3.5, whose open-source support ended on 2026-06-30. Its dependency set no longer receives patch releases for Tomcat, Spring Security, Jackson or Hibernate, so security fixes have to be pinned by hand. Spring Boot 4.0 ends on 2026-12-31, so the backend moves straight to the current line, Spring Boot 4.2.

## What Changes

- Backend on Spring Boot 4.2 (Spring Framework 7, Spring Security 7, Hibernate 7, Tomcat 11, Jackson 3) and Spring Modulith 2.2.
- Modular Spring Boot starters, including the separate Flyway starter, so migrations keep running at startup.
- JSON handling moves from Jackson 2 to Jackson 3 with the Jackson 2 defaults kept, so the JSON the API sends and accepts stays the same. Error responses no longer repeat the default `type` (`about:blank`) and the request path as `instance`.
- Tests move to Testcontainers 2 and the relocated Spring Boot test packages.
- The manual Tomcat version pin is removed; the Spring Boot dependency set provides patched releases again.
- No change to the database schema, stored data, API or UI.

## Capabilities

### New Capabilities

(none)

### Modified Capabilities

- `deployment`: the backend runs on framework releases that still receive security updates.

## Impact

- `backend/pom.xml`, Java imports of Jackson, Testcontainers and Spring Boot test/auto-configuration classes, possibly security and actuator configuration.
- Container images and CI keep Java 21.
- Open Dependabot PR for the Spring Modulith BOM is superseded.
