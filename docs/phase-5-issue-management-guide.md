# DevTrack — Phase 5: Issue Management (Detailed Study Guide)

> **Status:** Phase 5 Complete & Verified (72 Java source files, 20 / 20 tests passing, zero warnings)  
> **Stack:** Spring Data JPA `Specification` · `@EntityGraph` · `@Version` Optimistic Locking · `VIA_DTO` Pagination · Strict RBAC  
> **Workspace:** `/Users/rishidangi/Documents/DevTrack 3`

---

## 1. Big Picture: What Phase 5 Adds to DevTrack

Issues are the **central feature** of DevTrack—everything Jira/Linear users spend 80% of their day interacting with. Phase 5 powers:
- The **Issue Listing page** with multi-criteria filters (`status`, `priority`, `issueType`, `assigneeId`), keyword **search** (`title` + `description`), **sorting**, and **pagination**.
- The **Create / Edit Issue form** with member-only assignee dropdowns and due dates.
- The **Issue Details page** with quick actions for status, priority, assignment, and deletion.
- Built-in **optimistic concurrency control** (`version`) so two engineers editing the same issue can never silently overwrite each other.

---

## 2. Role & Permission Matrix for Issues

| Action / Endpoint | `PROJECT_MANAGER` | `DEVELOPER` (Reporter / Assignee) | `DEVELOPER` (Other) | `VIEWER` | Non-Member |
| :--- | :---: | :---: | :---: | :---: | :---: |
| `POST /issues` (no assignee) | ✅ `201` | ✅ `201` | ✅ `201` | ❌ `403` | ❌ `403` |
| `POST /issues` (with `assigneeId`) | ✅ `201` (member only) | ❌ `403` | ❌ `403` | ❌ `403` | ❌ `403` |
| `GET /issues` (list / filter / search) | ✅ `200` | ✅ `200` | ✅ `200` | ✅ `200` | ❌ `403` |
| `GET /issues/{issueId}` | ✅ `200` | ✅ `200` | ✅ `200` | ✅ `200` | ❌ `403` |
| `PATCH /issues/{issueId}` (details) | ✅ `200` | ✅ `200` | ❌ `403` | ❌ `403` | ❌ `403` |
| `PATCH /issues/{issueId}/status` | ✅ `200` | ✅ `200` | ❌ `403` | ❌ `403` | ❌ `403` |
| `PATCH /issues/{issueId}/priority` | ✅ `200` | ✅ `200` | ❌ `403` | ❌ `403` | ❌ `403` |
| `PATCH /issues/{issueId}/assignee` | ✅ `200` | ❌ `403` | ❌ `403` | ❌ `403` | ❌ `403` |
| `DELETE /issues/{issueId}` | ✅ `204` | ❌ `403` | ❌ `403` | ❌ `403` | ❌ `403` |

*(Global `ADMIN` can also perform all actions. Mutations on `ARCHIVED` projects return `400 Bad Request`.)*

---

## 3. Complete Endpoint Reference (`/api/v1/projects/{projectId}/issues`)

| Method & Path | Key Params / Body | Success | Notable Errors |
| :--- | :--- | :--- | :--- |
| `POST /issues` | `{ title, description?, issueType, priority, assigneeId?, dueDate? }` | `201 IssueResponse` | `400` non-member assignee / archived, `403` DEV assigning or VIEWER |
| `GET /issues` | `?status&priority&issueType&assigneeId&search&page&size&sort` | `200 { content, page }` | `400` unsupported sort field, `403` non-member |
| `GET /issues/{issueId}` | — | `200 IssueResponse` | `403` non-member, `404` missing or wrong project (IDOR) |
| `PATCH /issues/{issueId}` | `{ title?, description?, issueType?, priority?, status?, dueDate?, version? }` | `200 IssueResponse` | `400` blank title / archived, `403` unauthorized, `409` stale `version` |
| `PATCH /issues/{issueId}/assignee` | `{ assigneeId (nullable to unassign), version? }` | `200 IssueResponse` | `400` non-member assignee, `403` not PM, `409` stale `version` |
| `PATCH /issues/{issueId}/status` | `{ status, version? }` | `200 IssueResponse` | `403` unauthorized, `409` stale `version` |
| `PATCH /issues/{issueId}/priority` | `{ priority, version? }` | `200 IssueResponse` | `403` unauthorized, `409` stale `version` |
| `DELETE /issues/{issueId}` | — | `204 No Content` | `400` archived, `403` not PM, `404` missing |

---

## 4. Every File Created & Updated in Phase 5

| File | Purpose & Key Engineering Details |
| :--- | :--- |
| `CreateIssueRequest.java` | Validated title (`3..200`), description (`max 10000`), required `issueType`/`priority`, optional `assigneeId` & `dueDate`. |
| `UpdateIssueRequest.java` | Partial update DTO supporting optional `version` for cross-request optimistic locking. |
| `AssignIssueRequest.java` | `{ assigneeId, version }` — passing `assigneeId: null` cleanly unassigns the issue! |
| `UpdateIssueStatusRequest.java` | Dedicated quick-transition DTO (`@NotNull IssueStatus`, optional `version`). |
| `UpdateIssuePriorityRequest.java` | Dedicated quick-priority DTO (`@NotNull IssuePriority`, optional `version`). |
| `IssueResponse.java` | Includes `projectKey`, `reporterId`/`Name`, nullable `assigneeId`/`Name`, `dueDate`, **`version`**, UTC timestamps. |
| `IssueMapper.java` | Explicit static converter handling nullable `assignee` safely. |
| `IssueSpecifications.java` | Dynamic JPA `Specification<Issue>` composing null-safe `Criteria` predicates for `projectId`, `status`, `priority`, `issueType`, `assigneeId`, and case-insensitive `search`. |
| `IssueRepository.java` | Adds `@EntityGraph(attributePaths = {"project", "reporter", "assignee"})` on `findByIdAndProjectId`, `findAll(Specification, Pageable)`, and `findAllByProjectId`. |
| `CommentRepository.java` / `ActivityLogRepository.java` | Added `deleteAllByIssueId(Long issueId)` for clean FK-safe deletion inside `IssueService.deleteIssue`. |
| `IssueService.java` | RBAC, member-only assignment check, `saveAndFlush`, `checkExpectedVersion`, sort allowlist + page-size clamping (`1..100`), cascading child delete. |
| `IssueController.java` | Thin REST controller with `@Valid`, `@PageableDefault`, `@RequestParam(required = false)`, and OpenAPI `@Tag`/`@Operation`. |

---

## 5. Deep Dives & Subtle Engineering Decisions

### A. Dynamic Filtering via JPA `Specification` (`IssueSpecifications.java`)
Instead of writing $2^5 = 32$ derived repository methods (`findByProjectIdAndStatusAndPriority...`), `Specification` builds **one** parameterized SQL query from whichever filters the user actually passed:
```java
if (search != null && !search.isBlank()) {
    String pattern = "%" + search.trim().toLowerCase(Locale.ROOT) + "%";
    spec = spec.and((root, query, cb) -> cb.or(
        cb.like(cb.lower(root.get("title")), pattern),
        cb.like(cb.lower(cb.coalesce(root.get("description"), "")), pattern)
    ));
}
```
Notice `cb.coalesce(root.get("description"), "")`: safely handles `NULL` descriptions without surprises across SQL dialects!

### B. `@EntityGraph` on `findAll(Specification, Pageable)`
Without `@EntityGraph`, listing 20 issues and mapping `projectKey`, `reporterName`, and `assigneeName` triggers **1 + 20 + 20 + 20 = up to 61 SQL queries**! Overriding `findAll(@Nullable Specification, Pageable)` with `@EntityGraph(attributePaths = {"project", "reporter", "assignee"})` fetches everything in **1 SQL query** (plus 1 `COUNT` query for pagination metadata).

### C. Why `saveAndFlush()` Matters on Optimistic-Locked Updates
Inside a `@Transactional` method, plain `save(issue)` **defers** the SQL `UPDATE` until transaction commit (which happens *after* `IssueMapper.toResponse()` returns!). That means the HTTP response JSON would return the **stale** `version` (`0` instead of `1`) and stale `updatedAt`!  
Calling **`issueRepository.saveAndFlush(issue)`** forces Hibernate to flush immediately so the response returns the exact new `version` (`1`) and fresh `updatedAt` timestamp!

### D. Sort Allowlist & Page-Size Clamping (Security + Stability)
- `?size=999999` could exhaust heap memory and crash the database — clamped to **`1..100`**.
- `?sort=reporter.passwordHash,asc` would leak schema details or throw `500` — checked against `ALLOWED_SORT_FIELDS` (`id`, `title`, `priority`, `status`, `dueDate`, `createdAt`, `updatedAt`), cleanly returning **`400 Bad Request`**.

### E. Honest Trade-Off: Sorting by `EnumType.STRING` Priority
Because `priority` is stored as text (`LOW`, `MEDIUM`, `HIGH`, `CRITICAL`), `ORDER BY priority ASC` sorts alphabetically (`CRITICAL, HIGH, LOW, MEDIUM`) rather than urgency order! In production, you solve that either with a numeric `priority_rank` column or a JPQL `CASE WHEN` expression—an **awesome interview talking point**!

### F. Cross-Project IDOR Protection
Every single-issue endpoint loads via `findByIdAndProjectId(issueId, projectId)`. Even if a member of Project B guesses Issue #1 belonging to Project A, calling `/api/v1/projects/B/issues/1` returns `404 Not Found`.

---

## 6. End-to-End Request Trace (`PATCH /projects/{pid}/issues/{iid}/status`)

```text
1. Client sends Authorization: Bearer <JWT> + { "status": "IN_PROGRESS", "version": 0 }
2. JwtAuthenticationFilter authenticates user -> populates SecurityContextHolder
3. IssueController#updateStatus validates @NotNull status
4. IssueService#updateStatus starts @Transactional:
     a. authService.requireProject(projectId)                  -> 404 if missing
     b. authService.requireAnyRole(PM, DEVELOPER)              -> 403 if VIEWER or outsider
     c. authService.requireActive(project)                     -> 400 if ARCHIVED
     d. findScopedIssue(projectId, issueId)                    -> 404 if wrong project / missing
     e. requireCanEditIssue(issue, role, principal)            -> 403 if unrelated DEV
     f. checkExpectedVersion(issue, 0L)                        -> 409 if DB version != 0
     g. issue.setStatus(IN_PROGRESS)
     h. issueRepository.saveAndFlush(issue)                    -> SQL UPDATE ... WHERE id=? AND version=0
                                                                  DB increments version 0 -> 1
5. IssueMapper converts saved Issue -> IssueResponse (version: 1, status: IN_PROGRESS)
6. Returns HTTP 200 OK JSON
```

---

## 7. Automated Tests (`IssueIntegrationTest.java`, 20 / 20 Total Passing)

1. **`enforcesRoleRulesMemberOnlyAssignmentAndIdorProtection`**:
   - Assigning outsider → `400`; `DEVELOPER` assigning at create → `403`; `VIEWER` creating → `403`
   - PM creates issue assigned to `dev1` → `201`, `version: 0`
   - Cross-project IDOR lookup → `404`; outsider → `403`; `VIEWER` read → `200`
   - Unrelated `dev2` editing `dev1`'s issue → `403`; assignee `dev1` updating status → `200` (`version: 1`)
   - Stale `version: 0` update → **`409 Conflict`**
   - `dev1` trying to reassign or delete → `403`
   - PM unassigning (`assigneeId: null`, `version: 1` → `version: 2`) and deleting → `204` → subsequent `GET` returns `404`
2. **`filtersSearchesPaginatesAndValidatesSortFields`**:
   - Combined `status` + `assigneeId` filter, case-insensitive `search` across `title` OR `description`, pagination metadata (`page.totalElements`, `page.totalPages`), and invalid sort field `reporter.passwordHash` → `400 Bad Request`

---

## 8. Top 10 Phase 5 Interview Questions & Model Answers

1. **Why use JPA `Specification` instead of derived repository methods for filtering?**  
   Optional combinations of 5 filters need $2^5 = 32$ methods. `Specification` composes dynamic predicates cleanly in one type-safe query.
2. **Why validate `assigneeId` against `project_members` instead of just `users`?**  
   Prevents leaking or assigning tasks to unrelated users who can't even open the project (business-rule integrity beyond basic FK checks).
3. **Why call `saveAndFlush()` when updating an `@Version` entity?**  
   `save()` delays SQL until transaction commit (after mapping the response DTO). `saveAndFlush()` executes immediately so the JSON returns the newly incremented `version` and `updatedAt`.
4. **How does `version` in the request DTO prevent the "detached HTTP lost update" problem?**  
   A DB-only `@Version` only protects *overlapping* transactions. Comparing the client's `version` from when they opened the edit form protects against two users reading at 10:00 and saving at 10:02 and 10:05!
5. **Why clamp `size` and allowlist `sort` fields on list endpoints?**  
   Prevents memory/DB DoS (`?size=1000000`) and prevents callers from probing internal entity properties (`?sort=reporter.passwordHash`).
6. **What is the trade-off of sorting `EnumType.STRING` priorities alphabetically?**  
   `'CRITICAL' < 'HIGH' < 'LOW' < 'MEDIUM'` alphabetically, not by urgency. Fixable via a numeric rank column or SQL `CASE WHEN`.
7. **Why delete `comments` and `activity_logs` inside `deleteIssue` before `issueRepository.delete`?**  
   Because `comments.issue_id` and `activity_logs.issue_id` hold foreign keys pointing to `issues.id`. Deleting children first inside the same `@Transactional` boundary guarantees clean atomic deletion.
8. **How does `findByIdAndProjectId` stop IDOR attacks?**  
   Binds the lookup to both IDs so changing `issueId` in the URL to another project's issue returns `404` instead of leaking data.
9. **Why use `cb.coalesce(description, "")` in search predicates?**  
   Safely handles `NULL` descriptions in SQL `LOWER(...) LIKE ...` comparisons.
10. **Why did we keep `PATCH /{id}/status`, `/{id}/priority`, and `/{id}/assignee` as separate endpoints?**  
    Gives clearer REST semantics, simpler request payloads for Kanban drag-and-drop or dropdowns, and tighter per-action RBAC (`PM`-only for `/assignee`).
