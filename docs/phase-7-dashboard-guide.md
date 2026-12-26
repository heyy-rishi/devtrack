# DevTrack — Phase 7: Dashboard & Analytics APIs (Detailed Study Guide)

> **Status:** Phase 7 Complete & Verified (86 Java source files, 22 / 22 tests passing, zero warnings)  
> **Stack:** JPQL `GROUP BY` Constructor Projections · `EnumMap` Distributions · Empty-`IN` Guard · `@EntityGraph`  
> **Workspace:** `/Users/rishidangi/Documents/DevTrack 3`

---

## 1. Big Picture: What Phase 7 Adds to DevTrack

Instead of forcing React to download thousands of issues and count them with JavaScript `.filter()`, Phase 7 lets **MySQL do the heavy math** inside optimized `GROUP BY` queries and returns the entire dashboard in **one fast API call**:

- `GET /api/v1/dashboard` — Overview across all projects accessible to the logged-in user (or all projects for global `ADMIN`).
- `GET /api/v1/dashboard/projects/{projectId}` — Same summary scoped to one project (protected by `ProjectAuthorizationService`).

Both return `DashboardSummaryResponse`:
- `totalProjects`, `totalIssues`, `openIssues`, `inProgressIssues`, `resolvedIssues`, `assignedToMeCount`
- `issuesByPriority` (all 4 keys always present, defaulting to `0`)
- `issuesByStatus` (all 5 keys always present, defaulting to `0`)
- `assignedToMe` (top 10 recently updated issues assigned to the user)
- `recentActivity` (top 10 newest audit log events)

---

## 2. Files Created & Updated

| File | Purpose & Key Engineering Detail |
| :--- | :--- |
| `dto/response/StatusCount.java` | Typed Java `record` projection for `SELECT new ...StatusCount(i.status, COUNT(i))`. |
| `dto/response/PriorityCount.java` | Typed Java `record` projection for `SELECT new ...PriorityCount(i.priority, COUNT(i))`. |
| `dto/response/DashboardSummaryResponse.java` | Complete aggregated dashboard payload. |
| `repository/ProjectMemberRepository.java` | Added `findProjectIdsByUserId` (`SELECT pm.project.id`) — returns `BIGINT` IDs only, using `idx_project_members_user` without hydrating full entities! |
| `repository/IssueRepository.java` | Added JPQL `GROUP BY` projection queries (`countByStatusForProjects`, `countByPriorityForProjects`, `countByStatusAll`, `countByPriorityAll`) + top-10 `assignedToMe` queries with `@EntityGraph`. |
| `repository/ActivityLogRepository.java` | Added top-10 `findByProjectIdInOrderByCreatedAtDesc` & `findAllByOrderByCreatedAtDesc` with `@EntityGraph({"actor", "issue"})`. |
| `service/DashboardService.java` | Orchestrates aggregations, guards empty `IN ()`, pre-populates `EnumMap` with `0L`, enforces RBAC on project dashboard. |
| `controller/DashboardController.java` | `GET /api/v1/dashboard` and `GET /api/v1/dashboard/projects/{projectId}`. |
| `DashboardIntegrationTest.java` | Proves 0-project empty-`IN` safety, multi-project scoping, accurate `GROUP BY` counts, zero-filled enums, and RBAC `403` on non-member project dashboard. |

---

## 3. Why JPQL Constructor Projections Beat Loading Entities

```sql
-- What JPQL emits (tiny result: at most 5 rows regardless of 1M issues!):
SELECT i.status, COUNT(i.id)
FROM issues i
WHERE i.project_id IN (?, ?)
GROUP BY i.status;
```
- **Memory:** `O(5)` rows instead of `O(1,000,000)` `Issue` objects in JVM heap.
- **Type safety:** `new com.devtrack.dto.response.StatusCount(i.status, COUNT(i))` avoids fragile `Object[]` casting!
- **Index friendly:** Directly leverages our Phase 2 composite index `idx_issues_project_status_priority (project_id, status, priority)`.

---

## 4. Subtle Production Catches

1. **Empty `IN ()` SQL Crash:** A brand-new user belongs to `0` projects. Running `WHERE project_id IN ()` throws a SQL syntax error! `DashboardService` checks `if (projectIds.isEmpty()) return emptySummary();` before hitting the `issues` or `activity_logs` tables.
2. **Pre-initialized `EnumMap`:** `GROUP BY` omits statuses/priorities with `0` rows. Initializing `EnumMap` with `0L` for every enum constant guarantees frontend charts always receive `{ OPEN: 1, IN_PROGRESS: 1, IN_REVIEW: 0, RESOLVED: 1, CLOSED: 0 }`.
3. **Scalar ID Projection (`SELECT pm.project.id`):** Avoids loading full `ProjectMember` + `Project` entities just to gather accessible IDs.
4. **Separate `ADMIN` path:** Global `ADMIN` queries `countByStatusAll()` / `countByPriorityAll()` without constructing an unnecessary `IN` list of every project ID.

---

## 5. Top 6 Phase 7 Interview Questions & Model Answers

1. **Why aggregate on the backend instead of counting in React?**  
   Sending all rows over HTTP wastes bandwidth, breaks pagination, crashes browsers at scale, and exposes excessive data. SQL `GROUP BY` returns ≤ 5 summary rows instantly.
2. **Why use JPQL constructor projections (`SELECT new ...`) instead of `List<Object[]>`?**  
   Compile-time safety for downstream code, self-documenting field names (`sc.status()`, `sc.count()`), and zero manual casting bugs.
3. **What happens if you pass an empty `List` to `WHERE id IN :ids` in MySQL?**  
   SQL syntax error (or empty/invalid predicate depending on Hibernate version). Always guard with `if (ids.isEmpty()) return empty();`.
4. **Why use `EnumMap` instead of `HashMap` for enum distributions?**  
   `EnumMap` is backed by a compact array indexed by enum ordinal—faster, uses less memory, preserves enum declaration order, and guarantees zero-filled keys when initialized explicitly.
5. **Which Phase 2 index accelerates `countByStatusForProjects`?**  
   `idx_issues_project_status_priority (project_id, status, priority)` — covers both `project_id` and `status` directly in the B-Tree (covering index scan!).
6. **How do you prevent a developer from seeing analytics for a project they don't belong to?**  
   Overview filters strictly by `findProjectIdsByUserId(principal.getId())`; single-project endpoint runs `authService.requireMember(projectId, principal)` → `403 Forbidden`.
