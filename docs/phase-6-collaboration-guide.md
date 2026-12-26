# DevTrack — Phase 6: Collaboration & Automatic Activity Logs (Detailed Study Guide)

> **Status:** Phase 6 Complete & Verified (81 Java source files, 21 / 21 tests passing, zero warnings)  
> **Stack:** Automatic Transactional Audit Logging · `@EntityGraph` · Read-Only Timelines · Comment Moderation RBAC  
> **Workspace:** `/Users/rishidangi/Documents/DevTrack 3`

---

## 1. Big Picture: What Phase 6 Adds to DevTrack

Teams don't just track tickets—they **discuss** them and need an **immutable history** of every important change. Phase 6 powers:
- The **Comments thread** on every Issue Details page (chronological discussion, author edit, PM moderation delete).
- The **Project Activity Feed** (newest first: who created projects, added members, moved issues, posted comments, or deleted issues).
- The **Issue Audit History** (every change scoped strictly to one issue).

Critically, **there are zero `POST`/`PATCH`/`DELETE` endpoints for activity logs**—every audit row is created automatically inside the service layer in the **same database transaction** as the mutation it describes.

---

## 2. Permission Matrix

| Action / Endpoint | `PROJECT_MANAGER` | `DEVELOPER` (Author) | `DEVELOPER` (Other) | `VIEWER` | Non-Member |
| :--- | :---: | :---: | :---: | :---: | :---: |
| `POST /issues/{id}/comments` | ✅ `201` | ✅ `201` | ✅ `201` | ❌ `403` | ❌ `403` |
| `GET /issues/{id}/comments` | ✅ `200` | ✅ `200` | ✅ `200` | ✅ `200` | ❌ `403` |
| `PATCH /comments/{commentId}` | ❌ `403` (unless author) | ✅ `200` | ❌ `403` | ❌ `403` | ❌ `403` |
| `DELETE /comments/{commentId}` | ✅ `204` (moderation) | ✅ `204` | ❌ `403` | ❌ `403` | ❌ `403` |
| `GET /projects/{id}/activities` | ✅ `200` | ✅ `200` | ✅ `200` | ✅ `200` | ❌ `403` |
| `GET /issues/{id}/activities` | ✅ `200` | ✅ `200` | ✅ `200` | ✅ `200` | ❌ `403` |

*(Why can't even a `PROJECT_MANAGER` edit another user's comment? Preserves trust & audit integrity—PMs can moderate-delete inappropriate comments, never rewrite someone else's words!)*

---

## 3. Complete Endpoint Reference

| Method & Path | Payload | Success | Notes / Errors |
| :--- | :--- | :--- | :--- |
| `POST /api/v1/projects/{pid}/issues/{iid}/comments` | `{ content }` | `201 CommentResponse` | Logs `COMMENT_ADDED`; `400` archived, `403` VIEWER |
| `GET /api/v1/projects/{pid}/issues/{iid}/comments` | — | `200 List<CommentResponse>` | Chronological (`createdAt ASC`), N+1-free |
| `PATCH /api/v1/projects/{pid}/issues/{iid}/comments/{cid}` | `{ content }` | `200 CommentResponse` | Author only (`403` otherwise); logs `COMMENT_UPDATED` |
| `DELETE /api/v1/projects/{pid}/issues/{iid}/comments/{cid}` | — | `204 No Content` | Author or PM (`403` otherwise); logs `COMMENT_DELETED` |
| `GET /api/v1/projects/{pid}/activities?page=0&size=20` | — | `200 { content, page }` | Read-only, newest first, size clamped `1..100` |
| `GET /api/v1/projects/{pid}/issues/{iid}/activities?page=0&size=20` | — | `200 { content, page }` | Read-only, newest first, IDOR-scoped (`404`) |

---

## 4. Every Automatic Audit Event Wired Across Services

| Service | Event (`ActivityType`) | Scope (`issue_id`) | Structured `detailsJson` |
| :--- | :--- | :--- | :--- |
| `ProjectService` | `PROJECT_CREATED` | `null` (project) | `{"projectKey": "DEV"}` |
| `ProjectService` | `PROJECT_UPDATED` | `null` (project) | `{"name": "..."}` |
| `ProjectService` | `PROJECT_ARCHIVED` | `null` (project) | `null` |
| `ProjectService` | `MEMBER_ADDED` | `null` (project) | `{"memberUserId": ..., "email": "...", "role": "..."}` |
| `ProjectService` | `MEMBER_ROLE_UPDATED` | `null` (project) | `{"memberUserId": ..., "from": "...", "to": "..."}` |
| `ProjectService` | `MEMBER_REMOVED` | `null` (project) | `{"memberUserId": ..., "role": "..."}` |
| `IssueService` | `ISSUE_CREATED` | issue | `{"issueType": "...", "priority": "...", "assigneeId": ...}` |
| `IssueService` | `ISSUE_UPDATED` | issue | changed field keys/values only (skipped if no-op!) |
| `IssueService` | `ISSUE_ASSIGNED` | issue | `{"fromAssigneeId": ..., "toAssigneeId": ...}` |
| `IssueService` | `ISSUE_STATUS_CHANGED` | issue | `{"from": "OPEN", "to": "IN_PROGRESS"}` |
| `IssueService` | `ISSUE_PRIORITY_CHANGED` | issue | `{"from": "LOW", "to": "CRITICAL"}` |
| `IssueService` | `ISSUE_DELETED` | **`null` (project!)** | `{"deletedIssueId": ..., "title": "..."}` |
| `CommentService` | `COMMENT_ADDED` | issue | `{"commentId": ...}` |
| `CommentService` | `COMMENT_UPDATED` | issue | `{"commentId": ...}` |
| `CommentService` | `COMMENT_DELETED` | issue | `{"commentId": ...}` |

---

## 5. Files Created & Updated

- **DTOs & Mapper:** `CreateCommentRequest.java`, `UpdateCommentRequest.java`, `CommentResponse.java`, `ActivityLogResponse.java`, `CollaborationMapper.java`
- **Repositories (`@EntityGraph` N+1-free):**
  - `CommentRepository.java`: `@EntityGraph("author")` on `findByIssueIdOrderByCreatedAtAsc` and `@EntityGraph({"author", "issue"})` on `findByIdAndIssueId`
  - `ActivityLogRepository.java`: `@EntityGraph({"actor", "issue"})` on both paginated queries
- **Services:**
  - `ActivityLogService.java`: atomic `record(...)` helper using Jackson `ObjectMapper` for `detailsJson`, plus read-only paginated queries with page-size clamping (`1..100`)
  - `CommentService.java`: full RBAC, author-only edit, author/PM delete, automatic audit logging
  - Updated `ProjectService.java` and `IssueService.java` to call `activityLogService.record(...)` inside existing `@Transactional` methods
- **Controllers:** `CommentController.java` and read-only `ActivityLogController.java`
- **Tests:** `CollaborationIntegrationTest.java` (21 / 21 total passing!)

---

## 6. Key Engineering Decisions & Subtle Details

1. **Same-Transaction Audit Consistency:** Because `ActivityLogService.record(...)` uses default `Propagation.REQUIRED`, it joins the caller's transaction (`ProjectService`, `IssueService`, `CommentService`). If writing the audit row fails, the parent mutation **rolls back atomically**—guaranteeing the database and audit trail never drift apart.
2. **Surviving Issue Deletion (`ISSUE_DELETED` with `issue = null`):** Before deleting an issue, we remove its child `comments` and issue-linked `activity_logs` (satisfying FK constraints). Immediately afterwards, we insert `ISSUE_DELETED` with `issue = null` and `detailsJson = {"deletedIssueId": ..., "title": "..."}` so the project timeline preserves *who* deleted the ticket and what it was called!
3. **No-Op Guard on `ISSUE_UPDATED`:** We only insert an `ISSUE_UPDATED` log when `!changes.isEmpty()`, keeping the feed free of empty noise.
4. **Immutable Append-Only Audit Table:** `ActivityLog` has no setters, no `updatedAt`, and no mutating REST endpoints.
5. **Dual-Level Scoping on Comments:** `CommentService` verifies *both* `issue` belongs to `projectId` AND `comment` belongs to `issueId`—preventing cross-issue/cross-project IDOR tampering.

---

## 7. Automated Test Verification (`CollaborationIntegrationTest.java`, 21 / 21 Passing)

- `VIEWER` blocked from commenting (`403`), allowed to read comments & activity feed (`200`)
- `DEVELOPER` adds comment (`201`) & edits own comment (`200`)
- `PROJECT_MANAGER` **blocked from editing** developer's comment (`403`), **allowed to moderate-delete** it (`204`)
- Outsider blocked from comments & activity feed (`403`)
- Verified project activity feed automatically contained: `PROJECT_CREATED`, `MEMBER_ADDED`, `ISSUE_CREATED`, `COMMENT_ADDED`, `COMMENT_UPDATED`, `ISSUE_STATUS_CHANGED`, `COMMENT_DELETED`
- Deleted the issue (`204`) and confirmed **`ISSUE_DELETED`** remained visible in the project-level activity feed!

---

## 8. Top 8 Phase 6 Interview Questions & Model Answers

1. **Why generate activity logs inside the service layer instead of exposing a `POST /activities` API?**  
   Audit logs must be trustworthy and tamper-proof. Letting clients create them manually allows spoofing or omitting events.
2. **What happens if saving an `ActivityLog` fails during `updateStatus`?**  
   Because both share one `@Transactional` boundary (`REQUIRED`), the entire transaction rolls back—status stays unchanged and no inconsistent audit state exists.
3. **How do you audit `ISSUE_DELETED` without violating foreign keys?**  
   Delete issue-scoped logs and comments first, delete the issue, then record a project-level `ActivityLog` with `issue_id = NULL` and the deleted ID/title stored in `details_json`.
4. **Why allow a `PROJECT_MANAGER` to *delete* another user's comment, but NOT *edit* it?**  
   Editing someone else's words violates attribution and audit integrity; deleting handles moderation cleanly while preserving who said what.
5. **When would you switch audit logging from synchronous `@Transactional` to async events (`@ApplicationEventListener` / Kafka)?**  
   Synchronous is ideal for strong consistency inside a monolith. At massive write scale or when sending external notifications (Slack/email), use the **Transactional Outbox** pattern or Kafka consumers so side effects don't slow down core writes.
6. **Why store both `description` (human-readable) and `detailsJson` (structured)?**  
   `description` renders directly in timelines, while `detailsJson` enables filtering, analytics, or rich UI diffs (`OPEN` → `IN_PROGRESS`) without fragile string parsing.
7. **Why use `ASC` for comments and `DESC` for activity feeds?**  
   Comments are conversations read top-to-bottom (oldest first). Activity feeds highlight what just happened (newest first).
8. **How do you prevent N+1 queries on the activity feed?**  
   `@EntityGraph(attributePaths = {"actor", "issue"})` fetches the author and optional issue title in one SQL `LEFT JOIN` query.
