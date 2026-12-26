# DevTrack — Phase 1: Project Foundation (Complete Study Guide)

> **Status:** Phase 1 Complete & Verified against live MySQL 26.10.0  
> **Stack:** Java 21.0.11 · Spring Boot 3.5.16 · Maven 3.10.3 · MySQL 26.10.0 · H2 (tests) · OpenAPI 3 / Swagger  
> **Workspace:** `/Users/rishidangi/Documents/DevTrack 3`

---

## 1. Phase 1 Overview & Verification Result

Phase 1 established the engineering foundation of **DevTrack**—a modular layered monolith backend built natively on Apple Silicon macOS with zero Docker dependency.

### Your Live Verification Response

```http
HTTP/1.1 200
X-Content-Type-Options: nosniff
X-XSS-Protection: 0
Cache-Control: no-cache, no-store, max-age=0, must-revalidate
Pragma: no-cache
Expires: 0
X-Frame-Options: DENY
Content-Type: application/json
Transfer-Encoding: chunked
Date: Sat, 26 Dec 2026 02:27:49 GMT

{"status":"UP","service":"devtrack","database":"UP","timestamp":"2026-12-26T02:27:49.856579Z"}
```

### What Every Single Header & Field Proves

| Header / Field | Meaning | Why It's There |
| :--- | :--- | :--- |
| `HTTP/1.1 200` | Request succeeded | Controller returned `ResponseEntity.status(HttpStatus.OK)` |
| `X-Content-Type-Options: nosniff` | Prevents browsers from MIME-sniffing responses | Added automatically by Spring Security's `HeaderWriterFilter` |
| `X-XSS-Protection: 0` | Disables legacy broken browser XSS filters | Modern Spring Security default (rely on CSP instead) |
| `Cache-Control: no-cache, no-store, max-age=0, must-revalidate` + `Pragma` + `Expires` | Stops proxies/browsers from caching dynamic API data | Prevents leaking sensitive authenticated responses from cache |
| `X-Frame-Options: DENY` | Blocks embedding in `<iframe>` tags | Defends against clickjacking attacks |
| `Content-Type: application/json` | Body serialized as JSON | Produced by Jackson via `@RestController` |
| `Transfer-Encoding: chunked` | Streamed without pre-computing `Content-Length` | Standard embedded Tomcat HTTP/1.1 behavior |
| `"status":"UP"` | Spring Boot web app is alive and healthy | Confirms `DispatcherServlet` + controller routing work |
| `"database":"UP"` | Real JDBC connection from HikariCP to MySQL 26.10.0 passed `isValid(2)` | Proves driver, credentials, database, and pool all work |
| `"timestamp":"2026-12-26T02:27:49.856579Z"` | UTC timestamp (`Z` = Zulu/UTC) | Produced by `Instant.now()` + Jackson JSR-310 module |

*(Also notice the 5h30m difference: IST `07:57:49` → UTC `02:27:49Z`. Storing/returning UTC everywhere avoids timezone bugs.)*

### What Was Verified in Phase 1
- Git repository initialized with `.gitignore` and `.env.example`
- Layered package architecture created under `com.devtrack`
- Maven compiles cleanly with Java `21.0.11` (`release 21`)
- All dependencies resolve cleanly (`Spring Boot 3.5.16`, `Hibernate 6.6.53.Final`, `mysql-connector-j:26.10.0`, `jjwt:0.13.0`, `springdoc:2.8.5`, `H2`)
- Automated tests pass (`HealthControllerTest`: 2/2 passed)
- Live backend connects to local MySQL `26.10.0` via HikariCP and serves `GET /api/v1/health` → `200 OK`

---

## 2. Environment Setup & Key Engineering Fixes

### Why `JAVA_HOME` Mattered on Your Mac
- `java -version` pointed to Oracle **JDK 21.0.11**.
- Homebrew's `/opt/homebrew/bin/mvn` script falls back to `/opt/homebrew/opt/openjdk` (**JDK 27.0.1.1**) when `JAVA_HOME` is unset:
  ```bash
  JAVA_HOME="${JAVA_HOME:-/opt/homebrew/opt/openjdk/libexec/openjdk.jdk/Contents/Home}" exec ".../mvn" "$@"
  ```
- **Fix:** Export `JAVA_HOME=$(/usr/libexec/java_home -v 21)` in `~/.zshrc` (or before Maven commands) so both compilation and runtime stay locked to Java 21 LTS.

### Why We Created a Dedicated MySQL User & `utf8mb4` Database
- **Least privilege:** The app connects as `devtrack_user` with permissions *only* on `devtrack_db`, never as `root`.
- **Character set (`utf8mb4` / `utf8mb4_unicode_ci`):** MySQL's legacy `utf8` only stores up to 3 bytes per character and breaks on emojis and certain symbols. `utf8mb4` supports the full 4-byte Unicode range.

### Folder & Package Layout (Modular Layered Monolith)

```text
DevTrack 3/
├── .env.example                 # Template for environment variables (safe to commit)
├── .gitignore                   # Blocks secrets, build artifacts, node_modules, OS files
├── backend/
│   ├── pom.xml                  # Maven build descriptor & dependency declarations
│   └── src/
│       ├── main/
│       │   ├── java/com/devtrack/
│       │   │   ├── DevTrackApplication.java   # Boot entry point
│       │   │   ├── config/                    # Security, CORS, OpenAPI, JPA auditing beans
│       │   │   ├── security/                  # Phase 3: JWT filter, token service, principal
│       │   │   ├── controller/                # HTTP endpoints, validation, status codes
│       │   │   ├── service/                   # Business logic, RBAC, @Transactional boundaries
│       │   │   ├── repository/                # Spring Data JPA interfaces & JPQL queries
│       │   │   ├── entity/                    # Phase 2: JPA entities mapped to MySQL tables
│       │   │   ├── dto/
│       │   │   │   ├── request/               # Incoming validated API payloads
│       │   │   │   └── response/              # Outgoing API payloads (never expose entities)
│       │   │   ├── mapper/                    # Explicit entity <-> DTO converters
│       │   │   ├── exception/                 # Custom exceptions + @RestControllerAdvice
│       │   │   └── enums/                     # Domain enums stored as STRING
│       │   └── resources/
│       │       ├── application.yml            # Shared defaults across all environments
│       │       ├── application-dev.yml        # Local MySQL 26.10.0 profile
│       │       └── application-test.yml       # Fast in-memory H2 (MODE=MySQL) test profile
│       └── test/
│           └── java/com/devtrack/
│               └── HealthControllerTest.java  # MockMvc integration test
├── frontend/                    # Phase 9: React + Vite app
└── docs/                        # Guides, ER diagram, architecture notes
```

**Why this layering works:** Every package has a single, clear responsibility. HTTP details stay in `controller`, business rules and transactions live in `service`, SQL/ORM lives in `repository`, and database models never leak directly over REST because `dto` + `mapper` isolate the API contract.

---

## 3. Complete Dependency Breakdown (`backend/pom.xml`)

### Parent & Properties
- **`spring-boot-starter-parent:3.5.16`**: Manages compatible versions for ~100+ Spring, Hibernate, Jackson, Tomcat, and JUnit libraries via its BOM (Bill of Materials). That's why most dependencies below omit `<version>` tags. It also configures sensible Maven plugin defaults (UTF-8 encoding, Java compilation, executable JAR packaging).
- **`<java.version>21</java.version>`**: Tells `maven-compiler-plugin` to compile with `--release 21`.
- **`<mysql-connector-j.version>26.10.0</mysql-connector-j.version>`**: Matches your locally installed Homebrew MySQL `26.10.0`.
- **`<jjwt.version>0.13.0</jjwt.version>`**: Latest stable JJWT library for Phase 3 JWT signing/parsing.
- **`<springdoc.version>2.8.5</springdoc.version>`**: `springdoc-openapi` **v2.x** is the branch designed for **Spring Boot 3.x** (`v3.x` is for Spring Boot 4.x).

### Every Dependency Explained

| Dependency | Scope | What It Provides | Transitive Highlights | Used In |
| :--- | :--- | :--- | :--- | :--- |
| `spring-boot-starter-web` | compile | REST controllers, MVC routing, embedded web server, JSON serialization | Embedded Tomcat 10.1, Spring MVC, Jackson (incl. `jsr310` for `Instant`/dates) | Phase 1+ |
| `spring-boot-starter-data-jpa` | compile | ORM, repository abstraction, declarative transactions | Hibernate 6.6, Spring Data JPA, HikariCP pool, Jakarta Persistence API | Phase 2+ |
| `spring-boot-starter-security` | compile | Authentication/authorization filter chain, BCrypt hashing, method security | Spring Security 6 Web/Config/Core/Crypto | Phase 1 (scaffold), Phase 3+ (JWT) |
| `spring-boot-starter-validation` | compile | Declarative input validation (`@NotBlank`, `@Size`, `@Email`, `@Valid`) | Hibernate Validator, Jakarta Validation API | Phase 3+ |
| `com.mysql:mysql-connector-j` | `runtime` | JDBC driver (`com.mysql.cj.jdbc.Driver`) speaking the MySQL wire protocol | Runtime only—your Java code uses standard `java.sql` / JPA interfaces, not vendor classes | Phase 1+ (dev/prod) |
| `io.jsonwebtoken:jjwt-api` | compile | Public JWT interfaces (`Jwts`, `Claims`, builders) | Clean compile-time boundary | Phase 3 |
| `io.jsonwebtoken:jjwt-impl` | `runtime` | Actual crypto signing/verification implementation | Kept `runtime` to prevent coupling code to internals | Phase 3 |
| `io.jsonwebtoken:jjwt-jackson` | `runtime` | Uses Jackson to serialize/deserialize JWT JSON claims | Avoids adding a second JSON library | Phase 3 |
| `springdoc-openapi-starter-webmvc-ui` | compile | Auto-generates OpenAPI 3 JSON (`/v3/api-docs`) + interactive Swagger UI (`/swagger-ui.html`) | Swagger UI static assets + annotation scanner | Phase 1+, Phase 10 |
| `spring-boot-starter-test` | `test` | Unit & integration testing stack | JUnit 5 (Jupiter), Mockito, AssertJ, Spring Test, MockMvc, JSONPath | Phase 1+ |
| `spring-security-test` | `test` | Testing helpers for secured endpoints (`@WithMockUser`, JWT mock post-processors) | Never ships in production JAR | Phase 3+ |
| `com.h2database:h2` | `test` | Fast in-memory relational DB supporting `MODE=MySQL` | Lets `mvn test` run without Docker or live MySQL | Phase 1+ |

**Understanding Maven Scopes:**
- `compile` (default): Available at compile time, test time, and packaged into the final JAR.
- `runtime`: NOT on the compile classpath (enforces coding to interfaces), present when running tests and the final app.
- `test`: ONLY available while compiling and running tests; excluded from the deployable JAR.

**Build Plugin:** `spring-boot-maven-plugin` enables `mvn spring-boot:run` and packages a self-contained "fat JAR" containing all dependencies plus an embedded Tomcat server.

---

## 4. Configuration Files Explained Line-by-Line

### `.gitignore`
Prevents committing:
- `backend/target/` — generated bytecode and JARs (reproducible via Maven).
- `.env`, `.env.*`, `application-local.yml` — real secrets/passwords (`!.env.example` keeps the safe template tracked!).
- `frontend/node_modules/`, `frontend/dist/`, `frontend/.vite/` — frontend packages and build outputs.
- `.idea/`, `*.iml`, `.vscode/`, `.DS_Store` — personal IDE and macOS metadata.

### `.env.example`
Documents the exact environment variables the backend reads without exposing real credentials. You copy/export these locally or inject them via your hosting platform in production.

### `application.yml` (Shared Base Configuration)

```yaml
server:
  port: ${SERVER_PORT:8080}

spring:
  application:
    name: devtrack
  profiles:
    active: ${SPRING_PROFILES_ACTIVE:dev}
  jpa:
    open-in-view: false
    properties:
      hibernate:
        jdbc:
          time_zone: UTC

springdoc:
  api-docs:
    path: /v3/api-docs
  swagger-ui:
    path: /swagger-ui.html
    operations-sorter: method
```

- **`${VAR:default}` syntax:** Spring reads environment variable `VAR`; if absent, it falls back to `default`.
- **`spring.profiles.active`:** Chooses which `application-<profile>.yml` file gets merged on top of `application.yml`.
- **`spring.jpa.open-in-view: false`:** **Critical backend best practice.** Disables the `OpenEntityManagerInViewInterceptor`, ensuring the Hibernate session closes immediately when the `@Transactional` service method returns. Prevents holding DB connections open during slow JSON serialization and makes accidental lazy-loading outside transactions fail loudly in development (`LazyInitializationException`) instead of silently firing N+1 queries in production.
- **`hibernate.jdbc.time_zone: UTC`:** Ensures timestamps are always written and read in UTC regardless of the machine's local timezone (IST on your Mac vs UTC on Linux servers).
- **`operations-sorter: method`:** Groups Swagger endpoints nicely by HTTP method (`GET`, `POST`, `PATCH`, `DELETE`).

### `application-dev.yml` (Local MySQL Profile)

```yaml
spring:
  datasource:
    url: ${DB_URL:jdbc:mysql://localhost:3306/devtrack_db?useSSL=false&allowPublicKeyRetrieval=true&serverTimezone=UTC}
    username: ${DB_USERNAME:devtrack_user}
    password: ${DB_PASSWORD:}
    driver-class-name: com.mysql.cj.jdbc.Driver
    hikari:
      pool-name: devtrack-hikari-pool
      maximum-pool-size: 10
      minimum-idle: 2
      connection-timeout: 5000

  jpa:
    hibernate:
      ddl-auto: update
    show-sql: false
    properties:
      hibernate:
        format_sql: true

logging:
  level:
    com.devtrack: DEBUG
    org.hibernate.SQL: DEBUG
```

- **JDBC URL query parameters:**
  - `useSSL=false`: Localhost loopback dev traffic doesn't need TLS setup (enable SSL in production!).
  - `allowPublicKeyRetrieval=true`: Required by MySQL 8+/26's default `caching_sha2_password` auth plugin when connecting without SSL.
  - `serverTimezone=UTC`: Aligns JDBC driver date/time handling with Hibernate's UTC setting.
- **HikariCP Pool Settings:**
  - `maximum-pool-size: 10`: Caps concurrent MySQL connections (too many connections thrash DB CPU/memory; small pools are actually faster).
  - `minimum-idle: 2`: Keeps 2 warm connections ready for instant response.
  - `connection-timeout: 5000`: Fails fast after 5 seconds if the pool is exhausted rather than hanging requests forever.
- **`ddl-auto: update`:** Tells Hibernate to auto-create/alter tables from JPA entities during local dev. *Never use in production*—switch to `validate` plus versioned SQL migrations (Flyway/Liquibase) so schema changes are reviewed, repeatable, and reversible.
- **`show-sql: false` + `org.hibernate.SQL: DEBUG`:** `show-sql: true` dumps raw text to `System.out` (no timestamps, no log levels, can't filter). Using the SLF4J logger gives structured, formatted SQL controllable per environment.

### `application-test.yml` (Automated Test Profile)

```yaml
spring:
  datasource:
    url: jdbc:h2:mem:devtrack_test;MODE=MySQL;DATABASE_TO_LOWER=TRUE;DEFAULT_NULL_ORDERING=HIGH;DB_CLOSE_DELAY=-1
    username: sa
    password:
    driver-class-name: org.h2.Driver

  jpa:
    hibernate:
      ddl-auto: create-drop
```

- **`jdbc:h2:mem:devtrack_test`**: Creates an isolated in-memory database inside the test JVM (no disk I/O, no external server).
- **`MODE=MySQL`**: Makes H2 mimic MySQL SQL dialect behavior.
- **`DATABASE_TO_LOWER=TRUE`**: Matches MySQL lowercase table/column identifier conventions.
- **`DEFAULT_NULL_ORDERING=HIGH`**: Aligns `NULL` sorting behavior with MySQL.
- **`DB_CLOSE_DELAY=-1`**: Keeps the in-memory DB alive until the JVM exits (otherwise H2 drops it when the last connection closes).
- **`ddl-auto: create-drop`**: Builds a fresh schema at test startup and drops it on shutdown.
- **Caveat (great interview point!):** H2 `MODE=MySQL` is *not* 100% identical to real MySQL (differences exist in JSON functions, locks, full-text indexes, and `EXPLAIN` plans). That's why we verify schema & critical queries against your native MySQL 26.10.0 too.

---

## 5. Java Source Files — Line-by-Line Walkthrough

### A. `DevTrackApplication.java`

```java
@SpringBootApplication
public class DevTrackApplication {

    public static void main(String[] args) {
        SpringApplication.run(DevTrackApplication.class, args);
    }
}
```

- **`@SpringBootApplication`** is a meta-annotation combining three annotations:
  1. `@SpringBootConfiguration`: Marks this class as a source of Spring `@Bean` definitions.
  2. `@EnableAutoConfiguration`: Inspects the classpath (`spring-boot-starter-web`, `data-jpa`, `security`, etc.) and automatically configures Tomcat, Jackson, `DataSource`, HikariCP, `EntityManagerFactory`, `SecurityFilterChain`, etc., backing off whenever you define your own bean.
  3. `@ComponentScan`: Scans `com.devtrack` and every sub-package for `@Component`, `@RestController`, `@Service`, `@Repository`, `@Configuration`.
- **`SpringApplication.run(...)`** internally:
  1. Creates the `ApplicationContext` (Spring IoC container).
  2. Loads `application.yml` + active profile YAML + environment variables.
  3. Scans & instantiates singleton beans, resolving constructor dependencies (Dependency Injection).
  4. Runs auto-configurations (starts HikariCP pool, initializes Hibernate `EntityManagerFactory`, registers security filters).
  5. Starts embedded Tomcat on port `8080` and begins listening for HTTP requests.

### B. `SecurityConfig.java`

```java
@Configuration
@EnableWebSecurity
public class SecurityConfig {

    @Bean
    public SecurityFilterChain securityFilterChain(HttpSecurity http) throws Exception {
        http
                .csrf(AbstractHttpConfigurer::disable)
                .sessionManagement(session ->
                        session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .authorizeHttpRequests(auth -> auth
                        .requestMatchers(
                                "/api/v1/health",
                                "/swagger-ui/**",
                                "/swagger-ui.html",
                                "/v3/api-docs/**"
                        ).permitAll()
                        .anyRequest().authenticated()
                );

        return http.build();
    }
}
```

- **`@Configuration`**: Marks the class as a provider of Spring beans.
- **`@EnableWebSecurity`**: Activates Spring Security's servlet filter chain integration (`springSecurityFilterChain`).
- **`@Bean public SecurityFilterChain ...`**: Replaces Spring Boot's default "lock everything with a generated password" configuration with our explicit rules.
- **`.csrf(AbstractHttpConfigurer::disable)`**: CSRF exploits browsers automatically attaching session cookies to cross-origin requests. Because DevTrack uses stateless JWTs in the `Authorization` header (never cookies), browsers won't auto-send credentials, making CSRF protection unnecessary. *(In Phase 3, if you ever switched to HttpOnly cookies, you would re-enable CSRF.)*
- **`.sessionCreationPolicy(SessionCreationPolicy.STATELESS)`**: Tells Spring Security never to create or use an `HttpSession` (`JSESSIONID` cookie). Every request must prove its identity on its own—essential for REST APIs and horizontal scaling.
- **`.requestMatchers(...).permitAll()`**: Explicitly opens only health check and OpenAPI/Swagger documentation paths.
- **`.anyRequest().authenticated()`**: "Secure by default" — any new endpoint added in Phases 2–8 is automatically protected unless explicitly whitelisted.
- **Why `/api/v1/projects` returned `403 Forbidden` in our test:** Without an `AuthenticationEntryPoint` (added in Phase 3 alongside JWT), Spring Security 6's `Http403ForbiddenEntryPoint` responds with `403` when no auth mechanism (form login / HTTP basic / JWT entry point) is registered. In Phase 3 we will wire a custom entry point so missing/invalid tokens return `401 Unauthorized` and insufficient permissions return `403 Forbidden`.

### C. `HealthResponse.java`

```java
public record HealthResponse(
        String status,
        String service,
        String database,
        Instant timestamp
) {
}
```

- **Java `record`:** Introduced in Java 16 (standard in Java 21). Declaring those 4 components automatically generates:
  - A `private final` field for each component (shallow immutability).
  - A canonical public constructor `HealthResponse(String, String, String, Instant)`.
  - Accessor methods named `status()`, `service()`, `database()`, `timestamp()` (no `get` prefix!).
  - Proper value-based `equals()`, `hashCode()`, and `toString()`.
  - The class is implicitly `final` and extends `java.lang.Record`.
- **Why `Instant` instead of `LocalDateTime`:** `Instant` represents an unambiguous point on the UTC timeline (epoch seconds + nanoseconds). `LocalDateTime` has no timezone, which causes ambiguity across distributed clients/servers.
- **How Jackson serializes it:** Jackson 2.12+ natively supports Java `record`s, and `jackson-datatype-jsr310` formats `Instant` as ISO-8601 UTC (`"2026-12-26T02:27:49.856579Z"`).

### D. `HealthController.java`

```java
@RestController
@RequestMapping("/api/v1/health")
public class HealthController {

    private final DataSource dataSource;

    public HealthController(DataSource dataSource) {
        this.dataSource = dataSource;
    }

    @GetMapping
    public ResponseEntity<HealthResponse> checkHealth() {
        boolean dbUp = isDatabaseReachable();
        HealthResponse response = new HealthResponse(
                dbUp ? "UP" : "DOWN",
                "devtrack",
                dbUp ? "UP" : "DOWN",
                Instant.now()
        );
        HttpStatus status = dbUp ? HttpStatus.OK : HttpStatus.SERVICE_UNAVAILABLE;
        return ResponseEntity.status(status).body(response);
    }

    private boolean isDatabaseReachable() {
        try (Connection connection = dataSource.getConnection()) {
            return connection.isValid(2);
        } catch (SQLException ex) {
            return false;
        }
    }
}
```

- **`@RestController`** = `@Controller` + `@ResponseBody`. Return values are converted straight to JSON via `HttpMessageConverter` (Jackson) instead of resolving an HTML view template.
- **`@RequestMapping("/api/v1/health")`**: Base path for all handler methods in the class. Versioning with `/api/v1` lets future breaking changes ship under `/api/v2` without breaking existing clients.
- **Constructor Injection (`public HealthController(DataSource dataSource)`):** Since there is only one constructor, `@Autowired` is optional (Spring Boot injects it automatically). The field is `final`, guaranteeing `HealthController` can never exist in an uninitialized state.
- **`javax.sql.DataSource`:** Standard Java factory for JDBC connections. Spring Boot injects `HikariDataSource` behind this interface—so our controller stays decoupled from HikariCP internals.
- **`@GetMapping`**: Maps HTTP `GET /api/v1/health` to `checkHealth()`.
- **`ResponseEntity<HealthResponse>`**: Gives explicit control over HTTP status (`200 OK` when DB is up, `503 Service Unavailable` when DB is down). Load balancers and uptime monitors rely on `503` (not `200` with `"DOWN"` inside JSON!) to detect unhealthy instances.
- **`try (Connection connection = dataSource.getConnection())`**: *Try-with-resources* calls `connection.close()` automatically—even if an exception is thrown. On a pooled HikariCP connection, `close()` does **not** terminate the TCP socket; it returns the connection to the pool for reuse.
- **`connection.isValid(2)`**: Lightweight JDBC check (2-second timeout) confirming the connection is genuinely alive and MySQL responds (far cleaner and faster than manually running `SELECT 1`).
- **`catch (SQLException ex)`**: Converts a DB outage into a graceful `503` health response instead of an unhandled `500` stack trace.

### E. `HealthControllerTest.java`

```java
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class HealthControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Test
    void healthEndpointReturnsUpWhenDatabaseIsReachable() throws Exception {
        mockMvc.perform(get("/api/v1/health"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("UP"))
                .andExpect(jsonPath("$.service").value("devtrack"))
                .andExpect(jsonPath("$.database").value("UP"))
                .andExpect(jsonPath("$.timestamp").exists());
    }

    @Test
    void unauthenticatedAccessToOtherEndpointsIsRejected() throws Exception {
        mockMvc.perform(get("/api/v1/projects"))
                .andExpect(status().isForbidden());
    }
}
```

- **`@SpringBootTest`**: Boots the full Spring `ApplicationContext` for realistic integration testing.
- **`@AutoConfigureMockMvc`**: Configures `MockMvc`, which sends HTTP requests straight through the full Spring MVC + Security filter chain *without* binding a real TCP port (much faster than `RANDOM_PORT`).
- **`@ActiveProfiles("test")`**: Activates `application-test.yml` so tests hit in-memory H2 instead of requiring MySQL.
- **`@Autowired` on test field:** In JUnit 5 test classes managed by Spring, field injection is idiomatic and clean (unlike production code, where constructor injection is strictly preferred).
- **`jsonPath("$.status").value("UP")`**: Uses Jayway JSONPath syntax (`$` = root JSON object) to assert specific serialized JSON fields.
- **Note on test logs:** You saw Spring Security print *"Using generated security password"* during startup. That's only because we haven't registered our custom `UserDetailsService` bean yet (Phase 3 replaces it with database-backed authentication).

---

## 6. End-to-End Request Flow (`GET /api/v1/health`)

```text
1. curl opens TCP connection to localhost:8080
2. Embedded Tomcat worker thread parses HTTP request
3. Request enters Servlet Filter Chain:
   ├── CharacterEncodingFilter / RequestContextFilter
   └── Spring Security FilterChainProxy:
       ├── HeaderWriterFilter   (prepares X-Content-Type-Options, X-Frame-Options, Cache-Control)
       ├── CsrfFilter           (disabled)
       ├── SessionManagementFilter (STATELESS — no HttpSession created)
       └── AuthorizationFilter  (matches /api/v1/health -> permitAll())
4. DispatcherServlet (Front Controller) receives request
5. RequestMappingHandlerMapping resolves GET /api/v1/health -> HealthController#checkHealth
6. HealthController borrows Connection from HikariCP -> calls isValid(2) against MySQL 26.10.0
7. Connection returns to HikariCP pool via try-with-resources
8. HealthController returns ResponseEntity<HealthResponse> (HTTP 200)
9. MappingJackson2HttpMessageConverter serializes Java record -> JSON UTF-8 bytes
10. Tomcat writes HTTP headers + chunked JSON body back to curl
```

---

## 7. Quick-Reference Annotation Cheat Sheet

| Annotation | Layer / Scope | What It Does |
| :--- | :--- | :--- |
| `@SpringBootApplication` | Bootstrap | Combines `@SpringBootConfiguration`, `@EnableAutoConfiguration`, `@ComponentScan` |
| `@Configuration` | Config | Declares a class that produces Spring beans |
| `@Bean` | Config | Registers a method's return value as a singleton bean in the IoC container |
| `@EnableWebSecurity` | Security | Activates Spring Security's web filter chain |
| `@RestController` | Controller | `@Controller` + `@ResponseBody` (JSON API controller) |
| `@RequestMapping` | Controller | Sets base URL path (or method mapping) |
| `@GetMapping` | Controller | Shorthand for `@RequestMapping(method = RequestMethod.GET)` |
| `@SpringBootTest` | Test | Loads full Spring `ApplicationContext` |
| `@AutoConfigureMockMvc` | Test | Enables `MockMvc` without starting a real network server |
| `@ActiveProfiles("test")` | Test | Selects `application-test.yml` |
| `@Autowired` | DI (tests) | Asks Spring to inject a matching bean |

---

## 8. Edge Cases & Lessons Learned from Phase 1

1. **Maven vs System JDK mismatch:** Even when `java -version` shows JDK 21, Homebrew's `mvn` wrapper can silently execute on JDK 27. Always verify `mvn -version` shows `Java version: 21.0.11`.
2. **Transient `NoClassDefFoundError` during first cold build:** On the very first `mvn clean test` right after downloading plugins, Surefire threw `ClassNotFoundException: com.devtrack.dto.response.HealthResponse` even though `HealthResponse.class` existed on disk (major version 65). Re-running `mvn test` and a clean `mvn clean test` both passed deterministically in ~2s. Knowing how to inspect `target/classes` and verify bytecode with `javap -v` confirms whether a class is genuinely missing/corrupt vs a transient classpath/FS issue.
3. **`open-in-view: false` tradeoff:** Forces clean transactional boundaries early, which occasionally causes `LazyInitializationException` during Phase 2+ until you properly use `JOIN FETCH`, `@EntityGraph`, or DTO projections. That's a *feature*, not a bug—it exposes N+1 risks before they hit production.
4. **Never return `200 OK` on a failed health probe:** Returning `503 Service Unavailable` lets Kubernetes, AWS ALB, or Nginx automatically stop routing traffic to a broken instance.
5. **Security header defaults:** Even on a simple health endpoint, Spring Security automatically hardens responses with `X-Content-Type-Options: nosniff`, `X-Frame-Options: DENY`, and `no-cache` headers.

---

## 9. Phase 1 Interview Questions & Strong Answers

1. **What happens internally when `SpringApplication.run()` executes?**  
   It bootstraps the IoC container, resolves externalized properties/profiles, runs `@ComponentScan` to register beans, executes conditional auto-configurations based on classpath dependencies, initializes HikariCP/JPA/Security, and starts the embedded Tomcat server.

2. **Why disable `spring.jpa.open-in-view`?**  
   Keeping the Hibernate session open during HTTP response serialization ties up HikariCP connections under slow networks and silently triggers N+1 lazy queries outside transactions. Disabling it forces explicit fetching inside `@Transactional` service methods.

3. **Why use constructor injection instead of `@Autowired` field injection?**  
   Fields can be `final` (immutability), required dependencies are guaranteed at construction time (no `NullPointerException`), circular dependencies fail fast at startup, and unit tests can pass mocks via `new MyClass(mock)` without Spring reflection.

4. **Why is disabling CSRF safe here?**  
   CSRF relies on browsers automatically attaching cookies to cross-origin requests. Because DevTrack authenticates via explicit `Authorization: Bearer <jwt>` headers in a stateless API (`SessionCreationPolicy.STATELESS`), browsers never attach credentials automatically.

5. **What does `connection.close()` do when using HikariCP?**  
   HikariCP wraps physical JDBC connections in a proxy. Calling `close()` (automatically via try-with-resources) resets the proxy and returns the physical connection to the pool for reuse instead of incurring a costly TCP + TLS + auth handshake per request.

6. **Why use `application-dev.yml` and `application-test.yml` instead of one config file?**  
   Environment separation prevents test runs from touching real MySQL data, keeps secrets out of source code via env vars, and allows tailored logging/DDL strategies (`update` locally, `create-drop` in H2 tests, `validate` + migrations in production).

7. **Why return `HealthResponse` as a Java `record` instead of a POJO or `Map<String, Object>`?**  
   A `record` enforces immutability, eliminates boilerplate getters/equals/hashCode/toString, provides compile-time type safety (unlike untyped `Map`s), and keeps the API contract crystal clear for OpenAPI/Swagger generation.

8. **What is the difference between Maven `compile`, `runtime`, and `test` scopes?**  
   `compile` is available everywhere and bundled in the JAR. `runtime` (like `mysql-connector-j` and `jjwt-impl`) is excluded at compile time so your code depends only on abstractions, but included at runtime. `test` (like `h2` and `spring-boot-starter-test`) is excluded from the packaged JAR completely.

9. **What is the difference between `ddl-auto: update`, `create-drop`, and `validate`?**  
   `create-drop` builds tables on startup and drops them on shutdown (ideal for ephemeral tests). `update` attempts incremental diffs (convenient for early local dev, unsafe for prod). `validate` verifies the existing schema matches JPA mappings and fails fast if anything drifts—used in production alongside Flyway/Liquibase migrations.

10. **Why did `GET /api/v1/projects` return `403` instead of `401` right now?**  
    Because no `AuthenticationEntryPoint` (like JWT bearer auth) is wired yet, Spring Security falls back to `Http403ForbiddenEntryPoint`. In Phase 3, configuring a custom entry point will return `401 Unauthorized` for missing/invalid tokens and reserve `403 Forbidden` for authenticated users lacking permission.

---

## 10. Phase 1 Checklist & What's Next (Phase 2)

- [x] Git repo, `.gitignore`, `.env.example`
- [x] Layered package structure (`config`, `security`, `controller`, `service`, `repository`, `entity`, `dto`, `mapper`, `exception`, `enums`)
- [x] Spring Boot `3.5.16` + Java `21` + exact Maven dependencies
- [x] Profile-based YAML configuration (`dev` MySQL + `test` H2)
- [x] Stateless `SecurityConfig` scaffold + Swagger/OpenAPI wiring
- [x] `HealthController` + `HealthResponse` record + `HealthControllerTest`
- [x] Verified against live local MySQL `26.10.0` (`200 OK`, `database: UP`)

### Coming Up — Phase 2: Database & Core Entities
- Enable JPA auditing (`@EnableJpaAuditing`) for automatic `created_at` / `updated_at`
- Define all domain enums (`GlobalRole`, `ProjectRole`, `ProjectStatus`, `IssueType`, `IssuePriority`, `IssueStatus`, `ActivityType`)
- Build the 6 core entities: `User`, `Project`, `ProjectMember`, `Issue` (with `@Version`), `Comment`, `ActivityLog`
- Configure foreign keys, unique constraints, `@Index` definitions, and safe `equals`/`hashCode`
- Create Spring Data JPA repositories and verify generated MySQL schema + repository tests
