# DevTrack — Phase 2: Database & Core Entities (Complete Study Guide)

> **Status:** Phase 2 Complete & Verified against live MySQL 26.10.0  
> **Tests:** 7 / 7 passing (`HealthControllerTest`: 2, `DevTrackRepositoryTests`: 5)  
> **Workspace:** `/Users/rishidangi/Documents/DevTrack 3`

---

## 1. Phase 2 Overview & Live MySQL Verification

Phase 2 translated the ER diagram into clean, maintainable JPA entities, domain enums, constraints, composite B-Tree indexes, auditing infrastructure, and Spring Data JPA repositories.

### Your Live MySQL Output (`SHOW TABLES; SHOW INDEX FROM issues;`)

- **All 6 tables created cleanly in `devtrack_db`:**
  `activity_logs`, `comments`, `issues`, `project_members`, `projects`, `users`
- **All indexes on `issues` verified as `BTREE`:**
  - `PRIMARY` (`id`) — clustered InnoDB primary key
  - `idx_issues_project_status_priority` (`project_id`, `status`, `priority`)
  - `idx_issues_project_assignee` (`project_id`, `assignee_id`)
  - `idx_issues_project_created` (`project_id`, `created_at`)
  - `idx_issues_project_updated` (`project_id`, `updated_at`)
  - `idx_issues_assignee_status` (`assignee_id`, `status`)
  - `fk_issues_reporter` (`reporter_id`) — auto-created by InnoDB for the foreign key

### Subtle InnoDB Insight from Your Output
Notice MySQL did **not** create separate single-column indexes for `fk_issues_project` (`project_id`) or `fk_issues_assignee` (`assignee_id`)!  
**Why?** Because InnoDB automatically reuses any index whose **leftmost prefix** matches the foreign key column (`idx_issues_project_status_priority` starts with `project_id`; `idx_issues_assignee_status` starts with `assignee_id`). Only `reporter_id` lacked a leading index, so MySQL added `fk_issues_reporter`. That avoids wasted disk space and write overhead on `INSERT`/`UPDATE`.

*(Note: `Cardinality = 0` is completely normal because the tables are empty right now.)*

---

## 2. JPA Auditing (`JpaAuditingConfig.java` & `BaseTimestampEntity.java`)

### Why `JpaAuditingConfig` Is Its Own Class
```java
@Configuration
@EnableJpaAuditing
public class JpaAuditingConfig {
}
```
If you put `@EnableJpaAuditing` directly on `@SpringBootApplication`, lightweight controller slice tests (`@WebMvcTest`) fail at startup with `JPA metamodel must not be empty!` because `@WebMvcTest` intentionally skips loading JPA repositories/entities. Separating it lets `@WebMvcTest` run fast and `@DataJpaTest` explicitly opt in via `@Import(JpaAuditingConfig.class)`.

### Shared Base Class: `BaseTimestampEntity.java`
```java
@MappedSuperclass
@EntityListeners(AuditingEntityListener.class)
public abstract class BaseTimestampEntity {
    @CreatedDate
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @LastModifiedDate
    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;
    ...
}
```
- **`@MappedSuperclass`:** Shares columns/annotations across `User`, `Project`, `Issue`, and `Comment` **without** creating a separate table or `JOIN` (unlike `@Inheritance`).
- **`@EntityListeners(AuditingEntityListener.class)`:** Hooks into JPA lifecycle callbacks (`@PrePersist`, `@PreUpdate`) to fill UTC `Instant` timestamps automatically—services never have to manually call `setUpdatedAt(Instant.now())`.
- **`updatable = false` on `created_at`:** Guarantees Hibernate omits `created_at` from generated `UPDATE` statements.
- **Why `ProjectMember` and `ActivityLog` do NOT extend it:** `ProjectMember` only tracks `joined_at` (no `updated_at`), and `ActivityLog` is strictly append-only/immutable (`created_at` only).

---

## 3. Domain Enums (`com.devtrack.enums`)

Every enum is persisted using **`@Enumerated(EnumType.STRING)`** with an explicit column `length`.

| Enum | Values | Column Length | Used On |
| :--- | :--- | :--- | :--- |
| `GlobalRole` | `ADMIN`, `USER` | `VARCHAR(20)` | `users.global_role` |
| `ProjectRole` | `PROJECT_MANAGER`, `DEVELOPER`, `VIEWER` | `VARCHAR(24)` | `project_members.role` |
| `ProjectStatus` | `ACTIVE`, `ARCHIVED` | `VARCHAR(20)` | `projects.status` |
| `IssueType` | `BUG`, `FEATURE`, `TASK`, `IMPROVEMENT` | `VARCHAR(20)` | `issues.issue_type` |
| `IssuePriority` | `LOW`, `MEDIUM`, `HIGH`, `CRITICAL` | `VARCHAR(20)` | `issues.priority` |
| `IssueStatus` | `OPEN`, `IN_PROGRESS`, `IN_REVIEW`, `RESOLVED`, `CLOSED` | `VARCHAR(20)` | `issues.status` |
| `ActivityType` | 15 event constants (`PROJECT_*`, `MEMBER_*`, `ISSUE_*`, `COMMENT_*`) | `VARCHAR(32)` | `activity_logs.activity_type` |

**Why `STRING` instead of `ORDINAL`?**  
`ORDINAL` stores `0, 1, 2...`. If a future engineer inserts `URGENT` between `HIGH` and `CRITICAL`, every existing `CRITICAL` issue silently becomes `URGENT`! `STRING` stays readable in SQL and immune to constant reordering.

---

## 4. All 6 Core Entities Explained

### Common Patterns Used on Every Entity
1. **`GenerationType.IDENTITY` (`BIGINT AUTO_INCREMENT`):** Ideal for InnoDB clustered B-Tree primary keys (sequential inserts avoid random page splits caused by random UUIDv4 keys).
2. **`protected NoArgConstructor()`:** Required by Hibernate to instantiate entities and lazy proxies, while discouraging accidental empty objects in business code.
3. **`@ManyToOne(fetch = FetchType.LAZY)` everywhere:** Overrides JPA's dangerous `EAGER` default so queries never trigger surprise extra `JOIN`s or `SELECT`s.
4. **Unidirectional ownership (no `@OneToMany` lists):** Prevents accidentally loading huge child collections (`project.getIssues()`) into memory and avoids bidirectional sync bugs.
5. **Named constraints & foreign keys (`uk_...`, `fk_...`, `idx_...`):** Clean, readable schema and error logs instead of random Hibernate hashes like `FKj2x9k48s...`.
6. **Hibernate-safe `equals()` & `hashCode()`:**
   ```java
   @Override
   public boolean equals(Object o) {
       if (this == o) return true;
       if (!(o instanceof Issue other)) return false;
       return id != null && id.equals(other.id);
   }
   @Override
   public int hashCode() {
       return getClass().hashCode();
   }
   ```
   **Why?** Before `save()`, `id` is `null`. If `hashCode()` used `id`, placing an entity in a `HashSet` and then saving it would change its bucket and "lose" the object inside the `Set`! Constant `getClass().hashCode()` keeps hash buckets stable across transient → managed states. *(Two unsaved entities have `id == null`, so `equals()` returns `false` unless same reference `this == o`.)*

### Entity-by-Entity Table Breakdown

| Entity (`table`) | Columns & Constraints | Foreign Keys | Indexes | Special Design Note |
| :--- | :--- | :--- | :--- | :--- |
| **`User`** (`users`) | `id` PK, `name` (100), `email` (150) UNIQUE `uk_users_email`, `password_hash` (255), `global_role` (20), `bio` (500, null), `active` (bool, default `true`), `token_version` (int, default `0`), `created_at`, `updated_at` | None | `uk_users_email` | `incrementTokenVersion()` gives instant server-side JWT logout revocation without Redis. |
| **`Project`** (`projects`) | `id` PK, `name` (120), `project_key` (16) UNIQUE `uk_projects_key`, `description` (`TEXT`, null), `owner_id`, `status` (20, default `ACTIVE`), `created_at`, `updated_at` | `fk_projects_owner` → `users.id` | `uk_projects_key`, `idx_projects_owner`, `idx_projects_status` | Archiving sets `status = ARCHIVED` to preserve issues & audit history. |
| **`ProjectMember`** (`project_members`) | `id` PK, `project_id`, `user_id`, `role` (24), `joined_at` | `fk_project_members_project`, `fk_project_members_user` | `uk_project_members_project_user` (`project_id`, `user_id`), `idx_project_members_user` (`user_id`) | Dedicated join entity instead of `@ManyToMany` because membership carries `role` and `joined_at`. |
| **`Issue`** (`issues`) | `id` PK, `project_id`, `title` (200), `description` (`TEXT`, null), `issue_type` (20), `priority` (20), `status` (20, default `OPEN`), `reporter_id`, `assignee_id` (null), `due_date` (`DATE`, null), `version` (`BIGINT`, `@Version`), `created_at`, `updated_at` | `fk_issues_project`, `fk_issues_reporter`, `fk_issues_assignee` | 5 composite indexes (see Section 5) | `@Version` prevents lost updates during concurrent edits (`409 Conflict` in Phase 8). |
| **`Comment`** (`comments`) | `id` PK, `issue_id`, `author_id`, `content` (`TEXT`), `created_at`, `updated_at` | `fk_comments_issue`, `fk_comments_author` | `idx_comments_issue_created` (`issue_id`, `created_at`) | Matches exact thread read order (`ORDER BY created_at ASC`). |
| **`ActivityLog`** (`activity_logs`) | `id` PK, `project_id`, `issue_id` (null), `actor_id`, `activity_type` (32), `description` (500), `details_json` (`TEXT`, null), `created_at` | `fk_activity_logs_project`, `fk_activity_logs_issue`, `fk_activity_logs_actor` | `idx_activity_logs_project_created`, `idx_activity_logs_issue_created`, `idx_activity_logs_actor` | Immutable append-only audit log; nullable `issue_id` covers both project & issue events. |

### Optimistic Locking SQL Verified in Tests
When updating `issue.setStatus(IssueStatus.IN_PROGRESS)` and flushing, Hibernate emitted:
```sql
update issues
set assignee_id=?, description=?, due_date=?, issue_type=?, priority=?,
    project_id=?, reporter_id=?, status=?, title=?, updated_at=?, version=?
where id=? and version=?
```
If two users read `version = 0` at the same time:
- User A commits first → DB updates row, sets `version = 1` (`1 row affected`).
- User B commits second → `WHERE id = ? AND version = 0` matches `0 rows` → Hibernate throws `ObjectOptimisticLockingFailureException` (no silent overwrite!).

---

## 5. Index Strategy & Why Column Order Matters

| Index | Columns | Query Pattern Accelerated |
| :--- | :--- | :--- |
| `uk_project_members_project_user` | `(project_id, user_id)` | RBAC lookup ("is user X a member of project Y?") + prevents duplicate membership |
| `idx_project_members_user` | `(user_id)` | "List all projects I belong to" (cannot use `(project_id, user_id)` because `user_id` is not leftmost) |
| `idx_issues_project_status_priority` | `(project_id, status, priority)` | Filtered project boards & dashboard counts (`project_id`, `project_id + status`, or all 3) |
| `idx_issues_project_assignee` | `(project_id, assignee_id)` | Filter issues in a project by assignee |
| `idx_issues_project_created` | `(project_id, created_at)` | Paginated newest/oldest issues inside a project |
| `idx_issues_project_updated` | `(project_id, updated_at)` | Paginated recently-updated issues inside a project |
| `idx_issues_assignee_status` | `(assignee_id, status)` | Cross-project "My Open / In-Progress Issues" dashboard widget |
| `idx_comments_issue_created` | `(issue_id, created_at)` | Ordered comment thread per issue |
| `idx_activity_logs_project_created` | `(project_id, created_at)` | Project activity timeline |
| `idx_activity_logs_issue_created` | `(issue_id, created_at)` | Issue audit history |

**Leftmost-Prefix Rule:** A B-Tree index on `(A, B, C)` efficiently answers queries filtering on `(A)`, `(A, B)`, or `(A, B, C)` — **not** `(B)` or `(C)` alone. That's why we put the high-selectivity scoping column (`project_id`) first on project queries and `assignee_id` first on "my issues" queries.

---

## 6. Spring Data JPA Repositories (`com.devtrack.repository`)

Spring Data generates the concrete implementation classes at startup via dynamic proxies—we only declare clean interfaces.

| Repository | Key Methods | Purpose / Future Phase |
| :--- | :--- | :--- |
| `UserRepository` | `findByEmailIgnoreCase`, `existsByEmailIgnoreCase` | Login lookup & duplicate registration check (Phase 3) |
| `ProjectRepository` | `findByProjectKeyIgnoreCase`, `existsByProjectKeyIgnoreCase`, `findAllByOwnerId` | Project key uniqueness & owner queries (Phase 4) |
| `ProjectMemberRepository` | `findByProjectIdAndUserId`, `existsByProjectIdAndUserId`, `findAllByProjectId`, `findAllByUserId`, `deleteByProjectIdAndUserId` | Fast project-level RBAC enforcement (Phase 4) |
| `IssueRepository` | Extends `JpaSpecificationExecutor<Issue>` + `findByIdAndProjectId`, `findAllByProjectId(Pageable)`, `countByProjectId`, `countByAssigneeId` | Dynamic multi-filter search, sorting, pagination (Phase 5) & dashboard counts (Phase 7) |
| `CommentRepository` | `findByIssueIdOrderByCreatedAtAsc`, `findByIdAndIssueId` | Ordered thread retrieval & scoped lookup (Phase 6) |
| `ActivityLogRepository` | `findByProjectIdOrderByCreatedAtDesc(Pageable)`, `findByIssueIdOrderByCreatedAtDesc(Pageable)` | Paginated activity feeds (Phase 6–7) |

**Why `JpaSpecificationExecutor<Issue>`?**  
Without it, filtering by any combination of optional `status`, `priority`, `issueType`, `assigneeId`, and search text would require $2^5 = 32$ derived method names. `Specification` composes dynamic type-safe JPA `Criteria` predicates cleanly in one query!

**Why `findByIdAndProjectId(id, projectId)`?**  
Prevents **IDOR (Insecure Direct Object Reference)** bugs—a member of Project 1 cannot read or mutate Issue #42 belonging to Project 2 by swapping the `issueId` in the URL.

---

## 7. Repository Tests (`DevTrackRepositoryTests.java`)

- Uses **`@DataJpaTest`**: Slice test loading *only* JPA entities, repositories, Hibernate, and H2 (fast! ~0.25 s for all 5 tests).
- Uses **`@Import(JpaAuditingConfig.class)`**: Enables `@CreatedDate` / `@LastModifiedDate` inside the slice test.
- Each `@Test` runs inside a transaction that **automatically rolls back** after the test finishes—keeping tests isolated and repeatable.

| Test Method | What It Proves |
| :--- | :--- |
| `persistsAllEntitiesWithAuditingAndRelationships` | Saves all 6 entities, asserts auditing timestamps, default values (`ACTIVE`, `OPEN`, `version = 0`, `tokenVersion = 0`, `active = true`), case-insensitive lookups, ordered comment thread, counts, and nullable `ActivityLog.issue`. |
| `enforcesUniqueUserEmail` | Verifies `uk_users_email` throws `DataIntegrityViolationException`. |
| `enforcesUniqueProjectKey` | Verifies `uk_projects_key` throws `DataIntegrityViolationException`. |
| `enforcesUniqueProjectMembership` | Verifies `uk_project_members_project_user` throws `DataIntegrityViolationException`. |
| `incrementsIssueVersionOnUpdate` | Verifies `Issue.version` moves `0 -> 1` with `WHERE id = ? AND version = ?`. |

*(Why we split the 3 unique constraint tests into 3 methods: once `saveAndFlush()` throws `DataIntegrityViolationException`, the Hibernate session in that transaction is corrupted/aborted. Isolating each negative test in its own rolled-back transaction is clean and deterministic.)*

---

## 8. Quick-Reference Annotation Cheat Sheet

| Annotation | Purpose |
| :--- | :--- |
| `@EnableJpaAuditing` | Activates automatic population of `@CreatedDate` / `@LastModifiedDate`. |
| `@MappedSuperclass` | Shares JPA mappings with subclasses without creating a parent table. |
| `@EntityListeners(AuditingEntityListener.class)` | Hooks auditing callbacks into entity persist/update lifecycle. |
| `@Entity` / `@Table` | Maps class to DB table, plus named `uniqueConstraints` and `indexes`. |
| `@Id` / `@GeneratedValue(IDENTITY)` | Maps `BIGINT AUTO_INCREMENT` primary key in MySQL. |
| `@ManyToOne(fetch = LAZY, optional = false)` | Lazy FK reference (overrides dangerous `EAGER` default). |
| `@JoinColumn(..., foreignKey = @ForeignKey(...))` | Names the FK column and constraint cleanly. |
| `@Enumerated(EnumType.STRING)` | Stores enum names (not fragile integer ordinals). |
| `@Version` | Enables optimistic locking (`WHERE version = ?` on updates). |
| `@DataJpaTest` | Fast JPA-only integration test slice with automatic rollback. |

---

## 9. Top 10 Phase 2 Interview Questions & Model Answers

1. **Why override `@ManyToOne` from `EAGER` to `LAZY`?**  
   JPA defaults `@ManyToOne` to `EAGER`, pulling related rows even when unnecessary (wasting I/O and causing N+1 queries on list queries). `LAZY` lets each use case explicitly load only what it needs via `JOIN FETCH`, `@EntityGraph`, or DTO projections.

2. **Why model `ProjectMember` as its own entity instead of `@ManyToMany`?**  
   A plain `@ManyToMany` join table only holds two FKs. Because DevTrack needs `role`, `joined_at`, and direct RBAC repository lookups (`findByProjectIdAndUserId`), a dedicated join entity is required.

3. **Why shouldn't `equals()`/`hashCode()` rely on auto-generated `@Id` for `hashCode()`?**  
   New entities start with `id = null` and gain an `id` after persisting. If `hashCode()` changes after inserting into a `HashSet`, the set can no longer find the element. Returning `getClass().hashCode()` keeps hash buckets stable.

4. **Why is `EnumType.STRING` preferred over `EnumType.ORDINAL`?**  
   `ORDINAL` couples persisted rows to enum declaration order. Inserting or reordering constants silently corrupts historical data.

5. **How does `@Version` optimistic locking prevent lost updates?**  
   Hibernate adds `AND version = ?` to `UPDATE` statements and increments `version`. A stale concurrent transaction updates 0 rows and triggers `ObjectOptimisticLockingFailureException` instead of overwriting newer changes.

6. **Explain the InnoDB leftmost-prefix rule using our `issues` indexes.**  
   `(project_id, status, priority)` optimizes queries filtering on `project_id`, `(project_id, status)`, or all three—not `status` alone. That's also why InnoDB skipped creating a redundant single-column index for `fk_issues_project`.

7. **Why did we avoid putting `@OneToMany` lists on `Project` or `Issue`?**  
   Unnecessary bidirectional collections risk accidentally loading huge lists into memory, complicate serialization, and require keeping both sides in sync. Queries in repositories cover reads cleanly with pagination.

8. **Why is `JpaAuditingConfig` separated from `DevTrackApplication`?**  
   So `@WebMvcTest` slice tests (which exclude JPA) don't crash trying to initialize the JPA auditing handler.

9. **Why is `ActivityLog.issue_id` nullable while `project_id` is NOT NULL?**  
   Every event belongs to a project, while only some relate to a specific issue. One table cleanly stores both project-level events (`PROJECT_CREATED`, `MEMBER_ADDED`) and issue-level events (`STATUS_CHANGED`, `COMMENT_ADDED`).

10. **Why add `findByIdAndProjectId` instead of calling `findById` directly?**  
    Prevents cross-project IDOR vulnerabilities where a user with access to Project A guesses an `issueId` from Project B and accesses or edits it via URL tampering.

---

## 10. Phase 2 Checklist & Preview of Phase 3

- [x] `JpaAuditingConfig` + `BaseTimestampEntity`
- [x] All 7 domain enums (`EnumType.STRING`)
- [x] All 6 entities with named FKs, unique constraints, composite indexes, `@Version`
- [x] All 6 repositories (including `JpaSpecificationExecutor<Issue>`)
- [x] 7/7 automated tests passing (`DevTrackRepositoryTests` + `HealthControllerTest`)
- [x] Live MySQL 26.10.0 schema & BTREE indexes verified

### Ready for Phase 3: Authentication & Security
- Global exception handler (`@RestControllerAdvice`) + standardized `ApiError` JSON response
- Custom `401 Unauthorized` & `403 Forbidden` security handlers
- BCrypt `PasswordEncoder`, `JwtService` (HMAC-SHA key from env var + `token_version` claim), `UserPrincipal`, `JwtAuthenticationFilter`
- Auth APIs: `POST /api/v1/auth/register`, `POST /api/v1/auth/login`, `POST /api/v1/auth/logout` (increments `token_version`)
- Profile APIs: `GET /api/v1/users/me`, `PATCH /api/v1/users/me`
- Unit + MockMvc integration tests covering valid/invalid/expired/logged-out tokens
