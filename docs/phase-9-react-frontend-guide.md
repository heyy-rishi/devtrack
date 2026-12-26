# DevTrack — Phase 9: React Frontend (Detailed Study Guide)

> **Status:** Phase 9 Built & Verified with Vite Production Build  
> **Stack:** React 18 · Vite 6 · React Router v6 · Axios Interceptors · Modern Responsive CSS3  
> **Workspace:** `/Users/rishidangi/Documents/DevTrack 3/frontend`

---

## 1. Big Picture: All 9 Pages Built

DevTrack now has a complete, modern Linear/Jira-inspired web interface running natively on macOS (`http://localhost:5173`):

| # | Page / Route | Key Features |
| :---: | :--- | :--- |
| 1 | **Login** (`/login`) | Email/password sign-in, inline error handling, redirects to `/dashboard` |
| 2 | **Register** (`/register`) | Full name/email/password validation (min 8, max 72 for BCrypt), auto-login |
| 3 | **Dashboard** (`/dashboard`) | 6 KPI stat cards, CSS horizontal bar charts for **Status** & **Priority**, Assigned-to-Me list, Recent Activity feed |
| 4 | **Projects** (`/projects`) | Card grid with `projectKey` chips, role/status badges, Create Project form, pagination |
| 5 | **Project Details** (`/projects/:id`) | Project KPIs, Edit/Archive (PM only), Team Members invite/role/remove panel, Project Activity feed |
| 6 | **Issue Listing** (`/projects/:id/issues`) | Multi-filter (`status`, `priority`, `issueType`, `assigneeId`), keyword `search`, `sort` dropdown, pagination |
| 7 | **Issue Create / Edit** (`/issues/new`, `/issues/:iid/edit`) | Validated form, member-only assignee dropdown (PM), propagates `version` for optimistic locking |
| 8 | **Issue Details** (`/projects/:id/issues/:iid`) | Quick status/priority/assignee dropdowns (`version`-aware), Delete (PM), Comments thread (add/edit own/delete), Activity History |
| 9 | **Profile** (`/profile`) | Edit `name` & `bio`, role badge, member-since timestamp, Logout (invalidates server tokens!) |

---

## 2. How React Talks to Spring Boot (Axios + AuthContext)

### `src/api/client.js` (Axios Instance & Interceptors)
- **Base URL:** Reads `import.meta.env.VITE_API_BASE_URL` (defaults to `http://localhost:8080/api/v1`).
- **Request Interceptor:** Automatically attaches `Authorization: Bearer <token>` from `localStorage` on every API call—no repetitive header boilerplate in pages!
- **Response Interceptor:** Catches `401 Unauthorized` globally (excluding `/auth/login` and `/auth/register` so wrong-password errors render inline!), wipes the stale token, and redirects cleanly to `/login`.
- **`getErrorMessage()` Helper:** Parses DevTrack's uniform `ApiError` JSON (including `fieldErrors`!) into readable alert banners.

### `src/context/AuthContext.jsx`
- Stores `user` and `loading` state across the entire app.
- On page refresh, if a token exists in `localStorage`, calls `GET /api/v1/users/me` to restore the session before rendering protected routes.
- `logout()` calls `POST /api/v1/auth/logout` (incrementing `token_version` on MySQL!) and clears `localStorage`.

### `src/components/ProtectedRoute.jsx`
- Blocks unauthenticated access to `/dashboard`, `/projects`, `/profile`, etc., redirecting to `/login`.
- *(Important reminder: Frontend route guards & button hiding are **UX only**—our Spring Boot backend strictly enforces every permission on every request!)*

---

## 3. Running Backend + Frontend Together Locally

```bash
# Terminal 1 — Start Spring Boot Backend (port 8080)
cd "/Users/rishidangi/Documents/DevTrack 3/backend"
export JAVA_HOME=$(/usr/libexec/java_home -v 21)
export DB_PASSWORD='your_strong_password'
mvn spring-boot:run

# Terminal 2 — Start React Vite Frontend (port 5173)
cd "/Users/rishidangi/Documents/DevTrack 3/frontend"
npm install   # first time only
npm run dev
```

Open **`http://localhost:5173`** — register or log in and explore the full platform visually!

---

## 4. Top 6 Phase 9 Interview Questions & Answers

1. **Why use Axios interceptors instead of setting `Authorization` in every component?**  
   Centralizes auth token attachment and `401` expiration handling in one place (DRY, zero duplication across pages).
2. **Why skip the `401` redirect for `/auth/login` and `/auth/register`?**  
   A wrong password returns `401` too—redirecting would wipe the form instead of showing `"Invalid email or password"`.
3. **Why pass `issue.version` back on quick status/priority/assignee updates?**  
   Enables cross-request optimistic locking: if someone else modified the issue while your tab was open, the backend rejects the stale update with `409 Conflict`.
4. **Why is `localStorage` JWT storage a trade-off worth knowing?**  
   Simple and works great with `Authorization: Bearer` headers (immune to CSRF). *Trade-off:* vulnerable to XSS if an attacker injects JS; high-security production apps often prefer short-lived access tokens in memory + `HttpOnly; Secure; SameSite` refresh cookies.
5. **Why does hiding buttons by `project.myRole` NOT replace backend RBAC?**  
   Anyone can open DevTools or Postman and fire raw HTTP requests—backend checks are always the real security boundary.
6. **Why does Vite proxy / CORS work seamlessly on `localhost:5173`?**  
   In Phase 3, our Spring Boot `SecurityConfig` explicitly whitelisted `http://localhost:5173` in `CorsConfigurationSource`.
