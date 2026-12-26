# DevTrack — Engineering Project & Issue Management Platform

DevTrack is a full-stack, Jira/Linear-inspired engineering project and issue tracking platform built as a **clean modular layered monolith** with **Java 21**, **Spring Boot 3.5.16**, **MySQL**, and **React 18 (Vite 6)**.

It emphasizes real backend engineering fundamentals: stateless JWT authentication with server-side logout invalidation, project-level RBAC, N+1 query prevention, dynamic JPA Specifications, automatic transactional audit logs, backend-aggregated analytics, optimistic concurrency control, and automated testing.

---

## Architecture

```mermaid
flowchart LR
    UI["React 18 + Vite + Axios"] --> F["Spring Security Filter Chain (JwtAuthenticationFilter)"]
    F --> C["Controller Layer (@RestController + @Valid)"]
    C --> S["Service Layer (@Transactional + RBAC)"]
    S --> R["Repository Layer (Spring Data JPA + @EntityGraph)"]
    R --> DB[("MySQL 26.10 / InnoDB")]
    S --> A["ActivityLogService (automatic audit)"]
    C -. errors .-> E["GlobalExceptionHandler (@RestControllerAdvice)"]
```

---

## Key Features & Engineering Highlights

- **Authentication & Security:** BCrypt password hashing (capped at 72 chars), HS256 JWTs (`sub = immutable userId`), instant server-side logout via `users.token_version` (zero Redis needed), custom `401/403` filter-chain `ApiError` JSON handlers.
- **Project Management & RBAC:** Jira-style unique `projectKey`, creator auto-assigned as `PROJECT_MANAGER` inside one transaction, soft-archiving (`ARCHIVED`), last-manager protection invariant, strict backend enforcement (`PROJECT_MANAGER`, `DEVELOPER`, `VIEWER`).
- **Issue Management:** Dynamic multi-filter + case-insensitive search via JPA `Specification`, sort allowlist + page-size clamping (`1..100`), member-only assignment validation, cross-project IDOR protection (`findByIdAndProjectId`).
- **Concurrency Control:** JPA `@Version` optimistic locking on `issues` (protects both overlapping transactions and detached HTTP edits with `409 Conflict`), proven by a real 2-thread `CountDownLatch` test.
- **Collaboration & Audit Trail:** Chronological comments (author-only edit, author/PM delete moderation) and 15 automatically logged immutable `ActivityType` events (including project-scoped `ISSUE_DELETED` surviving FK cleanup).
- **Dashboard Analytics:** Backend-computed JPQL `GROUP BY` constructor projections (`StatusCount`, `PriorityCount`), zero-filled `EnumMap` distributions, empty-`IN ()` SQL guard, top-10 assigned issues & recent activity.
- **N+1 Query Prevention:** `spring.jpa.open-in-view: false` globally + targeted `@EntityGraph` joins across projects, members, issues, comments, and activity feeds.
- **Stable Pagination & Errors:** `PageSerializationMode.VIA_DTO` (`{ content, page }`) and centralized `ApiError` responses (`400`, `401`, `403`, `404`, `405`, `409`, `500`).

---

## Database Schema (ER Overview)

```mermaid
erDiagram
    USERS ||--o{ PROJECTS : owns
    USERS ||--o{ PROJECT_MEMBERS : joins
    PROJECTS ||--o{ PROJECT_MEMBERS : has
    PROJECTS ||--o{ ISSUES : contains
    USERS ||--o{ ISSUES : reports
    USERS ||--o{ ISSUES : assigned_to
    ISSUES ||--o{ COMMENTS : has
    USERS ||--o{ COMMENTS : writes
    PROJECTS ||--o{ ACTIVITY_LOGS : tracks
    ISSUES ||--o{ ACTIVITY_LOGS : relates_to
    USERS ||--o{ ACTIVITY_LOGS : performs
```

All enums use `EnumType.STRING`, all `@ManyToOne` associations use `FetchType.LAZY`, and `issues` carries 5 composite InnoDB B-Tree indexes aligned with the leftmost-prefix rule.

---

## Tech Stack

| Layer | Technologies |
| :--- | :--- |
| **Backend** | Java 21, Spring Boot 3.5.16, Spring Web, Spring Data JPA, Hibernate 6.6, Spring Security 6, JJWT 0.13.0, Jakarta Validation, Maven |
| **Database** | MySQL (native macOS / `utf8mb4`), HikariCP, H2 (`MODE=MySQL` for tests) |
| **Frontend** | React 18, Vite 6, React Router v6, Axios, responsive CSS3 |
| **Testing** | JUnit 5, Mockito, Spring Boot Test, MockMvc, `@DataJpaTest`, multi-thread concurrency test |
| **API Docs** | springdoc-openapi 2.8.5 (OpenAPI 3 + Swagger UI with Bearer JWT auth) |

---

## REST API Overview (`/api/v1`)

| Area | Endpoints |
| :--- | :--- |
| **Health** | `GET /health` |
| **Auth** | `POST /auth/register`, `POST /auth/login`, `POST /auth/logout` |
| **Users** | `GET /users/me`, `PATCH /users/me` |
| **Projects** | `POST /projects`, `GET /projects`, `GET /projects/{pid}`, `PATCH /projects/{pid}`, `DELETE /projects/{pid}` (archive) |
| **Members** | `GET /projects/{pid}/members`, `POST /projects/{pid}/members`, `PATCH /projects/{pid}/members/{uid}`, `DELETE /projects/{pid}/members/{uid}` |
| **Issues** | `POST/GET /projects/{pid}/issues`, `GET/PATCH/DELETE /projects/{pid}/issues/{iid}`, `PATCH .../assignee`, `PATCH .../status`, `PATCH .../priority` |
| **Comments** | `POST/GET /projects/{pid}/issues/{iid}/comments`, `PATCH/DELETE .../comments/{cid}` |
| **Activity** | `GET /projects/{pid}/activities`, `GET /projects/{pid}/issues/{iid}/activities` (read-only) |
| **Dashboard** | `GET /dashboard`, `GET /dashboard/projects/{pid}` |

---

## Local Setup (Native macOS, Zero Docker)

### Prerequisites
- Java 21 JDK (`export JAVA_HOME=$(/usr/libexec/java_home -v 21)`)
- Apache Maven 3.9+
- MySQL (running natively via Homebrew)
- Node.js 20+ & npm

### 1. Create Database & User
```sql
CREATE DATABASE IF NOT EXISTS devtrack_db CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci;
CREATE USER IF NOT EXISTS 'devtrack_user'@'localhost' IDENTIFIED BY 'your_strong_password';
GRANT ALL PRIVILEGES ON devtrack_db.* TO 'devtrack_user'@'localhost';
FLUSH PRIVILEGES;
```

### 2. Run Backend (`http://localhost:8080`)
```bash
cd backend
export JAVA_HOME=$(/usr/libexec/java_home -v 21)
export DB_PASSWORD='your_strong_password'
mvn spring-boot:run
```
Swagger UI: `http://localhost:8080/swagger-ui.html`

### 3. Run Frontend (`http://localhost:5173`)
```bash
cd frontend
npm install
npm run dev
```

---

## Automated Tests (`31 / 31` Passing)

```bash
cd backend
export JAVA_HOME=$(/usr/libexec/java_home -v 21)
mvn clean test
```

| Layer | Suites | Tests |
| :--- | :--- | :---: |
| Pure Unit (no Spring / Mockito) | `JwtServiceTest`, `ProjectServiceUnitTest`, `IssueServiceUnitTest` | 10 |
| JPA Slice (`@DataJpaTest`) | `DevTrackRepositoryTests` | 5 |
| Concurrency (2 threads) | `OptimisticLockingConcurrencyTest` | 1 |
| MockMvc Integration | Health, Auth/Profile, Project/RBAC, Issue, Collaboration, Dashboard, Exception Handling | 15 |

---

## Production Build & Configuration

- **Backend JAR:** `cd backend && mvn clean package -DskipTests` → `target/devtrack-backend-0.1.0-SNAPSHOT.jar`
- **Run in Production:** `SPRING_PROFILES_ACTIVE=prod java -jar target/devtrack-backend-0.1.0-SNAPSHOT.jar`
  - Required env vars: `DB_URL`, `DB_USERNAME`, `DB_PASSWORD`, `JWT_SECRET` (`openssl rand -base64 48`), `CORS_ALLOWED_ORIGINS`.
  - Uses `ddl-auto: validate`, hides stack traces, and disables Swagger UI unless `SPRINGDOC_ENABLED=true`.
- **Frontend Bundle:** `cd frontend && npm run build` → `dist/` (configure `VITE_API_BASE_URL` at build time).

---

## Detailed Study Guides (`docs/`)

- [Phase 1 — Foundation Guide](docs/phase-1-foundation-guide.pdf)
- [Phase 2 — Database & Entities Guide](docs/phase-2-database-entities-guide.pdf)
- [Phase 3 — Auth & Security Guide](docs/phase-3-auth-security-guide.pdf)
- [Phase 4 — Projects & RBAC Guide](docs/phase-4-projects-rbac-guide.pdf)
- [Phase 5 — Issue Management Guide](docs/phase-5-issue-management-guide.pdf)
- [Phase 6 — Collaboration & Activity Logs Guide](docs/phase-6-collaboration-guide.pdf)
- [Phase 7 — Dashboard & Analytics Guide](docs/phase-7-dashboard-guide.pdf)
- [Phase 8 — Engineering Hardening Guide](docs/phase-8-hardening-guide.pdf)
- [Phase 9 — React Frontend Guide](docs/phase-9-react-frontend-guide.pdf)
- [Phases 10–11 — Docs & Deployment Guide](docs/phase-10-11-docs-deployment-guide.pdf)
- [Backend Testing Handbook](docs/backend-testing-guide.pdf)
