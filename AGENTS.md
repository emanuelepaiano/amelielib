# AGENTS — Operational manual for development agents

> **Entry file for every session.** Before writing code: read this file, then `MILESTONES.md` (what to do), then `PROGRESS.md` (where we are). At the end of the session, update `PROGRESS.md`.
> The standard prompt to paste when opening a session is in `PROMPT.md`.

## 1. Context

**Amelielib** is a Spring Boot REST API that manages a library: books, members, and loans. Current status: **🟢 API + Frontend v2.1.0 (tag `v2.1.0` on `develop`), v2.0 and v2.1 phases COMPLETED** (M0–M5 closed in S3–S11 with tag `v1.0.0`; Frontend phase FE1–FE5 completed in S13–S17; v1.1 phase: **FE6** column sorting, **FE7** copies per book, **FE8** book language, **FE9** login and **FE10** IT/EN i18n closed in S19–S23; v2.0 phase "Amelielib": **AM1** rename closed in S26, **AM2** roles/authorization closed in S27–S29, **AM3** multi-DB closed in S30–S31, **AM4** settings panel closed in S32–S34 (TAM4.1 role guard, TAM4.2 Users tab, TAM4.3 Database/Advanced tab + advanced endpoint, TAM4.4 Profile page, TAM4.5 i18n/types/tests), **AV1** user avatar closed in S37, **LE1** loan extension closed in S39, **AM5** backup export/import closed in S43 (E2E H2→SQLite migration verified, release `v2.0.0`); v2.1 phase planned in S42 — **AM6** book description + genre filter closed (S44), **AM7** locations closed (S45), **AM8** location notification closed (S46), **AM9** dashboard shortcuts closed (S47), **AM10** CSV export/import closed (S50), **AM11** DB reset closed (S55–S56), **AM12** CSV delimiter closed (S53) — **v2.1 phase COMPLETED, release `v2.1.0` (S57) + **FE11** i18n 8 languages closed (S59, branch `features/implementazione_fe11`) + **FE12** i18n 10 languages closed (S60, branch `features/implementazione_fe12`) + **AM13** app identity (configurable name/slogan/logo) closed (S61, branch `features/implementazione_am13`), **AM14** app identity in login closed (S62, branch `features/implementazione_am14`), **UX1** UX optimizations (Advanced tab + Exit item in sidebar) closed (S63, branch `features/implementazione_ux1`), **UX1b** user menu in topbar (mobile logout) closed (S64, branch `features/implementazione_ux1b`), **UX2** login (language selector, no default hint, author signature — removed from the login screen in S68/UX2c) + Help item (documentation) + embedded Swagger browser in Advanced closed (S65, branch `features/implementazione_ux2`), **UX3** Loans: member/book info popup closed (S67, branch `features/implementazione_ux3`), **S69 (UX2d)**: removed the text "API v1.0.0 · springdoc" from the bottom of the sidebar, and the Swagger button in Advanced opens `/swagger-ui.html` in a new tab instead of the inline iframe**; v2.2 phase "Agent-ready" planned in S71 — **AG1** MCP server core closed (S72–S73, merged into `develop` in S74), **AG2** agent toggle in Settings → Advanced (priority env > file > property, decided in S74), **AG3** in-app AI chat assistant (OpenAI-compatible provider, local or cloud), **AG4** CLI (optional) — in corso): API compilable, tested and deployed in Docker; React SPA in `frontend/` served from the same jar in production (same origin, zero CORS).

## 2. Stack

| Component | Version | Notes |
|---|---|---|
| Java | 17 | target and runtime |
| Spring Boot | 3.2.5 | web + data-jpa + validation + actuator |
| Database | H2 (default), SQLite, PostgreSQL, MySQL | AM3: engine from `data/amelilib-settings.json` (written via `PUT /api/admin/settings`, read at startup), Spring profile (`h2`/`sqlite`/`postgres`/`mysql`) or env; priority env > file > profile. File-based H2 `jdbc:h2:file:./data/librarydb` (Docker volume `library-data`); in-memory in tests. Hibernate dialect auto-detected, except SQLite (`hibernate-community-dialects`) |
| API documentation | springdoc-openapi 2.5.0 | Swagger UI at `/swagger-ui.html`, spec at `/v3/api-docs` (single source of truth) |
| Test | spring-boot-starter-test + JaCoCo | 325 backend tests (161 frontend); gate ≥ 80% line coverage on services |
| Build/Deploy | Maven, Docker | jar via spring-boot-maven-plugin; `Dockerfile` multi-stage + `docker-compose.yml` (single service, healthcheck) |
| Frontend | Vite 6 + React 18 + TS | SPA in `frontend/`; Tailwind CSS + shadcn/ui; TanStack Query; typed client from `/v3/api-docs`; in-house 10-language i18n IT/EN/FR/ES/DE/ZH/JA/AR/RU/FA (`src/i18n/`, no additional dependency, FE10/FE11/FE12); Vitest + Testing Library; in production packaged in the jar (`classpath:/static`) |

Known absences (future options, non-blocking): CI (T5.5), PostgreSQL/Flyway, tests in Docker.

## 3. Architecture

```
src/main/java/com/emanuelepaiano/amelilib/
├── LibraryApplication.java       # entry point
├── model/                        # Book, Member, Loan, User (FE9, active field AM2), Location (AM7) + enums BookStatus/LoanStatus/Role (AM2)
├── repository/                  # 5 JpaRepository interfaces (+ JpaSpecificationExecutor for filters)
├── service/                    # Book/Member/Loan/User (AM2), Location (AM7) + AuthService (FE9), PasswordHasher, SortSpec, DbSettingsService (AM3), AdvancedSettingsService + LoanPeriodProvider/CsvConfigProvider/AgentEnabledProvider (AM4/AG2), BackupService (AM5: atomic export/import), CsvService (AM10: atomic CSV export/import) (@Transactional on writers)
├── config/                     # DataSeeder (admin seed, FE9), AuthFilter (protects /api/**, FE9; guards /api/admin/** + user in request, AM2), DbSettingsEnvironmentPostProcessor (AM3: reads data/amelilib-settings.json at startup, registered in META-INF/spring.factories), McpAccessFilter + McpServerConfig (AG1: MCP server on POST /mcp, 404 when disabled / 401 without token; AG2: enablement state from AdvancedSettingsService — priority env AMELIB_AGENT_ENABLED > file > property)
├── mcp/                        # AG1: McpToolSupport (DTO → CallToolResult, error mapping) + LibraryMcpTools (20 business tools: books/members/loans/locations)
├── dto/                        # request/response records (controllers do not expose JPA entities)
├── exception/                  # ResourceNotFoundException, BusinessException, UnauthorizedException (FE9), ForbiddenException (AM2), GlobalExceptionHandler
└── controller/                 # 11 @RestController classes (@Operation/@Tag annotations for springdoc; + BrandController AM13)
frontend/                      # SPA (Vite + React + TS, Tailwind, TanStack Query) — FE1–FE12 + AV1/LE1/AM4 (login, route guards, 10-language i18n: `src/i18n/` + selector in topbar; Backup tab AM5 in Settings)
src/main/resources/
└── application.properties
src/test/java/com/emanuelepaiano/amelilib/   # service unit tests, repository slices, API integration (284 tests)
Dockerfile, docker-compose.yml       # deploy single container (healthcheck + volume)
```

Flow: Controller → Service → Repository → H2. Entities: `Book`, `Member`, `Loan`; loans reference `bookId`/`memberId` (S8) and `LoanResponse` is enriched with title/name + `overdue` field. The OpenAPI spec is generated by springdoc; `swagger.yaml` and `docs.html` were removed in S11.

## 4. Complete API map (v2.1.0)

| Method | Endpoint | Notes |
|---|---|---|
| GET | `/api/books?title=&language=&genre=&status=&locationId=&page=&size=` | paginated list with filters (title/language/genre: case-insensitive substring, AM6 — `title` also searches the book's `description`; locationId: exact location ID, AM7); enriched with `locationId`/`locationName` (AM7) |
| GET | `/api/books/{id}` | |
| POST | `/api/books` | Bean validation; `description` optional (AM6); `locationId` optional, **400** if the location does not exist (AM7) |
| PUT | `/api/books/{id}` | |
| DELETE | `/api/books/{id}` | 400 if it has associated loans (including returned ones, fix S58) |
| GET | `/api/members?firstName=&lastName=&active=&page=&size=` | paginated list with filters |
| GET | `/api/members/{id}` | |
| POST | `/api/members` | default: `active=true`, `registrationDate=today`; `street`/`zipCode`/`city`/`province` optional (domicile address) |
| PUT | `/api/members/{id}` | updates first/last name/email/phone + address (optional, absent → cleared); `active` optional to activate/deactivate (absent → unchanged) |
| DELETE | `/api/members/{id}` | 400 if it has associated loans (including returned ones, fix S58) |
| GET | `/api/members/{id}/loans` | added in S8 (replaces the by-name alias, removed in S11) |
| GET | `/api/loans?status=&overdue=&q=&page=&size=` | status/overdue filters + `q` search (book/member) |
| GET | `/api/loans/{id}` | |
| POST | `/api/loans` | atomic check-out (book → CHECKED_OUT); dates optional, dueDate default = checkout + default duration (configurable via `/api/admin/advanced`, default 14 days) |
| POST | `/api/loans/{id}/return` | atomic return (book → AVAILABLE) |
| POST | `/api/loans/{id}/extend` | LE1: extends an active loan to a new due date — body `dueDate` (required); only `PENDING` loans that are not overdue, new date later than the current one → **400** otherwise; 404 if absent |
| GET | `/api/locations?q=&page=&size=` | AM7 (both roles): paginated list, `q` filter (case-insensitive substring on name/corridor); `display` = "Corridoio A · Scaffale 3" |
| GET | `/api/locations/{id}` | AM7: 404 if absent |
| POST | `/api/locations` | AM7: 201; `name` required, `corridor` optional |
| PUT | `/api/locations/{id}` | AM7: 404 if absent; `corridor: null` removes the corridor |
| DELETE | `/api/locations/{id}` | AM7: 204; **400** if there are books placed there; 404 if absent |
| POST | `/api/auth/login` | FE9: `username`/`password` → 200 with token (TTL 12h); **401** wrong credentials or deactivated user; 400 invalid body |
| POST | `/api/auth/logout` | FE9: invalidates the token in the `Authorization` header → 204 |
| POST | `/api/auth/password` | AM2: caller's password change (`oldPassword`/`newPassword`); **401** wrong old password; invalidates the user's other tokens (the current one stays valid) |
| GET | `/api/auth/me` | AV1: authenticated user's data — `username`/`role`/`avatar` (data URL or null) |
| PUT | `/api/auth/avatar` | AV1: sets the avatar — body `avatar` (PNG/JPEG/WebP/GIF data URL, max 256 KB); **400** invalid format or oversize; 204 |
| DELETE | `/api/auth/avatar` | AV1: removes the avatar → 204 (even if already absent) |
| GET | `/api/admin/users?q=&page=&size=` | AM2 (ADMIN only): paginated list, `q` filter on username |
| POST | `/api/admin/users` | AM2 (ADMIN only): 201; `username`/`password`/`role`; **400** username already in use |
| PUT | `/api/admin/users/{id}` | AM2 (ADMIN only): `role`/`password` (reset)/`active`; **400** no field / self-demotion / demoting the last ADMIN, 404 if absent |
| DELETE | `/api/admin/users/{id}` | AM2 (ADMIN only): 204; **400** last ADMIN, 404 if absent |
| GET | `/api/admin/settings` | AM3 (ADMIN only): current DB configuration (file `data/amelilib-settings.json` or profile/env); password masked |
| PUT | `/api/admin/settings` | AM3 (ADMIN only): `dbType` (`h2`/`sqlite`/`postgres`/`mysql`) + `host`/`port`/`name`/`username`/`password` or `jdbcUrl`; **400** invalid dbType / missing required fields; for postgres/mysql, absent password → keeps the one already saved (the GET returns it only masked); engine active after restart |
| GET | `/api/admin/advanced` | AM4 (ADMIN only): advanced settings — `loanDays` (default loan duration in days, default 14), `csvDelimiter` (CSV column delimiter, default `,`) (AM12), `appName` (default `Amelielib`), `appTagline` (default `la libreria di amelie`), `logo` (PNG data URL or `null`) (AM13), `agentEnabled` (AG2: **effective** enablement of the agent/MCP module — priority env `AMELIB_AGENT_ENABLED` > file > property `amelilib.agent.enabled`, default `false`) |
| PUT | `/api/admin/advanced` | AM4 (ADMIN only): body `loanDays` (≥ 1, **400** < 1/absent) + optional `csvDelimiter` (single character ≠ `"`/whitespace, **400** if invalid, absent → unchanged, AM12) + optional `appName`/`appTagline` (non-empty, max 100/200 characters, absent → unchanged, AM13) + optional `logo` (PNG data URL, max 256 KB, **400** if invalid, absent → unchanged, AM13) + optional `agentEnabled` (AG2: enables/disables the agent/MCP module at runtime, **no restart**, absent → unchanged; env `AMELIB_AGENT_ENABLED` takes priority); active for check-outs without an explicit `dueDate`, for CSV export/import, for the sidebar (AM13) and for the MCP endpoint `POST /mcp` (AG2); saved in `data/amelilib-advanced.json` |
| DELETE | `/api/admin/advanced/logo` | AM13 (ADMIN only): removes the custom logo (reverts to the default logo); 204 even if already absent; the other fields remain unchanged |
| GET | `/api/brand` | AM13/AM14 (public, no token): app identity — shown in the sidebar after login and on the login screen before authentication — `name` (default `Amelielib`), `tagline` (default `la libreria di amelie`), `logo` (PNG data URL or `null`) |
| GET | `/api/admin/backup/export` | AM5 (ADMIN only): full JSON backup — books/members/loans/users with stable IDs (users with salt/hash + avatar) |
| POST | `/api/admin/backup/import` | AM5 (ADMIN only): imports a JSON backup — atomic (one invalid row → **400** with per-row detail, no data imported); IDs reassigned by the DB, loan references remapped |
| POST | `/api/admin/reset` | AM11 (ADMIN only): wipes all business data — deletes in order loans → books → members → users — and recreates `admin`/`admin` (immediately loggable); all session tokens invalidated; configuration files unchanged; 200 with the counts `{loans, books, members, users}` of deleted records |
| GET | `/api/export/books` | AM10 (all authenticated roles): CSV export of all books — `text/csv` UTF-8 **with BOM**, all rows, attachment `books-<date>.csv`; columns `title, author, isbn, publishedDate, genre, language, copies, status, description, location` (composite display) |
| GET | `/api/export/members` | AM10 (all roles): CSV export of all members — columns `firstName, lastName, email, active, registrationDate` |
| GET | `/api/export/loans` | AM10 (all roles): CSV export of all loans (export only) — columns `bookId, memberId, checkoutDate, dueDate, returnDate, status` |
| POST | `/api/import/books` | AM10 (all roles): multipart CSV import (`file`) — **atomic**: one invalid row → **400** "Riga N: motivo" (row N: reason) (max 10 errors) and no data imported; `title`/`author` required; dates ISO-8601; `copies` ≥ 1; `status` case-insensitive (empty → AVAILABLE); `description` max 4000; `location` = exact display of an existing location (row in error if absent); extra columns (e.g. `id`) ignored |
| POST | `/api/import/members` | AM10 (all roles): multipart CSV import — atomic; `firstName`/`lastName`/`email` required (email validated); `active` true/false case-insensitive (empty → true); `registrationDate` ISO-8601 (empty → today); extra columns ignored |

**FE9**: all `/api/**` except `POST /api/auth/login` and `GET /api/brand` (AM14: app identity also shown in login) require the `Authorization: Bearer <token>` header → standard 401 JSON if absent/invalid. Default user: `admin`/`admin` (seeded at first startup; password hash SHA-256 + salt, table `app_user`).
**AM2**: the `/api/admin/**` endpoints require the `ADMIN` role → standard 403 JSON for the other roles. The `User` entity has the `active` field (deactivated users can no longer authenticate); role change, password reset, deactivation and deletion invalidate the user's in-memory tokens. **Last-Administrator guard**: demoting/deleting the only ADMIN and self-demotion → 400 (the app must always have at least one ADMIN).

**Rule**: every endpoint change must be reflected in `README.md` and in the `@Operation`/`@Tag` annotations (springdoc, `/v3/api-docs` — single source of truth) in the same session.

## 5. Development commands

```bash
mvn spring-boot:run        # local startup, http://localhost:8080
mvn test                   # 325 tests; `mvn verify` adds the JaCoCo gate (≥ 80% on services)
mvn -DskipTests package    # runnable jar target/amelilib-2.1.0.jar
docker compose up --build  # full API in a container, health at /actuator/health
```

## 6. Code status — critical note

Status **🟢 API + Frontend v2.1.0 (tag `v2.1.0` on `develop`), v2.0 and v2.1 phases COMPLETED — AM1 rename closed (S26), AM2 closed (S27–S29), AM3 closed (S30–S31), AM4 closed (S32–S34: TAM4.1 role guard + TAM4.2 Users tab + TAM4.3 Database/Advanced tab and endpoint `/api/admin/advanced` + TAM4.4 Profile page + TAM4.5 i18n/types/tests), AV1 avatar closed (S37: `User.avatar`, `GET /api/auth/me`, `PUT/DELETE /api/auth/avatar`, Profile + sidebar footer), LE1 loan extension closed (S39: `POST /api/loans/{id}/extend` + Extend dialog in Loans), **AM5 backup closed (S43: TAM5.1 atomic export/import + TAM5.2 Backup tab in Settings, TAM5.3 E2E H2→SQLite migration verified, TAM5.4 release `v2.0.0`)**; **v2.1 phase COMPLETED, release `v2.1.0` (S57: pom `2.1.0`, Dockerfile/compose aligned, tag on `develop`) — AM6 closed (S44: `Book.description` + `genre` filter)**, **AM7 closed (S45: `Location` entity, nullable `Book.locationId`, CRUD `/api/locations` with delete guard, Locations page + column/combobox in Books)**, **AM8 closed (S46: `LoanResponse.locationName` + Locate button with popover in Loans)**, **AM9 closed (S47: clickable dashboard cards/panels → `status`/`overdue` filters via URL search params in `BooksPage`/`LoansPage`)**, extra fix S47 (rows-per-page selector 5/10/25/50 in the tables, shared and persisted in `localStorage`), **fix S48** (members' domicile address `street`/`zipCode`/`city`/`province` optional + `active` flag modifiable via `PUT /api/members/{id}`; book title search also searches the `description`), **AM10 closed (S50: UTF-8 CSV export with BOM `GET /api/export/books|members|loans` + atomic CSV import `POST /api/import/books|members`, all authenticated roles; `CsvToolbar` in Books/Members/Loans)**, **AM11 closed (S55–S56: `POST /api/admin/reset` ADMIN only — wipes business data, recreates `admin`/`admin`, invalidates all tokens; risk zone in Settings → Database with double confirmation)**, **AM12 closed (S53: `csvDelimiter` field in the advanced settings, new `CsvConfigProvider` interface, `CsvService` writer+parser parameterized on the delimiter, select in the Advanced tab)**, **FE11 closed (S59: 6 new i18n dictionaries `fr/es/de/zh/ja/ar` — 391 keys each, `Lang`/`LANGS`/`getStoredLang` at 8 languages, locale-aware `fmtDate` for all languages, no API change)**, **FE12 closed (S60: 2 new i18n dictionaries `ru/fa` — 391 keys each, `Lang`/`LANGS`/`getStoredLang` at 10 languages, locale-aware `fmtDate`: `ru-RU` → dd.mm.yyyy, `fa-IR` with Gregorian calendar and Latin numerals → yyyy/mm/dd, no API change)**, **AM13 closed (S61: app identity — `appName`/`appTagline`/`logo` in `GET/PUT /api/admin/advanced` (defaults `Amelielib`/`la libreria di amelie`, PNG data URL logo max 256 KB), `DELETE /api/admin/advanced/logo`, `GET /api/brand` for all authenticated roles; sidebar shows dynamic logo/name/slogan after login, Advanced tab with name/slogan fields + PNG logo upload/removal, i18n 10 languages, `name` in `frontend/package.json` → `amelilib-frontend`), **AM14 closed (S62: public `GET /api/brand` (no token) + custom logo and app name visible on the login screen)**, **UX1 closed (S63: frontend-only UX optimizations — Advanced form in 2 container sections (Loans and CSV; App identity) with the single Save button at the bottom, Exit as a menu item with a log-out icon under Settings in the sidebar, +2 i18n keys × 10 languages → 400 keys/dictionary, no API change)**, **UX1b closed (S64: mobile logout — user menu from the avatar in the topbar (visible only under the expanded sidebar) with Profile, Settings (ADMIN only) and Exit; `popover.tsx` + `direction` prop up/down; no new i18n key, no API change)**, **UX2 closed (S65: frontend-only — login without the default-credentials hint + language selector and author signature (Emanuele Paiano) on the screen (**S66**: signature = name only, link to <https://emanuelepaiano.com> — **S68 (UX2c)**: author name/signature removed from the login screen); **Help** item in the topbar user menu and in the sidebar user area (next to Profile/Settings) → page `#/guida` with the project documentation in an iframe (`frontend/public/docs`, served from `/docs/index.html`, packaged in the jar/Docker image); Advanced tab with **API Documentation** section and integrated Swagger UI browser (iframe `/swagger-ui.html`, Vite proxy in dev); +5 i18n keys × 10 languages → 405 keys/dictionary (removed `login.defaultHint`), no API change), **UX3 closed (S67: Loans — click on the member's name → popup with contact details + domicile address, click on the book title → popup with the book's information; new `memberId` field in `LoanResponse` (backward-compatible), `useBookDetail`/`useMemberDetail` hooks (lazy fetch), +7 i18n keys × 10 languages → 412 keys/dictionary, +3 frontend tests)**, **AG1 TAG1.1 closed (S72: MCP server core — `io.modelcontextprotocol.sdk:mcp` 2.2.0 + `jackson-annotations` 2.22, `AgentEnabledProvider`/`AgentEnabledPropertyProvider` (`amelilib.agent.enabled` default off), `McpAccessFilter` (404 disabilitato / 401 senza token), `McpServerConfig` (Streamable HTTP servlet su `POST /mcp`), `McpToolSupport` + `LibraryMcpTools` — 15 tool libri/iscritti/prestiti, test `McpApiIntegrationTest` + `McpDisabledApiIntegrationTest`), AG1 TAG1.2 closed (S73: 5 tool posizioni `list/get/create/update/delete_location`, server info da impostazioni brand (AM13) + versione `amelilib.version`, MCP resource `openapi://amelilib/v3/api-docs` con la spec OpenAPI 3.1 generata da springdoc (stesso contenuto di `GET /v3/api-docs`, via `OpenApiSpecProvider`), ciclo completo checkout→return via tool, API REST v1.0.0 invariata)**: backend **325 tests** green (`mvn verify`, JaCoCo gate OK — service 94.5%; the suite uses `app.auth.enabled=false` in the test config, the FE9/AM2/AM3/AM4/AV1/AM5/AM10/AM11/AM12/AM13/AM14/AG1 tests enable the filter explicitly), frontend **161 tests** green (Vitest + Testing Library), `tsc && vite build` build green; `docker compose up --build` working with health `UP`, SPA served from the same jar on `:8080` (same origin, zero CORS) and persistence in the `library-data` volume (engine from `data/amelilib-settings.json`). Multi-DB verified E2E on H2/SQLite/PostgreSQL/MySQL (S31). Historical defects B-1…B-30 (all resolved) in `PROGRESS.md` §2. v2.2 phase "Agent-ready" planned in S71 — **AG1 closed (S72–S73)**, AG2 agent toggle, AG3 in-app chat assistant, AG4 CLI optional — in corso.

## 7. Conventions for developers

- **Dependency injection**: constructor injection, never `@Autowired` on fields.
- **States**: use enums (`BookStatus`, `LoanStatus`), never magic strings.
- **DTOs**: JPA entities do not leave the controllers; use request/response records in `dto/`.
- **Errors**: a single `@RestControllerAdvice`; domain exceptions `ResourceNotFoundException` (404) and `BusinessException` (400); JSON body `{timestamp, status, error, message}`.
- **Transactions**: `@Transactional` on service methods that write.
- **Validation**: `spring-boot-starter-validation` + annotations on the DTOs.
- **Language**: identifiers and code in English; comments, README and docs in English.
- **Frontend** *(from FE1 on)*: code only in `frontend/` (never mixed with the backend); **user-facing strings never hardcoded: always from the `frontend/src/i18n/` dictionaries (it/en/fr/es/de/zh/ja/ar/ru/fa, FE10/FE11/FE12)** via `useI18n()`; API types generated from `/v3/api-docs` (no hand-maintained types); the SPA does not introduce changes to API v1.0.0 (extended in FE5/FE7/FE8/FE9 for optional fields/endpoints, springdoc spec updated).
- **Unitary commits**: one task = one verifiable unit of work; never mix milestones.
- **Branch flow per milestone**: every milestone is developed on a dedicated branch `features/implementazione_mX` (e.g. `features/implementazione_m2`; for the frontend `features/implementazione_feX`) branched off `develop`; all commits of the milestone stay on that branch. At the end of the milestone, only if the build is green and the acceptance criteria pass, merge into `develop` and delete the branch. `develop` must always remain in a compilable state.

## 8. Golden rules

- **Never** remove or rename an endpoint without updating `README.md` and the OpenAPI annotations (springdoc) in the same session.
- **Always** verify that `mvn -DskipTests package` passes at the end of a backend task (for frontend tasks: `npm test` + green build).
- **The OpenAPI spec is the one generated by springdoc** (`/v3/api-docs`): `swagger.yaml` and `docs.html` were removed in S11 and must not be reintroduced.
- **PostgreSQL/Flyway**: still a future option, to be introduced only with an explicit documented decision (in M4, H2 file persistence was chosen).
- **One milestone = one branch**: never work directly on `develop`; the merge happens only on a verified milestone (see §7 "Branch flow per milestone").
- Update `PROGRESS.md` (sessions + task status) **before ending the session**.
