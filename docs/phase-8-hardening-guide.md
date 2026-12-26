# DevTrack — Phase 8: Advanced Engineering Hardening (Detailed Study Guide)

> **Status:** Phase 8 Complete & Verified (86 main files, 12 test files, **31 / 31 tests passing**, zero warnings)  
> **Stack:** True Two-Thread Optimistic Locking · Mockito Unit Tests · Race-Safe Exception Handling · N+1 Audit  
> **Workspace:** `/Users/rishidangi/Documents/DevTrack 3`

---

## 1. Big Picture: Why Phase 8 Makes DevTrack Resume-Ready

Basic CRUD tutorials stop once endpoints return `200 OK`. Phase 8 proves DevTrack handles **real production failure modes**:
1. **True Concurrent Writes:** Two real threads/transactions racing on the same `Issue` → **1 succeeds, 1 conflicts cleanly** (no lost updates!).
2. **Database Race Conditions:** `DataIntegrityViolationException` caught in `GlobalExceptionHandler` → `409 Conflict` (handles simultaneous duplicate registrations that slip past `existsByEmail`).
3. **Edge-Case HTTP Resilience:** Malformed JSON (`400`), invalid enum params (`400`), non-numeric IDs (`400`), missing params (`400`), and unsupported HTTP verbs (`405 Method Not Allowed`) all return uniform `ApiError` JSON.
4. **Fast Unit Tests (Mockito):** Business rules tested in milliseconds without booting Spring or a database.
5. **N+1 Query Audit:** Every list/detail query across the entire backend verified to use `@EntityGraph` or scalar/aggregate JPQL projections.

---

## 2. Files Created & Updated in Phase 8

| File | Type | What It Does |
| :--- | :--- | :--- |
| `GlobalExceptionHandler.java` | Updated | Added `DataIntegrityViolationException` (`409`), `MethodArgumentTypeMismatchException` (`400`), `MissingServletRequestParameterException` (`400`), and `HttpRequestMethodNotSupportedException` (`405`). |
| `OptimisticLockingConcurrencyTest.java` | New Test | Spawns 2 threads with `PROPAGATION_REQUIRES_NEW` + `CountDownLatch`; asserts `successes == 1`, `conflicts == 1`, DB `version == 1`. |
| `ProjectServiceUnitTest.java` | New Test | Pure Mockito (`@ExtendWith(MockitoExtension.class)`): duplicate key, last-PM guard, archived project rejection. |
| `IssueServiceUnitTest.java` | New Test | Pure Mockito: non-member assignee, DEV assignment block, stale `version` → `ObjectOptimisticLockingFailureException`, disallowed sort field. |
| `ExceptionHandlingIntegrationTest.java` | New Test | MockMvc edge cases: malformed JSON (`400`), bad enum query param (`400`), non-numeric path ID (`400`), `PUT` → `405`. |

---

## 3. Deep Dive: Two-Thread Optimistic Locking Proof

```java
// Both threads enter REQUIRES_NEW transactions, load version = 0, and WAIT at the latch
Issue issue = issueRepository.findById(issueId).orElseThrow();
bothLoaded.countDown();
bothLoaded.await();                  // Guarantees true simultaneous race!
issue.setStatus(targetStatus);
issueRepository.saveAndFlush(issue); // UPDATE ... WHERE id=? AND version=0
```
- **Winner thread:** updates `1 row`, DB sets `version = 1` → commits cleanly.
- **Loser thread:** updates `0 rows` → Hibernate throws `ObjectOptimisticLockingFailureException` → mapped to HTTP **`409 Conflict`** in REST APIs.
- **Why both DB `@Version` AND DTO `version` matter:**
  - DB `@Version` stops *overlapping transactions* milliseconds apart.
  - Request DTO `version` (Phase 5) stops *detached HTTP reads* minutes apart!

---

## 4. Complete Backend N+1 Query Audit

| Query / Feature | Fetch Strategy | Queries Executed (20 rows) |
| :--- | :--- | :--- |
| List my projects (`ProjectMemberRepository`) | `@EntityGraph({"project", "project.owner"})` | 1 JOIN + 1 COUNT |
| List project members | `@EntityGraph("user")` | 1 JOIN |
| List/search/filter issues | `@EntityGraph({"project", "reporter", "assignee"})` | 1 JOIN + 1 COUNT |
| List issue comments | `@EntityGraph("author")` | 1 JOIN |
| Project / issue activity feed | `@EntityGraph({"actor", "issue"})` | 1 JOIN + 1 COUNT |
| Dashboard status/priority charts | JPQL `GROUP BY` constructor projections | 1 query each (≤ 5 rows!) |
| Accessible project IDs | Scalar `SELECT pm.project.id` | 1 index-only query |

---

## 5. Complete Test Suite Breakdown (**31 / 31 Passing**)

| Test Class | Category | Tests |
| :--- | :--- | :---: |
| `JwtServiceTest` | Unit (no Spring) | 3 |
| `ProjectServiceUnitTest` | Unit (Mockito) | 3 |
| `IssueServiceUnitTest` | Unit (Mockito) | 4 |
| `DevTrackRepositoryTests` | JPA Slice (`@DataJpaTest`) | 5 |
| `OptimisticLockingConcurrencyTest` | Concurrency (2 threads) | 1 |
| `HealthControllerTest` | MockMvc Integration | 2 |
| `AuthAndProfileIntegrationTest` | MockMvc Integration | 5 |
| `ProjectAndRbacIntegrationTest` | MockMvc Integration | 3 |
| `IssueIntegrationTest` | MockMvc Integration | 2 |
| `CollaborationIntegrationTest` | MockMvc Integration | 1 |
| `DashboardIntegrationTest` | MockMvc Integration | 1 |
| `ExceptionHandlingIntegrationTest` | MockMvc Integration | 1 |
| **TOTAL** | **12 test files** | **31 / 31** |

*(Follows the **Test Pyramid**: fast pure unit tests + focused `@DataJpaTest` slice tests + realistic MockMvc integration tests + real multi-thread concurrency verification!)*

---

## 6. Top 8 Phase 8 Interview Questions & Model Answers

1. **Optimistic vs Pessimistic locking — when do you pick each?**  
   Optimistic (`@Version`) scales best when conflicts are rare (issues/Jira/docs)—no DB row locks held while reading. Pessimistic (`SELECT ... FOR UPDATE`) fits high-contention financial balances/inventory where retries are unacceptable.
2. **Why still catch `DataIntegrityViolationException` when you already call `existsByEmail()`?**  
   Check-then-act race condition (TOCTOU): two concurrent signups can both see `exists == false` before either commits. The DB `UNIQUE` constraint is the ultimate source of truth.
3. **Why use `CountDownLatch` in `OptimisticLockingConcurrencyTest`?**  
   Without a barrier, Thread 1 often finishes before Thread 2 even starts, giving a false-positive test that never actually tests concurrency.
4. **Why `PROPAGATION_REQUIRES_NEW` in the concurrency test?**  
   Guarantees each thread runs inside its own isolated DB transaction with its own Hibernate persistence context (`EntityManager`).
5. **Unit tests (Mockito) vs Integration tests (`@SpringBootTest` + MockMvc)?**  
   Mockito tests isolate pure business logic and run in milliseconds. Integration tests catch wiring, SQL, filter-chain, serialization, and constraint bugs that mocks miss.
6. **Why return `405 Method Not Allowed` instead of `500` on wrong HTTP verbs?**  
   HTTP semantics: tells clients clearly they hit a valid URL with an unsupported verb (e.g., `PUT` instead of `PATCH`).
7. **How does `verify(repo, never()).save(any())` strengthen unit tests?**  
   Confirms not only that the right exception was thrown, but also that no unwanted side effect (DB write) occurred before failing.
8. **Why is `open-in-view: false` + `@EntityGraph` better than `FetchType.EAGER`?**  
   Prevents hidden N+1 queries and connection-pool exhaustion while keeping fetch plans explicit and fast per endpoint.
