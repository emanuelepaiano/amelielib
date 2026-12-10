# MILESTONES — Refactor and deployment roadmap

> Roadmap for taking the project from **not compilable** to a **tested, Docker-deployable** API, in 6 milestones of increasing dependency. Each task lists the defects from `PROGRESS.md` that it resolves. A milestone is considered closed only if all acceptance criteria pass.

```
M0 baseline ──► M1 refactor ──► M2 domain ──► M3 tests ──► M4 docker ──► M5 release
(compiles and   (clean          (business      (verified   (container   (docs and
 starts up)     structure)      rules)         coverage)   deploy)     delivery)

Frontend phase (proposed in S12, to be validated):
FE1 scaffold+Books ──► FE2 Members/Loans/Dashboard ──► FE3 tests+Docker+docs

v1.1 phase (planned in S18):
FE6 sorting ──► FE7 copies ──► FE8 language ──► FE9 login ──► FE10 i18n ──► tag v1.1.0

v2.0 phase (planned in S25):
AM1 rename ──► AM2 roles/authz ──► AM3 multi-DB ──► AM4 settings UI ──► AM5 backup+release v2.0.0

v2.1 phase (planned in S42):
AM6 description+genre ──► AM7 locations ──► AM8 location notification ──► AM9 dashboard ──► AM10 CSV ──► AM11 reset ──► AM12 CSV delimiter

v2.2 phase "Agent-ready" (planned in S71):
AG1 MCP server ──► AG2 agent toggle ──► AG3 chat assistant ──► AG4 CLI (optional)

v2.3 phase "Notifications & Streaming" (planned in S82):
NS1 SMTP+mail service ──► NS2 templates+send ──► NS3 notifications page ──► ST1 assistant streaming (backend) ──► ST2 assistant streaming (frontend) ──► tag v2.3.0

v2.4 phase "Assistant v2" (planned in S93):
AG5 agent email tool ──► AG6 persistent chat history ──► AG7 markdown rendering ──► tag v2.4.0

v2.5 phase "Mobile & Assistant attachments" (planned in S101):
UX5 mobile assistant (history toggle + button) ──► UX6 mobile bottom bar ("Altro") ──► AG8 assistant attachments (3 sessions)

v2.6 phase "Ops & Automation" (planned in S115):
OPS1 CI pipeline ──► OPS2 Docker tests ──► OPS3 Flyway migrations ──► OPS4 scheduled overdue reminders ──► tag v2.6.0
```

---

## M0 — Compilable and working baseline 🔴→🟢

**Goal**: make the app compile and start, with all existing endpoints operational. No cosmetic refactoring: repair only.

### Task
- [x] **T0.1** (B-1): create `src/main/java/com/example/library/model/Book.java` — `@Entity`, fields `id, title, author, isbn, publishedDate (LocalDate), genre, status`; fix the imports in `BookRepository`, `BookService`, `BookController` to `com.example.library.model.Book`
- [x] **T0.2** (B-4): add `@Entity` (and `@Table` where useful) to `Member` and `Loan`
- [x] **T0.3** (B-2, B-6): rewrite `LoanRepository.findByBookIdAndStatus` → `Optional<Loan> findActiveByBookId(Long bookId)` with a correct JPQL query (parameter or constant, no orphaned parameter)
- [x] **T0.4** (B-5): fix the name search query → `LIKE CONCAT('%', :name, '%')`
- [x] **T0.5** (B-2): align `LoanService.save` to the new repository (check the `Optional`, throw on an active loan)
- [x] **T0.6** (B-3): fix the two `catch` blocks in `LoanController` — in M0 just return `ResponseEntity.badRequest().build()`; the structured response comes in M1

### Acceptance criteria
- [x] `mvn -DskipTests package` exits 0
- [x] `mvn spring-boot:run` starts without errors on `:8080`
- [x] Full books/members CRUD working via Swagger UI (`/swagger-ui.html`)
- [x] `POST /api/loans` + `POST /api/loans/{id}/return` working; double loan on the same book → 400

> **Milestone M0: CLOSED** (verified in session S3, 2026-11-14: green build, app started, all acceptance criteria satisfied via curl + Swagger UI).

**Dependencies**: none. **Estimate**: 1 session.

---

## M1 — Structural refactor

**Goal**: code structure conforming to the conventions in `AGENTS.md` §7. The external REST API does not change (same endpoints, same JSON for the same data).

### Task
- [x] **T1.1** (B-10): enums `BookStatus` (`AVAILABLE`, `CHECKED_OUT`, `RETURNED`) and `LoanStatus` (`PENDING`, `RETURNED`); `@Enumerated(STRING)` on the entities; remove the magic strings ✅ S4
- [x] **T1.2** (B-11): DTOs as `record`s in package `dto/` — `BookRequest/BookResponse`, `MemberRequest/MemberResponse`, `LoanRequest/LoanResponse`; entity↔DTO mapping in the services; controllers stop exposing JPA entities ✅ S4
- [x] **T1.3**: constructor injection in all services and controllers (remove `@Autowired` from fields) ✅ S5
- [x] **T1.4** (B-12): package `exception/` — `ResourceNotFoundException` (404), `BusinessException` (400), `GlobalExceptionHandler` with `@RestControllerAdvice` + JSON body `{timestamp, status, error, message}`; controllers no longer do `try/catch` ✅ S5
- [x] **T1.5**: `spring-boot-starter-validation` in `pom.xml`; `@NotBlank` on title/author/email, `@Email` on email, `@NotNull` on required fields; `@Valid` on the bodies ✅ S7
- [x] **T1.6** (B-14): `BookService.update` → takes a full DTO, not 7 parameters ✅ S7
- [x] **T1.7** (B-13): `MemberRepository.findActive()` derived from `findAllByActive(true)`; `MemberService.findActive` delegates to the repository ✅ S7
- [x] **T1.8**: `@Transactional` on writer services; `spring.jpa.show-sql=false` kept ✅ S7
- [x] **T1.9** (B-19): `publishedDate` as `LocalDate` end-to-end (entities, DTOs, docs) ✅ S7

### Acceptance criteria
- [x] `mvn -DskipTests package` green; no `@Autowired` on fields, no status strings, no `try/catch` in controllers
- [x] Non-existent resources → 404 with JSON body; invalid bodies → 400 with JSON body (verified via Swagger)
- [x] The endpoint in/out JSON is identical to pre-refactor (field by field)

> **Milestone M1: CLOSED** (verified in session S7, 2026-11-14: green build; 404/400 JSON verified via curl and Swagger UI; in/out JSON identical field by field; no `@Autowired` on fields, no status strings, no `try/catch` in controllers).

**Dependencies**: M0. **Estimate**: 1-2 sessions.

---

## M2 — Correct domain logic

**Goal**: the business rules are complete and atomic. The API may change here: the endpoints are normalized.

### Task
- [x] **T2.1** (B-9): `Loan` references `bookId`/`memberId` (Long) and stops duplicating `bookTitle`/`memberName` in the DB; `LoanResponse` enriched with titles/names on read; `GET /api/loans/member/{name}` → `GET /api/members/{id}/loans` (old endpoint kept as a deprecated alias, removed in M5) ✅ S8
- [x] **T2.2** (B-7): atomic check-out: verify the book exists → status `AVAILABLE` → set `CHECKED_OUT` + create the loan in **one transaction**; return: set `AVAILABLE` + `returnDate` in the same transaction ✅ S8
- [x] **T2.3** (B-8): domain validations — loan only on existing and available books; only on existing and `active` members ✅ S8
- [x] **T2.4**: **overdue** state: `LoanResponse.overdue = (status == PENDING && dueDate < today)`; endpoint `GET /api/loans?status=PENDING&overdue=true` (query params) ✅ S8
- [x] **T2.5**: `DELETE` of a book with `PENDING` loans → 400 `BusinessException`; `DELETE` of a member with active loans → 400 ✅ S8
- [x] **T2.6**: search/pagination — `GET /api/books?title=&status=&page=&size=` (same pattern for members and loans) ✅ S8

### Acceptance criteria
- [x] Full scenario via API: create book → create member → check-out (book goes to CHECKED_OUT) → return (back to AVAILABLE); every step verifies the state via `GET`
- [x] Loan on a missing/unavailable book or an inactive member → 400
- [x] Deleting a book/member with active loans → 400
- [x] Pagination and filters respond correctly

> **Milestone M2: CLOSED** (verified in session S8, 2026-11-14: E2E scenario via curl — check-out/return with state synchronization, 404/400 on missing book/unavailable book/inactive member, 400 on delete with ongoing loans, pagination and filters (including `overdue`) verified; README/swagger.yaml/docs.html docs aligned).

**Dependencies**: M1. **Estimate**: 1-2 sessions.

---

## M3 — Tests

**Goal**: the behavior is locked in by tests; `mvn test` is the gate for every future change.

### Task
- [x] **T3.1** (B-16): `spring-boot-starter-test` in `pom.xml`; `src/test/java` directory ✅ S9
- [x] **T3.2**: service unit tests (Mockito) — coverage of all M2 rules: atomic check-out/return, conflicts, domain validations, overdue ✅ S9
- [x] **T3.3**: repository slice tests (`@DataJpaTest`) — search queries, `findActiveByBookId`, `findAllByActive` ✅ S9
- [x] **T3.4**: API integration tests (`@SpringBootTest` + `MockMvc`) — one path per endpoint: 200/201, 400, 404 with the expected JSON body ✅ S9
- [x] **T3.5**: `jacoco` optional in `pom.xml`; suggested threshold: ≥ 80% line coverage on the services ✅ S9

### Acceptance criteria
- [x] `mvn test` green, 0 failures
- [x] Every M2 business rule has at least one named test
- [x] The E2E path "book → member → check-out → return" is a runnable test

> **Milestone M3: CLOSED** (verified in session S9, 2026-11-14: `mvn verify` green — 62 tests, 0 failures; service unit tests (32), repository slices (13), API integration (17); JaCoCo line coverage on the services **97.1%** (≥ 80% threshold, check run in the `verify` phase; report `target/site/jacoco/index.html`). Named tests for every M2 rule: `loanCheckoutReturnE2E_sincronizzaStati`, conflicts/validations, delete guard, overdue, filters/pagination.)

**Dependencies**: M2. **Estimate**: 1-2 sessions.

---

## M4 — Docker and deployment

**Goal**: `docker compose up --build` produces a working API with persistent data and a health check.

### Task
- [x] **T4.1** (B-18): multi-stage `Dockerfile` — stage 1: `maven:3.9-eclipse-temurin-17` + `mvn package`; stage 2: lean runtime + jar only + `EXPOSE 8080`; entrypoint `java -jar` ✅ S10 — *documented deviation*: `alpine:3.22` base + `openjdk17-jre-headless` (musl native build from the Alpine repository) instead of `eclipse-temurin:17-jre-alpine`: the "standard" Temurin tarballs are glibc and do not run on Alpine, and the temurin-alpine base pushed the image over the 250 MB limit. Non-root user (`app`).
- [x] **T4.2**: `.dockerignore` (target/, .git/, .DS_Store, data/, *.md, IDE) ✅ S10
- [x] **T4.3**: `spring-boot-starter-actuator` — `/actuator/health` endpoint exposed, other endpoints hidden; `liveness`/`readiness` groups ✅ S10
- [x] **T4.4** (B-18): persistence — file-based H2 (`jdbc:h2:file:./data/librarydb`) with Docker volume `library-data:/app/data`; overridable via the `SPRING_DATASOURCE_URL` env var (stated in compose) ✅ S10 — **decision: H2 file** (simple, no extra container); PostgreSQL/Flyway remains a future option (T4.5 skipped)
- [ ] **T4.5** (optional, only if PostgreSQL is chosen) — skipped: H2 file chosen; the `docker-compose.yml` planned in T4.6 is the single `app` service with healthcheck and volume
- [x] **T4.6**: manual verification — `docker compose up --build`, `curl /actuator/health` → `UP`, E2E CRUD via container, down/up → data still present ✅ S10

### Acceptance criteria
- [x] Image build < 10 min, final image < 250 MB
- [x] `docker compose up --build && curl /actuator/health` → `{"status":"UP"}`
- [x] Data survives `docker compose down && docker compose up`
- [x] Swagger UI reachable at `localhost:8080/swagger-ui.html` from the container

> **Milestone M4: CLOSED** (verified in session S10, 2026-11-14: `docker compose up --build` green; `GET /actuator/health` → `{"status":"UP","groups":["liveness","readiness"]}` and container `healthy`; E2E check-out/return via container with a double-return 400; persistence verified with `down`/`up` (volume `library-data`); Swagger UI 200 from the container; real image size (push/`docker save`) **≈ 112 MB** < 250 MB — the "virtual size" from `docker images` (369 MB) is the accounting of uncompressed layers, not the distributed size.)

**Dependencies**: M3. **Estimate**: 1 session (+1 if PostgreSQL is chosen).

---

## M5 — Documentation, hygiene and release

**Goal**: anyone coming from zero (human or agent) can clone, build and operate without guessing.

### Task
- [x] **T5.1** (B-15): README rewritten — structure, local setup, **Docker setup**, full endpoint table with curl examples, test and deployment sections ✅ S11
- [x] **T5.2** (B-15): `swagger.yaml` and `docs.html` **deleted**; `@Operation`/`@Tag` annotations on the 3 controllers; Swagger UI / `/v3/api-docs` is the single source of truth ✅ S11
- [x] **T5.3** (B-17): `.gitignore` verified (`target/`, `data/`, `.DS_Store`, IDE — already created in S3); `git init`/commits already in place (repository active since S3); **tag `v1.0.0`** ✅ S11
- [x] **T5.4**: removed the deprecated alias `GET /api/loans/member/{name}` (controller, service, tests); unknown path → 404 JSON new `NoResourceFoundException` handler ✅ S11
- [ ] **T5.5**: optional — GitHub Actions CI: skipped (out of scope for v1.0.0)

### Acceptance criteria
- [x] Fresh clone → `docker compose up --build` → app UP, zero undocumented instructions used
- [x] A single source of truth for the API (Swagger UI / `/v3/api-docs`)
- [x] Coherent `git log`, `.DS_Store` and `target/` out of the repo

> **Milestone M5: CLOSED** (verified in session S11, 2026-11-15: single springdoc spec with 8 paths and 3 tags (`Libri`, `Iscritti`, `Prestiti` — Books, Members, Loans); deprecated alias removed (404 JSON); `mvn test` green (61 tests); complete README (local/Docker setup, endpoints, errors, curl, tests, deploy); tag `v1.0.0` on `develop`. Technical note: Spring 6.1 throws `NoResourceFoundException` for unknown paths — handled explicitly as 404 so it is not caught by the generic 500 handler.)

**Dependencies**: M4. **Estimate**: 1 session.

---

## Frontend phase — web SPA

> Status: **COMPLETED** (validated and implemented in S13–S15, 2026-11-15). Regime identical to the milestones: branch `features/implementazione_feX` branched off `develop`, commits only there, merge into `develop` only once the acceptance criteria are verified, `PROGRESS.md` updated at the end of the session.

**Overall goal**: a SPA that consumes the v1.0.0 API **without modifying it** (the `/v3/api-docs` spec remains the single source of truth), served from the same jar in production (single container, zero CORS).

**Proposed stack**: Vite + React + TypeScript · Tailwind CSS + shadcn/ui · TanStack Query · typed client generated from OpenAPI (openapi-typescript) · Vitest + Testing Library.

### FE1 — Scaffold and Books CRUD

**Goal**: navigable SPA base + full books CRUD.

- [x] **TFE1.1**: Vite + React + TS scaffold in `frontend/`; react-router (HashRouter, no backend changes); `vite.config.ts` with proxy `/api` → `localhost:8080` ✅ S13
- [x] **TFE1.2**: typed API client generated from `/v3/api-docs` (openapi-typescript) + fetch wrapper that maps the `{timestamp, status, error, message}` errors into toasts ✅ S13
- [x] **TFE1.3**: Tailwind CSS + shadcn/ui — theme with CSS variables, `cn()`, components: Table, Dialog, Badge, Input, Select, Pagination, Button, Sonner ✅ S13
- [x] **TFE1.4**: TanStack Query for server state (cache, refetch, pagination) ✅ S13
- [x] **TFE1.5**: **Books** page — paginated table, `title`/`status` filters, create/edit forms in a Dialog, delete with 400/404 handling ✅ S13

**Acceptance criteria**
- [x] `npm run dev` (:5173) with backend on :8080: full books CRUD via UI (201/200/204, 404 and 400 as toasts)
- [x] Client types coherent with `/v3/api-docs`, regenerable with a single command (`npm run gen:types`)
- [x] v1.0.0 API unchanged: no endpoint modified

> **Milestone FE1: CLOSED** (S13, 2026-11-15: commit `745c511`, merge to `develop` `27bfe29`).

**Dependencies**: none (API closed in v1.0.0). **Estimate**: 1-2 sessions.

### FE2 — Members, Loans and Dashboard

**Goal**: complete screens + business flows.

- [x] **TFE2.1**: **Members** page — table with `firstName`/`lastName`/`active` filters, CRUD, link to the member's loans (`GET /api/members/{id}/loans`) ✅ S14
- [x] **TFE2.2**: **Loans** page — table with `status`/`overdue` filters, `overdue` badge, check-out form (book + member), return action ✅ S14
- [x] **TFE2.3** (optional): **Dashboard** page — counters (available books, ongoing loans, overdue) reusing the existing filter endpoints ✅ S14

**Acceptance criteria**
- [x] E2E scenario via UI: create book → create member → check-out (CHECKED_OUT) → return (AVAILABLE)
- [x] Invalid loan (unavailable book / inactive member) → 400 toast; overdue rows highlighted
- [x] Pagination and filters working on all 3 entities

> **Milestone FE2: CLOSED** (S14, 2026-11-15: commit `5be2110`, merge to `develop` `c987a2e`; mobile preview fix followed in `4c287f8`).

**Dependencies**: FE1. **Estimate**: 2 sessions.

### FE3 — Tests, Docker and docs

**Goal**: tested SPA, deployed in the existing single container, documented.

- [x] **TFE3.1**: Vitest + Testing Library — happy/error paths for books/members/loans and fetch wrapper error handling ✅ S15
- [x] **TFE3.2**: multi-stage `Dockerfile` (stage `node` → `dist/` copied into the jar's `static/`); `docker-compose.yml` unchanged (single service, same origin, zero CORS) ✅ S15
- [x] **TFE3.3**: README — frontend section (dev setup, build, deploy); AGENTS.md updated (frontend stack and conventions) ✅ S15

**Acceptance criteria**
- [x] Frontend tests green (`npm test`): 27 tests in 6 files
- [x] `docker compose up --build` → SPA served on `:8080` + working E2E check-out/return scenario
- [x] Fresh clone → dev and prod startable without undocumented instructions

> **Milestone FE3: CLOSED** (S15, 2026-11-15: `npm test` 27/27; `npm run build` green; `docker compose up --build` → `GET /` returns the SPA, health `UP`, E2E check-out/return via container (CHECKED_OUT → AVAILABLE, loan RETURNED); hygiene: `frontend/.vite/` untracked in git).

**Dependencies**: FE2. **Estimate**: 1-2 sessions.

### FE5 — Search in Loans and pagination fixes (outside the original roadmap, requested in S17)

**Goal**: make the Loans table efficient with large amounts of data — search by book/member (with the new `q` API parameter) and fixing the pagination defects (B-23, B-24).

- [x] **TFE5.1** (backend): `GET /api/loans?q=` — case-insensitive substring search on the book's title/author or the member's first/last name; the query resolves the `Book`/`Member` IDs and filters the loans (Specification; the `overdue` filter combined in memory); springdoc spec and README updated ✅ S17
- [x] **TFE5.2** (frontend): search box in Loans (300 ms debounce, resets the page) + `q` parameter in `useLoans`; client types regenerated from `/v3/api-docs` ✅ S17
- [x] **TFE5.3** (frontend): fixes **B-23** — off-by-one in `Pagination.onPage` (the "previous" was a no-op and the "next" skipped a page; all 3 tables) and **B-24** — out-of-range page clamping in Loans (aligned with Books/Members) ✅ S17
- [x] **TFE5.4**: tests — 9 new on the backend (unit `LoanService` ×4, slice `Book`/`Member` ×4, integration ×1), 5 new on the frontend (`pagination.test.tsx` ×4, Loans search ×1) ✅ S17

**Acceptance criteria**
- [x] `mvn verify` green: 70 tests, JaCoCo ≥ 80% gate on the services met
- [x] `npm test` 40/40 + `npm run build` green
- [x] Search by title/author/first/last name verified via API (curl + integration tests), combinable with `status`/`overdue`
- [x] Pagination: ‹/› navigates page by page in all tables; an out-of-range page falls back to the last one

> **Milestone FE5: CLOSED** (S17, 2026-11-15: `mvn verify` green (70 tests, JaCoCo gate OK), `npm test` 40/40, green build; live verification: `GET /api/loans?q=…` by title/author/first/last name + `status`, empty page with no match).

**Dependencies**: FE1–FE4. **Estimate**: 1 session.

> **Frontend phase: COMPLETED** (S13–S17). Note: the API was extended in FE5 with the optional `q` parameter on `GET /api/loans` (no endpoint removed or renamed; springdoc spec updated).

---

## v1.1 phase — Evolutions requested in S18 (FE6–FE10)

> Status: **COMPLETED** — FE6 (S19), FE7 (S20), FE8 (S21), FE9 (S22) and FE10 (S23) closed; **tag `v1.1.0`** on `develop`. Regime identical to previous milestones: branch `features/implementazione_feX` branched off `develop`, commits only there, merge into `develop` only once the acceptance criteria are verified, `PROGRESS.md` updated at the end of the session. These milestones change the API (new fields/endpoints) → at closure the tag **`v1.1.0`** is applied to `develop`.

**Recommended, rational order**: FE6 (sorting, pure) → FE7 (copies, domain) → FE8 (language, same model as FE7) → FE9 (login, cross-cutting) → FE10 (i18n, touches all UI strings including login).

### FE6 — Sorting by column (Pageable)

**Goal**: sort the tables (Books, Members, Loans) by clicking the column headers; the sorting is executed on the API side with `Pageable` (`sort=field,asc|desc`).

- [x] **TFE6.1** (backend): optional `sort` parameter on `GET /api/books`, `/api/members`, `/api/loans` — `PageRequest.of(page, size, Sort)` with a whitelist of sortable fields per entity (non-sortable field → 400 JSON). Planned fields: books `title, author, publishedDate, status`; members `firstName, lastName, registrationDate, active`; loans `id, checkoutDate, dueDate, returnDate, status` (optional `bookTitle`/`memberName` via JOIN only if required) ✅ S19
- [x] **TFE6.2** (frontend): clickable column headers in the 3 tables (asc → desc → none cycle, visual ↑/↓ indicator), sort in the TanStack Query `queryKey`, `page` reset on sort change ✅ S19
- [x] **TFE6.3**: tests (integration: asc/desc order, invalid field → 400; frontend: header click → `sort` param + page reset) + `@Operation` spec and README updated ✅ S19

**Acceptance criteria**
- [x] `GET /api/books?sort=title,desc` (and similar) returns sorted pages; invalid sort → 400
- [x] In the UI, clicking a column sorts the table with an indicator persistent across page navigation
- [x] `mvn verify` + `npm test` + green build

> **Milestone FE6: CLOSED** (S19, 2026-11-16: `mvn verify` green — 81 tests, JaCoCo gate OK; `npm test` 41/41 + green build; live verification of `sort=title,desc` and 400 on a non-sortable field. Note: discovered and fixed **B-25** — navigation between pages did not advance because the clamp triggered during the fetch of the new page (fix: `placeholderData` in the hooks).)

**Dependencies**: none. **Estimate**: 1-2 sessions.

### FE7 — Copies per book

**Goal**: every book has a `copies` attribute (number of copies); the loan business logic considers the available copies instead of the binary `AVAILABLE`/`CHECKED_OUT`.

**Design decision to be settled at the start of the milestone** (documented in `PROGRESS.md`): `copies` int ≥ 1 (default 1 for existing data); check-out rule = active loans of the book < copies; `BookStatus` remains the book's aggregated status (CHECKED_OUT only if no copy is available) or a derived `availableCopies` field is introduced in `BookResponse`.

- [x] **TFE7.1**: domain — `Book.copies` (Bean Validation `@Min(1)`), request/response DTOs, default 1 on existing data ✅ S20
- [x] **TFE7.2**: business logic — check-out allowed if `active loans < copies` (otherwise 400 "copie non disponibili" (no copies available)); return that frees a copy; book status synchronized; delete guard unchanged (PENDING loans) ✅ S20
- [x] **TFE7.3**: UI — "Copie" (Copies) column in the Books table (e.g. `1/2`), copies field in the create/edit form (≥ 1 validation), updated hints in the "Nuovo prestito" (New loan) modal (only books with available copies) ✅ S20
- [x] **TFE7.4**: tests (2 copies → 2 simultaneous check-outs; the third → 400; return frees a copy; existing libraries with `copies=1` unchanged) + spec/README ✅ S20

**Acceptance criteria**
- [x] Book with `copies=2`: 2 active loans possible, the third → 400
- [x] The return frees a copy (the book becomes available again if at least one copy remains)
- [x] UI shows available/total copies; the form validates ≥ 1
- [x] `mvn verify` + `npm test` + green build

> **Milestone FE7: CLOSED** (S20, 2026-11-16: `mvn verify` green — 93 tests, JaCoCo gate OK; `npm test` 42/42 + green build; live E2E verification: 1st check-out → `AVAILABLE 2/1`, 2nd → `CHECKED_OUT 2/0`, 3rd → 400 "non ha copie disponibili (2 di 2 in prestito)" (no available copies, 2 of 2 on loan), return → `AVAILABLE 2/1`. Design decision: `copies` int ≥ 1 with default 1 (pre-FE7 rows with NULL read as 1), loan rule on the PENDING count, `BookStatus` aggregated and recomputed at check-out/return, `availableCopies` derived in `BookResponse` — details in `PROGRESS.md` §4.)

**Dependencies**: none (FE8 recommended immediately after). **Estimate**: 2 sessions.

### FE8 — Book language

**Goal**: new `Book.language` field (e.g. "Italiano", "English"), editable, displayed and filterable.

- [x] **TFE8.1**: domain — `language` on the entity and DTOs (optional in the request) ✅ S21
- [x] **TFE8.2**: `language` filter on `GET /api/books` (case-insensitive substring, same pattern as `title`) + `@Operation` spec ✅ S21
- [x] **TFE8.3**: UI — "Lingua" (Language) column, field in the form, optional filter in the Books page header ✅ S21
- [x] **TFE8.4**: tests (CRUD with language + filter) + README ✅ S21

**Acceptance criteria**
- [x] Books CRUD with `language`; `GET /api/books?language=it` filters correctly
- [x] `mvn verify` + `npm test` + green build

> **Milestone FE8: CLOSED** (S21, 2026-11-16: `mvn verify` green — 99 tests, JaCoCo gate OK; `npm test` 43/43 + green build; live verification: create with `language`, `GET /api/books?language=ita` → 1 match, `language=ENG` case-insensitive, combined with `title`, PUT updating the language. Note: the verification instance was on :8081 (in-memory) because an obsolete instance occupied :8080.)

**Dependencies**: FE7 (same model, to avoid conflicts). **Estimate**: 1 session.

### FE9 — Login (default admin/admin)

**Goal**: login screen in the SPA with default user `admin`/`admin`; protected API endpoints; persistent session.

**Design decision (closed in S22, details in `PROGRESS.md`)**: minimal **in-house auth without Spring Security/OAuth** — `User` entity in H2 (table `app_user`) seeded with `admin`/`admin`, SHA-256 + salt password hash per user; `POST /api/auth/login` → in-memory UUID token (12h TTL); `POST /api/auth/logout` → invalidation; `AuthFilter` protects `/api/**` (except login) with a standard JSON 401; `app.auth.enabled` to disable the filter in the hermetic test suite. The SPA does not modify existing endpoints: only new `/api/auth/*` routes.

- [x] **TFE9.1** (backend): `User` (model + seed), `login`/`logout` endpoints, token validation on `/api/**`, 401 handled by the `GlobalExceptionHandler` ✅ S22
- [x] **TFE9.2** (frontend): login screen (redirect to `#/login` if not authenticated), token persisted in `localStorage`, 401 → redirect to the login, logout button in the sidebar; the `api.ts` wrapper sends the header ✅ S22
- [x] **TFE9.3**: tests (login 200/401, protected endpoint without token → 401 / with token → 200, logout that invalidates; frontend: login flow and protected page) + README (default credentials documented) ✅ S22

**Acceptance criteria**
- [x] Fresh app open with no session → login screen; `admin`/`admin` → usable app
- [x] Wrong credentials → 401 + message; refresh keeps the session; logout returns to the login
- [x] `mvn verify` + `npm test` + green build

> **Milestone FE9: CLOSED** (S22, 2026-11-16: `mvn verify` green — **118 tests**, JaCoCo gate OK; `npm test` **51/51** + green build; live verification via `docker compose up --build` container: SPA served on `:8080`, JSON 401 without a token, login `admin`/`admin` → 200 + token, 401 wrong credentials with message, 200/201 with a token, logout 204 → 401. Notes: failed login → 401 (aligned with the criterion), in-memory token → the session must be redone after every restart; container in CET time zone vs host CEST (cosmetic). Merged to `develop`.)

**Dependencies**: FE6–FE8 (having a stable domain first is recommended). **Estimate**: 2 sessions.

### FE10 — Multilingual i18n

**Goal**: multilingual (IT/EN) UI with a language selector; all user-facing strings externalized.

- [x] **TFE10.1**: approach — lightweight in-house context (choice documented in `PROGRESS.md`, no i18next dependency) with `it.json`/`en.json` in `frontend/src/i18n/`; `I18nProvider` + `useI18n()` hook (`t(key, params?)` with `{{…}}` interpolation); IT/EN selector in the topbar; choice persisted in `localStorage` (`lib-lang`); default Italian ✅ S23
- [x] **TFE10.2**: extraction of all UI strings (sidebar, topbar, pages, forms, dialogs, toasts, empty states, pagination, selector) including the FE9 login screen; locale-respecting dates (`fmtDate(iso, lang)` in `format.ts`: `it-IT`/`en-GB` day-first); fallback messages of the `api.ts` wrapper in the persisted language ✅ S23
- [x] **TFE10.3**: tests (language switch changing the labels, default `it`, persistence, interpolation; `i18n.test.tsx` + locale case in `format.test.ts`) + README ("Lingua dell'interfaccia" (Interface language) section with a procedure to add a language) ✅ S23

**Acceptance criteria**
- [x] The IT/EN selector changes all UI labels (no hardcoded strings in components — verified with grep: only strings in tests, comments and generated types remain)
- [x] `npm test` (56 tests) + green build

> **Milestone FE10: CLOSED** (S23, 2026-11-16: dependency-free in-house i18n — `it.json`/`en.json` dictionaries (keys typed from `it.json`), `I18nProvider` + `useI18n()`, topbar selector, persisted choice (`lib-lang`, default `it`), `it-IT`/`en-GB` dates; all UI strings externalized (pages, sidebar, topbar, dialogs, toasts, pagination, login); `npm test` 56/56 + green build; topbar: username from the session instead of the hardcoded name from the mockup.)

**Dependencies**: FE9 (the login screen has to be translated too). **Estimate**: 2 sessions.

> **Phase closure: DONE (S23)** — FE6–FE10 complete → **release `v1.1.0`**: tag `v1.1.0` on `develop`, pom version `1.1.0`, README/AGENTS/PROGRESS aligned, `mvn -DskipTests package` + Docker rebuild verified.

---

## v2.0 phase — "Amelielib" (AM1–AM5)

> Status: **COMPLETED** (planned in S25, 2026-11-16): **AM1** closed (S26), **AM2** closed (S27–S29), **AM3** closed (S30–S31), **AM4** closed (S32–S34), **AV1** closed (S37), **LE1** closed (S39), **AM5** closed (S43); **tag `v2.0.0` on `develop`**. Regime identical to previous phases: branch `features/implementazione_amX` branched off `develop`, commits only there, merge into `develop` only once the acceptance criteria are verified, `PROGRESS.md` updated at the end of the session. At closure the tag **`v2.0.0`** is applied to `develop`.

**Design decisions (closed in S25; details in `PROGRESS.md`)**:
- **Rename**: application/jar/doc/UI name only. The `com.example.library` Java package remains unchanged (explicit decision).
- **Multi-DB**: database change = new configuration + app restart (the `EntityManagerFactory` is built at startup; no live switch). Existing data is carried over via JSON export/import (AM5).
- **DB config outside the business database**: `data/amelilib-settings.json` (overridable via env for Docker), read at startup.
- **Roles**: enum `Role {ADMIN, OPERATOR}` — Operator = books/members/loans CRUD + own password change; Administrator = everything + `/api/admin/**` (users CRUD, DB config, advanced settings, backup). Guard: the last ADMIN cannot be deleted/demoted; on role change/deletion the user's tokens are invalidated.
- **"Avanzate" (Advanced settings)**: default loan duration + DB config (+ backup in AM5). Flyway remains out of scope; `ddl-auto=update` on all 4 DBs (explicit decision, §8).
- **Backup (AM5, decision S43)**: the import is atomic (one invalid row → 400, no data written) and the IDs are reassigned by the destination DB. **Users are identified by username**: if one already exists in the database it is updated (salt/hash/role/active/avatar/createdAt) — necessary because engine-to-engine migration starts from a destination DB that already has the seeded `admin` (found during the TAM5.3 E2E verification). Books/members/loans are always added, never overwritten.

### AM1 — Rename "Amelielib"

**Goal**: the app is identified as "Amelielib" everywhere (config, artifact, docs, UI); API and code unchanged.

- [x] **TAM1.1**: `spring.application.name=amelilib` in `application.properties` ✅ S26
- [x] **TAM1.2**: `artifactId` in `pom.xml` `spring-controller` → `amelilib` (jar `amelilib-<version>.jar`); references updated in the `Dockerfile` (jar `COPY` line) and in the `docker-compose.yml` image ✅ S26
- [x] **TAM1.3**: frontend — `common.brand`/`login.title` in `it.json`/`en.json` → "Amelielib"; title of `frontend/index.html` ✅ S26
- [x] **TAM1.4**: README/AGENTS/PROMPT/MILESTONES titles updated; `mvn -DskipTests package` + `mvn test` + `npm test` + green build ✅ S26

**Acceptance criteria**
- [x] "Amelielib" visible in the SPA (sidebar, login) and in the docs; no functional change (all tests green)

> **Milestone AM1: CLOSED** (S26, 2026-11-16: `spring.application.name=amelilib`, artifactId `amelilib` (jar `amelilib-1.1.0.jar`), aligned Dockerfile/compose, brand "Amelielib" in `it.json`/`en.json` + `index.html` title, README/AGENTS/PROMPT titles updated; `mvn verify` green (118 tests, JaCoCo gate OK), `npm test` 56/56 + green build; `com.example.library` Java package unchanged by the S25 design decision).

**Dependencies**: none. **Estimate**: 1 session.

### AM2 — Roles and authorization (backend)

**Goal**: the API distinguishes Operator and Administrator: Operator = CRUD + password change; Administrator = user management.

- [x] **TAM2.1**: enum `Role` (`ADMIN`, `OPERATOR`) on `User` with `@Enumerated(STRING)`; migration of the existing values (currently the string `"ADMIN"`); `DataSeeder` updated ✅ S27
- [x] **TAM2.2**: `ForbiddenException` (403) + handler in `GlobalExceptionHandler`; `AuthFilter` exposes the authenticated user to the request; rules: `/api/admin/**` ADMIN only, books/members/loans CRUD for both roles ✅ S27
- [x] **TAM2.3**: `POST /api/auth/password` (self): old password + new password; invalidates the user's other tokens (the current one stays valid); 401 if the old password is wrong ✅ S28
- [x] **TAM2.4**: user management — `GET /api/admin/users` (paginated), `POST /api/admin/users` (username/password/role), `PUT /api/admin/users/{id}` (role, password reset, active/inactive), `DELETE /api/admin/users/{id}` ✅ S28 — `User.active` (pre-AM2 rows with NULL → active; login of inactive users rejected with 401)
- [x] **TAM2.5**: guard — the last ADMIN cannot be deleted/demoted (400), self-demotion → 400; invalidation of the user's tokens on role change/deletion ✅ S29 (invalidation was already in TAM2.4; added `UserRepository.countByRole` + guard in `UserService.update/delete` + current user from the request in the controller)
- [x] **TAM2.6**: tests (Operator on `/api/admin/**` → 403, Admin → 200; password change 200/400/401; last-admin guard) + springdoc spec and README ✅ S29 (+5 tests: self-demotion 400, 2nd admin demotion 200, last-admin delete 400, password change 400 Bean Validation, last-admin guard with auth disabled; `@Operation`/README/AGENTS aligned)

**Acceptance criteria**
- [x] Operator: CRUD OK, `/api/admin/**` → 403; Admin: users CRUD OK
- [x] Password change working; last admin not removable/demotable
- [x] `mvn verify` green, spec and README updated

> **Milestone AM2: CLOSED** (S29, 2026-11-17: `mvn verify` green — **131 tests**, JaCoCo gate OK; last-Administrator guard (self-demotion and demotion/deletion of the only ADMIN → 400, the app always keeps at least one ADMIN); Operator 403 on `/api/admin/**` and Admin user CRUD verified; password change 200/400/401; springdoc spec, README and AGENTS.md aligned).

**Dependencies**: AM1. **Estimate**: 2 sessions.

### AM3 — Multi-database support (SQLite/PostgreSQL/MySQL)

**Goal**: the app runs on H2 (default), SQLite, PostgreSQL or MySQL; the administrator changes the configuration via the API.

- [x] **TAM3.1**: drivers `org.xerial:sqlite-jdbc`, `org.postgresql:postgresql`, `com.mysql:mysql-connector-j` (runtime) in `pom.xml`; profiles `h2` (default) / `sqlite` / `postgres` / `mysql`; hardcoded `spring.jpa.database-platform` removed (dialect auto-detected by Hibernate) ✅ S30 (commit `3092868`)
- [x] **TAM3.2**: `data/amelilib-settings.json` — dbType + connection (host/port/name/user/password or jdbcUrl), read at startup and written on save; overridable via env for Docker; the config always stays outside the business DB ✅ S30 (`DbSettingsEnvironmentPostProcessor` + `DbSettingsService`; priority env > file > profile; SQLite dialect via `hibernate-community-dialects`)
- [x] **TAM3.3**: `GET /api/admin/settings` / `PUT /api/admin/settings` API (ADMIN only; password masked in the response) ✅ S30
- [x] **TAM3.4**: E2E verification on every engine: H2 default, file SQLite, PostgreSQL and MySQL (Docker); data persistence across restarts; test suite unchanged (in-memory H2 as the test DB) ✅ S31
- [x] **TAM3.5**: docs — README (profiles, env, DB-change procedure) and AGENTS.md §2 (stack) ✅ S30–S31 (README/AGENTS sections written in S30; final alignment and counts in S31)

**Acceptance criteria**
- [x] The app starts on each of the 4 engines with `/actuator/health` → UP and data persistence (S31: H2/SQLite/PostgreSQL/MySQL E2E, data survived restart on all 4)
- [x] DB config change via API working; engine switch = config + restart (documented) (S31: H2 → `PUT /api/admin/settings` postgres → restart → PostgreSQL boot; same for MySQL)
- [x] `mvn verify` green (S31: 162 tests, JaCoCo gate OK)

> **Milestone AM3: CLOSED** (S31, 2026-11-17: E2E verified on all 4 engines — H2 (default, file), SQLite (file settings), PostgreSQL and MySQL (Docker): in every case health `UP`, book/member/loan/return scenario, data persistent across restarts; engine switch via `PUT /api/admin/settings` + restart verified for PG and MySQL; fix **B-28** (derived URL in the settings response for files without a `jdbcUrl`); `mvn verify` 162 green tests, JaCoCo gate OK; README/AGENTS docs aligned).

**Dependencies**: AM2. **Estimate**: 2-3 sessions.

### AM4 — Settings panel and profile (frontend)

**Goal**: the SPA manages users, DB config and advanced settings based on the role.

- [x] **TAM4.1**: role guard — "Impostazioni" (Settings) nav hidden from Operator, route guard, 403 → toast + redirect ✅ S32
- [x] **TAM4.2**: **Settings** page (Admin only) — **Utenti** (Users) tab: users CRUD (list, create, edit role/password, delete) ✅ S32
- [x] **TAM4.3**: **Database** tab (choice of H2/SQLite/Postgres/MySQL + connection fields, save with the "richiede restart" (restart required) warning) and **Avanzate** (Advanced) tab (default loan duration) ✅ S33 (new backend endpoint `GET/PUT /api/admin/advanced` — `loanDays` ≥ 1, stored in `data/amelilib-advanced.json`, used by `LoanService` for the default `dueDate`; `PUT /api/admin/settings`: omitted password → keeps the one already saved, useful because the GET returns it masked)
- [x] **TAM4.4**: **Profilo** (Profile) page (all roles): password change form ✅ S33 (`/profilo` route, nav entry for all roles, `POST /api/auth/password` already existing from AM2; 401 wrong old password → toast)
- [x] **TAM4.5**: i18n (new it/en keys), types regenerated from `/v3/api-docs`, UI tests (visibility by role, 403) ✅ S34

**Acceptance criteria**
- [x] E2E via UI: Admin creates an Operator → the Operator logs in and sees only CRUD + Profile, without Settings (S34: live E2E — Admin creates Operator 201, Operator 403 on `/api/admin/**` and CRUD OK; UI visibility covered by `App.test.tsx`)
- [x] The Settings tabs save the DB config and advanced settings; UI tests + green build (S34: `SettingsPage.test.tsx` 9 tests, `npm test` 73/73 + green build, `mvn verify` 175 tests)

> **Milestone AM4: CLOSED** (S34, 2026-11-17: role guard + Users/Database/Advanced tabs + Profile page; types regenerated from the live spec, complete i18n, 73 UI tests + green build, `mvn verify` 175 tests; live roles E2E verified).

**Dependencies**: AM2, AM3. **Estimate**: 2-3 sessions.

### AV1 — User avatar (outside the original roadmap, requested in S37)

**Goal**: every user can have an optional avatar image; if absent, the UI shows the name's initial (as today).

**Design decision (S37)**: the avatar is a **base64 data URL** (PNG/JPEG/WebP/GIF, max 256 KB) persisted on `User.avatar` (TEXT) — no file on disk, so it works identically on all 4 engines (H2/SQLite/PostgreSQL/MySQL) and in the AM5 export/import; self-service management in Profile (no dedicated admin endpoint needed).

- [x] **TAV1.1** (backend): `User.avatar`; `GET /api/auth/me` (username/role/avatar), `PUT /api/auth/avatar` (data URL; 400 unsupported type/oversize), `DELETE /api/auth/avatar`; validation in `AuthService` + springdoc spec and README ✅ S37
- [x] **TAV1.2** (frontend): Profile page — avatar section (image/initial display, upload with client-side type/size validation, removal); sidebar footer shows the image when present; `use-me` hook (query + mutations with invalidation); it/en i18n; types regenerated from `/v3/api-docs`; UI tests ✅ S37

**Acceptance criteria**
- [x] Avatar set/remove via UI working; if absent the initial appears; invalid file → 400 toast (S37: live E2E `me`/`PUT`/`DELETE` verified on a sandbox instance; `mvn verify` 190 tests, `npm test` 80 + green build)

**Dependencies**: FE9 (auth). **Estimate**: 1-2 sessions.

### LE1 — Loan extension (outside the original roadmap, requested in S39)

**Goal**: the operator can extend the due date of a still-active loan, without having to return it and create a new one.

**Design decision (S39)**: new endpoint `POST /api/loans/{id}/extend` with a mandatory `dueDate` body; constraints: only `PENDING` loans (400 if already returned), loan not expired (400 if `dueDate < today`), new date later than the current one (400); the book's status does not change (the copy stays on loan until the return). No new field on `Loan`.

- [x] **TLE1.1** (backend): `POST /api/loans/{id}/extend` — `dto/LoanExtendRequest` (`dueDate` `@NotNull`), `LoanService.extend` (404 missing, 400 already returned / expired / date not later), springdoc `@Operation` + README ✅ S39
- [x] **TLE1.2** (frontend): **Estendi** (Extend) button on the `PENDING` rows of Loans + dialog with the new date (pre-filled with the current due date), confirmation/error toasts, `use-loans` hook (`extend` mutation), it/en i18n, client types regenerated from `/v3/api-docs` ✅ S39
- [x] **TLE1.3**: tests — 5 backend integration tests (200 with the new due date, 400 already returned, 400 expired, 400 date not later, 400 Bean Validation), 2 frontend tests (extension with toast, 400 with toast + dialog open) ✅ S39

**Acceptance criteria**
- [x] Extension working via API and UI; the 4 cases of 400 and the 404 are verified by tests (S39: `mvn verify` 195 tests, `npm test` 83 + green build)

**Dependencies**: none (FE2). **Estimate**: 1 session.

### AM5 — Backup import/export and v2.0 release

**Goal**: data can be exported/imported (also for migration between DB engines); release `v2.0.0`.

- [x] **TAM5.1**: `GET /api/admin/backup/export` (JSON: books, members, loans, users with stable IDs) and `POST /api/admin/backup/import` (ADMIN only; JSON validation → 400) ✅ S43
- [x] **TAM5.2**: frontend — **Backup** tab in Settings (JSON file download, file upload, confirmation) ✅ S43
- [x] **TAM5.3**: DB migration flow: export → engine change (restart) → import — verified E2E (e.g. H2 → SQLite or PostgreSQL) ✅ S43
- [x] **TAM5.4**: release `v2.0.0` — tag on `develop`, pom version, README/AGENTS/PROGRESS aligned, Docker rebuild + health check ✅ S43

**Acceptance criteria**
- [x] Export → engine change → import preserves the data (verified E2E)
- [x] Clone → `docker compose up --build` → UP; `mvn verify` + `npm test` + green build

> **Milestone AM5: CLOSED** (S43, 2026-11-17: TAM5.1/TAM5.2 atomic export/import + Backup tab; TAM5.3 H2→SQLite E2E migration verified live — 2 books/2 members/1 loan/2 users preserved, salt/hash migrated (operator login OK), loan references remapped, username upsert fix (design decision: the destination DB already has the seeded `admin`); TAM5.4 release **`v2.0.0`** — pom `2.0.0`, aligned Dockerfile/compose, aligned docs, tag `v2.0.0` on `develop`, Docker rebuild + health verified. **v2.0 "Amelielib" phase: COMPLETED**).

**Dependencies**: AM3, AM4. **Estimate**: 1-2 sessions.

> **v2.0 phase total: ~8-11 sessions → closure with the `v2.0.0` tag.**

---

## v2.1 phase — New features (requested in S42, 2026-11-17)

> Status: **COMPLETED** (planned in S42, after the closure of AM5 — tag `v2.0.0`): **AM6 closed (S44), AM7 closed (S45), AM8 closed (S46), AM9 closed (S47), AM10 closed (S50), AM11 closed (S55–S56), AM12 closed (S53)**. Regime identical to previous phases: branch `features/implementazione_amX` branched off `develop`, commits only there, merge into `develop` only once the acceptance criteria are verified, `PROGRESS.md` updated at the end of the session. Proposed order: **AM5 → AM6 → AM7 → AM8 → AM9 → AM10 → AM11 → AM12** (AM8 depends on AM7; AM10 after AM6/AM7 because the CSV must include the new fields; AM11 before AM12, being the most destructive operation; AM12 depends on AM10). At the closure of the phase the tag **`v2.1.0`** is proposed.
>
> **Design decisions for points 6 and 7 — CLOSED in S42 with the user**: **nullable** position with no default record (AM7); notification at checkout via the **"Localizza" (Locate) button** on the loan row (AM8). CSV roles (AM10): export/import available to all authenticated roles.

### AM6 — Book description and search by genre

**Goal**: (1) new optional `description` field (summary/review) on the book, editable and displayed; (2) book search/filter by genre.

Context note: `Book.genre` already exists (entity, DTO, column and form field in the UI) — only the API filter is missing. `description` is entirely new.

- [x] **TAM6.1** (backend): `Book.description` optional `String` (`@Size(max = 4000)`, column `@Column(length = 4000)`), present in the request/response DTOs; new filter `GET /api/books?genre=` (case-insensitive substring, same pattern as `language`); `genre` added to the sort whitelist; springdoc spec and README updated ✅ S44
- [x] **TAM6.2** (frontend): "Descrizione" (Description) textarea in the book form (create/edit, max 4000 characters client-side); "Descrizione" (Description) column in the table (truncated text with ellipsis + tooltip, `hidden mob:table-cell`); **Genere** (Genre) filter in the Books page header (substring, 300 ms debounce like language); it/en i18n; client types regenerated from `/v3/api-docs` ✅ S44
- [x] **TAM6.3**: tests (CRUD with description, `@Size` over 4000 → 400; `genre` filter case-insensitive, combinable with `title`; `sort` `genre`; frontend: field in the form, column, filter) + docs ✅ S44

**Acceptance criteria**
- [x] Books CRUD with `description`; books without a description stay NULL and the UI shows "—"
- [x] `GET /api/books?genre=fant` returns the Fantasy books; combinable with the other filters
- [x] `mvn verify` + `npm test` + green build

> **Milestone AM6: CLOSED** (S44, 2026-11-18: `Book.description` (max 4000, NULL when absent) in the DTOs + truncated column in the UI, `GET /api/books?genre=` filter (case-insensitive substring) + sortable `genre`, textarea in the book form; `mvn verify` green — **215 tests** (JaCoCo gate OK), `npm test` **89/89** + green build; live verification: `genre=fant` (2 matches), `genre=fantasc` case-insensitive, `sort=genre,desc`, description CRUD via API).

**Dependencies**: AM5. **Estimate**: 1 session.

### AM7 — Book locations (shelves/corridors)

**Goal**: new `Location` table (position: shelf/corridor) in a many-to-one association with books, useful for large libraries; optional for small libraries.

**Design decisions (proposed in S42, to be validated at the start of the milestone)**:
- `Location` entity (`location` table): `id`, `name` (mandatory, e.g. "Scaffale 3"), `corridor` (optional, e.g. "Corridoio A"); composed display **"Corridoio A · Scaffale 3"**.
- `Book.locationId` **nullable — decision closed (S42)**: **no generic default record**; existing books remain without a position (display "—"). Rejected alternatives: auto-create an "Area generale" (General area) at startup (invented data to migrate) or a mandatory position (friction for small libraries).
- `BookRequest.locationId` optional; `BookResponse.locationName` = composed string (`null` if the book has no position).
- Positions CRUD: `GET /api/locations?q=&page=&size=` (substring on name/corridor), `POST /api/locations`, `PUT /api/locations/{id}`, `DELETE /api/locations/{id}` (**400 if books refer to it** — same guard pattern as books/members). Roles: **both** (the OPERATOR places books on shelves).
- Books filter by position: `GET /api/books?locationId=` (exact id; UI: positions combobox, reuse of the `combobox.tsx` component).
- UI: **Posizioni** (Positions) nav entry (paginated table + CRUD dialog); Books page: "Posizione" (Position) column + combobox in the form (option "—").

- [x] **TAM7.1** (backend): `Location` entity + repository, `Book.locationId`, `/api/locations` CRUD (400 delete with positioned books), `locationName` derived in `BookResponse`, `locationId` filter on `GET /api/books` + springdoc spec and README ✅ S45
- [x] **TAM7.2** (frontend): **Posizioni** (Positions) page (CRUD) + nav entry; Books: "Posizione" (Position) column + combobox in the form; it/en i18n; types regenerated from `/v3/api-docs` ✅ S45
- [x] **TAM7.3**: tests (positions CRUD, delete with books → 400, book with/without position, `locationId` filter; frontend: Positions page + column/form) + docs ✅ S45

**Acceptance criteria**
- [x] Positions CRUD via API and UI; deleting a position with books → 400
- [x] Book with a position: the column shows "Corridoio A · Scaffale 3"; without: "—"
- [x] `GET /api/books?locationId=1` filters correctly
- [x] `mvn verify` + `npm test` + green build

> **Milestone AM7: CLOSED** (S45, 2026-11-18: `Location` entity (`location` table, mandatory `name` + optional `corridor`, composed display "Corridoio A · Scaffale 3"), `Book.locationId` nullable with no default record, `/api/locations` CRUD (`q` filter on name/corridor, delete with 400 guard), `locationId`/`locationName` in `BookResponse` + `GET /api/books?locationId=` filter; frontend: **Posizioni** (Positions) page (CRUD + debounced `q` search), nav entry for both roles, "Posizione" (Position) column in Books + combobox in the form; `mvn verify` green — **242 tests** (JaCoCo gate OK), `npm test` **97/97** + green build; live verification: positions CRUD, delete with books → 400, composed display, `locationId` filter, `q` case-insensitive on name and corridor. S45 test fix: `q` filter on positions made hermetic (unique data, B-30) + TS build (optional `LocationResponse` types).)

**Dependencies**: AM5. **Estimate**: 2 sessions.

### AM8 — Position notification at check-out

**Goal**: after lending a book with a position (AM7), the operator immediately knows where to find it without searching.

**Design decision (closed in S42 with the user)**: no toast nor automatic column — **"Localizza" (Locate) button on the loan row** that opens a popover with the position ("Corridoio A · Scaffale 3") or the "Posizione non registrata" (Position not registered) message if the book has none. To feed the popover, `LoanResponse.locationName` is enriched on read anyway (same pattern as `bookTitle`/`memberName`, `null` when absent).

- [x] **TAM8.1** (backend): `locationName` enrichment in `LoanResponse` (listing and detail) + tests ✅ S46
- [x] **TAM8.2** (frontend): "Localizza" (Locate) button on the Loans rows + popover (position or "Posizione non registrata" (Position not registered)); it/en i18n; regenerated types + UI tests ✅ S46

**Acceptance criteria**
- [x] `GET /api/loans` returns `locationName` when the book has one, `null` otherwise
- [x] The "Localizza" (Locate) button shows the position in the popover; book without a position → "Posizione non registrata" (Position not registered) message
- [x] `mvn verify` + `npm test` + green build

> **Milestone AM8: CLOSED** (S46, 2026-11-18: `LoanResponse.locationName` enriched in listing and detail (same batch pattern as `bookTitle`/`memberName`, null if the book has no position; `LoanService` depends on `LocationRepository`), `@Operation` and README updated; frontend: **Localizza** (Locate) button on every Loans row + popover (position or "Posizione non registrata" (Position not registered)) via the new `components/ui/popover.tsx` (closes on outside click/Escape), it/en i18n (4 `loans.localize*` keys), types regenerated from the live `/v3/api-docs`; `mvn verify` green — **246 tests** (JaCoCo gate OK), `npm test` **99/99** + green build; live verification (instance :8090): checkout with a position → `locationName: "Corridoio Z · Scaffale Z"` in POST/GET/listing, book without a position → null. Note: during the session `mvn verify` gave sporadic `NoClassDefFoundError` caused by the Eclipse JDT Language Server (VS Code) rewriting `target/classes` in parallel with surefire — environmental factor, resolved with a rerun; no code defect.)

**Dependencies**: AM7. **Estimate**: 1 session.

### AM9 — Dashboard: the cards are shortcuts

**Goal**: the dashboard widgets act as buttons leading to the corresponding table with the filter already set (e.g. click on "Disponibili" (Available) → Books table with the status = Available filter).

**Design decisions (proposed in S42)**:
- Navigation via **URL search params** (HashRouter): the filter becomes part of the URL → shareable, persistent and testable.
- Mapping: "Libri in catalogo" (Books in catalog) → `/libri`; "Disponibili" (Available) → `/libri?status=AVAILABLE`; "Prestiti in corso" (Loans in progress) → `/prestiti?status=PENDING`; "Scaduti" (Overdue) → `/prestiti?status=PENDING&overdue=true`; "Prestiti recenti" (Recent loans) panel → `/prestiti`; "Da richiamare" (To collect) panel → `/prestiti?status=PENDING&overdue=true`.
- `BooksPage`/`LoansPage`: the `status` filters (and `overdue` on Loans) derive from the **URL params** (single source of truth; changing the filter from the page updates the URL, page reset on change); the text search stays local. The cards/panels become `<button>` elements with visual affordance (hover + arrow).

- [x] **TAM9.1**: clickable dashboard cards (4 cards + 2 panels) with the navigation above; visual affordance ✅ S47
- [x] **TAM9.2**: `BooksPage`/`LoansPage` read/write `status`/`overdue` from `useSearchParams` (sync with the existing filters) ✅ S47
- [x] **TAM9.3**: i18n + UI tests (card click → navigates with the params; page applies the filter read from the URL) ✅ S47

**Acceptance criteria**
- [x] Click on "Disponibili" (Available) → Books table with the status = Available filter already applied; changing the filter on the page reflects in the URL
- [x] `npm test` + green build

> **Milestone AM9: CLOSED** (S47, 2026-11-18: the 4 Dashboard cards and 2 panels are clickable (hover affordance + `IconArrowUpRight` arrow): "Libri in catalogo" (Books in catalog) → `/libri`, "Disponibili" (Available) → `/libri?status=AVAILABLE`, "Prestiti in corso" (Loans in progress) → `/prestiti?status=PENDING`, "Scaduti" (Overdue) → `/prestiti?status=PENDING&overdue=true`, "Prestiti recenti" (Recent loans) panel → `/prestiti`, "Attenzione" (Attention) panel → `/prestiti?status=PENDING&overdue=true`; `BooksPage`/`LoansPage`: `status` filters (+ `overdue` on Loans) derived from `useSearchParams` — the URL is the single source of truth, changing the filter updates the URL (parameter removed if "tutti" (all)) and the page applies the filter read from the URL; text search stays local; no new user-facing strings (i18n unchanged); tests: 5 new (3 dashboard navigations + 2 bidirectional URL↔filter syncs, `useLocation` probe) and pages rendered wrapped in `MemoryRouter`; `npm test` **106/106** + green build; live verification: SPA served and target endpoints verified).

**Dependencies**: none (pure frontend). **Estimate**: 1 session.

### FIX S48 — Member address and search by description (outside the roadmap, requested in S48)

**Goal**: (1) optional fields for the members' address (`street`, `zipCode`, `city`, `province`); (2) the member's `active` flag, present in the model but not editable, becomes editable via `PUT /api/members/{id}`; (3) book search (`GET /api/books?title=`) also matches the `description` field.

- [x] **T48.1** (backend): `Member.street/zipCode/city/province` optional (entity + DTOs, `@Size` 200/10/100/10); `MemberService.update` accepts the full `MemberRequest` — address optional (absent/null → cleared) and `active` editable (absent → unchanged); backup export/import (AM5) carried over to the new fields; books `title` filter = OR of title/description (case-insensitive substring); springdoc `@Operation` + README ✅ S48
- [x] **T48.2** (frontend): Members — "Indirizzo di domicilio (facoltativo)" (Address (optional)) section in the create/edit form + **Stato** (Status) selector (Attivo/Inattivo (Active/Inactive)) + **Indirizzo** (Address) column (composed display, "—" when absent); Books search placeholder/aria → "Cerca per titolo o descrizione" (Search by title or description); it/en i18n; types regenerated from `/v3/api-docs` ✅ S48
- [x] **T48.3**: tests — backend +7 (`MemberService` unit ×3, `BookRepository` slice ×2, integration ×2) → **253 tests** `mvn verify` green (JaCoCo gate OK); frontend +3 (`MembersPage.test.tsx`) → **112 green tests** + green build; live verification on instance :8081 ✅ S48

**Acceptance criteria**
- [x] Member created/modified with the optional address; `active` can be enabled/disabled via UI and API (absent → unchanged)
- [x] `GET /api/books?title=<term>` returns the books containing it in the title **or** the description
- [x] `mvn verify` + `npm test` + green build (S48: 253 / 112 / green)

> **Fix S48: CLOSED** (S48, 2026-11-18: branch `feature/member-address-active` — backend of the previous interrupted session completed and verified, frontend + tests + docs added; merged to `develop`).

**Dependencies**: none. **Estimate**: 1 session.

### AM10 — CSV export and table import

**Goal**: export the tables (books, members, loans) to single CSV files and import single CSVs for books and members.

**Design decisions (roles closed in S42: export/import for all authenticated roles)**:
- **Export** (all authenticated roles): `GET /api/export/books`, `GET /api/export/members`, `GET /api/export/loans` → `Content-Type: text/csv`, **UTF-8 with BOM** (Excel compatibility with accents), all rows (no pagination), streaming.
- **Import** (all roles; explicit confirmation in the UI): `POST /api/import/books`, `POST /api/import/members` (multipart `file`). **Atomic**: all rows or none; error → 400 with per-row detail ("Riga N: motivo" (Row N: reason)). The `id` column is ignored (new rows); dates ISO-8601; `status`/`active` case-insensitive.
- **Columns = canonical stable English names, untranslated** (identical round-trip in both UI languages):
  - books: `title, author, isbn, publishedDate, genre, language, copies, status, description, location` — `location` = composed string "Corridoio A · Scaffale 3"; on import: exact match, error row if the position does not exist
  - members: `firstName, lastName, email, active, registrationDate`
  - loans (export only): `bookId, memberId, checkoutDate, dueDate, returnDate, status`
- **UI**: toolbar in Books/Members/Loans — **Esporta CSV** (Export CSV) button (client-side blob download) on all 3 pages; **Importa CSV** (Import CSV) button (file input + confirmation dialog with row count, success/error toasts) **only on Books and Members**. it/en i18n.

- [x] **TAM10.1** (backend): export endpoints (3) + import (2) with row-by-row parsing and validation, streaming CSV response; springdoc `@Operation` + README ✅ S50
- [x] **TAM10.2** (frontend): Export/Import buttons, client-side download, import dialog with confirmation, toasts; it/en i18n ✅ S50
- [x] **TAM10.3**: tests (export: header + rows + BOM; import: valid file, invalid row → 400 with the row indicated and no data imported, empty file → 400, books round-trip; frontend: export triggers the download, import with/without an error outcome) + docs ✅ S50

**Acceptance criteria**
- [x] The 3 exports return UTF-8 CSV with a header and all rows, openable in Excel without encoding issues (S50: BOM `\uFEFF` + `text/csv;charset=UTF-8` + RFC-4180 escaping verified by tests)
- [x] Books/members CSV import working; invalid row → no data imported + message indicating the row (S50: atomic `@Transactional` import, 400 with "Riga N: motivo" (Row N: reason) and a maximum of 10 errors in the message)
- [x] `mvn verify` + `npm test` + green build (S50: `mvn verify` **284 tests** JaCoCo gate OK, `npm test` **124/124**, green build)

**Dependencies**: AM6, AM7 (the CSV columns include the new `description` and `location` fields). **Estimate**: 2 sessions.

> **Milestone AM10: CLOSED** (S50, 2026-11-18: resuming the interrupted session — the `CsvService`/`CsvController` backend was already written, the test fixes and the missing pieces were added: UTF-8 CSV export with BOM (all rows, sorted by ID, RFC-4180 escaping, attachment `books/members/loans-<data>.csv`) on `GET /api/export/books|members|loans`; atomic multipart import on `POST /api/import/books|members` (row-by-row validation, 400 "Riga N: motivo" (Row N: reason) with a maximum of 10 errors, `location` = exact match on the display, extra columns ignored, multipart 10 MB); `MissingServletRequestPartException` handler → 400; frontend: `CsvToolbar` (Export/Import CSV buttons, client-side download, import dialog with row count, toasts) on Books/Members/Loans (import only for Books and Members), `countCsvRows` + `apiText`/FormData in the `api.ts` wrapper, it/en i18n; types regenerated from the live `/v3/api-docs`; `mvn verify` green — **284 tests** (JaCoCo gate OK), `npm test` **124/124** + green build).

### AM11 — Database reset (Settings → Database)

**Goal**: the administrator can wipe all data from the Settings panel → Database tab, in a separate container, with an explicit warning; after the reset the only user is `admin`/`admin`.

**Design decisions (proposed in S42)**:
- `POST /api/admin/reset` (**ADMIN only**; 403 for the other roles, 401 without a token): `@Transactional` — deletes the business data in the order `loans → books → members → users`, then **recreates the `admin` user with the `admin` password** (new salt/hash, same logic as the `DataSeeder`) in the same transaction → immediately loggable. The configuration (files `data/amelilib-settings.json` / `data/amelilib-advanced.json`) is **outside** the business database and is not touched.
- **UI**: Database tab, separate **"Zona a rischio"** (Danger zone) container (red border): red **Reset database** button → warning dialog (lists what is deleted, including users) + **confirmation by typing "RESET"** → success toast. it/en i18n.

- [x] **TAM11.1** (backend): `POST /api/admin/reset` + springdoc `@Operation` + README (403 Operator documented) ✅ S55
- [x] **TAM11.2** (frontend): danger zone in the Database tab, dialog with "RESET" typing, toast; it/en i18n ✅ S55
- [x] **TAM11.3**: tests (reset → 200 + empty business tables + immediate `admin`/`admin` login; OPERATOR → 403; without a token → 401) + docs ✅ S56 (backend: `ResetApiIntegrationTest` 3 tests — 200 with counts + empty business tables + the only user `admin` + pre-reset tokens invalid + immediate `admin`/`admin` login, OPERATOR → 403, without a token → 401; frontend: `SettingsPage.test.tsx` +3 — danger zone, double confirmation (button disabled until "RESET" is typed), 200 → toast + dialog closed, error → toast + dialog open)

**Acceptance criteria**
- [x] After the reset: no book/member/loan/user left; `admin`/`admin` login works immediately (S56: `resetDaAdmin_200ETableBusinessVuoteEAdminSubitoLoggabile` — totalElements 0 on books/members/loans, the only user `admin`, pre-reset tokens → 401, immediate login OK; deleted users cannot authenticate)
- [x] The action requires double confirmation (dialog + typing) and only the ADMIN can see it and start it (S56: frontend — confirmation button disabled until "RESET" is typed, only in the Database tab reachable by ADMINs (`RequireAdmin` guard + 403 tested in S32/S34); backend — OPERATOR → 403, without a token → 401)
- [x] `mvn verify` + `npm test` + green build (S56: `mvn verify` **300 tests** JaCoCo gate OK, `npm test` **133/133**, green build)

> **Milestone AM11: CLOSED** (S56, 2026-11-19: TAM11.3 — `ResetApiIntegrationTest` (3 tests: 200 + counts + empty business tables + the only user `admin` immediately loggable + pre-reset tokens invalidated, OPERATOR → 403, without a token → 401) + danger zone UI tests (double confirmation with "RESET" typing, 200 → toast + dialog closed, error → toast + dialog open). **v2.1 phase: all AM6–AM12 tasks completed → release `v2.1.0` (S57: pom `2.1.0`, aligned Dockerfile/compose, tag `v2.1.0` on `develop`).**

**Dependencies**: AM5 (last, once the system is stable). **Estimate**: 1 session.

### AM12 — Configurable CSV delimiter (advanced settings)

**Goal**: the column delimiter character of the CSV export/import (today a hardcoded comma in `CsvService`) becomes configurable from the advanced settings, so that CSVs can be imported/exported with a different delimiter (e.g. `;`, common in Excel and localizations).

**Design decisions (to be validated at the start of the milestone)**:
- New `csvDelimiter` field in `GET/PUT /api/admin/advanced`: single character, excluding `"` and spaces/newlines (RFC-4180 quoting stays based on `"`); default `,` (backward-compatible: without the field the export does not change).
- `CsvService` uses the delimiter from the advanced settings for both the **export** (writer) and the **import** (parser) → the export→import round-trip always stays coherent within the same app.
- No change to `Content-Type`, BOM, attachment names or the import validation rules; the columns stay canonical.
- UI (Advanced tab, Admin only): CSV delimiter field (single-character input or select of `,`/`;`/tab); it/en i18n; types regenerated from `/v3/api-docs`.
- PUT: `csvDelimiter` optional (absent → unchanged, same pattern as `active`/user fields).

- [x] **TAM12.1** (backend): `csvDelimiter` in `AdvancedSettings` (default `,`) + validation (1 character, ≠ `"`/whitespace); `CsvService` export/import use the value from the advanced settings; springdoc `@Operation` + README ✅ S53
- [x] **TAM12.2** (frontend): Advanced tab — CSV delimiter field (comma/semicolon select + client-side single-character validation), it/en i18n, types regenerated ✅ S53
- [x] **TAM12.3**: tests (backend: PUT advanced settings with `;` → 200, export with `;`, import of a `;` file working, invalid delimiter → 400, default `,` when absent; frontend: field in the Advanced tab) + docs ✅ S53

**Acceptance criteria**
- [x] `PUT /api/admin/advanced` with a valid `csvDelimiter` (and with or without `loanDays`) → 200; invalid delimiter → 400 (S53: integration tests `adminSalvaCsvDelimiter_200EExportImportLoUsano` + `adminSalvaCsvDelimiterNonValido_400`)
- [x] With `csvDelimiter=";"`: the CSV exports use `;` and importing a `;` file works (atomic, same rules); without the field the format stays comma (existing exports unchanged) (S53: export→import round-trip with `;` in the unit tests)
- [x] `mvn verify` + `npm test` + green build (S53: `mvn verify` **297 tests** JaCoCo gate OK, `npm test` **130/130**, green build)

**Dependencies**: AM10. **Estimate**: 1 session.

> **Milestone AM12: CLOSED** (S53, 2026-11-18: `csvDelimiter` in `GET/PUT /api/admin/advanced` (default `,`; single character ≠ `"`/whitespace, 400 if invalid; absent in the PUT → unchanged), new `CsvConfigProvider` interface (same pattern as `LoanPeriodProvider`) implemented by `AdvancedSettingsService`; `CsvService` writer+parser use the configured delimiter (coherent export→import round-trip); frontend: comma/semicolon select in the Advanced tab (tab is excluded: the server rejects whitespace), it/en i18n, types regenerated from the live spec; `mvn verify` green — **297 tests** (JaCoCo gate OK), `npm test` **130/130** + green build).

> **v2.1 phase total: ~9 sessions (AM6 1 + AM7 2 + AM8 1 + AM9 1 + AM10 2 + AM11 1 + AM12 1), after the closure of AM5 (tag `v2.0.0`) → closure with the proposed `v2.1.0` tag.**

### FE11 — i18n: new languages (outside the roadmap, requested in S59)

**Goal**: extend the interface i18n from IT/EN to **8 languages**: French, Spanish, German, Chinese, Japanese, Arabic.

**Design decisions (S59)**:
- One JSON dictionary per language in `frontend/src/i18n/` (`fr.json`/`es.json`/`de.json`/`zh.json`/`ja.json`/`ar.json`), the same 391 keys as `it.json` (reference dictionary); completeness guaranteed by the `Record<Lang, Record<MessageKey, string>>` type (the tsc build fails if a key is missing).
- `Lang` with 8 values and `LANGS` with 8 entries in `index.tsx` with native endonyms (Italiano/English/Français/Español/Deutsch/中文/日本語/العربية); `getStoredLang` validates the value persisted in `lib-lang` against `LANGS`.
- `fmtDate` locale-aware for all languages (`LOCALES`: `it-IT`, `en-GB`, `fr-FR`, `es-ES`, `de-DE`, `zh-CN`, `ja-JP`, `ar-u-nu-latn` — Arabic uses Latin numerals for consistency with the other UI languages).
- No API change; the topbar selector is unchanged in code (it expands on its own with `LANGS`). **The RTL layout for Arabic is not implemented** (optional follow-up).

- [x] **TFE11.1**: 6 new dictionaries (391 keys each, aligned on `it.json`) ✅ S59
- [x] **TFE11.2**: `index.tsx` (`Lang`, `LANGS`, `DICTS`, `getStoredLang`), `format.ts` (`LOCALES` map), `SettingsPage.tsx` (`lang: Lang` prop) ✅ S59
- [x] **TFE11.3**: tests (fr/de selector, `ja` persistence, `getStoredLang` with an invalid value, `translate` in 8 languages, fr/es/de/zh/ja/ar date locales) + README/AGENTS/PROGRESS docs ✅ S59

**Acceptance criteria**
- [x] UI available in all 8 languages with working selector and persistence; `npm test` **137/137** green + `npm run build` green (S59)

> **Milestone FE11: CLOSED** (S59, 2026-11-19: 8 UI languages (IT/EN/FR/ES/DE/中文/日本語/العربية) — 6 new dictionaries (391 keys each), `Lang`/`LANGS`/`getStoredLang` updated, `fmtDate` locale-aware for all languages (Arabic with Latin numerals); `npm test` **137/137** + green build; no API change; branch `features/implementazione_fe11`. **Note**: Arabic RTL layout not implemented (optional follow-up).

**Dependencies**: FE10. **Estimate**: 1 session (actual: 1).

### FE12 — i18n: new languages (outside the roadmap, requested in S60)

**Goal**: extend the interface i18n from 8 to **10 languages**: Russian, Persian.

**Design decisions (S60)**:
- One JSON dictionary per language in `frontend/src/i18n/` (`ru.json`/`fa.json`), the same 391 keys as `it.json` (reference dictionary); completeness guaranteed by the `Record<Lang, Record<MessageKey, string>>` type (the tsc build fails if a key is missing).
- `Lang` with 10 values and `LANGS` with 10 entries in `index.tsx` with native endonyms (…/Русский/فارسی); `getStoredLang` validates the value persisted in `lib-lang` against `LANGS`.
- `fmtDate` locale-aware for all languages (`LOCALES` added: `ru-RU` → `gg.mm.aaaa`; `fa-IR-u-ca-gregory-nu-latn` → `aaaa/mm/gg` with the Gregorian calendar — the Persian locale default is the Jalali calendar — and Latin numerals for consistency with Arabic).
- No API change; the topbar selector is unchanged in code (it expands on its own with `LANGS`). **The RTL layout for Arabic/Persian is not implemented** (optional follow-up).

- [x] **TFE12.1**: 2 new dictionaries `ru.json`/`fa.json` (391 keys each, aligned on `it.json`) ✅ S60
- [x] **TFE12.2**: `index.tsx` (`Lang`, `LANGS`, `DICTS`, `getStoredLang`), `format.ts` (`LOCALES` map) ✅ S60
- [x] **TFE12.3**: tests (`ru` selector, `fa` persistence, `getStoredLang` with the `ru` value, `translate` in 10 languages, `ru`/`fa` date locales) + README/AGENTS/PROGRESS docs ✅ S60

**Acceptance criteria**
- [x] UI available in all 10 languages with working selector and persistence; `npm test` **139/139** green + `npm run build` green (S60)

> **Milestone FE12: CLOSED** (S60, 2026-11-19: 10 UI languages (IT/EN/FR/ES/DE/中文/日本語/العربية/Русский/فارسی) — 2 new dictionaries (391 keys each), `Lang`/`LANGS`/`getStoredLang` updated, `fmtDate` locale-aware (Russian `gg.mm.aaaa`, Persian Gregorian calendar + Latin numerals `aaaa/mm/gg`); `npm test` **139/139** + green build; no API change; branch `features/implementazione_fe12`. **Note**: Arabic/Persian RTL layout not implemented (optional follow-up).

**Dependencies**: FE11. **Estimate**: 1 session (actual: 1).

### AM13 — App identity: configurable name, slogan and logo (outside the roadmap, requested in S61)

**Goal**: after login the sidebar shows the app **name** and **slogan** under the logo, configurable in Settings → Advanced (defaults `Amelielib` / `la libreria di amelie`), and allows **changing the logo with a PNG**. The residual `spring-controller` name in `frontend/package.json` is renamed to `amelilib-frontend`.

**Design decisions (S61)**:
- The brand stays in the advanced settings (`data/amelilib-advanced.json`, outside the business DB): `appName`/`appTagline` (absent in the PUT → unchanged; validated by the service: not empty, max 100/200 characters) and `logo` (data URL, **PNG** only, max 256 KB after decoding — same limit as the AV1 avatar).
- **`GET /api/brand`** (all authenticated roles, NOT `/api/admin/**`) returns `{name, tagline, logo}` with the defaults applied server-side: the sidebar uses it after login (the endpoint requires authentication, so the login screen stays with the usual i18n identity).
- **`DELETE /api/admin/advanced/logo`** (ADMIN only) removes the logo (idempotent 204, like `DELETE /api/auth/avatar`); the other fields remain unchanged.
- Frontend: `useBrand()` (query `['brand']`) in the sidebar (logo `<img>` if configured, otherwise the default icon; name/slogan with the `Amelielib`/`la libreria di amelie` fallback during loading); Advanced tab: app name/tagline fields + PNG upload (client-side PNG + 256 KB validation) + Remove logo button; `useSaveAdvanced`/`useRemoveLogo` also invalidate the `['brand']` query. The `common.brand`/`common.brandTagline` i18n keys are removed (replaced by the dynamic data); +9 `settings.adv.*` keys for the 10 languages (398 keys/dictionary).

- [x] **TAM13.1**: backend — `AdvancedSettingsService` (`appName`/`appTagline`/`logo`/`removeLogo`/`brand()`, defaults `Amelielib`/`la libreria di amelie`, `MAX_LOGO_BYTES` 256 KB, `isValidLogo`), `AdvancedSettingsRequest`/`Response` DTOs + `BrandResponse`, `BrandController` (`GET /api/brand`), `AdvancedController` (`DELETE /api/admin/advanced/logo`), springdoc spec updated ✅ S61
- [x] **TAM13.2**: tests — `AdvancedSettingsServiceTest` (+7: brand defaults, round-trip, preservation, name/slogan/logo validations, removeLogo) + `BrandApiIntegrationTest` (+4: 401 without a token, 200 defaults, 200 for OPERATOR, idempotent logo removal) + `AdvancedApiIntegrationTest` (+1: invalid logo 400; brand assertions in the defaults) ✅ S61
- [x] **TAM13.3**: frontend — dynamic sidebar brand, `use-brand.ts`/`useRemoveLogo`, Advanced tab (name/slogan/PNG logo + removal), 10-language i18n, `frontend/package.json` → `amelilib-frontend`, types regenerated from `/v3/api-docs` (temporary in-memory instance :8090), tests (+7: sidebar brand ×2, Advanced ×5) + README/AGENTS/MILESTONES/PROGRESS docs ✅ S61

**Acceptance criteria**
- [x] Sidebar shows `Amelielib` / `la libreria di amelie` by default and reflects the name/slogan/logo saved in Settings → Advanced (all roles); PNG upload max 256 KB with removal; non-PNG/oversize logo → 400; `mvn verify` **315 green tests** (JaCoCo gate OK), `npm test` **146/146** + green build (S61)

> **Milestone AM13: CLOSED** (S61, 2026-11-20: `appName`/`appTagline`/`logo` in `GET/PUT /api/admin/advanced` (defaults `Amelielib` / `la libreria di amelie`; logo data URL PNG max 256 KB), `DELETE /api/admin/advanced/logo`, `GET /api/brand` (all authenticated roles); sidebar with dynamic logo/name/slogan, Advanced tab with name/slogan + PNG logo upload/removal, 10-language i18n (398 keys/dictionary), `name` in `frontend/package.json` → `amelilib-frontend`; `mvn verify` **315 green tests** + `npm test` **146/146** + green build; branch `features/implementazione_am13`).

**Dependencies**: AM4 (advanced settings), AV1 (data URL pattern). **Estimate**: 1 session (actual: 1).

---

### AM14 — App identity on the login screen (outside the roadmap, requested in S62)

**Goal**: the custom logo and the app name configured in Settings → Advanced (AM13) are also visible on the **login screen**, before entering the app.

**Design decisions (S62)**:
- **`GET /api/brand` becomes public** (no token): the brand contains no sensitive data (app name/slogan/logo, already exposed in the sidebar) and the login screen shows it before authentication. `AuthFilter` whitelist: `/api/auth/login` + `/api/brand`.
- Frontend: `LoginPage` uses the existing `useBrand()` hook (the `api()` wrapper attaches `Authorization` only if there is a session): the custom logo as an `<img>` (otherwise the default icon) and the `brand.name` title with the `t('login.title')` fallback during loading/on error; the subtitle stays the i18n string "Accedi per continuare" (Log in to continue).
- No new endpoint and no schema change: only the description of `GET /api/brand` changes in the springdoc spec (frontend types regenerated).

- [x] **TAM14.1**: backend — `AuthFilter` (`/api/brand` whitelist), `BrandController` javadoc/springdoc description updated ✅ S62
- [x] **TAM14.2**: tests — `BrandApiIntegrationTest` (the 401 without a token test replaced by `brandSenzaToken_200Pubblico`) ✅ S62
- [x] **TAM14.3**: frontend — `LoginPage` with dynamic logo/name, tests (+2: custom logo, default icon fallback) + README/AGENTS/MILESTONES/PROGRESS docs ✅ S62

**Acceptance criteria**
- [x] Custom logo (Settings → Advanced) and the configured name visible on the login screen before entering; `mvn test` **315 green tests**, `npm test` **148/148** + green build (S62)

> **Milestone AM14: CLOSED** (S62, 2026-11-20: `GET /api/brand` public (no token) — the login screen shows the custom logo (or the default icon) and the configured app name; backend **315 tests** + frontend **148 tests** green, green build; branch `features/implementazione_am14`).

**Dependencies**: AM13 (app identity). **Estimate**: 1 session (actual: 1).

---

### UX1 — UX improvements: Advanced tab + ESCI entry in the sidebar (outside the roadmap, requested in S63)

**Goal**: improve SPA usability — (1) reorganize the Settings → Advanced form into container sections with the Salva (Save) button at the bottom, (2) turn the **Esci** (Exit) button in the sidebar footer into a menu entry with an icon under the Impostazioni (Settings) entry.

**Design decisions (S63)**:
- **Advanced tab**: two container sections — **Prestiti e CSV** (Loans and CSV) (default loan duration + CSV column delimiter) and **Identità dell'app** (App identity) (name, slogan, logo) — with a single **Salva** (Save) button at the bottom of the page that validates and submits all fields (before, the button was in the middle of the form, in front of the identity fields that the PUT already included).
- **ESCI**: a `<button>` in the user area of the sidebar (under Impostazioni (Settings), same style as the secondary entries: log-out icon + label; icon only when `side` is not extended), removed from the footer, which keeps avatar/username/role. It is not added to `NAV_ITEMS`/`MobileNav`: it is an action, not a route.
- i18n: 2 new keys `settings.adv.section.loansCsv`/`settings.adv.section.identity` in all 10 languages (400 keys/dictionary); the ESCI label reuses the existing `common.logout` key.
- No API change.

- [x] **TUX1.1**: frontend — `SettingsPage.tsx` `AdvancedTab` in 2 container sections + a single Salva (Save) at the bottom, i18n ×10 ✅ S63
- [x] **TUX1.2**: frontend — `IconLogout` in `icons.tsx` + `LogoutRow` in `sidebar.tsx` under Impostazioni (Settings), button removed from the footer ✅ S63
- [x] **TUX1.3**: tests + docs — +3 frontend tests (Advanced sections; ESCI rendered in the user area; click → `POST /api/auth/logout`), README/AGENTS/MILESTONES/PROGRESS aligned ✅ S63

**Acceptance criteria**
- [x] Advanced form organized into sections with Salva (Save) at the bottom; ESCI menu entry with an icon under Impostazioni (Settings); `npm test` **151/151** + green build (S63)

> **Milestone UX1: CLOSED** (S63, 2026-11-20: frontend-only work, no API change; frontend **151 green tests**, green build; branch `features/implementazione_ux1`).

**Dependencies**: none. **Estimate**: 1 session (actual: 1).

---

### UX1b — User menu in the topbar: mobile logout (outside the roadmap, requested in S64)

**Goal**: provide an access point to the **logout in the mobile/compact version** — below 861px the sidebar footer (where UX1 put the Esci (Exit) entry) is not visible and the bottom bar contains only routes.

**Design decisions (S64)**:
- **User menu from the avatar in the topbar** (option chosen by the user among topbar/bottom bar/profile): the `h-8 w-8` avatar (`Avatar` component, AV1) as trigger, visible only below the extended sidebar (`side:hidden` — above 861px the sidebar footer already shows the user + Esci (Exit), no duplication).
- The menu (`Popover`) shows username/role (like the footer) + **Profilo** (Profile), **Impostazioni** (Settings) (ADMIN only) and **Esci** (Exit) rows (separated by a line, same style as the sidebar secondary entries).
- `popover.tsx`: new `direction: 'up' | 'down'` prop — default `'up'` (AM8 behavior unchanged); `'down'` for top triggers, where opening upward would go outside the viewport.
- No new i18n keys: `nav.profile`, `nav.settings`, `common.logout`, `common.menu` reused.

- [x] **TUX1b.1**: frontend — `topbar.tsx` user menu from the avatar (Profile/Settings/Exit) + `popover.tsx` `direction` prop ✅ S64
- [x] **TUX1b.2**: tests + docs — new `topbar.test.tsx` (+3: complete ADMIN menu, OPERATOR without Settings, Exit click → `POST /api/auth/logout`), README/AGENTS/MILESTONES/PROGRESS aligned ✅ S64

**Acceptance criteria**
- [x] Logout reachable in the mobile version via the topbar menu; `npm test` **154/154** + green build (S64)

> **Milestone UX1b: CLOSED** (S64, 2026-11-20: frontend-only, no API change; frontend **154 green tests**, green build; branch `features/implementazione_ux1b`).

**Dependencies**: UX1 (Esci (Exit) entry in the sidebar), AV1 (avatar). **Estimate**: 1 session (actual: 1).

---

### UX2 — Login (language, no hint, author) + Guida (Guide) + embedded Swagger browser (outside the roadmap, requested in S65)

**Goal**: five UX requests (S65): (1) an embedded browser in the frontend for the Swagger UI, entry from Settings → Advanced; (2) a **Guida** (Guide) entry in the bar next to Profile/Settings showing the documentation in `docs/` (copied into the Docker image); (3) the name **Emanuele Paiano** as the project author; (4) removing the "utente di default admin/admin" (default user admin/admin) notice from the login screen; (5) the language dropdown also on the login screen.

**Design decisions (S65)**:
- **Guida** (Guide): `NavItem` in the user area of the sidebar (`IconHelp` icon, `to: /guida`, visible to all roles) + `MenuRow` in the topbar user menu (mobile). New `GuidePage` on the `/guida` route (protected) framing the documentation in an iframe on `/docs/index.html`. The documentation moves from `docs/` (root) to **`frontend/public/docs`** — Vite copies it into `dist/`, so it ends up packaged in the jar and the Docker image (served by the container on `/docs/index.html`; single source of truth).
- **Swagger**: new "Documentazione API" (API documentation) section in the **Avanzate** (Advanced) tab of Settings with a toggle button that opens/closes an iframe on `/swagger-ui.html` (same origin in production; Vite proxy `/swagger-ui` → `:8080` in dev).
- **Login**: the default-credentials hint removed (the `admin`/`admin` user is still created by the API seed, but no longer shown on screen); the existing `LanguageSelect` (FE10) added to the login card + signature line "Progetto di Emanuele Paiano" (Project by Emanuele Paiano). The author is also cited in `README.md` (header), `frontend/package.json` (`author`) and `pom.xml` (`developers`).
- i18n: +6 keys × 10 languages (`nav.guide`, `settings.adv.section.docs`, `settings.adv.docsHint`, `settings.adv.docsOpen`, `settings.adv.docsClose`, `login.author`), `login.defaultHint` removed → **405 keys/dictionary**.

- [x] **TUX2.1**: frontend — login: default-credentials hint removed, language selector + author signature (Emanuele Paiano) added; i18n ×10; author in README/package.json/pom.xml ✅ S65
- [x] **TUX2.2**: frontend — Guida (Guide): entry in the topbar (user menu) + sidebar user area, `/guida` route with `GuidePage` (documentation iframe), `docs/` → `frontend/public/docs` (packaged into dist → jar → Docker image) ✅ S65
- [x] **TUX2.3**: frontend — embedded Swagger browser in Settings → Advanced (iframe `/swagger-ui.html`) + Vite proxy for development ✅ S65
- [x] **TUX2.4**: tests + docs — +4 tests (new `GuidePage`, sidebar, topbar, settings), README/AGENTS/MILESTONES/PROGRESS aligned ✅ S65
- [x] **TUX2.5 (S69/UX2d)**: user follow-up — removed the "API v1.0.0 · springdoc" text from the sidebar footer; the Swagger button in Advanced opens `/swagger-ui.html` in a **new tab** (`window.open`, target `_blank`) instead of the inline iframe (`swaggerOpen` state and iframe removed; i18n: −2 keys `common.apiVersion`/`settings.adv.docsClose` → **409 keys/dictionary**) ✅ S69

**Acceptance criteria**
- [x] `npm test` **158/158** + green build; documentation present in `dist/docs` (and therefore in the Docker image) (S65)

> **Milestone UX2: CLOSED** (S65, 2026-11-21: frontend-only, no API change; frontend **158 green tests**, green build; branch `features/implementazione_ux2`).

**Dependencies**: UX1/UX1b (menu structure), FE10 (i18n + `LanguageSelect`). **Estimate**: 1 session (actual: 1).

---

### UX3 — Member/book information popups in Loans (outside the roadmap, requested in S67)

**Goal**: in the Loans table, clicking a **member's name** opens a popup with the member's **personal details and address**; clicking a **book's title** opens a popup with the **book's information**.

**Design decisions (S67)**:
- **`memberId` in `LoanResponse`** (backend, new backward-compatible field): the loans enrichment already exposes `bookTitle`/`memberName`; with `memberId` the popup can call `GET /api/members/{id}` (`bookId` was already there for the books). `@Operation` and README updated.
- **Lazy fetching of the details**: new `useBookDetail(id)` (`use-books.ts`) and `useMemberDetail(id)` (`use-members.ts`) hooks — TanStack Query enabled only while the popup is open, `staleTime` 30 s (reopening the same row does not refetch).
- **`LoansPage`**: the book title and the member name become buttons (dashed underline, `aria-label` for the screen reader) that open two label/value `DetailGrid` `Dialog`s: book (author, ISBN, genre, language, publication date, available/total copies, status, position, description) and member (**Contatti** (Contacts) section: email, phone, status, registration date + **Indirizzo di domicilio** (Address) section: street, ZIP, city, province — fallback "Indirizzo non registrato" (Address not registered)).
- i18n: +7 keys × 10 languages (`loans.detailBookTitle`, `loans.detailMemberTitle`, `loans.detailContacts`, `loans.detailAddressTitle`, `loans.detailNoAddress`, `loans.detailBookAria`, `loans.detailMemberAria`) → **412 keys/dictionary**.

- [x] **TUX3.1**: backend — `memberId` in `LoanResponse` + enrichment + `@Operation`/README updated ✅ S67
- [x] **TUX3.2**: frontend — `useBookDetail`/`useMemberDetail` + clickable title/name in `LoansPage` + 2 popups (book information, member contacts + address) + i18n ×10 + regenerated types ✅ S67
- [x] **TUX3.3**: tests + docs — +3 `LoansPage` tests (book popup, member popup, no-address fallback), `memberId` assertions in the backend enrichment tests, README/AGENTS/MILESTONES/PROGRESS aligned ✅ S67

**Acceptance criteria**
- [x] `mvn test` **315/315** + `npm test` **161/161** + green build; `memberId` verified on the live API (S67)

> **Milestone UX3: CLOSED** (S67, 2026-11-22: small backend change (new `memberId` field in `LoanResponse`) + frontend popups; branch `features/implementazione_ux3`).

**Dependencies**: AM8 (loans enrichment), FE10 (i18n), FE9 (auth). **Estimate**: 1 session (actual: 1).

---

## v2.2 phase — "Agent-ready" (planned in S71, 2026-11-29)

**Phase goal**: make Amelielib **agent-ready** — external AI agents can operate the app through **MCP tools** (AG1), the module is **optional and can be disabled from Settings → Advanced** (AG2), and the app itself offers an **in-app AI chat assistant** backed by a configurable **OpenAI-compatible LLM provider** (local: Ollama/LM Studio/vLLM; cloud: OpenAI, etc.) (AG3). A thin **CLI** is an optional complement (AG4). Everything is disabled by default; the REST API v1.0.0 is not modified.

**Cross-phase design decisions (S71)**:
- **MCP, not CLI, is the primary agent interface**: MCP exposes structured tools (JSON schema, discovery, input validation) to any MCP-compatible client; the CLI (AG4) is a secondary convenience for humans and shell automation.
- **The inference engine is a client-side concern**: the MCP server is model-agnostic — agents can use local engines (Ollama, LM Studio, vLLM — all OpenAI-compatible) or cloud providers without any change to the app.
- **Dependency**: the official **MCP Java SDK** (`io.modelcontextprotocol:mcp`) — not Spring AI (its MCP starter requires Boot 3.4+; the app stays on 3.2.5).
- **Transport**: **Streamable HTTP** on the same port, endpoint `POST /mcp` (same origin, zero CORS, single Docker service).
- **Feature flag**: `amelilib.agent.enabled` (default `false`) — property + field in `data/amelilib-advanced.json` (AM3/AM4 pattern); when disabled, `/mcp` returns **404** at runtime (no restart needed).
- **Auth/roles**: MCP requests require the same `Authorization: Bearer <token>` (FE9); the role guard (AM2) applies to tools. v1 toolset = business tools (books/members/loans/locations) for both roles; admin tools (users/settings/backup/reset) are not exposed in v1.
- **Tools call the service layer directly** (constructor injection) — no new REST endpoints, no spec changes; responses reuse existing DTOs.
- **LLM provider abstraction (AG3)**: `LlmProvider` interface with a single `OpenAiCompatibleProvider` implementation (`baseUrl` + `apiKey` + `model` from advanced settings — covers OpenAI cloud, Ollama, LM Studio, vLLM, Groq, OpenRouter). The API key is stored server-side only and **masked** in `GET /api/admin/advanced` (AM3 pattern).
- **PII note**: when a cloud provider is configured, member data (email, phone, address) is sent to the provider; the default is "no provider configured" (assistant disabled). Documented in the README.

### AG1 — MCP server core (embedded, optional)

**Goal**: embed an MCP server in the Spring Boot app that exposes the app's business operations as MCP tools; disabled by default, enabled via `amelilib.agent.enabled`.

- [x] **TAG1.1** (S72): MCP server core — `pom.xml` (`io.modelcontextprotocol.sdk:mcp` 2.2.0 + `jackson-annotations` 2.22); `AgentEnabledProvider` + `AgentEnabledPropertyProvider` (`amelilib.agent.enabled`, default off); `McpAccessFilter` (404 when disabled, 401 without a valid token); `McpServerConfig` (Streamable HTTP servlet on `POST /mcp`); business tools for books/members/loans (15 tools: `list_books`/`get_book`/`create_book`/`update_book`/`delete_book`, `list_members`/`get_member`/`create_member`/`update_member`/`delete_member`, `list_loans`/`get_loan`/`checkout_book`/`return_loan`/`extend_loan`); integration tests (`initialize`/`tools/list`/`tools/call`, checkout via tools, 404 when disabled, 401 without token).
- [x] **TAG1.2** (S73): locations tools (`list_locations`/`get_location`/`create_location`/`update_location`/`delete_location`); MCP **resource** `openapi://amelilib/v3/api-docs` exposing the OpenAPI spec (same content as `GET /v3/api-docs`, via `OpenApiSpecProvider`) so agents can self-document; server info (name from brand settings AM13, version from `amelilib.version`); full checkout→return cycle via tools; docs polish (README/AGENTS aligned).

**Acceptance criteria**
- [x] With `amelilib.agent.enabled=true`: `POST /mcp` answers `initialize`, `tools/list` returns the business tools, `tools/call` executes them (checkout verified)
- [x] When disabled (default): `POST /mcp` → **404**
- [x] REST API v1.0.0 unchanged (springdoc spec identical); full checkout→return E2E via tools; `mvn verify` green (JaCoCo gate ≥ 80% on services)

> **Milestone AG1: CLOSED** (S72–S73, merged into `develop` in S74 — commit `d016b15`: 20 MCP tools, OpenAPI MCP resource, server info from brand settings; `mvn verify` green — 325 tests, JaCoCo gate OK).

**Dependencies**: none (uses existing services/auth). **Estimate**: 2 sessions.

### AG2 — Agent toggle in Settings → Advanced + docs

**Goal**: enable/disable the agent module from Settings → Advanced (ADMIN only), with i18n (10 languages) and documentation.

**Design decisions (S71)**:
- New field **`agentEnabled`** (boolean, default `false`) in `data/amelilib-advanced.json` — `GET/PUT /api/admin/advanced` (optional field, absent → unchanged, AM4 pattern); springdoc updated.
- **Runtime toggle**: the MCP filter reads the flag from `AdvancedSettingsService` (in memory) → 404 when off, no restart needed.
- **Priority (S74, confirmed with the user)**: **env > file > property** (consistent with the AM3 pattern) — the environment variable `AMELIB_AGENT_ENABLED` (e.g. in `docker-compose.yml`) overrides the UI toggle; the default in `application.properties` is `false`. The UI toggle is the normal user-facing mechanism; the env var is a deployment-level override.
- Frontend: new **Agent** section in the Advanced tab: toggle switch + hint with the endpoint (`http://<host>:8080/mcp`) and a short description; ADMIN only.
- i18n: +N keys × 10 languages.

- [x] **TAG2.1**: backend — `agentEnabled` in the advanced settings (service + DTO + endpoint), runtime check in the MCP filter, springdoc `@Operation` updated.
- [x] **TAG2.2**: frontend — Agent section in the Advanced tab (toggle + endpoint hint), i18n ×10, tests.
- [x] **TAG2.3**: docs — README (new "Agent-ready (MCP)" section), AGENTS.md, MILESTONES/PROGRESS aligned.

**Acceptance criteria**
- [x] Toggle on → `/mcp` reachable; toggle off → **404** (no restart)
- [x] `mvn verify` + `npm test` + green build

**Dependencies**: AG1. **Estimate**: 1 session.

### AG3 — In-app AI chat assistant (OpenAI-compatible provider)

**Goal**: an optional in-app AI assistant (chat) that answers questions about the library and performs actions (e.g. "check out book X to member Y"), backed by a configurable OpenAI-compatible LLM provider (local or cloud).

**Design decisions (S71)**:
- **`LlmProvider`** interface in `agent/` + **`OpenAiCompatibleProvider`** implementation (Spring `RestClient`): `baseUrl` + `apiKey` + `model` from the advanced settings (`llmBaseUrl`/`llmApiKey`/`llmModel`, all optional — absent → assistant disabled). Covers OpenAI cloud, Ollama (`http://localhost:11434/v1`), LM Studio (`http://localhost:1234/v1`), vLLM, Groq, OpenRouter.
- **Assistant = LLM + tools**: reuses the AG1 tool definitions via the OpenAI-compatible `tools` parameter (function calling) — the model picks the tools, the app executes them against the services and feeds the results back (bounded loop, max 5 iterations). No new business endpoints.
- **Endpoint**: `POST /api/assistant/chat` (all authenticated roles; the role guard applies to the tools the model can call) — body `message` (+ optional `conversationId` for multi-turn); response `reply` + `actions` (list of executed tool calls, for transparency).
- **Security**: `llmApiKey` server-side only, masked in `GET /api/admin/advanced` (AM3 pattern), never exposed to the SPA; LLM call timeout (60 s) → 504 with a clear message.
- **PII**: documented in the README — with a cloud provider, data leaves the machine; default = no provider (disabled).
- Frontend: new **Assistant** page `#/assistente` (chat UI: message list, input, action badges), visible to all roles; when no provider is configured, shows a hint pointing to Settings → Advanced. i18n ×10.

- [x] **TAG3.1** (S76): backend — `LlmProvider` + `OpenAiCompatibleProvider`, `llmBaseUrl`/`llmApiKey`/`llmModel` in the advanced settings (masked key), `AssistantService` (chat loop with tool execution, max iterations, timeout), `AssistantController` (`POST /api/assistant/chat`), springdoc.
- [x] **TAG3.2** (S76): frontend — Assistant page (chat UI) + `use-assistant.ts` hook, i18n ×10, tests.
- [x] **TAG3.3** (S77): tests + docs — `OpenAiCompatibleProviderTest` (mocked OpenAI-compatible HTTP server, tool-call round trip, error mapping 502/504), `AssistantServiceTest` (no provider → 503, max iterations, provider error → 502/504, multi-turn history), `AssistantApiIntegrationTest` (401/503/502, full tool round trip, masked key); README/AGENTS aligned.

**Acceptance criteria**
- [x] With a provider configured: the chat answers questions and executes actions, listing the executed actions (verified against a mocked OpenAI-compatible HTTP server — full tool-call round trip in `AssistantApiIntegrationTest`; no live Ollama in the session)
- [x] Without a provider: `POST /api/assistant/chat` → **503** "no provider configured"; the UI shows the hint
- [x] The API key is never exposed (masked in GET, absent from the SPA)
- [x] `mvn verify` + `npm test` + green build

**Dependencies**: AG1 (tool definitions), AG2 (settings pattern). **Estimate**: 2 sessions.

### AG4 — CLI (optional)

**Goal**: a thin CLI (`amelilib`) wrapping the REST API for humans and shell automation. **Optional milestone — can be skipped without affecting the phase.**

**Design decisions (S71)**: picocli-based Java CLI (separate small module or a second jar), commands mirroring the main endpoints (`books list/add/update/delete`, `members …`, `loans checkout/return/extend`, `locations …`); token from the `AMELIB_TOKEN` env var or a config file; JSON output (machine-readable) + optional table output.

- [x] **TAG4.1** (S78): CLI scaffold (picocli, config/token handling, HTTP client).
- [x] **TAG4.2** (S78): commands for books/members/loans/locations.
- [x] **TAG4.3** (S79): packaging (fat jar `amelilib-cli`) + README section.

**Acceptance criteria**
- [x] The CLI works against a running instance (login token + a full checkout→return cycle)
- [x] Documented in the README

**Dependencies**: none (REST API). **Estimate**: 1-2 sessions.

---

## v2.3 phase "Notifications & Streaming" (planned in S82)

**Phase goal**: two capability areas on top of the v2.2 base:
1. **Email notifications** — SMTP settings (host/port/username/password/from/TLS) configurable from Settings → Advanced (ADMIN, password masked, no restart), a `MailService` that sends emails to members, and a **manual notification client** in the SPA with **customizable email templates** (overdue loans, generic message), preview and send with per-member results.
2. **AI assistant streaming** — the assistant reply is streamed token-by-token (typewriter / ChatGPT style) over Server-Sent Events, while the existing blocking endpoint stays unchanged for backward compatibility (CLI, agents, tests).

**Design decisions (S82)**:
- **Emails are manual only**: no scheduler/cron in this phase (automatic overdue reminders are a future option). The operator triggers the send from the SPA.
- **SMTP settings live in the advanced settings** (`data/amelilib-advanced.json`): `smtpHost`, `smtpPort` (default 587), `smtpUsername`, `smtpPassword` (server-side only, masked `••••••` in GET, empty → unchanged — AM3 pattern), `smtpFrom`, `smtpFromName` (optional), `smtpUseTls` (default true). The mail session is built **on demand** from the settings (no restart, AG2 pattern).
- **Templates are stored in `data/amelilib-templates.json`** (separate from settings — they are content, not configuration), seeded with two defaults on first start: `overdue` (overdue loans) and `generic` (free message). Templates are plain text with `{{placeholders}}`: `{{firstName}}`, `{{lastName}}`, `{{email}}`, `{{appName}}`, `{{appTagline}}`, `{{date}}`, `{{loanCount}}`, `{{overdueBooks}}` (overdue template only). Unknown placeholders are left as-is.
- **Roles**: all notification endpoints are **ADMIN only** (sending emails is an administrative operation).
- **Streaming**: new endpoint `POST /api/assistant/chat/stream` → `text/event-stream` (SSE). Events: `token` (text chunk), `action` (tool executed), `done` (conversationId + actions), `error` (503/502/504 mid-stream). Pre-stream failures (no provider) return the usual JSON error before the stream starts. The blocking `POST /api/assistant/chat` is unchanged.

### NS1 — SMTP settings + mail service (backend)

**Goal**: the app can send emails through a configurable SMTP server; the settings are in Advanced settings (ADMIN), the password is masked, no restart required.

- [x] **TNS1.1**: `spring-boot-starter-mail` in `pom.xml`; SMTP fields in `AdvancedSettings`/request/response records (validation: port 1–65535, `smtpFrom` valid email, `smtpPassword` masked in GET, empty → unchanged) — **S83**
- [x] **TNS1.2**: `MailService` (on-demand `Session` from advanced settings; `send(to, subject, body)`; `MailNotConfiguredException` 503 / `MailSendException` 502 + handlers in `GlobalExceptionHandler`) + `POST /api/admin/notifications/test` (ADMIN, body `to`) + springdoc — **S83**
- [x] **TNS1.3**: tests — fake SMTP server in test scope (GreenMail 2.1.15, test scope only), `MailServiceTest` (send OK, fromName, SMTP auth, not configured → 503, transport failure → 502, `MailConfig` branches), `NotificationsTestApiIntegrationTest` (401/403/503/502/200 + masked password) — **S84**

**Acceptance criteria**
- [x] SMTP configured via `PUT /api/admin/advanced` → the test email is actually sent (verified against the fake SMTP server)
- [x] `smtpPassword` is never exposed (masked in GET, absent from the SPA)
- [x] `mvn verify` green (JaCoCo gate OK)

**Dependencies**: none (AM4 settings pattern). **Estimate**: 1 session.

### NS2 — Email templates + send/preview endpoints (backend)

**Goal**: customizable email templates with placeholders; preview (render without sending) and send to selected members; a convenience send for members with overdue loans.

- [x] **TNS2.1**: template storage `data/amelilib-templates.json` (seeded with `overdue` + `generic` on first start) + `GET /api/notifications/templates` + `PUT /api/notifications/templates/{id}` (customize subject/body; 404 unknown id; `id` immutable) + springdoc
- [x] **TNS2.2**: rendering engine (placeholder substitution per member + their overdue loans) + `POST /api/notifications/preview` (body `templateId` + `memberId` → `{subject, body}`, no send)
- [x] **TNS2.3**: `POST /api/notifications/send` — body `{templateId, recipients: {kind: "OVERDUE" | "MEMBERS", memberIds: [...]}, subject?, body?}` → `{sent, failed, skipped, details: [{memberId, email, status: SENT|FAILED|NO_EMAIL, error?}]}`; `kind=OVERDUE` → all members with at least one overdue PENDING loan; members without email → `skipped`; tests (fake SMTP: sent/failed/no-email; preview does not send)

**Acceptance criteria**
- [x] The preview renders the placeholders for the selected member without sending anything
- [x] A send with `kind=OVERDUE` emails exactly the members with overdue loans; per-member results in the response
- [x] Templates are customizable via PUT; defaults are seeded on first start
- [x] `mvn verify` green

**Dependencies**: NS1. **Estimate**: 1-2 sessions.

### NS3 — Notifications page in the SPA (frontend)

**Goal**: manual notification client: SMTP status + test email, template editor, recipient selection, preview, send with results.

**Design decisions (S82)**:
- New page `#/notifiche` (Notifications), **ADMIN only** (route guard + sidebar entry, same pattern as Settings).
- Page layout: **SMTP status** card (configured host:port/from or "not configured" + "Send test email" button with recipient input) · **Template** section (select overdue/generic, subject + body editor with placeholder hints, save) · **Recipients** section (radio "Members with overdue loans" / "Specific members" multi-select) · **Preview** button → dialog with the rendered subject/body · **Send** button → confirmation → results summary (sent/failed/skipped + per-member table).
- Settings → Advanced: new **Email (SMTP)** section (host, port, username, password, from, from name, TLS checkbox) — same pattern as the LLM/Agent sections.
- i18n ×10, types regenerated from `/v3/api-docs`.

- [x] **TNS3.1**: page scaffold + SMTP status card + test email + SMTP section in the Advanced tab (S87)
- [x] **TNS3.2**: template editor + recipients + preview dialog + send + results summary (S87)
- [x] **TNS3.3**: i18n ×10 + UI tests (page render, template save, preview, send results with mocked API) + types (S88)

**Acceptance criteria**
- [x] Full flow in the UI: configure SMTP (Advanced) → test → edit template → preview → send → results
- [x] `npm test` + green build

> **Milestone NS3: CLOSED** (S89, 2026-12-01: acceptance verified — full flow covered by the 11 UI tests in `NotificationsPage.test.tsx` (mocked API: render configured/not configured, test email, template save, preview, send OVERDUE/MEMBERS with results summary); `npm test` **180/180** + `tsc && vite build` green (re-verified in S89); merged into `develop`, branch deleted.)

**Dependencies**: NS1, NS2. **Estimate**: 1-2 sessions.

### ST1 — Assistant streaming backend (SSE)

**Goal**: stream the assistant reply token-by-token (typewriter style) over Server-Sent Events; the blocking endpoint stays unchanged.

**Design decisions (S82)**:
- New endpoint `POST /api/assistant/chat/stream` → `text/event-stream` (all authenticated roles, same as chat). SSE events (JSON `data:` lines): `token` `{"text": "…"}` · `action` `{"tool": "list_books"}` · `done` `{"conversationId": "…", "actions": […]}` · `error` `{"status": 503|502|504, "message": "…"}`.
- Pre-stream failures (no provider configured → 503) return the usual JSON error **before** the stream starts; mid-stream failures (provider error, timeout) are emitted as an `error` event. The `SseEmitter` timeout is set ≥ 60 s to match the assistant timeout.
- `LlmProvider` gains `stream(config, messages, tools, handler)`; `OpenAiCompatibleProvider` sends `stream: true` and parses the SSE lines (`data: {…}`, `data: [DONE]`).
- `AssistantService.streamChat`: same bounded loop (max 5 iterations, 60 s timeout, in-memory history) — tool iterations stream no text (content is usually empty), the final answer is streamed.
- The blocking `POST /api/assistant/chat` is unchanged (CLI/agents/tests keep working).

- [x] **TST1.1**: `LlmProvider.stream` + `OpenAiCompatibleProvider` SSE parsing (mocked streaming server in tests) — done in S89: `stream` sends `stream: true`, reads the SSE body via `RestClient.exchange` (Spring 6.1 has no `BodyExtractor`), parses `data:` lines, accumulates tool-call chunks, `[DONE]` ends the stream
- [x] **TST1.2**: `AssistantService.streamChat` + `AssistantController` `POST /api/assistant/chat/stream` (`SseEmitter`) + springdoc — done in S89: `AssistantStreamListener` (token/action/done/error), same bounded loop as blocking chat, `SseEmitter` 120 s, pre-stream failures as JSON 503, mid-stream failures as `error` event; smoke-tested end-to-end against a fake OpenAI-compatible SSE server
- [x] **TST1.3**: tests — streaming round trip with tool calls (token/action/done events), 503 before the stream, mid-stream error event, timeout → error event — done in S90: `AssistantServiceTest` +6 (streamChat: 503 pre-stream, direct answer, tool-call round trip, max iterations, 502/504 error events), `OpenAiCompatibleProviderTest` +5 (SSE chunks in order, fragmented tool-call accumulation, HTTP error, non-JSON chunk, connection refused), new `AssistantStreamApiIntegrationTest` +5 (401, 503 JSON pre-stream, full SSE round trip token/action/done, mid-stream error 502, timeout error 504) against a fake OpenAI-compatible SSE server (JDK `HttpServer`)

**Acceptance criteria**
- [x] With a (mocked) provider: the stream emits `token` events, `action` events for tool calls, then `done` with the conversationId
- [x] Without a provider: 503 JSON before the stream starts
- [x] The blocking endpoint is unchanged
- [x] `mvn verify` green

> **Milestone ST1: CLOSED** (S90, 2026-12-01: acceptance verified — `AssistantStreamApiIntegrationTest.streamConProvider_emitteTokenActionEDone` covers the full SSE round trip (action event for the tool call, token events for the streamed answer, `done` with conversationId + actions), `streamSenzaProvider_503JsonPrimaDelFlusso` covers the 503 JSON before the stream, the blocking endpoint is covered by the unchanged `AssistantApiIntegrationTest` (5 tests), `mvn verify` green: **446 backend tests** (430 + 16 new), JaCoCo gate OK; merged into `develop`, branch deleted.)

**Dependencies**: AG3. **Estimate**: 1-2 sessions.

### ST2 — Assistant streaming frontend (typewriter UI)

**Goal**: the Assistant page displays the reply token-by-token (ChatGPT style).

**Design decisions (S82)**:
- New hook `useAssistantStream`: `fetch` POST to `/api/assistant/chat/stream` (EventSource cannot POST), reads `response.body` (ReadableStream), parses SSE lines, callbacks `onToken`/`onAction`/`onDone`/`onError`.
- `AssistantPage`: the assistant message grows incrementally (typewriter), action badges appear as tools execute, input disabled while streaming, errors mapped to the existing 503/502/504 messages.

- [x] **TST2.1**: `useAssistantStream` hook (SSE parsing)
- [x] **TST2.2**: AssistantPage typewriter integration + tests (mocked stream)

**Acceptance criteria**
- [x] The reply appears incrementally; action badges appear during tool execution
- [x] `npm test` + green build

> **Milestone ST2: CLOSED** (S91, 2026-12-01: `frontend/src/hooks/use-assistant-stream.ts` — `fetch` POST to `/api/assistant/chat/stream` (EventSource cannot POST), `response.body` ReadableStream read chunk-by-chunk, SSE `event:`/`data:` parsing with `\n\n` buffering, callbacks `onToken`/`onAction`/`onDone`/`onError`, pre-stream non-2xx → `onError` with HTTP status + JSON `message` (503 → banner), mid-stream `error` event → `onError(status, message)` (toast), 401 → session clear + redirect (FE9, shared `onUnauthorized` exported from `api.ts`), `streaming` state + `cancel()` (AbortController); `AssistantPage` typewriter — assistant message grows with `token` events, action badges appear as tools execute, input/send/new-chat disabled while streaming, "Sto pensando…" until the first token, final `actions` list from the `done` event; `use-assistant.ts` (blocking hook) removed — the SPA now uses the streaming endpoint; `AssistantPage.test.tsx` rewritten with a mocked SSE `ReadableStream` (6 tests: empty state, streamed reply + action badge + request body, conversationId continuation from `done`, 503 pre-stream JSON → banner, mid-stream `error` 502 → toast, new chat reset); `npm test` green **181 tests**, `tsc && vite build` green; merged into `develop`, branch deleted.)

**Dependencies**: ST1. **Estimate**: 1 session.

### Release v2.3.0

- [x] **TREL1**: pom `2.2.0` → `2.3.0`, Dockerfile/compose aligned, docs aligned, tag `v2.3.0` on `develop` — **CLOSED (S92: pom `2.3.0`, `amelilib.version` `2.3.0`, Dockerfile `amelilib-2.3.0.jar`, compose `amelilib:2.3.0`, README/AGENTS aligned, `mvn -DskipTests package` green, tag `v2.3.0` on `develop`)**.

**Dependencies**: NS1–NS3, ST1–ST2. **Estimate**: 0.5-1 session.

---

## v2.4 phase "Assistant v2" (planned in S93, 2026-12-02)

**Phase goal**: three capability areas on top of the v2.3 base, all around the in-app assistant:
1. **Agent email tool** — when asked, the assistant can compose and send a free-form notification email (recipient, subject and body written by the LLM), reusing the NS1 `MailService`.
2. **Persistent chat history** — assistant conversations are persisted (they survive restarts), listed and resumable from the SPA, and deletable from the frontend.
3. **Markdown rendering** — assistant replies are rendered as markdown (ChatGPT-style tables, code blocks, lists, bold; emojis display naturally).

**Design decisions (S93)**:
- **AG5 — role guard**: sending emails is an administrative operation (NS2 decision) → the `send_email` tool is **ADMIN only**. The controller passes the caller's `AuthenticatedUser` (from `AuthFilter.CURRENT_USER_ATTR`) to `AssistantService`; the tool registry exposes `send_email` only to ADMIN (for the other roles the tool is not in the spec and execution is rejected).
- **AG5 — free-form writing**: the LLM composes `subject` (max 200) and `body` (max 4000, plain text); `to` is a validated email address. Errors (503 not configured / 502 transport) are mapped to tool error text so the model can report the failure to the user.
- **AG6 — storage**: JPA entity `AssistantConversation` (id UUID, `userId`, `title`, `createdAt`, `updatedAt`, `messages` as a JSON TEXT column) — multi-DB compatible (H2/SQLite/PostgreSQL/MySQL). The DB keeps the full history; the LLM window still sends only the last 40 messages (AG3 limit). Title = first user message truncated (no extra LLM call).
- **AG6 — ownership**: every conversation belongs to the user who created it; list/get/delete are scoped to the caller (404 for unknown or foreign conversations).
- **AG7 — rendering scope**: markdown rendering applies to the Assistant page only (not the whole SPA). `react-markdown` + `remark-gfm` (GFM tables, strikethrough, task lists); raw HTML is not rendered (safe by default). Tables styled ChatGPT-like (borders, striped rows, header background); code blocks monospace on a subtle background.
- **AG7 — system prompt**: the assistant is instructed to use markdown tables when presenting tabular data.

### AG5 — Agent email tool (the assistant sends emails on request)

**Goal**: an ADMIN user can ask the assistant to send a notification email with free-form content ("send a reminder to Marco about the overdue books") and the email is actually sent.

- [x] **TAG5.1**: `send_email` tool in `LibraryToolRegistry` — args `to` (valid email, required), `subject` (required, max 200), `body` (required, free-form, max 4000); reuses `MailService.send`; 503/502 mapped to tool error text — **S94**
- [x] **TAG5.2**: role guard — the caller's `AuthenticatedUser` is passed from `AssistantController` to `AssistantService` (blocking + streaming); `send_email` is exposed/executed only for ADMIN — **S94**
- [x] **TAG5.3**: tests — GreenMail fake SMTP (send OK, not configured → tool error, transport failure → tool error, non-ADMIN blocked), springdoc/README/AGENTS aligned — **S94**

**Acceptance criteria**
- [x] An ADMIN user asks the assistant to send an email → the email is actually sent (verified against the fake SMTP server), the reply confirms it and the `send_email` action badge is shown
- [x] A non-ADMIN user cannot trigger an email send via the assistant
- [x] `mvn verify` green (JaCoCo gate OK)

**Dependencies**: NS1 (`MailService`). **Estimate**: 1 session.

### AG6 — Persistent chat history (deletable from the frontend)

**Goal**: assistant conversations survive app restarts; the SPA lists them, resumes them and deletes them.

- [x] **TAG6.1**: JPA entity `AssistantConversation` + repository; `AssistantService` persists history per turn (replaces the in-memory map; LLM window = last 40 messages, the DB keeps the full history) — **S95**
- [x] **TAG6.2**: endpoints — `GET /api/assistant/conversations` (own only, paginated, `updatedAt` desc), `GET /api/assistant/conversations/{id}` (messages), `DELETE /api/assistant/conversations/{id}` (own only; 404 unknown/foreign), `POST /api/assistant/conversations` (create, optional title; auto-created on first message) + springdoc — **S95**
- [x] **TAG6.3**: frontend — history sidebar in the Assistant page (title + date), click to resume (loads messages, sets `conversationId`), delete button with confirmation, "Nuova conversazione" resets; i18n ×10; tests — **S96**

**Acceptance criteria**
- [x] A conversation survives an app restart and can be resumed from the list
- [x] A user sees only their own conversations; delete removes them (204) and they disappear from the list
- [x] `mvn verify` green + `npm test` green + `tsc && vite build` green

**Dependencies**: AG3/ST1/ST2. **Estimate**: 2 sessions (backend, frontend).

### AG7 — Markdown rendering in the assistant (ChatGPT-style tables)

**Goal**: assistant replies render markdown — GFM tables, code blocks, lists, bold — ChatGPT-style; emojis display naturally.

- [x] **TAG7.1**: `react-markdown` + `remark-gfm` (frontend only, Assistant page); ChatGPT-style table styling (borders, striped rows, header background), code blocks monospace on a subtle background; raw HTML not rendered — **S97**
- [x] **TAG7.2**: system prompt — instruct the model to use markdown tables for tabular data; streaming: markdown re-renders incrementally per token — **S97**
- [x] **TAG7.3**: frontend tests (table rendering, code block, plain text unchanged, no raw HTML) — **S97**

**Acceptance criteria**
- [x] A reply containing a markdown table renders as a styled table (borders/stripes), code blocks are monospace, emojis display
- [x] No XSS: raw HTML in the reply is not rendered
- [x] `npm test` green + `tsc && vite build` green

**Dependencies**: ST2. **Estimate**: 1 session.

**Total: ~4 sessions (AG5: 1, AG6: 2, AG7: 1).**

---

## v2.5 phase "Mobile & Assistant attachments" (planned in S101, 2026-12-02)

> Richiesta dall'utente dopo UX4/UX4b (S99–S100): usabilità mobile dell'assistente, bottom bar mobile e allegati. Ogni milestone = sessione/branch dedicata (`features/implementazione_ux5`, `features/implementazione_ux6`, `features/implementazione_ag8`).

### UX5 — Assistente mobile: toggle cronologia + bottone "Nuova conversazione"

**Goal**: rendere accessibile la cronologia conversazioni in mobile (dove l'`<aside>` è nascosto, `< 721px`) e dare al bottone "Nuova conversazione" un aspetto da bottone, non da testo.

- [x] **TAG5.1**: icona toggle (es. orologio/cronologia) **solo in mobile** (`mob`, `< 721px`) accanto a "Nuova conversazione" nell'header della chat — apre/chiude la cronologia come pannello slide-over dal lato destro, riutilizzando l'elenco esistente (titolo + data, resume, delete con conferma); la sidebar desktop `mob:flex` resta invariata — **S102**
- [x] **TAG5.2**: bottone "Nuova conversazione" da `variant="ghost"` a una variante più "da bottone" (`outline` o default) — stessa etichetta e comportamento — **S102**
- [x] **TAG5.3**: test frontend (toggle apre/chiude il pannello in mobile, pannello con elenco conversazioni, bottone con la nuova variante) — **S102**

**Acceptance criteria**
- [x] Sotto 721px: l'icona accanto a "Nuova conversazione" apre/chiude il pannello cronologia; resume e delete funzionano dal pannello
- [x] Sopra 721px: nessuna icona, sidebar a destra invariata
- [x] `npm test` green + `tsc && vite build` green

**Dependencies**: UX4/UX4b. **Estimate**: 1 session.

### UX6 — Bottom bar mobile: voci utente dietro la tab "Altro"

**Goal**: in mobile (`< 721px`) la bottom bar (`MobileNav`) mostra oggi **tutte e 10** le voci di nav (main + zona utente: Profilo, Impostazioni, Notifiche, Guida). Le voci della zona utente devono passare in una sezione raggiungibile da una tab **"Altro"** accanto ai bottoni principali.

- [x] **TAG6.1**: `MobileNav` = voci main (Home, Libri, Iscritti, Prestiti, Posizioni, Assistente) + tab "Altro"; "Altro" apre un pannello (bottom sheet) con le voci della zona utente — Profilo, Impostazioni (solo ADMIN), Notifiche (solo ADMIN), Guida — filtrate per ruolo come oggi; Esci resta raggiungibile dal menu avatar in topbar (UX1b), opzionalmente duplicato nel pannello — **S103**
- [x] **TAG6.2**: i18n — nuova chiave `nav.more` ("Altro") ×10 lingue — **S103**
- [x] **TAG6.3**: test frontend (7 tab in mobile, pannello "Altro" con voci filtrate per ruolo, navigazione funzionante, chiusura pannello) — **S103**

**Acceptance criteria**
- [x] Sotto 721px: la bottom bar mostra le 6 voci main + "Altro"; le voci della zona utente sono raggiungibili solo tramite "Altro"
- [x] Sopra 721px: sidebar invariata (voci utente nel footer sidebar)
- [x] `npm test` green + `tsc && vite build` green

**Dependencies**: UX1b. **Estimate**: 1 session.

### AG8 — Allegati dell'assistente (foto e documenti da analizzare)

**Goal**: l'assistente accetta allegati (immagini e documenti) per conversazione, li analizza con il modello e li elimina quando la conversazione viene eliminata.

**Design decisions (proposte in S101, da confermare in TAG8.1)**:
- **Storage**: file su disco in `data/attachments/<conversationId>/<attachmentId>` (fuori dal DB business, stesso pattern dei template NS2); metadati in una nuova entità JPA `AssistantAttachment` (`id`, `conversationId`, `filename`, `contentType`, `size`, `createdAt`).
- **API** (tutti i ruoli autenticati, ownership → 404, stesso pattern di AG6):
  - `POST /api/assistant/conversations/{id}/attachments` — upload multipart (max 5 MB; immagini PNG/JPEG/WebP/GIF, documenti PDF/TXT/CSV/MD) → 201 con i metadati
  - `GET /api/assistant/conversations/{id}/attachments` — elenco
  - `DELETE /api/assistant/conversations/{id}/attachments/{attachmentId}` — 204
  - `DELETE /api/assistant/conversations/{id}` elimina anche i file e le righe (cascata)
- **Integrazione LLM**: immagini → inviate al provider OpenAI-compatible come `image_url` (data URL base64) nel messaggio utente (vision); documenti → estrazione del testo lato server (TXT/CSV/MD letti direttamente; PDF/DOCX con libreria — da decidere in TAG8.2) iniettato nel messaggio utente con cap di dimensione (es. 20k caratteri); `ChatMessage` esteso con parti di contenuto (testo + immagine).
- **Frontend**: bottone paperclip accanto all'input, file picker con i tipi ammessi, chip degli allegati (miniatura immagine / nome documento + dimensione) con rimozione per singolo allegato; gli allegati viaggiano col messaggio e sono mostrati nella bolla utente; persistiti per conversazione (visibili al resume).

- [x] **TAG8.1** (backend): entità `AssistantAttachment` + repository, endpoint upload/list/delete, cascata alla delete della conversazione, validazione tipo/dimensione, test — chiuso in S104 (branch `features/implementazione_ag8`): `AssistantAttachment` (UUID id, `conversationId`, `filename`, `contentType`, `size`, `createdAt`), `AssistantAttachmentRepository`, `AssistantAttachmentService` (upload/list/delete + `deleteAllForConversation`; file su disco in `data/attachments/<conversationId>/`, tipi ammessi PNG/JPEG/WebP/GIF + PDF/TXT/CSV/MD, max 5 MB, `contentType` derivato dall'estensione), 3 endpoint con ownership → 404, `server.tomcat.max-http-form-post-size=-1` (il `maxPostSize` Tomcat default 2 MB rifiutava i body multipart prima del resolver Spring), test `AssistantAttachmentServiceTest` (20) + `AssistantAttachmentsApiIntegrationTest` (12) — backend 515 tests green
- [x] **TAG8.2** (backend): integrazione LLM — vision per le immagini (`image_url` nel provider), estrazione testo per i documenti, `ChatMessage` con parti, test — chiuso in S105 (branch `features/implementazione_ag8`): `AssistantRequest.attachmentIds` (opzionale) su `POST /api/assistant/chat` + `/chat/stream`, `AssistantService.buildUserMessage` (risoluzione per-turno: immagini → parti `image_url` data URL base64, documenti → testo estratto cap 20.000 caratteri, `attachmentIds` senza `conversationId` → **400**, ignoto/altrui → **404**), `AssistantAttachmentService.resolveForChat`/`extractText` (TXT/CSV/MD UTF-8, PDF via PDFBox 3.0.5)/`imageDataUrl`, `ChatMessage` con parti (text + image), cronologia persistita resta testo semplice (no base64 nel DB), test `AssistantServiceTest` (+7) + `OpenAiCompatibleProviderTest` (+2) + `AssistantAttachmentServiceTest` (+9) + `AssistantAttachmentsChatApiIntegrationTest` (4, mock OpenAI-compatible) — backend 537 tests green
- [x] **TAG8.3** (frontend): UI upload (paperclip + chip + anteprime), display nelle bolle, i18n ×10, test — chiuso in S105 (branch `features/implementazione_ag8`): `useAssistantAttachments`/`useAssistantAttachmentMutations` (hook TanStack Query: elenco allegati + upload multipart + delete), pagina Assistente — graffetta (disabilitata senza conversazione attiva) con file input nascosto (tipi ammessi dall'API), chip pending con anteprima immagine (`URL.createObjectURL`) + dimensione + rimozione, chip degli allegati persistiti al resume (solo metadati: nome + dimensione), chip nelle bolle utente, invio con `attachmentIds` (bloccato durante l'upload), i18n ×10 (6 chiavi: `assistant.attach`/`attachHint`/`attachments`/`attachmentRemove`/`uploading`/`uploadError` → 513 chiavi/dizionario), tipi rigenerati da `/v3/api-docs`, 7 test frontend — frontend 208 tests green, `tsc && vite build` green

**Acceptance criteria**
- [x] Upload di un'immagine/documento in una conversazione → l'assistente lo analizza nella risposta
- [x] Delete della conversazione → file e metadati eliminati
- [x] Conversazione o allegato ignoto/altrui → 404
- [x] `mvn verify` + `npm test` + green build

> **Milestone AG8: CLOSED** (S106, 2026-12-03: acceptance criteria verified — `mvn verify` green (**537 backend tests**, JaCoCo gate OK), `npm test` **208/208** green, `tsc && vite build` green; branch `features/implementazione_ag8` merged into `develop` (commit `e564d02`) and deleted.)

**Dependencies**: AG6. **Estimate**: 3 sessions (1 per TAG).

**Total: ~5 sessions (UX5: 1, UX6: 1, AG8: 3).**

---

### AM15 — Tags per i libri (pianificata in S108)

**Goal**: ogni libro può avere uno o più tag (keyword) che migliorano ricerca e identificazione; tabella dedicata con relazione many-to-many.

**Design decisions (proposte in S108, da confermare in TAG15.1)**:
- **Modello dati**: nuova entità JPA `Tag` (`id` IDENTITY, `name` VARCHAR max 50, **normalizzata in minuscolo**, `@Column(unique = true)` — unicità case-insensitive portabile su H2/SQLite/PostgreSQL/MySQL); relazione `Book.tags` `@ManyToMany` con join table `book_tag` (`book_id`, `tag_id`); cancellare un libro o un tag rimuove solo le righe di join (nessuna cascata sull'altro lato); schema creato da `ddl-auto=update` (pattern AM7).
- **API tag** (nuovo `TagController`, entrambi i ruoli, pattern Locations AM7):
  - `GET /api/tags?q=&page=&size=` — lista paginata, `q` substring case-insensitive, arricchita con `bookCount`
  - `POST /api/tags` — 201; `name` required (max 50); **400** se esiste già (case-insensitive)
  - `PUT /api/tags/{id}` — rename; 404 se assente, 400 se nome già usato
  - `DELETE /api/tags/{id}` — 204; rimuove il tag e le sue associazioni; 404 se assente
- **Integrazione Books** (retro-compatibile, pattern AM6/AM7):
  - `BookRequest` (POST/PUT): campo opzionale `tags` (lista di nomi) → **400** se un tag non esiste (pattern `locationId` AM7)
  - `BookResponse`: campo `tags` (lista di nomi)
  - `GET /api/books`: nuovo filtro `tag` (case-insensitive, exact sul nome normalizzato) via `JpaSpecificationExecutor`
  - opzionale: il filtro `title` cerca anche nei tag (pattern fix S48 sulla `description`)
- **Integrazioni esistenti**: backup AM5 (export/import atomico con remapping dei tag), CSV AM10 (colonna `tags` unita con `;`, separatore fisso distinto dal delimiter configurabile), reset AM11 (`Tag` nella lista di cancellazione, prima dei books); MCP AG1 (follow-up opzionale: tool tag + `tags` nei tool books) — **eseguito in AM15b (S126–S127, branch `features/implementazione_am15b`, merged in `develop`**: 5 tool tag + `tags` in create/update_book + filtro `tag` in list_books, 25 tool MCP).
- **Frontend**: colonna **Tags** (badge) in Books, filtro `tag` nella toolbar (combobox dei tag esistenti), campo **Tags** nel form libro (chip: suggerimenti dai tag esistenti + creazione nuovi); pagina `#/tag` opzionale (CRUD tipo Locations); i18n ×10 (~10–12 chiavi `tags.*`); tipi rigenerati da `/v3/api-docs`.

- [x] **TAG15.1** (backend, S109): entità `Tag` + join table `book_tag` + `TagService`/`TagRepository` + CRUD API `/api/tags` (arricchita con `bookCount`) + test (unit `TagServiceTest` 8 + API `TagsApiIntegrationTest` 8 + slice `TagRepositoryTest` 3) — `mvn verify` 556 test verdi, JaCoCo OK
- [x] **TAG15.2** (backend, S110): `tags` in `BookRequest` (lista di nomi, opzionale, **400** se un nome non esiste) + `BookResponse.tags` (nomi ordinati); filtro `GET /api/books?tag=` (nome esatto case-insensitive, subquery correlata) + la ricerca `title` cerca anche nei nomi dei tag; 9 test nuovi (5 unit `BookServiceTest` + 4 API `LibraryApiIntegrationTest`) — `mvn verify` 565 test verdi, JaCoCo OK
- [x] **TAG15.3** (backend, S111): integrazione tag in backup/CSV/reset — `BackupExportResponse.BookDto.tags` + `BackupImportRequest.BookImport.tags` (upsert per nome), `CsvService` colonna `tags` (unita con `;`, import richiede tag esistenti), `ResetService` cancella i tag (join rows → `Tag`) prima dei books + `ResetResponse.tags`; fix NPE Hibernate 6.4 nella ricerca `title` (subquery correlata senza `FROM`); test round-trip (CSV 3 + Backup 3 + Reset 1) — `mvn verify` 575 test verdi, JaCoCo OK
- [x] **TAG15.4** (frontend, S112): colonna Tags (badge) + filtro `?tag=` (combobox) + `TagChips` create/assign nel form libro + i18n ×10 (11 chiavi → 524/dizionario) + tipi rigenerati da `/v3/api-docs` + 4 test Vitest — frontend **212 test** verdi, `tsc && vite build` verde
- [x] **TAG15.5** (docs, S112): README (endpoint + curl già allineati), AGENTS.md (API map + architecture + conteggi test), MILESTONES/PROGRESS aggiornati, springdoc (spec generata, single source of truth)

**Acceptance criteria**
- [x] Un libro può avere più tag; i tag sono riusabili tra libri (tabella dedicata + join table)
- [x] `GET /api/books?tag=...` filtra per tag; il form libro crea/assegna tag
- [x] Backup/CSV/reset gestiscono i tag (round-trip atomico)
- [x] `mvn verify` (JaCoCo ≥ 80% services) + `npm test` + `tsc && vite build` verdi; spec OpenAPI aggiornata nella stessa sessione

**Dependencies**: AM6/AM7 (pattern), AM5/AM10/AM11 (integrazioni). **Estimate**: 3-4 sessions (1 per TAG15.1–TAG15.3, 1 per TAG15.4–TAG15.5).

---

## v2.6 phase "Ops & Automation" (planned in S115, 2026-12-05)

**Goal**: harden the project for continuous operation — automated CI, integration tests against real databases, versioned schema migrations, and automatic overdue-loan email reminders.

### OPS1 — CI pipeline (GitHub Actions, T5.5 follow-up)

**Goal**: every push/PR to `develop` is verified automatically (backend + frontend + Docker build).

**Design decisions (proposed in S115, to be confirmed in TAG1.1)**:
- Workflow `.github/workflows/ci.yml`, triggered on `push` + `pull_request` to `develop`.
- Job **backend**: JDK 17, `mvn verify` (575 tests + JaCoCo gate ≥ 80% on services), upload `target/` on failure.
- Job **frontend**: Node 20, `npm ci`, `npm test` (Vitest), `tsc && vite build`.
- Job **docker** (optional): `docker build` of the image (no push).
- No secrets required (public workflow, no registry).

- [x] **TAG1.1**: workflow + verification on a real push (green run) — workflow `.github/workflows/ci.yml` written in S116 (backend/frontend/docker jobs, per the design decisions above); verified on a real push in S118 (run `47917730206` on `develop` @ `abddf59`: all 3 jobs green)
- [x] **TAG1.2**: docs — README (CI section), AGENTS.md (§5 dev commands), MILESTONES/PROGRESS (S116)

**Acceptance criteria**
- [x] Push to `develop` → workflow green (backend + frontend jobs) — S118: run `47917730206` (push to `develop` @ `abddf59`) — backend `mvn verify`, frontend Vitest+build, docker build all **success**
- [x] A failing test makes the workflow red (visible failure) — guaranteed by construction: a failing `mvn -B verify` / `npm test` step fails the job, and `target/` is uploaded as an artifact on failure
- [x] Docs updated in the same session — TAG1.2 (S116) in the same session as TAG1.1

**Dependencies**: none. **Estimate**: 1 session.

### OPS2 — Docker tests (testcontainers)

**Goal**: run the API integration suite against real PostgreSQL and MySQL databases (not only H2/SQLite), catching engine-specific issues (dialect, DDL, types).

**Design decisions (proposed in S115, to be confirmed in TAG2.1)**:
- Test-scope dependencies: `org.testcontainers:testcontainers` + `org.testcontainers:postgresql` + `org.testcontainers:mysql`.
- New test profile (e.g. `testcontainers`) with `@Testcontainers` + static `@Container` (PostgreSQL 16, MySQL 8); a subset of the API integration tests runs against each engine (smoke: books/members/loans CRUD + backup/CSV round-trip).
- Tests skipped when Docker is unavailable (`assume`/`@EnabledIf`) so local `mvn verify` stays green without Docker.
- Integration into CI (OPS1): dedicated job with the Docker service available.

- [x] **TAG2.1**: testcontainers setup + PostgreSQL/MySQL integration tests
- [x] **TAG2.2**: CI job (OPS1) + docs (README/AGENTS)

**Acceptance criteria**
- [x] Integration suite green against PostgreSQL 16 and MySQL 8 containers
- [x] Local `mvn verify` green without Docker (tests skipped)
- [x] CI job green — S118: run `47938965399` (push to `develop` @ `490b5d1`) — job `PostgreSQL 16 + MySQL 8 smoke` **success**

**Dependencies**: OPS1 (CI job). **Estimate**: 1-2 sessions.

### OPS3 — Flyway migrations

**Goal**: manage the schema with versioned migrations instead of `ddl-auto=update` (portable across H2/SQLite/PostgreSQL/MySQL).

**Design decisions (confirmed in TAG3.1, S119 — explicit documented decision per AGENTS.md §8)**:
- Scope: all 4 engines (H2/SQLite/PostgreSQL/MySQL), engine-specific migration variants where needed (Flyway locations `mysql/`, `postgresql/` + default).
- Baseline: `V1__baseline.sql` = current schema (generated from the entities), then `ddl-auto=validate` (no more auto DDL).
- Versioning: `V<n>__<description>.sql` per schema change; new entities/fields only via migration.
- Tests: fresh DB created by migrations (all engines), existing DB baseline (no data loss).
- **Per-engine `ddl-auto` (refined in TAG3.2, S120 — B-33)**: `validate` for H2/PostgreSQL/MySQL, `none` for SQLite. sqlite-jdbc reports `Types.INTEGER` for every integral column regardless of the declared type, and identity columns must be `integer primary key` to work, so Hibernate schema validation can never pass on SQLite (even against Hibernate's own generated schema). On SQLite the schema is owned by Flyway alone; schema drift on that engine is not caught at startup (accepted trade-off, documented in AGENTS.md).

- [x] **TAG3.1**: documented decision (scope, baseline, versioning policy) in MILESTONES.md/AGENTS.md — confirmed in S119: scope = all 4 engines (H2/SQLite/PostgreSQL/MySQL) with engine-specific variants where needed; baseline `V1__baseline.sql` (current schema generated from the entities) + `ddl-auto=validate`; versioning `V<n>__<description>.sql` per schema change (new entities/fields only via migration); documented in AGENTS.md §2/§8
- [x] **TAG3.2** (S120): Flyway dependency (`flyway-core` 9.22.3, BOM-managed) + per-engine baseline migrations `db/migration/{h2,sqlite,postgresql,mysql}/V1__baseline.sql` (9 tables each, engine-specific types) + `FlywayEngineMigrationStrategy` (picks the migration folder from the JDBC URL scheme) + `ddl-auto=validate` for H2/PostgreSQL/MySQL and `ddl-auto=none` for SQLite (B-33: sqlite-jdbc reports `Types.INTEGER` for every integral column, so Hibernate schema validation can never pass on SQLite — identity columns must stay `integer primary key`; Flyway owns the schema) + tests (full `mvn verify` green, 585 tests; B-32 fixed: order-dependent MCP test assertion) + E2E on SQLite: fresh DB created by migrations only (Flyway `flyway_schema_history` v1) and existing DB baselined at v1 without data loss
- [x] **TAG3.3** (S120–S124): docs (README/AGENTS, S120) + verification on the 4 engines — H2: test suite; SQLite: E2E done in S120; PostgreSQL/MySQL: CI `engine-tests.yml` run `48344154848` green on `develop` @ `6058ea1`; backend CI `ci.yml` green after the S124 push (B-34 test-isolation fix)

**Acceptance criteria**
- [x] Fresh database created by migrations only (no `ddl-auto=update`) — H2 (test suite, Flyway `db/migration/h2`) + SQLite (E2E S120: `flyway_schema_history` v1, login + book creation); PostgreSQL/MySQL via CI `engine-tests.yml` at merge
- [x] Existing database migrates without data loss (baseline) — SQLite E2E S120 (existing DB baselined at v1, existing book intact); PostgreSQL/MySQL via CI `engine-tests.yml` at merge
- [x] `mvn verify` green; verified on H2/SQLite/PostgreSQL/MySQL — `mvn verify` green (604 tests, JaCoCo gate OK, S124); H2 + SQLite verified locally; PostgreSQL/MySQL verified via CI `engine-tests.yml` (run `48344154848` green on `6058ea1`) + backend CI `ci.yml` green after the S124 push

**Dependencies**: OPS2 (testcontainers for multi-engine verification). **Estimate**: 2-3 sessions.

### OPS4 — Scheduled overdue-loan email reminders (NS2 follow-up)

**Goal**: automatic email reminders to members with overdue loans, reusing the NS2 `overdue` template and `NotificationService`.

**Design decisions (proposed in S115, to be confirmed in TAG4.1)**:
- `@Scheduled` job (fixed-rate check, e.g. hourly) with runtime configuration in advanced settings: `overdueRemindersEnabled` (default `false`) + `overdueRemindersEveryDays` (default 7) — ADMIN, no restart (NS1/AM4 pattern).
- Idempotency: JPA entity `OverdueReminderLog` (`memberId`, `sentAt`) — a member is reminded only if no reminder was sent within the interval (no daily spam).
- Reuses `NotificationService.send` with template `overdue` and recipients `OVERDUE`; mail failures (503/502) do not break the batch (NS2 pattern); no SMTP configured → the job skips silently (log only).
- Tests: unit (`OverdueReminderServiceTest`) + integration (GreenMail fake SMTP + controllable clock).

- [x] **TAG4.1** (S122): advanced settings + `OverdueReminderLog` + scheduled service + tests
- [x] **TAG4.2** (S122): docs (README/AGENTS, API map for the advanced settings) + MILESTONES/PROGRESS

**Acceptance criteria**
- [x] The job sends the `overdue` template to members with overdue loans, at most once per interval per member
- [x] Configurable/disablable at runtime (no restart); no SMTP configured → no error
- [x] `mvn verify` green (JaCoCo gate OK)

**Dependencies**: NS1/NS2 (MailService + NotificationService). **Estimate**: 1-2 sessions.

**Total: ~5-8 sessions (OPS1: 1, OPS2: 1-2, OPS3: 2-3, OPS4: 1-2).**

---

## Operational plan

| Milestone | Defects resolved | Estimate | Gate (DoD) |
|---|---|---|---|
| M0 Baseline | B-1…B-6 | 1 session | `mvn package` green + CRUD via Swagger |
| M1 Refactor | B-10…B-14, B-19 | 1-2 sessions | §7 conventions respected, API unchanged |
| M2 Domain | B-7…B-9 | 1-2 sessions | E2E scenarios verified via API |
| M3 Test | B-16 | 1-2 sessions | `mvn test` green |
| M4 Docker | B-18 | 1 (+1) session | Health UP, persistent data |
| M5 Release | B-15, B-17 | 1 session | Clone→deploy from zero without guides |
| FE1 Scaffold+Books ✅ | — | 1-2 sessions | Books CRUD via UI |
| FE2 Members/Loans ✅ | — | 2 sessions | E2E scenario via UI |
| FE3 Test/Docker/Doc ✅ | — | 1-2 sessions | SPA in the container + green tests |
| FE4 Search in check-out ✅ | — | 1 session | Books/members combobox in the modal |
| FE5 Loans search + pagination fixes ✅ | B-23, B-24 | 1 session | `q` on `/api/loans` + correct pager |
| FE6 Sorting by column ✅ | — | 1-2 sessions | Pageable `sort` + clickable headers |
| FE7 Copies per book ✅ | — | 2 sessions | multi-copy loan (`copies`) |
| FE8 Book language ✅ | — | 1 session | `language` field + filter |
| FE9 Admin login ✅ | B-26 | 2 sessions | minimal auth, admin/admin |
| FE10 i18n IT/EN ✅ | — | 2 sessions | externalized strings + selector |
| AM1 Rename Amelielib ✅ | — | 1 session | brand renamed, API/code unchanged |
| AM2 Roles and authorization ✅ | — | 2 sessions | 403 by role + users CRUD + password change + last-admin guard |
| AM3 Multi-DB SQLite/PG/MySQL ✅ | B-28 | 2-3 sessions | 4 engines E2E (H2/SQLite/PG/MySQL) + settings API + docs |
| AM4 Settings panel+profile ✅ | — | 2-3 sessions | UI by role, Users/Database/Advanced tabs |
| AV1 User avatar ✅ | — | 1-2 sessions | optional avatar per user (self-service) |
| LE1 Loan extension ✅ | — | 1 session | `POST /api/loans/{id}/extend` + Estendi (Extend) dialog in Loans |
| AM5 Backup + v2.0.0 release ✅ | — | 1-2 sessions | export/import + tag `v2.0.0` |
| AM6 Book description + genre filter ✅ | — | 1 session | `description` field + `GET /api/books?genre=` |
| AM7 Book locations ✅ | — | 2 sessions | `Location` entity one-to-many + `Book.locationId` |
| AM8 Position notification at checkout ✅ | — | 1 session | `locationName` in `LoanResponse` + "Localizza" (Locate) button |
| AM9 Dashboard shortcuts ✅ | — | 1 session | clickable cards/panels → filters via URL params |
| AM10 CSV Export/Import ✅ | — | 2 sessions | export of 3 tables + books/members CSV import |
| AM11 Database reset ✅ | — | 1 session | `POST /api/admin/reset` + danger zone UI |
| AM12 CSV delimiter (advanced) ✅ | — | 1 session | `csvDelimiter` via `/api/admin/advanced` (writer + parser) |
| FE11 i18n new languages (FR/ES/DE/ZH/JA/AR) ✅ | — | 1 session | 8 UI languages (dictionaries + selector + locale-aware dates), no API change |
| FE12 i18n new languages (RU/FA) ✅ | — | 1 session | 10 UI languages, no API change |
| AM13 App identity (name/slogan/logo) ✅ | — | 1 session | dynamic brand in the sidebar + name/slogan/PNG logo via advanced settings |
| AM14 App identity on login ✅ | — | 1 session | configured logo/name visible on the login screen (`GET /api/brand` public) |
| UX1 UX improvements (Advanced + ESCI) ✅ | — | 1 session | Advanced form in sections with Salva (Save) at the bottom + ESCI menu entry in the sidebar |
| UX1b User menu in the topbar (mobile logout) ✅ | — | 1 session | avatar in the topbar → Profile/Settings/Exit, visible below the extended sidebar |
| UX2 Login (language/no hint/author) + Guida (Guide) + embedded Swagger ✅ | — | 1 session | in-app Guida (`/docs`) + Swagger browser in Advanced + language selector on login |
| UX3 Member/book information popups in Loans ✅ | — | 1 session | click on name/title in Loans → popups with member contacts+address and book information (`memberId` in `LoanResponse`) |
| AG1 MCP server core ✅ | — | 2 sessions | `POST /mcp` serves the business tools; 404 when disabled — TAG1.1: core + books/members/loans tools + tests; TAG1.2: locations tools + MCP resource + docs |
| AG2 Agent toggle (Advanced) ✅ | — | 1 session | runtime enable/disable from Settings → Advanced |
| AG3 In-app chat assistant ✅ | — | 2 sessions | chat with tool execution via a configurable OpenAI-compatible provider |
| AG4 CLI (optional) ✅ | — | 1-2 sessions | `amelilib` CLI wrapping the REST API |
| NS1 SMTP settings + mail service | — | 1 session | SMTP config in advanced settings (masked password) + `MailService` + test endpoint |
| NS2 Email templates + send/preview | — | 1-2 sessions | templates file + GET/PUT templates + preview + send (OVERDUE/MEMBERS) |
| NS3 Notifications page (SPA) | — | 1-2 sessions | manual notification client: SMTP status/test, template editor, preview, send + results |
| ST1 Assistant streaming (backend) | — | 1-2 sessions | `POST /api/assistant/chat/stream` SSE (token/action/done/error) |
| ST2 Assistant streaming (frontend) | — | 1 session | typewriter UI in the Assistant page |
| v2.3.0 release | — | 0.5-1 session | pom/Dockerfile/compose aligned + tag `v2.3.0` on `develop` ✅ (S92) |
| AG5 Agent email tool | — | 1 session | `send_email` tool (ADMIN only) reusing `MailService`; free-form subject/body composed by the LLM |
| AG6 Persistent chat history | — | 2 sessions | conversations persisted (JPA `AssistantConversation`) + list/resume/delete in the SPA |
| AG7 Markdown rendering (assistant) | — | 1 session | ChatGPT-style tables/code/emojis rendered in the Assistant page |
| v2.4.0 release | — | 0.5-1 session | pom/Dockerfile/compose aligned + tag `v2.4.0` on `develop` ✅ (S98) |
| UX5 Mobile assistant (history toggle + button) | — | 1 session | history panel in mobile (< 721px) from an icon next to "Nuova conversazione" + button restyled |
| UX6 Mobile bottom bar ("Altro") | — | 1 session | user-zone nav items behind an "Altro" tab in `MobileNav` |
| AG8 Assistant attachments | — | 3 sessions | upload/analyze images+documents per conversation, cascade delete with the conversation |
| AM15 Book tags | — | 3-4 sessions | `Tag` entity + join table `book_tag` (many-to-many) + `/api/tags` CRUD + `tags` in Books request/response + `GET /api/books?tag=` filter |
| OPS1 CI pipeline (GitHub Actions) | — | 1 session | workflow green on push/PR (backend `mvn verify` + frontend `npm test`/build + Docker build) |
| OPS2 Docker tests (testcontainers) | — | 1-2 sessions | integration suite green against PostgreSQL 16 + MySQL 8 containers; skipped locally without Docker |
| OPS3 Flyway migrations | — | 2-3 sessions | documented decision + `V1__baseline.sql` + `ddl-auto=validate`, fresh DB by migrations, baseline on existing DB, 4 engines |
| OPS4 Scheduled overdue reminders | — | 1-2 sessions | `@Scheduled` job reusing NS2 `overdue` template, per-member cooldown (`OverdueReminderLog`), runtime-configurable |

**Total: 6-9 sessions (M0–M5, closed) + 5 sessions for the Frontend phase (S13–S17, completed) + ~8-9 sessions for the v1.1 phase (FE6–FE10, planned in S18) → closure with the `v1.1.0` tag.**

**v2.3 phase "Notifications & Streaming" (planned in S82): 5-7 sessions (NS1–NS3, ST1–ST2) + release `v2.3.0`.**

**v2.0 phase: COMPLETED (tag `v2.0.0` on `develop`). v2.1 phase (AM6–AM12, planned in S42, AM12 added in S53): COMPLETED — AM6 (S44), AM7 (S45), AM8 (S46), AM9 (S47), AM10 (S50), AM11 (S55–S56) and AM12 (S53) closed → **release `v2.1.0`** (S57: pom `2.1.0`, aligned Dockerfile/compose, tag `v2.1.0` on `develop`, Docker rebuild + health check).**

**FE11 (outside the phase, requested in S59): CLOSED (S59)** — i18n to 8 languages (IT/EN/FR/ES/DE/中文/日本語/العربية), no API change, branch `features/implementazione_fe11`; Arabic RTL layout not implemented (optional follow-up).

**FE12 (outside the phase, requested in S60): CLOSED (S60)** — i18n to 10 languages (+ Русский/فارسی), no API change, branch `features/implementazione_fe12`; Arabic/Persian RTL layout not implemented (optional follow-up).

**AM13 (outside the phase, requested in S61): CLOSED (S61)** — app identity: name/slogan configurable in Settings → Advanced (defaults `Amelielib` / `la libreria di amelie`) shown under the logo in the sidebar after login (`GET /api/brand`), customizable logo with a PNG (max 256 KB, `DELETE /api/admin/advanced/logo`), `name` in `frontend/package.json` → `amelilib-frontend`; backend 315 + frontend 146 green tests; branch `features/implementazione_am13`.

**AM14 (outside the phase, requested in S62): CLOSED (S62)** — app identity on the login screen: `GET /api/brand` **public** (no token, `AuthFilter` whitelist) and the login screen shows the custom logo (or the default icon) and the app name configured in Settings → Advanced, also before authentication; backend 315 + frontend 148 green tests, green build; branch `features/implementazione_am14`.

**UX1 (outside the phase, requested in S63): CLOSED (S63)** — frontend-only UX improvements: Advanced tab reorganized into 2 container sections (Loans and CSV; App identity) with a single Salva (Save) button at the bottom; ESCI turned into a menu entry with a log-out icon in the user area of the sidebar (under Impostazioni (Settings)), removed from the footer; 10-language i18n (400 keys/dictionary); frontend 151 green tests, green build; branch `features/implementazione_ux1`.

**UX1b (outside the phase, requested in S64): CLOSED (S64)** — logout reachable in the mobile version: user menu from the avatar in the topbar (visible only below the extended sidebar) with username/role + Profile, Settings (ADMIN only) and Exit; `popover.tsx` + `direction` prop (`up`/`down`); no new i18n keys; frontend 154 green tests, green build; branch `features/implementazione_ux1b`.

**UX3 (outside the phase, requested in S67): CLOSED (S67)** — in the Loans table, clicking the member's name opens a popup with the member's personal details and address, and clicking the book's title opens a popup with the book's information; backend: new `memberId` field in `LoanResponse` (backward-compatible) to enable `GET /api/members/{id}`; frontend: `useBookDetail`/`useMemberDetail` hooks (lazy fetching) + clickable title/name in `LoansPage` (2 label/value grid `Dialog`s); 10-language i18n (412 keys/dictionary); backend 315 + frontend 161 green tests, green build; branch `features/implementazione_ux3`.

**UX2 (outside the phase, requested in S65; follow-ups S66/S68): CLOSED (S65)** — login without the default-credentials hint, with the language selector and the author signature (Emanuele Paiano, also cited in README/package.json/pom.xml; **S66: the signature is the name only, as a link to <https://emanuelepaiano.com>** — **S68 (UX2c): the author's name/signature removed from the login screen**); **Guida** (Guide) entry in the topbar user menu and in the sidebar user area (next to Profile/Settings) → `#/guida` page showing the project documentation in an iframe (`docs/` → `frontend/public/docs`, packaged into the jar/Docker image, served on `/docs/index.html`); Advanced tab with a **Documentazione API** (API documentation) section and embedded Swagger UI browser (iframe `/swagger-ui.html`, Vite proxy in dev); 10-language i18n (405 keys/dictionary, `login.defaultHint` removed); no API change; frontend 158 green tests, green build; branch `features/implementazione_ux2`.

**v2.2 phase "Agent-ready" (planned in S71): COMPLETED (S80)** — AG1 MCP server core **CLOSED (S72–S73, merged into `develop` in S74 — commit `d016b15`)** (MCP Java SDK, Streamable HTTP `POST /mcp`, flag `amelilib.agent.enabled` default off), AG2 agent toggle in Settings → Advanced (ADMIN, i18n ×10, runtime enable/disable, priority **env > file > property** — S74), AG3 in-app chat assistant **CLOSED (S76–S77)** (`LlmProvider` OpenAI-compatible — local or cloud provider, `POST /api/assistant/chat`, TAG3.3 tests + docs), AG4 CLI (optional) **CLOSED (S78–S79)**: picocli `amelilib` CLI (second fat jar `amelilib-2.1.0-cli.jar` in the same module, via maven-assembly-plugin), commands mirroring the REST endpoints (`books`/`members`/`loans`/`locations` + `login`/`whoami`), token from `--token`/`AMELIB_TOKEN`/`~/.amelilib/config.json`, JSON output + optional `--table`; TAG4.1+TAG4.2 (S78) + TAG4.3 packaging + README (S79); verified against a running instance (login + full checkout→return cycle). **Phase closed in S80**: all acceptance criteria verified, `develop` green (381 backend tests, `mvn verify` + JaCoCo gate OK), docs aligned (AGENTS.md/PROGRESS.md); release `v2.2.0` (S81: pom `2.2.0`, Dockerfile/compose aligned, tag `v2.2.0` on `develop`).

**v2.3 phase "Notifications & Streaming" (planned in S82): COMPLETED (S92)** — NS1 SMTP settings + mail service **CLOSED (S83–S84)**, NS2 email templates + send/preview **CLOSED (S85–S86)**, NS3 notifications page in the SPA **CLOSED (S87–S88, merged into `develop` in S89)**, ST1 assistant streaming (backend SSE) **CLOSED (S89–S90, branch `features/implementazione_st1` merged into `develop`)**, ST2 assistant streaming (frontend typewriter) **CLOSED (S91, branch `features/implementazione_st2` merged into `develop`)** → **release `v2.3.0` (S92: pom `2.3.0`, Dockerfile/compose aligned, docs aligned, tag `v2.3.0` on `develop`)**.

**v2.4 phase "Assistant v2" (planned in S93): COMPLETED (S98)** — AG5 agent email tool **CLOSED (S94, branch `features/implementazione_ag5`)** (the assistant composes and sends free-form notification emails on request, `send_email` tool ADMIN only, reuses `MailService`), AG6 persistent chat history **CLOSED (S95–S96, branch `features/implementazione_ag6`)** (JPA `AssistantConversation` — messages as JSON TEXT, `AssistantConversationRepository`, `AssistantService` DB-persisted history with last-40 LLM window, 4 conversation endpoints, TAG6.3 SPA history sidebar with resume/delete), AG7 markdown rendering in the assistant **CLOSED (S97, branch `features/implementazione_ag7`)** (ChatGPT-style tables, code blocks, emojis; `react-markdown` + `remark-gfm`) → **release `v2.4.0` (S98: pom `2.4.0`, Dockerfile/compose aligned, docs aligned, tag `v2.4.0` on `develop`)**. ~4 sessions.

**v2.5 phase "Mobile & Assistant attachments" (planned in S101): COMPLETED (S106)** — UX5 mobile assistant **CLOSED (S102, branch `features/implementazione_ux5`)** (history toggle icon next to "Nuova conversazione" + button restyled), UX6 mobile bottom bar with the "Altro" tab for the user-zone items **CLOSED (S103, branch `features/implementazione_ux6`)** (bottom bar = 6 main items + "Altro" tab opening a bottom sheet with the role-filtered user-zone items, i18n `nav.more` ×10), AG8 assistant attachments **CLOSED (S104–S105, branch `features/implementazione_ag8` merged into `develop` in S106)** (TAG8.1 storage+API, TAG8.2 LLM vision/extraction, TAG8.3 frontend upload UI) → **release `v2.5.0` (S107: pom `2.5.0`, Dockerfile/compose aligned, docs aligned, tag `v2.5.0` on `develop`)**. ~5 sessions.

**AM15 (outside the phase, requested in S108): COMPLETED (S108–S112, branch `features/implementazione_am15`)** — book tags: dedicated `Tag` entity (`name` max 50, lowercased, unique) + `book_tag` join table (many-to-many), `/api/tags` CRUD (both roles, AM7 pattern), `tags` in Books request/response + `GET /api/books?tag=` filter, backup/CSV/reset integration, frontend (Tags column/filter/chips form + i18n ×10); backend **575 tests** green (`mvn verify`, JaCoCo OK), frontend **212 tests** green (Vitest), `tsc && vite build` green; branch `features/implementazione_am15` (merged into `develop` in S113). ~4 sessions.

**v2.6 phase "Ops & Automation" (planned in S115, 2026-12-05): COMPLETED (S124)** — OPS1 CI pipeline **CLOSED (S116–S118, verified on a real push: run `47917730206` green)**, OPS2 Docker tests **CLOSED (S117–S118, verified on a real push: run `47938965399` green)**, OPS3 Flyway migrations **CLOSED (S119–S124)** (explicit documented decision per AGENTS.md §8; per-engine baseline `V1__baseline.sql` + `ddl-auto` validate/none (B-33); verified on all 4 engines: H2 test suite, SQLite E2E S120, PostgreSQL/MySQL CI `engine-tests.yml` run `48344154848` green on `6058ea1`; backend CI `ci.yml` green after the S124 push — B-34 test-isolation fix), OPS4 scheduled overdue-loan email reminders **CLOSED (S122, branch `features/implementazione_ops4`, merged into `develop` in S123)** (NS2 follow-up, per-member cooldown via `OverdueReminderLog`) → **release `v2.6.0` (S125: pom `2.6.0`, Dockerfile/compose aligned, docs aligned, tag `v2.6.0` on `develop`)**. ~5-8 sessions.

### Operating rules
- One session = a maximum of 2 tasks; never skip a milestone (the dependencies are real: the M3 tests presuppose the M1 enums).
- At the end of a session: tick the tasks here, add the row to `PROGRESS.md` §3, update §1/§2 if the set of files changes.
- If a milestone turns out larger than expected, it is split into smaller tasks here — it is not quietly expanded.
