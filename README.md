# Amelielib — Library REST API + SPA

Spring Boot REST API for managing a library: **books**, **members**, and **loans**, with a web SPA that consumes it.

**Project author**: **Emanuele Paiano**

- **Backend**: **Java 17** · **Spring Boot 3.2.5** · **Spring Data JPA** · **H2** (file-based for deployment, in-memory for tests) · **springdoc-openapi 2.5.0** · **Maven**
- **Frontend**: **Vite** · **React 18** · **TypeScript** · **Tailwind CSS** · **TanStack Query** · typed client generated from `/v3/api-docs` (openapi-typescript) · **Vitest** + Testing Library
- **Version**: **v2.6.0** (API + frontend, phase v2.0 "Amelielib", phase v2.1, phase v2.2 "Agent-ready", phase v2.3 "Notifications & Streaming", phase v2.4 "Assistant v2", phase v2.5 "Mobile & Assistant attachments" and phase v2.6 "Ops & Automation" complete: AM1 rename, AM2 roles/authorization, AM3 multi-DB, AM4 settings panel, AM5 backup export/import, AV1 avatar, LE1 loan extension, AM6 description + genre filter, AM7 locations, AM8 location notification, AM9 dashboard shortcuts, AM10 CSV export/import, AM11 database reset, AM12 configurable CSV delimiter, AG1 MCP server, AG2 agent toggle, AG3 in-app AI assistant, AG4 CLI, NS1 SMTP settings + mail service, NS2 email templates + send/preview, NS3 notifications page, ST1 assistant streaming (backend SSE), ST2 assistant streaming (frontend typewriter), AG5 agent email tool, AG6 persistent chat history, AG7 markdown rendering in the assistant, UX5 mobile assistant, UX6 mobile bottom bar, AG8 assistant attachments (upload + LLM vision/extraction), AM15 book tags, OPS1 CI pipeline, OPS2 Docker engine tests (PostgreSQL/MySQL), OPS3 Flyway migrations, OPS4 scheduled overdue-loan email reminders; tag `v2.6.0` on `develop`)

## Project structure

```
src/main/java/com/emanuelepaiano/amelilib/
├── LibraryApplication.java       # entry point
├── model/                        # JPA entities: Book, Member, Loan, User, Location (AM7), Tag (AM15), AssistantConversation (AG6), AssistantAttachment (AG8) + enums BookStatus, LoanStatus, Role
├── dto/                          # request/response records (entities never leave the controllers)
├── repository/                   # 8 JpaRepository interfaces (+ JpaSpecificationExecutor)
├── service/                      # domain logic, @Transactional on writers
├── controller/                   # 16 @RestController, constructor injection
└── exception/                    # GlobalExceptionHandler (@RestControllerAdvice)
src/main/resources/application.properties
src/test/java/…                   # unit tests (Mockito), slices (@DataJpaTest), integration (MockMvc)
frontend/                        # SPA (Vite + React + TS, Tailwind, TanStack Query)
├── public/docs/                # project documentation (Help page, packaged in dist)
├── src/pages/                   # Dashboard, Books, Members, Loans, Locations, Assistant, Guide, Login, Notifications, Profile, Settings
├── src/hooks/                  # TanStack Query queries/mutations per entity
├── src/components/ui/          # shadcn-style components (Button, Dialog, Table, Badge, …)
├── src/client/types.ts         # types generated from /v3/api-docs (npm run gen:types)
└── scripts/generate-types.mjs  # regenerate types from the live API
Dockerfile · docker-compose.yml · .dockerignore
```

## Local setup

```bash
# Backend (primo)
mvn spring-boot:run        # app su http://localhost:8080

# Frontend (secondo terminale)
cd frontend
npm install
npm run dev                # SPA su http://localhost:5173 (proxy /api → :8080)
```

- **Swagger UI**: <http://localhost:8080/swagger-ui.html> — it is the single source of truth for the spec (JSON at `/v3/api-docs`).
- **H2 console** (dev only): <http://localhost:8080/h2-console>, JDBC URL `jdbc:h2:file:./data/librarydb`.
- Input/output dates are **ISO-8601** (`yyyy-MM-dd`).

## CLI

A standalone command-line client for the REST API (AG4, v2.2 "Agent-ready"). It is built as a self-contained fat jar (`picocli` + Jackson, no Spring runtime) alongside the main application jar:

```bash
mvn -DskipTests package     # → target/amelilib-2.6.0.jar (app) + target/amelilib-2.6.0-cli.jar (CLI)
java -jar target/amelilib-2.6.0-cli.jar --help
```

**Configuration** — resolved in this order (first match wins): `--url`/`--token` options > environment variables `AMELIB_URL`/`AMELIB_TOKEN` > `~/.amelilib/config.json` > default `http://localhost:8080`. `login` writes the token to `~/.amelilib/config.json` so later commands need no flags.

**Commands** (mirror the REST endpoints):

| Command | Description |
|---|---|
| `login <user> <pass>` | Authenticate and store the token in the config file |
| `whoami` | Show the authenticated user (`GET /api/auth/me`) |
| `books` | `list` / `get` / `add` / `update` / `delete` |
| `members` | `list` / `get` / `add` / `update` / `delete` |
| `loans` | `list` / `get` / `checkout` / `return` / `extend` |
| `locations` | `list` / `get` / `add` / `update` / `delete` |

Output is pretty-printed JSON by default; add `--table` for a tabular view of list commands. Exit codes: `0` success, `1` API/business error, `2` usage error.

Example — a full checkout→return cycle against a running instance:

```bash
java -jar target/amelilib-2.6.0-cli.jar login admin admin
java -jar target/amelilib-2.6.0-cli.jar loans checkout --book-id 1 --member-id 1
java -jar target/amelilib-2.6.0-cli.jar books get 1          # status: CHECKED_OUT
java -jar target/amelilib-2.6.0-cli.jar loans return 11      # status: RETURNED
java -jar target/amelilib-2.6.0-cli.jar books get 1          # status: AVAILABLE
```

## Endpoints

Complete list with expected HTTP statuses. List endpoints return a `Page`
object (`content`, `totalElements`, `totalPages`, `number`, `size`, …) with `page` (default 0)
and `size` (default 10). Sorting is controlled with the optional parameter
`sort=field` or `sort=field,asc|desc` (sortable fields per entity:
books `title, author, publishedDate, status` · members `firstName, lastName,
registrationDate, active` · loans `id, checkoutDate, dueDate, returnDate, status`);
invalid field or direction → 400.

### Books

| Method | Path | Notes |
|---|---|---|
| GET | `/api/books` | filters: `title` (substring, case-insensitive — also searches the book's `description` and tag names, AM15), `language`, `genre` (substring, case-insensitive), `status`, `locationId` (exact location ID, AM7), `tag` (exact tag name, case-insensitive, AM15); ordering: `sort` (fields `title, author, publishedDate, genre, status`); paginated; enriched: `locationId`, `locationName` (composite display, AM7), `tags` (sorted tag names, AM15) |
| GET | `/api/books/{id}` | 404 if missing |
| POST | `/api/books` | 201; `title`/`author` required; `copies` optional (≥ 1, default 1, FE7); `language` optional (e.g. "Italiano", FE8); `description` optional (summary/review, max 4000 characters, AM6); `locationId` optional (existing location, **400 if not in DB**, AM7); `tags` optional (list of existing tag names, **400 if a name doesn't exist**, AM15) |
| PUT | `/api/books/{id}` | 404 if missing |
| DELETE | `/api/books/{id}` | 204; 404 if missing; **400 if it has associated loans (including returned, fix S58)** |

### Members

| Method | Path | Notes |
|---|---|---|
| GET | `/api/members` | filters: `firstName`, `lastName` (substring), `active`; ordering: `sort` (fields `firstName, lastName, registrationDate, active`); paginated |
| GET | `/api/members/{id}` | 404 if missing |
| GET | `/api/members/{id}/loans` | list (not paginated) of the member's loans |
| POST | `/api/members` | 201; `firstName`/`lastName`/`email` (valid) required; `street`/`zipCode`/`city`/`province` optional (residential address); defaults `active=true`, `registrationDate`=today |
| PUT | `/api/members/{id}` | 404 if missing; updates first name/last name/email/phone and the residential address (optional, missing → cleared); `active` optional to activate/deactivate the member (missing → unchanged) |
| DELETE | `/api/members/{id}` | 204; 404 if missing; **400 if it has associated loans (including returned, fix S58)** |

### Loans

| Method | Path | Notes |
|---|---|---|
| GET | `/api/loans` | filters: `status` (PENDING, RETURNED), `overdue=true`, `q` (searches by book title/author or member first/last name, substring case-insensitive); ordering: `sort` (fields `id, checkoutDate, dueDate, returnDate, status`); paginated. Each loan is enriched with `bookTitle`, `memberName` and `locationName` (display of the book's location, AM7; `null` if the book has none) and exposes `memberId` for the member detail (UX3) |
| GET | `/api/loans/{id}` | enriched: `bookTitle`, `memberName`, `memberId` (member detail, UX3), `locationName` (book location, `null` if missing), `overdue` |
| POST | `/api/loans` | 201; `bookId`/`memberId` required; defaults `checkoutDate`=today, `dueDate`=today + default loan period (configurable via `PUT /api/admin/advanced`, default 14 days). FE7: the loan is allowed as long as the active (PENDING) loans are < the book's `copies`; the book is `CHECKED_OUT` only if no copy is available (otherwise it stays `AVAILABLE`). 404 if book/member missing, 400 if member inactive, 400 if no copies available |
| POST | `/api/loans/{id}/return` | the book goes back to `AVAILABLE`, `returnDate` set; 400 if already returned |
| POST | `/api/loans/{id}/extend` | LE1: extends an active loan to a new due date — body `dueDate` (required); only non-overdue `PENDING` loans and a new date later than the current one → **400** otherwise; 404 if the loan is missing |

### Locations (AM7)

CRUD of book locations (shelves/corridors); available to both roles.
`Book.locationId` is nullable — no default record, books may stay without a location.

| Method | Path | Notes |
|---|---|---|
| GET | `/api/locations` | filters: `q` (substring case-insensitive on name or corridor); paginated; `display` = composite string "Corridoio A · Scaffale 3" |
| GET | `/api/locations/{id}` | 404 if missing |
| POST | `/api/locations` | 201; `name` required (e.g. "Scaffale 3"), `corridor` optional (e.g. "Corridoio A") |
| PUT | `/api/locations/{id}` | 404 if missing; `corridor: null` removes the corridor |
| DELETE | `/api/locations/{id}` | 204; 404 if missing; **400 if there are books positioned there** |

### Tags (AM15)

CRUD of book tags (labels); available to both roles. The `name` is normalized to
lowercase and unique (case-insensitive). `bookCount` = number of books that have the tag.

| Method | Path | Notes |
|---|---|---|
| GET | `/api/tags` | filters: `q` (substring case-insensitive on name); paginated; each tag enriched with `bookCount` |
| GET | `/api/tags/{id}` | 404 if missing |
| POST | `/api/tags` | 201; `name` required (max 50 chars); **400** if a tag with the same name (case-insensitive) already exists |
| PUT | `/api/tags/{id}` | 404 if missing; **400** if the new name is already used by another tag (case-insensitive) |
| DELETE | `/api/tags/{id}` | 204; removes the tag and its associations (join rows) from the books that use it; 404 if missing |

### Operations

| Method | Path | Notes |
|---|---|---|
| GET | `/actuator/health` | `{"status":"UP","groups":["liveness","readiness"]}`; used by the container healthcheck (the other actuator endpoints are hidden) |

### MCP server (AG1/AG2)

Model Context Protocol endpoint for AI agents (Streamable HTTP transport).
Disabled by default (`amelilib.agent.enabled=false`); when disabled, `POST /mcp`
returns **404**. When enabled it requires a valid Bearer token (**401** if
missing/invalid). The endpoint is a servlet outside the `DispatcherServlet`.
The server name comes from the brand settings (AM13, default `Amelielib`) and
the version mirrors the application version (`amelilib.version`).

**AG2**: the agent module can be toggled at runtime (no restart) from
Settings → Advanced (`agentEnabled` in `data/amelilib-advanced.json`). The
effective state has priority **env `AMELIB_AGENT_ENABLED` > file > property
`amelilib.agent.enabled`** (default off).

| Method | Path | Notes |
|---|---|---|
| POST | `/mcp` | MCP JSON-RPC over HTTP + SSE. `initialize` → 200 with an `Mcp-Session-Id` header (the `Accept` header must include both `application/json` and `text/event-stream`); notifications (e.g. `notifications/initialized`) → 202; requests (`tools/list`, `tools/call`, `resources/list`, `resources/read`) → SSE stream that closes after the response. 25 tools: books (`list_books`, `get_book`, `create_book`, `update_book`, `delete_book`), members (`list_members`, `get_member`, `create_member`, `update_member`, `delete_member`), loans (`list_loans`, `get_loan`, `checkout_book`, `return_loan`, `extend_loan`), locations (`list_locations`, `get_location`, `create_location`, `update_location`, `delete_location`), tags (`list_tags`, `get_tag`, `create_tag`, `update_tag`, `delete_tag`). `create_book`/`update_book` accept an optional `tags` array (existing tag names, error if a name doesn't exist; absent on update → unchanged) and `list_books` accepts an optional `tag` filter (exact name, case-insensitive). Tool results are JSON text; domain errors come back as `isError=true` with a message. One resource: `openapi://amelilib/v3/api-docs` — the OpenAPI 3.1 spec generated by springdoc (same content as `GET /v3/api-docs`), so agents can self-document the REST API |

### Assistant (AG3)

In-app AI chat assistant backed by a configurable OpenAI-compatible LLM
provider (local or cloud: OpenAI, Ollama, LM Studio, vLLM, Groq, OpenRouter).
Disabled by default: if no provider is configured (`llmBaseUrl`/`llmApiKey`/
`llmModel` in the advanced settings), the assistant endpoints return
**503** "no provider configured". The assistant reuses the AG1 tool
definitions via the OpenAI-compatible `tools` parameter (function calling):
the model picks the tools, the app executes them against the services and
feeds the results back (bounded loop, max 5 iterations, 60 s timeout).

Two modes: the blocking `POST /api/assistant/chat` (JSON request/response)
and the streaming `POST /api/assistant/chat/stream` (ST1, Server-Sent
Events, `text/event-stream`) — same conversation semantics, but the reply
arrives incrementally as `token` events, with `action` events for each
executed tool call and a final `done` event. The SPA's Assistant page
(`#/assistente`) uses the streaming endpoint (ST2): the reply is shown
token-by-token (typewriter effect), the action badges appear as the tools
execute, and the input is disabled while the stream is open; a missing
provider (503 before the stream) shows the "not configured" banner, a
mid-stream failure (502/504 `error` event) an error toast.

**Persistent conversations (AG6)**: the chat history is persisted in the
database (JPA entity `AssistantConversation`, one row per conversation with
the full message list as a JSON column), so a conversation survives a
restart and can be resumed from the conversation list. Each conversation
belongs to the user who started it: the list/detail/delete endpoints and
`POST /api/assistant/chat` with a `conversationId` return **404** for an
unknown or foreign conversation (never 403). The LLM window is the last 40
messages of the history (the database keeps the full history). A
conversation is created automatically on the first message (blank
`conversationId` → new conversation with a server-generated UUID id), or
explicitly with `POST /api/assistant/conversations` (optional `title`).
The title defaults to the first user message, truncated to 100 characters.

**Attachments (AG8)**: a conversation can carry files the user wants the
assistant to analyze — images (PNG/JPEG/WebP/GIF) and documents
(PDF/TXT/CSV/MD), max 5 MB each, uploaded with
`POST /api/assistant/conversations/{id}/attachments` and stored on disk
under `data/attachments/<conversationId>/` (metadata in the database).
When a chat turn includes `attachmentIds`, the attachments are sent to the
model: images as `image_url` parts (base64 data URLs, vision-capable
providers), documents as extracted text (TXT/CSV/MD read directly, PDF via
PDFBox) capped at 20,000 characters. Only the current turn's attachments
reach the model; the persisted history keeps plain text (no base64 in the
database). `attachmentIds` without a `conversationId` → **400**; an
unknown or foreign attachment → **404**. Deleting a conversation also
deletes its attachments (files + rows).

**Email tool (AG5)**: the assistant can also send free-form notification
emails through the `send_email` tool (arguments `to`, `subject` max 200
chars, `body` max 4000 chars), reusing the NS1 `MailService` (SMTP
configuration from the advanced settings). The tool is **exposed and
executed only for the ADMIN role**: for other roles it is not even listed
in the `tools` spec, and a direct call is rejected with a tool error.
Mail failures (service not configured → 503, SMTP transport error → 502)
come back to the model as tool error text, so the assistant can report the
failure to the user instead of crashing.

**PII**: with a cloud provider the book/member data leaves the machine.
Default = no provider (disabled). The API key is server-side only and masked
in `GET /api/admin/advanced` (never exposed to the SPA).

| Method | Path | Notes |
|---|---|---|
| POST | `/api/assistant/chat` | all authenticated roles (the role guard applies to the tools the model can call — the `send_email` tool, AG5, is available only to ADMIN). Body `message` (required) + `conversationId` (optional, to continue a conversation — AG6: blank creates a new persisted conversation with a server-generated UUID; unknown or foreign id → **404**) + `attachmentIds` (optional, AG8: ids of the conversation's attachments to analyze in this turn — images go to the model as `image_url` (vision), documents (PDF/TXT/CSV/MD) as extracted text capped at 20k characters; `attachmentIds` without a `conversationId` → **400**, unknown or foreign attachment → **404**). Response `reply` (the assistant's answer), `actions` (list of executed tool calls, for transparency), `conversationId` (echoed / new). **503** no provider configured; **502** provider error; **504** LLM call timeout (60 s) |
| POST | `/api/assistant/chat/stream` | ST1 (all authenticated roles; the `send_email` tool, AG5, is available only to ADMIN): streaming version of the assistant — same body (`message` + optional `conversationId` + optional `attachmentIds`, AG6/AG8 semantics as above), response `text/event-stream` (SSE). Events: `token` `{"text":"…"}` (reply chunks, in order), `action` `{"tool":"…"}` (one per executed tool call, before the reply that uses its result), `done` `{"conversationId":"…","actions":[…]}` (final, closes the stream), `error` `{"status":502|504,"message":"…"}` (mid-stream failure, closes the stream). Failures **before** the stream starts (no provider configured, unknown/foreign conversation, `attachmentIds` without a conversation) return the usual JSON error (**503**/**404**/**400**) instead of an SSE event. The blocking `POST /api/assistant/chat` is unchanged |
| GET | `/api/assistant/conversations?page=&size=` | AG6 (all authenticated roles): paginated list of the **caller's** conversations, `updatedAt` descending — `id`, `title`, `createdAt`, `updatedAt` |
| GET | `/api/assistant/conversations/{id}` | AG6 (all authenticated roles): conversation detail — `id`, `title`, `createdAt`, `updatedAt`, `messages` (full history, `role`/`content`); **404** if the conversation is unknown or belongs to another user |
| POST | `/api/assistant/conversations` | AG6 (all authenticated roles): creates an empty conversation — body `title` (optional, max 200 chars, absent → set from the first message) → 201 with `id`, `title`, `createdAt`, `updatedAt` |
| DELETE | `/api/assistant/conversations/{id}` | AG6 (all authenticated roles): deletes the caller's conversation → 204; **404** if unknown or belonging to another user |
| POST | `/api/assistant/conversations/{id}/attachments` | AG8 (all authenticated roles): uploads a file to the conversation — multipart part `file`; allowed types: images (PNG/JPEG/WebP/GIF) and documents (PDF/TXT/CSV/MD), max **5 MB** per file; `contentType` is derived from the extension (not the client-declared value); → 201 with the metadata (`id`, `conversationId`, `filename`, `contentType`, `size`, `createdAt`); **400** missing/empty part, unsupported type, or file over the limit; **404** if the conversation is unknown or belongs to another user. Files are stored on disk under `data/attachments/<conversationId>/` (outside the business database) |
| GET | `/api/assistant/conversations/{id}/attachments` | AG8 (all authenticated roles): lists the conversation's attachments (metadata only, chronological by `createdAt`) → 200; **404** if the conversation is unknown or belongs to another user |
| DELETE | `/api/assistant/conversations/{id}/attachments/{attachmentId}` | AG8 (all authenticated roles): deletes an attachment (file + metadata) → 204; **404** if the conversation or the attachment is unknown or belongs to another user. Deleting the conversation (`DELETE /api/assistant/conversations/{id}`) also removes all its attachments (files + rows) |

### Authentication (FE9)

| Method | Path | Notes |
|---|---|---|
| POST | `/api/auth/login` | 200: `token` (valid for 12 hours), `username`, `role`, `expiresAt`; **401** wrong credentials or deactivated user; 400 invalid body |
| POST | `/api/auth/logout` | 204; invalidates the token from the `Authorization` header (401 if the token is not valid) |
| POST | `/api/auth/password` | AM2: changes the password **of the caller** (body `oldPassword`/`newPassword`); 200 on success, **401** if the old password is wrong; invalidates the user's other tokens (the current one stays valid) |
| GET | `/api/auth/me` | AV1: data of the authenticated user: `username`, `role`, `avatar` (data URL or `null` if missing) |
| PUT | `/api/auth/avatar` | AV1: sets the caller's avatar — body `avatar` (base64 data URL `data:image/png|jpeg|webp|gif;base64,…`, max 256 KB); 204; **400** unsupported type, invalid base64, or image over the limit |
| DELETE | `/api/auth/avatar` | AV1: removes the caller's avatar → 204 (even if already missing) |

### User management (AM2, Administrator only)

| Method | Path | Notes |
|---|---|---|
| GET | `/api/admin/users` | paginated list; filter `q` (username, substring case-insensitive); response `id, username, role, active, createdAt` |
| POST | `/api/admin/users` | 201; `username`/`password`/`role` (`ADMIN`/`OPERATOR`) required; **400** if the username is already in use |
| PUT | `/api/admin/users/{id}` | updates one or more fields: `role`, `password` (reset), `active`; 200; **400** if no field is present, if there is an auto-demotion or the demotion of the last Administrator, 404 if the user is missing |
| DELETE | `/api/admin/users/{id}` | 204; **400** if it is the last Administrator, 404 if the user is missing |

### Database settings (AM3, Administrator only)

| Method | Path | Notes |
|---|---|---|
| GET | `/api/admin/settings` | current database configuration: from the file `data/amelilib-settings.json` if present, otherwise from the active profile/env; the password is masked (`••••••`) |
| PUT | `/api/admin/settings` | saves the configuration: `dbType` (`h2`, `sqlite`, `postgres`, `mysql`) + `host`/`port`/`name`/`username`/`password` or an explicit `jdbcUrl`; **400** if `dbType` is invalid or required fields are missing for postgres/mysql. For postgres/mysql, if no password is provided the already-saved one is kept (useful because the GET returns it masked only). The new engine is active **after the app restart** |

### Advanced settings (AM4, Administrator only)

| Method | Path | Notes |
|---|---|---|
| GET | `/api/admin/advanced` | current advanced settings: `loanDays` (default loan period in days, default 14), `csvDelimiter` (CSV column delimiter, default `,`), `appName` (default `Amelielib`), `appTagline` (default `la libreria di amelie`), `logo` (PNG data URL or `null`) (AM13), `agentEnabled` (AG2: **effective** enablement of the agent/MCP module — priority env `AMELIB_AGENT_ENABLED` > file > property `amelilib.agent.enabled`, default `false`), `llmBaseUrl`/`llmApiKey`/`llmModel` (AG3: OpenAI-compatible LLM provider for the assistant; `llmApiKey` masked, absent = assistant disabled), `smtpHost`/`smtpPort` (default 587)/`smtpUsername`/`smtpPassword` (masked `••••••`, never in clear)/`smtpFrom`/`smtpFromName` (optional)/`smtpUseTls` (default `true`) (NS1: SMTP configuration for email notifications; missing host or from = mail service disabled), `overdueRemindersEnabled` (OPS4: enables the hourly overdue-loan email reminder job, default `false`), `overdueRemindersEveryDays` (OPS4: cooldown in days between two reminders for the same member, default 7) |
| PUT | `/api/admin/advanced` | body `loanDays` (≥ 1) + `csvDelimiter` optional (single character, different from `"` and from whitespace/newline; missing → unchanged) + `appName`/`appTagline` optional (AM13: non-empty, max 100/200 characters, missing → unchanged) + `logo` optional (AM13: PNG data URL, max 256 KB, missing → unchanged, **400** if invalid) + `agentEnabled` optional (AG2: enables/disables the agent/MCP module at runtime, **no restart**; missing → unchanged; the env var `AMELIB_AGENT_ENABLED` takes priority over this value) + `llmBaseUrl`/`llmApiKey`/`llmModel` optional (AG3: OpenAI-compatible LLM provider for the assistant; missing → unchanged, `llmApiKey` blank → keeps the saved one, masked in the GET) + `smtpHost`/`smtpPort` (1–65535)/`smtpUsername`/`smtpPassword`/`smtpFrom`/`smtpFromName`/`smtpUseTls` optional (NS1: SMTP configuration for email notifications; missing → unchanged, `smtpHost`/`smtpFrom` blank → cleared, `smtpPassword` blank → keeps the saved one, never returned in clear, `smtpFrom` must be a valid email address, **400** if not) + `overdueRemindersEnabled` optional (OPS4: enables/disables the hourly overdue-loan email reminder job at runtime, **no restart**; missing → unchanged) + `overdueRemindersEveryDays` optional (OPS4: cooldown in days between two reminders for the same member, ≥ 1, **400** if < 1; missing → unchanged); the new values are active for check-outs **without an explicit `dueDate`**, for CSV export/import, for the sidebar (AM13), for the MCP endpoint (`POST /mcp`, AG2), for the assistant (`POST /api/assistant/chat` and `/api/assistant/chat/stream`, AG3/ST1), for email notifications (`POST /api/admin/notifications/test`, NS1) and for the overdue-loan email reminders (OPS4); saved in `data/amelilib-advanced.json` (outside the business database) |
| DELETE | `/api/admin/advanced/logo` | AM13: removes the custom logo (back to the default logo); 204 even if already missing; the other fields remain unchanged |

### App identity (AM13/AM14, public)

| Method | Path | Notes |
|---|---|---|
| GET | `/api/brand` | **public (no token, AM14)**: the app's name and tagline shown under the logo in the sidebar after login and on the login screen before authentication — `name` (default `Amelielib`) and `tagline` (default `la libreria di amelie`), always populated, + `logo` (custom PNG data URL or `null` = default logo). Configurable in Settings → Advanced (Administrator only) |

### Notifications (NS1, Administrator only)

| Method | Path | Notes |
|---|---|---|
| POST | `/api/admin/notifications/test` | NS1: sends a test email to verify the SMTP configuration. Body: `to` (recipient email address, required). **503** if the mail service is not configured (missing host or from in Settings → Advanced), **502** on SMTP transport error. The mail session is built on demand from the advanced settings (no restart) |

### Email notifications (NS2, Administrator only)

| Method | Path | Notes |
|---|---|---|
| GET | `/api/notifications/templates` | NS2: lists the email templates (`id`, `subject`, `body`). Stored in `data/amelilib-templates.json` (outside the business database); on first access the file is seeded with the two defaults `overdue` (overdue loans) and `generic` (free message). Templates are plain text with `{{placeholders}}` |
| PUT | `/api/notifications/templates/{id}` | NS2: customizes a template — body: `subject` (required, max 200 chars) + `body` (required, max 4000 chars). The template `id` is immutable. **404** if the id is unknown |
| POST | `/api/notifications/preview` | NS2: renders a template for a member without sending anything — body: `templateId` (required) + `memberId` (required) → `{subject, body}` with the `{{placeholders}}` substituted (`{{firstName}}`, `{{lastName}}`, `{{email}}`, `{{appName}}`, `{{appTagline}}`, `{{date}}`, `{{loanCount}}`, `{{overdueBooks}}`); unknown placeholders are left as-is. **404** if the template or the member is unknown |
| POST | `/api/notifications/send` | NS2: sends a template by email to a group of members — body: `templateId` (required) + `recipients` (`kind`: `OVERDUE` = all members with at least one overdue pending loan, or `MEMBERS` + `memberIds` list, required for `MEMBERS`) + optional `subject`/`body` (override the template's values, still rendered with the placeholders) → `{sent, failed, skipped, details: [{memberId, email, status: SENT/FAILED/NO_EMAIL, error?}]}`. Members without an email are skipped (`NO_EMAIL`); a transport failure marks the member `FAILED` without aborting the batch. **503** if the mail service is not configured, **404** if the template or a member is unknown, **400** if `memberIds` is empty/absent for `MEMBERS` or the body is invalid |

### Backup (AM5, Administrator only)

| Method | Path | Notes |
|---|---|---|
| GET | `/api/admin/backup/export` | complete JSON backup: `books`, `members`, `loans`, `users` with their current (stable) IDs. Each book includes its tag names (`tags`, sorted); loans reference the backup IDs; users include the password's salt and SHA-256 hash (never plaintext) and the avatar if present |
| POST | `/api/admin/backup/import` | imports a JSON backup — **atomic**: if even a single row is invalid → **400** with the per-row detail and no data is imported. Entities are created with IDs reassigned by the database; loan references (bookId/memberId) are remapped to the imported IDs (the import also works on a non-empty database: books/members/loans are added, never overwritten). Tags are identified by name: an existing tag is reused, a missing one is created (AM15). Users are identified by username: if it already exists in the database it is **updated** (salt/hash/role/active/avatar/createdAt) — required for migration between engines (the destination database already has the seeded `admin`) |

Migration flow between databases (with AM3): export the backup → change the engine
(`PUT /api/admin/settings` + restart) → import the backup.

### Database reset (AM11, Administrator only)

| Method | Path | Notes |
|---|---|---|
| POST | `/api/admin/reset` | wipes all business data — deletes in the order loans → tags (join rows, then `Tag`) → books → members → users — and recreates the default user `admin`/`admin` (immediately loggable). The file configuration (`data/amelilib-settings.json`, `data/amelilib-advanced.json`) remains unchanged. All session tokens are invalidated. 200 with the counts of deleted records `{loans, books, members, users, tags}`; ADMIN only (403 for other roles, 401 without token) |

### CSV (AM10, all authenticated roles)

| Method | Path | Notes |
|---|---|---|
| GET | `/api/export/books` | CSV export of **all books** (no pagination, ordered by ID) — `Content-Type: text/csv`, **UTF-8 with BOM** (Excel compatibility with accented characters), attachment `books-<date>.csv`. Columns: `title, author, isbn, publishedDate, genre, language, copies, status, description, location, tags` (`location` = composite display of the location, empty if missing; `tags` = tag names joined with `;`, a fixed separator distinct from the configurable column delimiter, AM15) |
| GET | `/api/export/members` | CSV export of **all members** — columns: `firstName, lastName, email, active, registrationDate` |
| GET | `/api/export/loans` | CSV export of **all loans** (export only) — columns: `bookId, memberId, checkoutDate, dueDate, returnDate, status` |
| POST | `/api/import/books` | CSV import of books (multipart, part `file`) — **atomic**: if even one row is invalid → **400** with the per-row detail ("Riga N: motivo" — row N: reason, row 1 is the header) and no data is imported. `title` and `author` required; `publishedDate`/dates ISO-8601; `copies` integer ≥ 1 (empty → 1); `status` AVAILABLE/CHECKED_OUT/RETURNED case-insensitive (empty → AVAILABLE); `description` max 4000 characters; `location` = exact display of an existing location (empty → none); `tags` = tag names joined with `;` — each must **already exist** in the database (a missing name → row error, AM15); extra columns (e.g. `id`) are ignored |
| POST | `/api/import/members` | CSV import of members — same atomic rules. `firstName`, `lastName` and `email` required (email validated); `active` true/false case-insensitive (empty → true); `registrationDate` ISO-8601 (empty → today); extra columns are ignored |

Column names are **canonical English, stable, and never translated** (the export → import
round-trip is identical regardless of the UI language). The
**column delimiter** is configurable in the advanced settings
(`csvDelimiter` via `/api/admin/advanced`, default comma): both export and import
use it, so the round-trip stays consistent (useful for Excel files with
` ; ` separator). The SPA shows the **Esporta CSV** (Export CSV) buttons (all 3 pages
Books/Members/Loans) and **Importa CSV** (Import CSV) (Books and Members only) with
client-side download and a confirmation dialog with the row count.

**All `/api/**` endpoints except `POST /api/auth/login` and `GET /api/brand` (AM14:
app identity also shown on the login screen) require the header**
`Authorization: Bearer <token>` — missing or invalid token → standard 401 JSON.
The `/api/admin/**` endpoints require the role **`ADMIN`** — other roles
receive a standard 403 JSON. Role changes, password resets, deactivation or
deletion of a user invalidate its in-memory tokens. **Last Administrator
guard** (AM2): demoting or deleting the sole remaining ADMIN
is rejected with 400, as is an administrator's self-demotion —
the app must always have at least one Administrator.
Default user: **`admin`/`admin`** (created automatically on first startup; the
password is stored as a salted SHA-256 hash, table `app_user`). Tokens live
in memory on the server: at every app restart the session must be redone.

## Database and profiles (AM3)

The app runs on **H2 (default)**, **SQLite**, **PostgreSQL** or **MySQL**.
The choice is made at startup, with this priority order:

1. **Environment variables** — `SPRING_DATASOURCE_URL`, `SPRING_DATASOURCE_DRIVER_CLASS_NAME`,
   `SPRING_DATASOURCE_USERNAME`/`PASSWORD` (and, for profiles, `SPRING_PROFILES_ACTIVE`).
   A complete override requires all connection fields: a partial override
   (e.g. only the URL) mixes values from different sources and can break the boot.
2. **File `data/amelilib-settings.json`** — written by `PUT /api/admin/settings`,
   read at startup (outside the business database; in the container it lives in the volume
   `library-data`): `{"dbType": "postgres", "host": "db", "port": 5432, "name": "amelilib",
   "username": "amelilib", "password": "…", "jdbcUrl": "jdbc:postgresql://db:5432/amelilib"}`
   (the `jdbcUrl` is always derived and saved by `PUT /api/admin/settings`).
3. **Active Spring profile** — `application-h2.properties` (default),
   `application-sqlite.properties`, `application-postgres.properties`,
   `application-mysql.properties`.

**Changing engine = new configuration + restart** (the `EntityManagerFactory` is
built at startup; no live switch). To migrate data between engines: JSON
export (AM5) → engine change → import. Data stays in the Docker volume
`library-data` (`./data/`) across restarts. The Hibernate dialect is
auto-detected from the JDBC URL, except SQLite which uses the dialect from
`hibernate-community-dialects` (not present in the core of Hibernate 6.4).

### Schema migrations (Flyway, OPS3)

The schema is managed by **Flyway** versioned migrations, not by Hibernate
auto-DDL. Migrations live in `src/main/resources/db/migration/<engine>/`
(`h2`, `sqlite`, `postgresql`, `mysql`); `FlywayEngineMigrationStrategy`
selects the folder from the JDBC URL scheme at startup.

- `V1__baseline.sql` = the current schema (generated from the JPA entities),
  applied with `baseline-on-migrate=true` and `baseline-version=1`: an
  existing database is baselined at v1 without touching its data, a fresh
  database is created by the migration.
- New entities/fields are added only via a new migration
  `V<n>__<description>.sql` (one per engine where the DDL differs).
- `spring.jpa.hibernate.ddl-auto` is **per engine**: `validate` for
  H2/PostgreSQL/MySQL (schema drift fails the boot), `none` for SQLite —
  the sqlite-jdbc driver reports `Types.INTEGER` for every integral column
  regardless of the declared type, so Hibernate schema validation can never
  pass on SQLite (identity columns must stay `integer primary key` to work).
  On SQLite the schema is owned by Flyway alone; drift on that engine is not
  caught at startup (accepted trade-off).

## Errors

All errors have the same JSON body:

```json
{
  "timestamp": "2026-11-14T12:00:00.000+00:00",
  "status": 400,
  "error": "Bad Request",
  "message": "Dati di richiesta non validi: title (titolo obbligatorio)"
}
```

| Status | Cause |
|---|---|
| 400 | Bean validation (`Dati di richiesta non validi: campo (motivo)` — invalid request data: field (reason)); invalid enum query parameter (`Parametro status non valido: FOO` — invalid status parameter: FOO); domain rules (no copies available, inactive member, delete with ongoing loans, double return); invalid `sort` (field/direction); last Administrator guard: self-demotion or demotion/deletion of the sole ADMIN (AM2); invalid database settings: invalid `dbType` or required fields missing for postgres/mysql (AM3); advanced settings: invalid CSV delimiter, empty or over-limit name/tagline, non-PNG logo or over 256 KB (AM4/AM12/AM13) |
| 401 | Not authenticated: missing/invalid token on a protected endpoint, or wrong credentials at login (FE9), wrong old password on password change (AM2) |
| 403 | Insufficient role: `/api/admin/**` endpoint with a role other than `ADMIN` (AM2) |
| 404 | `Libro non trovato` (book not found), `Iscritto non trovato` (member not found), `Prestito non trovato` (loan not found), `Utente non trovato` (user not found) |
| 500 | Unexpected internal error |

## curl examples

> **FE9**: the examples below require the `Authorization: Bearer <token>`
> header (obtained from login). Login is the only public endpoint.

```bash
# Login (FE9): get the token
curl -X POST localhost:8080/api/auth/login -H 'Content-Type: application/json' \
  -d '{"username":"admin","password":"admin"}'

# Create a book
curl -X POST localhost:8080/api/books -H 'Content-Type: application/json' \
  -d '{"title":"Dune","author":"Frank Herbert","isbn":"9780441172719","publishedDate":"1965-08-01","genre":"Fantasy"}'

# Create a member
curl -X POST localhost:8080/api/members -H 'Content-Type: application/json' \
  -d '{"firstName":"Mario","lastName":"Rossi","email":"mario@example.com"}'

# Create a member with a residence address (optional) and inactive status
curl -X POST localhost:8080/api/members -H 'Content-Type: application/json' \
  -d '{"firstName":"Anna","lastName":"Neri","email":"anna@example.com","street":"Via Torino 5","zipCode":"10100","city":"Torino","province":"TO","active":false}'

# Check-out (book 1, member 1)
curl -X POST localhost:8080/api/loans -H 'Content-Type: application/json' -d '{"bookId":1,"memberId":1}'

# List overdue loans
curl 'localhost:8080/api/loans?status=PENDING&overdue=true'

# Search loans by book or member (substring, case-insensitive)
curl 'localhost:8080/api/loans?q=Dune'

# Return
curl -X POST localhost:8080/api/loans/1/return

# Available books filtered by title
curl 'localhost:8080/api/books?title=Dune&status=AVAILABLE'

# Books sorted by title in descending order
curl 'localhost:8080/api/books?sort=title,desc'

# Books in a given language (substring, case-insensitive) — FE8
curl 'localhost:8080/api/books?language=ita'

# Books of a given genre (substring, case-insensitive) — AM6
curl 'localhost:8080/api/books?genre=fant'

# Search books by title or description (substring, case-insensitive)
curl 'localhost:8080/api/books?title=zanzibar'

# Create a location and assign a book (AM7)
curl -X POST localhost:8080/api/locations -H 'Content-Type: application/json' \
  -d '{"name":"Scaffale 3","corridor":"Corridoio A"}'
curl 'localhost:8080/api/books?locationId=1'
curl -X POST localhost:8080/api/books -H 'Content-Type: application/json' \
  -d '{"title":"Dune","author":"Frank Herbert","locationId":1}'

# Create a tag and list tags (AM15)
curl -X POST localhost:8080/api/tags -H 'Content-Type: application/json' \
  -d '{"name":"Fantasy"}'
curl 'localhost:8080/api/tags?q=fant'

# Create a book with tags and filter books by tag (AM15)
curl -X POST localhost:8080/api/books -H 'Content-Type: application/json' \
  -d '{"title":"Dune","author":"Frank Herbert","tags":["fantasy","epic"]}'
curl 'localhost:8080/api/books?tag=fantasy'

# Create a book with 3 copies (FE7)
curl -X POST localhost:8080/api/books -H 'Content-Type: application/json' \
  -d '{"title":"Dune","author":"Frank Herbert","copies":3}'

# Health
curl localhost:8080/actuator/health

# Logout (FE9): invalidate the token
curl -X POST localhost:8080/api/auth/logout -H "Authorization: Bearer <token>"

# Change the caller's password (AM2)
curl -X POST localhost:8080/api/auth/password -H "Authorization: Bearer <token>" \
  -H 'Content-Type: application/json' -d '{"oldPassword":"admin","newPassword":"nuova"}'

# Authenticated user's data (AV1): username, role, avatar
curl localhost:8080/api/auth/me -H "Authorization: Bearer <token>"

# Set the caller's avatar (AV1): base64 data URL, PNG/JPEG/WebP/GIF, max 256 KB
curl -X PUT localhost:8080/api/auth/avatar -H "Authorization: Bearer <token>" \
  -H 'Content-Type: application/json' \
  -d '{"avatar":"data:image/png;base64,iVBORw0KGgo…"}'

# Remove the avatar (AV1)
curl -X DELETE localhost:8080/api/auth/avatar -H "Authorization: Bearer <token>"

# Create a user (AM2, ADMIN only)
curl -X POST localhost:8080/api/admin/users -H "Authorization: Bearer <token>" \
  -H 'Content-Type: application/json' -d '{"username":"mario","password":"pw123","role":"OPERATOR"}'

# List users (AM2, ADMIN only)
curl 'localhost:8080/api/admin/users?q=mar' -H "Authorization: Bearer <token>"

# Current database settings (AM3, ADMIN only)
curl 'localhost:8080/api/admin/settings' -H "Authorization: Bearer <token>"

# Change the database: PostgreSQL (AM3) — active after restart
curl -X PUT localhost:8080/api/admin/settings -H "Authorization: Bearer <token>" \
  -H 'Content-Type: application/json' \
  -d '{"dbType":"postgres","host":"db.lab","port":5433,"name":"lib","username":"u1","password":"pw1"}'

# Advanced settings (AM4, ADMIN only): default loan duration
# + CSV delimiter (AM12) + app name/slogan/logo (AM13, optional)
curl 'localhost:8080/api/admin/advanced' -H "Authorization: Bearer <token>"
curl -X PUT localhost:8080/api/admin/advanced -H "Authorization: Bearer <token>" \
  -H 'Content-Type: application/json' \
  -d '{"loanDays":21,"csvDelimiter":";","appName":"Amelielib","appTagline":"la libreria di amelie"}'

# App identity (AM13/AM14): public endpoint (no token) — sidebar after login + login screen
curl 'localhost:8080/api/brand'
# Remove the custom logo (AM13, ADMIN only)
curl -X DELETE localhost:8080/api/admin/advanced/logo -H "Authorization: Bearer <token>"

# Backup (AM5, ADMIN only): export all data to a JSON file
curl 'localhost:8080/api/admin/backup/export' -H "Authorization: Bearer <token>" -o backup.json
# …after changing the engine (PUT /api/admin/settings + restart), import the backup
curl -X POST localhost:8080/api/admin/backup/import -H "Authorization: Bearer <token>" \
  -H 'Content-Type: application/json' \
  --data-binary @backup.json

# Reset the database (AM11, ADMIN only): wipes loans/books/members/users, recreates admin/admin
curl -X POST localhost:8080/api/admin/reset -H "Authorization: Bearer <token>"

# Export CSV (AM10): all rows, UTF-8 with BOM
curl 'localhost:8080/api/export/books' -H "Authorization: Bearer <token>" -o books.csv
# Import CSV (AM10): atomic, one invalid row → 400 with no data imported
curl -X POST localhost:8080/api/import/books -H "Authorization: Bearer <token>" \
  -F 'file=@books.csv'
```

## Tests

```bash
mvn test        # 575 tests: unit (Mockito), slice (@DataJpaTest), integration (@SpringBootTest + MockMvc)
mvn verify      # adds the JaCoCo report and the ≥ 80% line coverage gate on services
```

Coverage report: `target/site/jacoco/index.html`.

### Engine smoke tests (OPS2, testcontainers)

The suite includes a smoke subset that runs against **real database engines** instead of H2: `PostgresSmokeIntegrationTest` (PostgreSQL 16) and `MysqlSmokeIntegrationTest` (MySQL 8), started as containers via [Testcontainers](https://java.testcontainers.org/). Each engine runs the books/members/loans CRUD, the backup export/import round-trip and the books CSV export/import round-trip through the API (auth enabled, `admin`/`admin`).

- **Docker available** → the containers start and the tests run (this is what CI does: the `Engine tests (testcontainers)` workflow in `.github/workflows/engine-tests.yml`).
- **Docker unavailable** → the tests are **skipped** (not failed), so a local `mvn verify` stays green without Docker.

```bash
mvn test -Dtest='PostgresSmokeIntegrationTest,MysqlSmokeIntegrationTest'   # run only the engine smoke suite
```

## Frontend (SPA)

SPA in `frontend/` that consumes the API: Dashboard, Books, Members, Loans, Locations (AM7), Assistant, Guide, Login, Notifications, Profile, Settings — CRUD with filters and pagination, search in all tables (for loans via `GET /api/loans?q=`), **sorting by column** (header click: asc → desc → none cycle, executed on the API side via `sort`), **Copies** column (`available/total`) with `copies` field in the book form (FE7), **Language** column/filter (FE8), **Location** column and location combobox in the book form (AM7), **Locations** page (CRUD of shelves/corridors, AM7), **Locate** button on the loan row with a popover of the book's location (AM8), **dashboard shortcuts** — the Dashboard cards and panels navigate to the corresponding table with the filter already set (e.g. "Available" → `/libri?status=AVAILABLE`; the `status`/`overdue` filters of Books/Loans are read from and updated in the URL, shareable) (AM9), **configurable rows per page** — a selector (5/10/25/50) in the pagination bar of every table, shared choice remembered across sessions, check-out/return flows, search selectors (comboboxes) in the "New loan" modal (only books with available copies), overdue highlighting, light/dark theme. **FE9**: **login** screen (the default user `admin`/`admin` is created on first startup, but the screen no longer references it — UX2) with the token persisted in `localStorage`; without an active session the app redirects to `#/login`, a 401 from the API does the same; **Exit** menu item with log-out icon in the sidebar user area, under Settings (UX1, S63 — previously a button in the footer, which now only shows avatar/username/role); in the mobile/compact version (below 861px) the avatar in the topbar opens a **user menu** with Profile, Settings (Administrator only) and Exit (UX1b, S64). **FE10**: **multilingual** UI with a selector in the topbar (see below). **FE11**: extended to **8 languages** — IT/EN/FR/ES/DE/中文/日本語/العربية — with locale-formatted dates. **FE12**: extended to **10 languages** — added Русский and فارسی (Persian) — with locale-formatted dates (Persian uses the Gregorian calendar and Latin numerals). **AM13**: **app identity** — the sidebar shows the app's name and tagline under the logo (`GET /api/brand`, default `Amelielib` / `la libreria di amelie`) and the custom logo if configured (PNG); in **Settings → Advanced** the Administrator can change the name, tagline and logo (PNG upload max 256 KB, removal with a dedicated button). **AM14**: **app identity on login** — `GET /api/brand` is **public** (no token) and the login screen shows, before sign-in, the custom logo (or the default icon) and the configured app name. **UX2**: the login screen also has the **language selector** (FE10); the **author's signature** (the name **Emanuele Paiano** as a link to the site <https://emanuelepaiano.com>) was **removed from the login screen** in **UX2c** (S68); the **Help** item (question icon) is in the topbar user menu and in the sidebar user area, next to Profile and Settings: it opens the `#/guida` page showing the project documentation in an internal browser (iframe on `/docs/index.html`); the **Settings → Advanced** tab has an **API Documentation** section whose **Open Swagger** button opens the Swagger UI (`/swagger-ui.html`) in a **new browser tab** (since S69/UX2d: it used to be an embedded iframe browser). **AM4**: **Settings** page (`#/impostazioni`, Administrator only) with the **Users** tab (user CRUD: role, password reset, active flag, TAM4.2), the **Database** tab (DB configuration, AM3, + reset risk zone, AM11), the **Advanced** tab (loan days, CSV delimiter, app identity, agent toggle, LLM, SMTP, API documentation) and the **Backup** tab (export/import, AM5). **AV1/TAM4.4**: **Profile** page (`#/profilo`) — avatar upload/removal and password change. **AG3/ST2/AG6/AG7/AG8/UX4/UX5**: **Assistant** page (`#/assistente`) — streaming chat with typewriter effect (ST2), markdown rendering with ChatGPT-style tables and code blocks (AG7), persistent conversation history (AG6: right sidebar on desktop, slide-over panel on mobile, UX5), attachments (AG8: paperclip upload with pending/persisted chips — images reach the LLM as vision parts, documents are extracted server-side), the `send_email` tool is available to the Administrator only (AG5). **NS3**: **Notifications** page (`#/notifiche`, Administrator only) — SMTP status + test email, template editor, recipients, preview, send with per-member results. **AM15**: **Tags** — Tags column (badges) in the Books table, `?tag=` filter combobox, TagChips create/assign in the book form. **UX6**: mobile bottom bar (below 721px) — 6 main items + an "Altro" tab opening a bottom sheet with the role-filtered user-zone items (Profile, Settings, Notifications, Guide) + logout.

### Local development

```bash
# terminale 1 — backend su :8080
mvn spring-boot:run

# terminale 2 — SPA su :5173 (Vite proxya /api → :8080)
cd frontend
npm install
npm run dev
```

Open <http://localhost:5173>.

### Interface language (FE10/FE11/FE12, i18n)

All user-facing strings (sidebar, topbar, pages, forms, toasts, empty states, pagination, login screen) are externalized in **10 JSON dictionaries**: `frontend/src/i18n/it.json` (reference), `en.json`, `fr.json`, `es.json`, `de.json`, `zh.json`, `ja.json`, `ar.json`, `ru.json`, `fa.json` — 524 keys each (the completeness of the other dictionaries is verified by the build, which types them against the keys of `it.json`). The `frontend/src/i18n/index.tsx` module exposes the provider (`I18nProvider`) and the `useI18n()` hook → `{ lang, setLang, t }`, where `t(key, params?)` translates the key (e.g. `t('loans.createdMsg', { title, name, date })`, `{{…}}` interpolation).

- **Selector**: in the topbar, next to the theme toggle; the options show the endonym (Italiano / English / Français / Español / Deutsch / 中文 / 日本語 / العربية / Русский / فارسی).
- **Default**: Italian; the choice is persisted in `localStorage` (key `lib-lang`, validated against the set of 10 languages) and survives refresh.
- **Dates**: `fmtDate(iso, lang)` in `frontend/src/lib/format.ts` formats according to the UI locale (`it-IT`, `en-GB`, `fr-FR`, `es-ES` → `dd/mm/yyyy`, `de-DE`/`ru-RU` → `dd.mm.yyyy`, `zh-CN`/`ja-JP` → `yyyy/mm/dd`, `ar-u-nu-latn` with Latin numerals, `fa-IR` with the Gregorian calendar — the default is the Persian jalali calendar — and Latin numerals → `yyyy/mm/dd`); day-first for it/en/fr/es/ar.
- **fetch wrapper error messages** (`frontend/src/lib/api.ts`) use the persisted language (no React context needed).
- **RTL note**: the interface stays `dir="ltr"` even in Arabic and Persian (layout not mirrored) — optional follow-up.

**Adding a language**: (1) copy `it.json` to `xx.json` and translate all the values (keys stay identical — the other dictionaries are typed against the keys of `it.json`, the build verifies completeness); (2) add the language to the `Lang` type, the `LANGS` constant (the endonym label appears in the selector) and `DICTS` in `frontend/src/i18n/index.tsx`; (3) add the locale to the `LOCALES` map in `frontend/src/lib/format.ts` if the date format changes.

### Types generated from the spec

`frontend/src/client/types.ts` is generated from `/v3/api-docs` (openapi-typescript, no hand-maintained types). With the backend running:

```bash
cd frontend
npm run gen:types
```

### Frontend tests and build

```bash
cd frontend
npm test        # Vitest + Testing Library: happy/error paths of the pages + fetch wrapper
npm run build   # tsc (tipi) + vite build → dist/
```

### Local production (without Docker)

```bash
cd frontend && npm run build
cd ..
cp -r frontend/dist static
SPRING_WEB_RESOURCES_STATIC_LOCATIONS=file:./static mvn spring-boot:run
# SPA su http://localhost:8080
```

## Docker deployment

```bash
docker compose up --build -d
```

- **Image**: multi-stage build (`Dockerfile`) — frontend stage (Node → `dist/`), Maven stage, Alpine runtime with only the headless JRE 17, non-root user.
- **SPA**: in production it is served from the same container at <http://localhost:8080> (static resources in `/app/static`, same origin, zero CORS); `docker-compose.yml` is unchanged (single service).
- **Health check**: `GET /actuator/health` (configured in `docker-compose.yml`, `liveness`/`readiness` groups).
- **Persistence**: H2 file-based (`jdbc:h2:file:./data/librarydb`) in a Docker volume (`library-data` → `/app/data`): data survives `docker compose down && docker compose up`. **AM3**: engine selectable among H2/SQLite/PostgreSQL/MySQL — via `PUT /api/admin/settings` (file `data/amelilib-settings.json` in the volume), Spring profiles, or environment variables (see the "Database and profiles" section).
- **Swagger UI** reachable from the container at <http://localhost:8080/swagger-ui.html> (and, since UX2, also from Settings → Advanced, which opens it in a new tab — S69).
- **Documentation**: the project documentation is packaged in the image (`frontend/public/docs` → `dist/docs` → jar) and served by the container at <http://localhost:8080/docs/index.html>; it is the content of the **Help** item in the app.

## CI (GitHub Actions)

Every push and pull request to `develop` runs the CI pipeline (`.github/workflows/ci.yml`, OPS1 — v2.6 phase) with three independent jobs:

- **backend** — JDK 17 (Temurin), `mvn -B verify`: full test suite (575 tests) + JaCoCo gate (≥ 80% line coverage on services); on failure the `target/` directory is uploaded as an artifact.
- **frontend** — Node 20, `npm ci`, `npm test` (Vitest, 212 tests) and `npm run build` (`tsc --noEmit && vite build`).
- **docker** — builds the production image (`docker build -t amelilib:ci .`) to verify the multi-stage `Dockerfile`; no image is pushed.

No secrets are required. A green run is the gate for merging a milestone branch into `develop`.

## Development conventions (excerpt from AGENTS.md)

- Constructor injection (never `@Autowired` on fields); states as enums, never magic strings.
- JPA entities do not leave the controllers: DTO records only, with Bean Validation on requests.
- A single `@RestControllerAdvice` for errors; `@Transactional` on writers.
- Every endpoint change must be reflected in the springdoc spec in the same session (Swagger UI is the single source of truth).
- Git flow: one milestone = one `features/implementazione_mX` branch from `develop`; merge into `develop` only when `mvn -DskipTests package` and the acceptance criteria are green.

## Roadmap / status

See `MILESTONES.md` (roadmap M0–M5, Frontend phase, v1.1, v2.0, v2.1, v2.2, v2.3, v2.4, v2.5 and v2.6 phases closed — release `v2.6.0`, + AM15 book tags closed in S108–S113) and `PROGRESS.md` (session log, defects, status).
