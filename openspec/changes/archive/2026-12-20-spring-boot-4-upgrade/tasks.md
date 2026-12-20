## 1. Build

- [x] 1.1 Set Spring Boot parent to 4.2.x and Spring Modulith to 2.2.x; remove the `tomcat.version` pin
- [x] 1.2 Switch to modular starters (webmvc, flyway) and their test starters; Testcontainers 2 artifacts
- [x] 1.3 Check other pinned versions (PostgreSQL driver, GreenMail) against the new dependency set

## 2. Code

- [x] 2.1 Move Jackson usage to Jackson 3 (`tools.jackson.*`), keep Jackson 2 defaults
- [x] 2.2 Fix relocated Spring Boot packages (auto-configuration conditions, actuator, test annotations)
- [x] 2.3 Fix Spring Security 7, Hibernate 7 and Spring Framework 7 API changes the compiler or tests report
- [x] 2.4 Move tests to Testcontainers 2 packages

## 3. Verify

- [x] 3.1 Backend tests green (`./mvnw test`), including migration and module structure tests
- [x] 3.2 Start the dev stack and check sign-in and a few API responses for unchanged JSON
- [x] 3.3 Frontend tests and build unaffected (no frontend file changed)
