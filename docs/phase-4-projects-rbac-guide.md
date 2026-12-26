# DevTrack — Phase 4: Project Management & Project-Level RBAC (Detailed Study Guide)

> **Status:** Phase 4 Complete & Verified (62 Java source files, 18 / 18 tests passing, zero Spring Data warnings)  
> **Stack:** Spring Boot 3.5.16 · Spring Data JPA `@EntityGraph` · `VIA_DTO` Pagination · Centralized Backend RBAC  
> **Workspace:** `/Users/rishidangi/Documents/DevTrack 3`

---

## 1. Big Picture: What Phase 4 Adds to DevTrack

In Phase 3, DevTrack learned **who you are** (Authentication: `register`, `login`, `logout`, `users/me`).  
In Phase 4, DevTrack learns **what projects exist, who belongs to them, and what each person is allowed to do** (Project Management + Authorization / RBAC).

On the real React website (Phase 9), Phase 4 powers:
- The **Projects Listing page** (paginated list of projects *you* belong to, with your role badge)
- The **Create Project modal/form** (Jira-style uppercase `projectKey` like `DEV` or `PAY`)
- The **Project Settings & Archive actions** (only for `PROJECT_MANAGER`)
- The **Team Members panel** (invite teammates by email, change roles, remove members)

---

## 2. Role-Based Access Control (RBAC) Matrix

DevTrack separates **Global Role** (`ADMIN` / `USER` on `users`) from **Project Role** (`PROJECT_MANAGER` / `DEVELOPER` / `VIEWER` on `project_members`). A user can be `PROJECT_MANAGER` in Project A and `VIEWER` in Project B simultaneously!

| Action / Endpoint | `PROJECT_MANAGER` | `DEVELOPER` | `VIEWER` | Non-Member (`USER`) | Global `ADMIN` |
| :--- | :---: | :---: | :---: | :---: | :---: |
| `POST /api/v1/projects` (Create) | ✅ | ✅ | ✅ | ✅ | ✅ |
| `GET /api/v1/projects` (List accessible) | Own member rows | Own member rows | Own member rows | Empty page (if none) | All projects |
| `GET /api/v1/projects/{id}` (View details) | ✅ `200` | ✅ `200` | ✅ `200` | ❌ `403` | ✅ `200` |
| `PATCH /api/v1/projects/{id}` (Update) | ✅ `200` | ❌ `403` | ❌ `403` | ❌ `403` | ✅ `200` |
| `DELETE /api/v1/projects/{id}` (Archive) | ✅ `204` | ❌ `403` | ❌ `403` | ❌ `403` | ✅ `204` |
| `GET /api/v1/projects/{id}/members` (List) | ✅ `200` | ✅ `200` | ✅ `200` | ❌ `403` | ✅ `200` |
| `POST /api/v1/projects/{id}/members` (Add) | ✅ `201` | ❌ `403` | ❌ `403` | ❌ `403` | ✅ `201` |
| `PATCH /api/v1/projects/{id}/members/{uid}` | ✅ `200` | ❌ `403` | ❌ `403` | ❌ `403` | ✅ `200` |
| `DELETE /api/v1/projects/{id}/members/{uid}` | ✅ `204` | ❌ `403` | ❌ `403` | ❌ `403` | ✅ `204` |

**Why backend RBAC is non-negotiable:** Hiding buttons in React is *UX*, not *security*. Anyone can call `PATCH` or `DELETE` directly using `curl`, Postman, or Swagger. Every single permission check runs inside `ProjectAuthorizationService` on the backend.

---

## 3. Complete Endpoint Reference

| Method & Path | Request Body | Success | Common Errors |
| :--- | :--- | :--- | :--- |
| `POST /api/v1/projects` | `{ name, projectKey, description? }` | `201 Created` (`ProjectResponse`) | `400` invalid key/name, `401` no JWT, `409` duplicate key |
| `GET /api/v1/projects?page=0&size=20` | — | `200 OK` (`{ content, page }`) | `401` no JWT |
| `GET /api/v1/projects/{projectId}` | — | `200 OK` (`ProjectResponse` incl. `myRole`) | `403` non-member, `404` missing project |
| `PATCH /api/v1/projects/{projectId}` | `{ name, description? }` | `200 OK` (`ProjectResponse`) | `400` archived project, `403` not PM, `404` missing |
| `DELETE /api/v1/projects/{projectId}` | — | `204 No Content` (soft-archives) | `400` already archived, `403` not PM, `404` missing |
| `GET /api/v1/projects/{projectId}/members` | — | `200 OK` (`ProjectMemberResponse[]`) | `403` non-member, `404` missing project |
| `POST /api/v1/projects/{projectId}/members` | `{ email, role }` | `201 Created` (`ProjectMemberResponse`) | `400` archived/invalid, `403` not PM, `404` user/project missing, `409` duplicate member |
| `PATCH /api/v1/projects/{projectId}/members/{userId}` | `{ role }` | `200 OK` (`ProjectMemberResponse`) | `400` archived or last PM, `403` not PM, `404` missing |
| `DELETE /api/v1/projects/{projectId}/members/{userId}` | — | `204 No Content` | `400` archived or last PM, `403` not PM, `404` missing |

---

## 4. Every File Created & Updated in Phase 4

### A. `config/WebConfig.java` — Stable Pagination JSON (`VIA_DTO`)
```java
@Configuration
@EnableSpringDataWebSupport(pageSerializationMode = PageSerializationMode.VIA_DTO)
public class WebConfig {}
```
- **Problem solved:** Without this, Spring Data 3.3+ logs a warning because serializing raw `PageImpl` exposes internal Spring class fields that can change across framework upgrades.
- **Clean output format:**
  ```json
  {
    "content": [ { "id": 1, "name": "DevTrack Core", "projectKey": "DEV", "myRole": "PROJECT_MANAGER", ... } ],
    "page": { "size": 20, "number": 0, "totalElements": 1, "totalPages": 1 }
  }
  ```

### B. Request & Response DTOs + `ProjectMapper`
| File | Key Rules / Design Details |
| :--- | :--- |
| `CreateProjectRequest.java` | `name` (`2..120`), `projectKey` (`2..16`, regex `^[A-Za-z][A-Za-z0-9_]*$`, normalized to uppercase in service!), `description` (`max 5000`). |
| `UpdateProjectRequest.java` | `name` (`2..120`), `description` (`max 5000`). `projectKey` is intentionally immutable after creation so future URLs/references never break! |
| `AddProjectMemberRequest.java` | Invites by **`email`** (user-friendly!) + `@NotNull ProjectRole role`. |
| `UpdateProjectMemberRoleRequest.java` | `@NotNull ProjectRole role`. |
| `ProjectResponse.java` | Includes `ownerId`, `ownerName`, `status`, **`myRole`** (lets React hide/show PM buttons cleanly, while backend always enforces), timestamps. |
| `ProjectMemberResponse.java` | `id`, `userId`, `name`, `email`, `role`, `joinedAt`. |
| `ProjectMapper.java` | Pure static helper class—explicit, zero magic, never returns JPA entities directly. |

### C. N+1-Safe Repository Updates (`@EntityGraph`)
Remember from Phase 2: every `@ManyToOne` is `FetchType.LAZY`. When mapping a list of 20 `ProjectMember` rows to `ProjectMemberResponse`, calling `member.getUser().getName()` would fire **1 + 20 = 21 SQL queries** (classic N+1 problem!).

Using **`@EntityGraph`** solves it in **one SQL `LEFT JOIN` query**:
```java
@EntityGraph(attributePaths = "user")
List<ProjectMember> findAllByProjectId(Long projectId);

@EntityGraph(attributePaths = {"project", "project.owner"})
Page<ProjectMember> findAllByUserId(Long userId, Pageable pageable);
```
And on `ProjectRepository`:
```java
@EntityGraph(attributePaths = "owner")
Optional<Project> findWithOwnerById(Long id);

@EntityGraph(attributePaths = "owner")
Page<Project> findAllBy(Pageable pageable);
```

**Why `@EntityGraph` beats changing `FetchType.EAGER`:** `EAGER` forces joins on *every* query forever (even `existsBy...` or `countBy...`). `@EntityGraph` fetches associations **only on the specific queries that actually need them**.

### D. `ProjectAuthorizationService.java` — Single Source of Truth for RBAC
Centralizes every project-level check so Phases 5 (Issues), 6 (Comments/Activity), and 7 (Dashboard) reuse the exact same guard:
- `requireProject(projectId)` → loads project + owner via `@EntityGraph`, or throws `404 ResourceNotFoundException`.
- `requireActive(project)` → throws `400 BadRequestException` if `status == ARCHIVED`.
- `requireMember(projectId, principal)` → verifies membership (or global `ADMIN`), else throws `403 ForbiddenException`. Returns `ProjectRole` (or `null` for non-member `ADMIN`).
- `requireAnyRole(projectId, principal, ProjectRole...)` → uses `EnumSet` for fast, clean role checks (e.g., Phase 5 will call `requireAnyRole(id, user, PROJECT_MANAGER, DEVELOPER)`).
- `requireManager(projectId, principal)` → shorthand for `requireAnyRole(..., PROJECT_MANAGER)`.

### E. `ProjectService.java` — Transactional Business Logic & Invariants
1. **Atomic Project Creation (`@Transactional`):**
   - Uppercases & checks uniqueness of `projectKey` (`409` if taken).
   - Saves `Project` AND immediately inserts `ProjectMember(project, owner, PROJECT_MANAGER)`.
   - If the membership insert ever failed, the project insert **rolls back automatically**—no orphaned projects!
2. **Soft-Delete / Archiving (`archiveProject`):**
   - Sets `status = ARCHIVED` instead of `DELETE FROM projects`.
   - Preserves all issues, comments, and audit history for compliance and reporting.
   - `requireActive(project)` blocks further updates, archiving, and member mutations on archived projects (`400 Bad Request`).
3. **Last-Manager Protection (`ensureNotLastManager`):**
   - Before demoting or removing a `PROJECT_MANAGER`, checks `countByProjectIdAndRole(projectId, PROJECT_MANAGER) <= 1`.
   - Throws `400 BadRequestException("A project must have at least one PROJECT_MANAGER")` so no project can ever become permanently unmanageable (orphaned)!
4. **Admin Sort Safety Catch:**
   - `ProjectController.listProjects` defaults to `sort = "joinedAt"` (a field on `ProjectMember`).
   - When a global `ADMIN` calls `GET /api/v1/projects`, `ProjectService` queries `ProjectRepository` instead—where `joinedAt` doesn't exist! Building an explicit `PageRequest` sorting by `updatedAt DESC` for `ADMIN` prevents a `PropertyReferenceException` crash.

### F. Controllers (`ProjectController` & `ProjectMemberController`)
Thin HTTP adapters: validate incoming DTOs with `@Valid`, extract `@AuthenticationPrincipal UserPrincipal`, delegate all logic to `ProjectService`, and return semantic HTTP codes (`201`, `200`, `204`).

---

## 5. End-to-End Request Flow (`POST /api/v1/projects/{id}/members`)

```text
1. Client sends Authorization: Bearer <JWT> + { "email": "dev@devtrack.io", "role": "DEVELOPER" }
2. JwtAuthenticationFilter verifies HS256 signature, expiry, active=true, tokenVersion match
3. SecurityContextHolder stores authenticated UserPrincipal (the caller)
4. DispatcherServlet routes to ProjectMemberController#addMember
5. @Valid checks email format + non-null role (else GlobalExceptionHandler -> 400 + fieldErrors)
6. ProjectService#addMember starts @Transactional boundary:
   a. authService.requireProject(projectId)          -> 404 if project doesn't exist
   b. authService.requireManager(projectId, caller)  -> 403 if caller is VIEWER/DEVELOPER/outsider
   c. authService.requireActive(project)             -> 400 if project is ARCHIVED
   d. userRepository.findByEmailIgnoreCase(email)    -> 404 if target user doesn't exist
   e. projectMemberRepository.existsByProjectIdAndUserId -> 409 if already a member
   f. Inserts ProjectMember row in project_members
7. ProjectMapper converts entity -> ProjectMemberResponse
8. Returns HTTP 201 Created JSON
```

---

## 6. How to Test Phase 4 Live in Swagger UI

Restart your backend (`mvn spring-boot:run`), open `http://localhost:8080/swagger-ui.html`:
1. Register/log in User A (`rishi@devtrack.io`), click **`Authorize`**, paste User A's token.
2. Call **`POST /api/v1/projects`** with `{"name":"DevTrack Core","projectKey":"dev","description":"Main API"}` → returns `201` with `"projectKey": "DEV"` and `"myRole": "PROJECT_MANAGER"`.
3. Register a second user (`teammate@devtrack.io`) via **`POST /api/v1/auth/register`**, copy their token temporarily.
4. Still authorized as User A, call **`POST /api/v1/projects/{id}/members`** with `{"email":"teammate@devtrack.io","role":"VIEWER"}` → returns `201`.
5. Click **`Authorize`** → **Logout** → paste **teammate's** token:
   - `GET /api/v1/projects/{id}` → **`200 OK`** (`"myRole": "VIEWER"`).
   - `PATCH /api/v1/projects/{id}` → **`403 Forbidden`**!
6. Check MySQL:
   ```bash
   mysql -u devtrack_user -p devtrack_db -e "SELECT id, name, project_key, status FROM projects; SELECT project_id, user_id, role FROM project_members;"
   ```

---

## 7. Automated Tests (`ProjectAndRbacIntegrationTest.java`)

- **3 comprehensive MockMvc tests** covering:
  1. `creatorBecomesProjectManagerAndDuplicateKeyConflicts` (`201`, uppercase normalization, `myRole`, `VIA_DTO` page list, duplicate key `409`).
  2. `enforcesProjectLevelRbacAcrossRolesAndOutsiders` (outsider `403`, missing project `404`, `VIEWER`/`DEVELOPER` read `200`, blocked update/archive/add-member `403`).
  3. `protectsLastProjectManagerAndRejectsMutationsOnArchivedProject` (duplicate member `409`, cannot demote or remove last PM `400`, promote second PM `200`, archive `204`, post-archive update `400`).
- **FK-safe cleanup lesson:** Updated `AuthAndProfileIntegrationTest`'s `@BeforeEach` to delete `project_members` → `projects` → `users` in child-before-parent order so test execution order never triggers FK constraint errors.

*(Verification note: `mvn clean test` ran `18 / 18` passing; after adding `WebConfig.java`, `ProjectAndRbacIntegrationTest` re-ran `3 / 3` passing with zero warnings.)*

---

## 8. Top 10 Phase 4 Interview Questions & Strong Answers

1. **Why is frontend role-hiding not enough for RBAC?**  
   Any client can bypass the UI and send HTTP requests directly via `curl`/Postman/DevTools. Authorization must always be enforced on the backend.
2. **Explain the N+1 query problem and how `@EntityGraph` fixes it.**  
   Loading N `ProjectMember` rows with lazy `user` references executes 1 query for members + N queries for each user. `@EntityGraph(attributePaths = "user")` generates a single `LEFT JOIN` query.
3. **Why use `@EntityGraph` instead of `FetchType.EAGER`?**  
   `EAGER` forces joins on every query globally (even counts/existence checks), while `@EntityGraph` applies selectively only on methods that need the related fields.
4. **Why must creating a `Project` and adding its creator as `PROJECT_MANAGER` share one `@Transactional` method?**  
   Atomicity: if saving the membership fails, the project insert rolls back so you never leave an inaccessible, ownerless project in MySQL.
5. **Why protect against removing or demoting the last `PROJECT_MANAGER`?**  
   Business invariant: otherwise a project becomes permanently locked with nobody authorized to manage members, settings, or archiving.
6. **Why soft-delete (`ARCHIVED`) instead of hard `DELETE` for projects?**  
   Preserves issues, comments, and `activity_logs` for auditing/analytics and avoids accidental irreversible data loss.
7. **Why return `403` vs `404` when a non-member requests an existing vs non-existent project?**  
   `404` means the resource does not exist; `403` means it exists but you lack permission. *(Bonus security nuance: high-secrecy systems sometimes return `404` for both to prevent ID enumeration.)*
8. **Why is `projectKey` immutable after project creation?**  
   External links, bookmarks, Git commit messages, and issue keys reference it—changing it breaks traceability.
9. **Why configure `PageSerializationMode.VIA_DTO`?**  
   Raw `PageImpl` JSON exposes unstable internal Spring metadata; `VIA_DTO` produces a clean, guaranteed `{ content, page }` API contract.
10. **Why extract `ProjectAuthorizationService` instead of checking roles in every controller?**  
    Follows DRY and Single Responsibility: one tested guard shared across Projects, Members, Issues, Comments, Activity Logs, and Dashboard prevents subtle permission drift.
