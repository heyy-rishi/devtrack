# DevTrack — Phase 3: Authentication & Security (Complete Study Guide)

> **Status:** Phase 3 Complete & Verified (`Tests run: 15, Failures: 0, Errors: 0`)  
> **Stack:** Spring Security 6 · JJWT 0.13.0 · BCrypt · Jakarta Validation · `@RestControllerAdvice` · OpenAPI Bearer Auth  
> **Workspace:** `/Users/rishidangi/Documents/DevTrack 3`

---

## 1. Big Picture: What We Built in Phase 3

Before Phase 3, DevTrack had a database schema (`users`, `projects`, `issues`, etc.) and a health check, but **no concept of "who is calling this API?"**.

Phase 3 added **complete authentication, user profiles, and standardized error handling**:
1. **Registration (`POST /api/v1/auth/register`)** — Creates a user account, hashes the password with BCrypt, and returns a signed JWT access token.
2. **Login (`POST /api/v1/auth/login`)** — Verifies email + password against the BCrypt hash and issues a signed JWT.
3. **Protected Endpoints (`GET/PATCH /api/v1/users/me`)** — Rejects anonymous/tampered/expired tokens with clean JSON `401 Unauthorized`.
4. **Real Logout (`POST /api/v1/auth/logout`)** — Increments `users.token_version` in MySQL so previously issued JWTs stop working **immediately** (no Redis needed).
5. **Centralized Error Handling (`GlobalExceptionHandler`)** — Converts validation, auth, duplicate, optimistic-lock, and server errors into one consistent `ApiError` JSON format.
6. **Swagger UI Authorize Button (`OpenApiConfig`)** — Lets you paste a JWT right inside `/swagger-ui.html`.

---

## 2. HTTP Verbs, Swagger `Authorize`, and `curl` (How It Connects to the Website)

Think of `curl` and **Swagger UI** as **temporary control panels** for your backend until we build the React frontend in Phase 9.

- **HTTP Verbs (`GET`, `POST`, `PATCH`, `DELETE`):**
  - `GET` — Read / view data (opening Profile, viewing Projects or Issues).
  - `POST` — Create or trigger an action (Sign Up, Log In, Log Out, Create Project).
  - `PATCH` — Update part of a record (edit name/bio, change issue status).
  - `DELETE` — Remove a record (member, issue, or comment).
- **Digital Keycard Analogy:** `/auth/login` is the reception desk handing you a keycard (`accessToken`). Clicking **`Authorize`** in Swagger taps that keycard on the badge reader (**paste only the raw token—no `Bearer ` prefix!**). In React, Axios does this silently behind the scenes.
- **Live Swagger Verification:** Calling `POST /api/v1/auth/register` with an existing email returned a clean **`409 Conflict`** `ApiError` JSON response live against MySQL (`"An account with this email already exists"`).

| `curl` Flag | What It Means | Frontend Equivalent (React / Axios) |
| :--- | :--- | :--- |
| `-X POST` | Use HTTP `POST` (default is `GET`) | `axios.post(...)` |
| `-H "Content-Type: application/json"` | Tells Spring the request body is JSON | Axios sets this automatically for objects |
| `-H "Authorization: Bearer TOKEN"` | Proves identity on protected endpoints | Axios interceptor attaches stored JWT |
| `-d '{...}'` | Request body (form data as JSON) | Values from React login/signup inputs |
| `-i` | Shows HTTP status & response headers too | Browser DevTools → Network tab |
| `-s` | Silent mode (hides progress bar) | Clean output for copying the token |

### What Actually Happens Across the 4 `curl` Commands
1. **Register:** Sends name/email/password → Backend hashes password with BCrypt, saves row in `users` (`token_version = 0`, `global_role = USER`), signs a JWT containing `sub=userId` and `tv=0`, and returns `accessToken`.
2. **Get Profile (`GET /api/v1/users/me`):** Sends `Authorization: Bearer <TOKEN>` → `JwtAuthenticationFilter` verifies signature + expiry + checks `users.token_version == 0` in DB → returns `200 OK` with your profile (never `passwordHash` or `tokenVersion`).
3. **Logout (`POST /api/v1/auth/logout`):** Authenticates via `<TOKEN>` → increments `users.token_version` from `0` to `1` in MySQL → returns `204 No Content`.
4. **Retry Profile with OLD `<TOKEN>`:** Old token still says `tv=0`, while DB now says `token_version=1` → mismatch → rejected with **`401 Unauthorized`**! *(You now have genuine server-side logout!)*

---

## 3. JWT Anatomy (What's Inside `accessToken`)

A JWT is three Base64URL-encoded strings separated by dots: **`HEADER.PAYLOAD.SIGNATURE`**

```json
// Header
{ "alg": "HS256" }

// Payload (Claims) — signed, NOT encrypted! Never put passwords/secrets here!
{
  "jti": "c4f1...random-uuid...",
  "sub": "1",
  "email": "rishi@devtrack.io",
  "role": "USER",
  "tv": 0,
  "iat": 1766723000,
  "exp": 1766724800
}

// Signature
HMACSHA256(base64Url(header) + "." + base64Url(payload), JWT_SECRET)
```

### Why Each Claim Was Chosen
- **`sub` = immutable `userId` (not email):** If a user updates their email later, old tokens keep working and DB lookup is an instant primary-key read.
- **`tv` = `tokenVersion`:** Enables instant logout revocation without storing a token blacklist or running Redis.
- **`jti` = random UUID:** Gives every token a unique ID even if issued within the same second.
- **`iat` / `exp`:** Issued-at and expiration timestamps (default **30 minutes** = `1800000` ms).
- **Important security rule:** Anyone can *decode* a JWT payload! Signing only guarantees nobody *modified* it (tampering breaks the HMAC signature). Never store sensitive data like passwords inside JWT claims.

---

## 4. Every File Created / Updated in Phase 3

### Configuration
| File | Responsibility |
| :--- | :--- |
| `config/JwtProperties.java` | Strongly-typed `@ConfigurationProperties(prefix = "devtrack.jwt")` Java `record` (`secret`, `expirationMs`). |
| `config/OpenApiConfig.java` | Defines OpenAPI 3 title/version + `bearerAuth` HTTP Bearer JWT scheme for Swagger UI. |
| `config/SecurityConfig.java` | Full stateless filter chain: CORS, CSRF disabled, `STATELESS`, custom `401`/`403` JSON handlers, `permitAll()` on health/register/login/Swagger, `authenticated()` everywhere else, `JwtAuthenticationFilter` placed before `UsernamePasswordAuthenticationFilter`, `BCryptPasswordEncoder`, `AuthenticationManager`, `@EnableMethodSecurity`. |
| `application.yml` | Requires `${JWT_SECRET}` env var (no hardcoded prod secret!), sets `expiration-ms` (30 min) and `cors.allowed-origins`. |
| `application-dev.yml` / `application-test.yml` | Safe local dev / test-only Base64 256-bit+ fallback keys. |
| `.env.example` | Documents `JWT_SECRET` (with `openssl rand -base64 48`), `JWT_EXPIRATION_MS`, `CORS_ALLOWED_ORIGINS`. |

### Centralized Exception Handling (`com.devtrack.exception`)
| File | HTTP Status | Purpose |
| :--- | :--- | :--- |
| `ApiError.java` | — | Uniform error JSON (`timestamp`, `status`, `error`, `message`, `path`, optional `fieldErrors`). |
| `BadRequestException.java` | `400` | Invalid business input. |
| `UnauthorizedException.java` | `401` | Failed authentication. |
| `ForbiddenException.java` | `403` | Authenticated but lacking permission. |
| `ResourceNotFoundException.java` | `404` | Missing entity ID. |
| `DuplicateResourceException.java` | `409` | Duplicate email / project key / membership. |
| `GlobalExceptionHandler.java` | `400/401/403/404/409/500` | `@RestControllerAdvice` handling validation, malformed JSON, auth, duplicates, `ObjectOptimisticLockingFailureException` (`409`), and safe `500` fallback (logs stack trace server-side, hides internals from client). |

### Security Layer (`com.devtrack.security`)
| File | Responsibility |
| :--- | :--- |
| `UserPrincipal.java` | Implements Spring's `UserDetails`; stores `id`, `name`, `email`, `passwordHash`, `globalRole` (mapped to `ROLE_USER` / `ROLE_ADMIN`), `active`, `tokenVersion`. |
| `CustomUserDetailsService.java` | Loads accounts from MySQL via `UserRepository.findByEmailIgnoreCase`. Replaces Spring Security's generated-password in-memory user! |
| `JwtService.java` | Decodes Base64 secret into `SecretKey`, generates signed JWTs, parses/verifies signature & expiry, extracts `userId` and `tokenVersion`. |
| `JwtAuthenticationFilter.java` | `OncePerRequestFilter` that extracts `Authorization: Bearer ...`, validates token, loads user, verifies `active` and `tokenVersion`, and populates `SecurityContextHolder`. |
| `RestAuthenticationEntryPoint.java` | Writes JSON `ApiError` (`401 Unauthorized`) for filter-level auth failures. |
| `RestAccessDeniedHandler.java` | Writes JSON `ApiError` (`403 Forbidden`) for filter-level authorization failures. |

**Critical Architecture Insight:** Why do we have **both** `GlobalExceptionHandler` *and* `RestAuthenticationEntryPoint` / `RestAccessDeniedHandler`?  
Because Servlet filters (like `JwtAuthenticationFilter` and `AuthorizationFilter`) execute **before** `DispatcherServlet`. Exceptions thrown there never reach `@RestControllerAdvice`. Registering custom filter handlers guarantees every error in the entire API—filter or controller—returns the exact same `ApiError` JSON shape!

### DTOs, Mapper, Services & Controllers
| File | Key Details |
| :--- | :--- |
| `RegisterRequest.java` | `@NotBlank`, `@Email`, `@Size(min=2, max=100)` name, `@Size(min=8, max=72)` password (**max 72 because BCrypt silently truncates bytes past 72!**). |
| `LoginRequest.java` | `@NotBlank @Email`, `@NotBlank` password. |
| `UpdateProfileRequest.java` | `@NotBlank @Size(min=2, max=100)` name, `@Size(max=500)` bio. |
| `UserResponse.java` / `UserMapper.java` | Exposes safe profile fields only — never leaks `passwordHash` or `tokenVersion`. |
| `AuthResponse.java` | Returns `accessToken`, `tokenType: "Bearer"`, `expiresInSeconds`, `user`. |
| `AuthService.java` | Normalizes email (`trim().toLowerCase(ROOT)`), checks duplicates, hashes password with BCrypt, **always assigns `GlobalRole.USER`** on self-registration (prevents privilege escalation!), delegates login to `AuthenticationManager`, increments `tokenVersion` on logout. |
| `UserService.java` | `getProfile(userId)` (`readOnly = true`) and `updateProfile(userId, request)`. |
| `AuthController.java` | `POST /api/v1/auth/register` (`201`), `POST /api/v1/auth/login` (`200`), `POST /api/v1/auth/logout` (`204`). |
| `UserController.java` | `GET /api/v1/users/me` (`200`), `PATCH /api/v1/users/me` (`200`). |

---

## 5. End-to-End Request Flows

### Registration Flow (`POST /api/v1/auth/register`)
```text
1. Client sends JSON { name, email, password }
2. SecurityConfig matches permitAll() -> bypasses auth requirement
3. DispatcherServlet routes to AuthController#register(@Valid RegisterRequest)
4. If validation fails -> MethodArgumentNotValidException -> GlobalExceptionHandler (400 + fieldErrors)
5. AuthService normalizes email, checks existsByEmailIgnoreCase -> if taken, 409 Conflict
6. passwordEncoder.encode(password) generates salted BCrypt hash ($2a$10$...)
7. Creates User with GlobalRole.USER (never trusts client input!) -> saves to MySQL
8. JwtService signs HS256 JWT (sub=userId, tv=0, exp=now+30m)
9. Returns HTTP 201 Created + AuthResponse JSON (no passwordHash!)
```

### Protected Request Flow (`GET /api/v1/users/me`)
```text
1. Client sends Authorization: Bearer <JWT>
2. JwtAuthenticationFilter runs (OncePerRequestFilter):
   - Missing header? -> anonymous -> AuthorizationFilter -> RestAuthenticationEntryPoint (401 JSON)
   - Invalid signature / expired? -> clearContext + auth error msg -> 401 JSON
   - Valid JWT -> loads User by id -> checks user.isActive() & user.tokenVersion == claim.tv
   - Match -> stores UsernamePasswordAuthenticationToken(principal) in SecurityContextHolder
3. DispatcherServlet routes to UserController#getMyProfile(@AuthenticationPrincipal UserPrincipal)
4. UserService#getProfile(principal.getId()) loads profile inside readOnly transaction
5. UserMapper converts User -> UserResponse -> HTTP 200 OK JSON
```

---

## 6. Automated Tests Added (`15 / 15` Passing)

| Test Class | Tests | What They Verify |
| :--- | :--- | :--- |
| `JwtServiceTest` *(unit)* | 3 | Generates & parses valid claims; rejects tampered signature (`SignatureException`); rejects expired token (`ExpiredJwtException`). |
| `AuthAndProfileIntegrationTest` *(MockMvc)* | 5 | Register hashes password with BCrypt & hides sensitive fields; duplicate email returns `409`; invalid payload returns `400` + `fieldErrors`; wrong password returns `401`; full flow: unauthenticated `401` → invalid token `401` → valid token `200` → `PATCH` profile → logout `204` → old token rejected `401` → re-login works! |
| `HealthControllerTest` *(updated)* | 2 | Health check `200 UP`; unauthenticated `/api/v1/projects` now returns `401 Unauthorized` JSON `ApiError`. |
| `DevTrackRepositoryTests` *(Phase 2)* | 5 | Entities, auditing, constraints, indexes, `@Version`. |

---

## 7. Security Best Practices & Trade-Offs

- **BCrypt Strength (`10` default):** Slow, salted adaptive hash designed to resist brute-force/rainbow-table attacks. Increasing to `12` improves security margin but quadruples CPU time per login (~250–400 ms). `10` is standard and responsive.
- **DB lookup in `JwtAuthenticationFilter`:** Checking `token_version` and `active` queries `users` by primary key (~0.2 ms in MySQL) on every authenticated request. *Trade-off:* slightly less "100% stateless" than skipping DB, **but** gives immediate logout, instant account disable, and zero Redis dependency. Ideal for a modular monolith!
- **CORS (`allowCredentials(false)`):** Safe with `Authorization: Bearer` headers and explicitly restricts origins to `http://localhost:5173,http://localhost:3000` (never wildcard `*` in production).
- **Production secret enforcement:** `application.yml` uses `${JWT_SECRET}` with **no fallback**, guaranteeing the app fails fast at startup if someone forgets to inject a real secret in production.
- **Never expose internal errors:** `GlobalExceptionHandler` logs the real stack trace via SLF4J and returns `"An unexpected error occurred"` to clients.

---

## 8. Top 10 Phase 3 Interview Questions & Strong Answers

1. **Authentication vs Authorization?**  
   Authentication proves *who* you are (login / JWT verification → `401 Unauthorized`). Authorization determines *what* you are allowed to do (`PROJECT_MANAGER` vs `VIEWER` → `403 Forbidden`).

2. **Why is BCrypt preferred over SHA-256 for passwords?**  
   SHA-256 is designed to be ultra-fast (attackers try billions of guesses/sec on GPUs) and unsalted. BCrypt embeds a unique random salt per password and uses an intentionally slow, configurable work factor (`2^cost`).

3. **Why cap registration password length at 72 characters?**  
   BCrypt only hashes the first 72 bytes of input and silently ignores anything beyond byte 72. Capping at 72 prevents surprising truncation bugs.

4. **Is a JWT encrypted? Can I store secrets in it?**  
   No! Standard JWS tokens are **signed**, only Base64URL-encoded—anyone can read the payload. Signing detects tampering, not eavesdropping. Never store passwords or secrets in claims.

5. **How do you implement immediate logout with stateless JWTs?**  
   Three common approaches: (1) short TTL + refresh tokens in DB, (2) Redis revoked-`jti` blacklist, or (3) `token_version` counter on `users` (what DevTrack uses—instant invalidation with zero extra infra!).

6. **Why put `userId` instead of `email` in the JWT `sub` claim?**  
   `userId` is immutable and an instant primary-key lookup. Email can change, which would break active tokens or leak PII into logs.

7. **Why didn't `@RestControllerAdvice` catch invalid JWT errors?**  
   Servlet filters run *before* `DispatcherServlet`. Exceptions inside `JwtAuthenticationFilter` / `AuthorizationFilter` must be handled by `AuthenticationEntryPoint` (`401`) and `AccessDeniedHandler` (`403`).

8. **What prevents a user from registering themselves as `ADMIN`?**  
   `RegisterRequest` has no `role` field, and `AuthService.register()` explicitly hardcodes `GlobalRole.USER` (preventing mass-assignment privilege escalation).

9. **Why extend `OncePerRequestFilter` instead of plain `Filter`?**  
   Servlet containers can dispatch a single HTTP request internally more than once (e.g., forwards/async dispatches). `OncePerRequestFilter` guarantees JWT validation runs exactly once per request.

10. **Why is `AuthenticationManager.authenticate(...)` better than manually checking `passwordEncoder.matches`?**  
    It delegates through Spring Security's `DaoAuthenticationProvider`, which automatically checks account flags (`isEnabled()` / `isAccountNonLocked()`), throws standard exceptions (`BadCredentialsException`, `DisabledException`), and keeps auth behavior consistent if you later plug in LDAP/OAuth/SSO.
