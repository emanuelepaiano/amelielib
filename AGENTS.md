# AGENTS — Manuale operativo per agenti di sviluppo

> **File di ingresso per ogni sessione.** Prima di scrivere codice: leggi questo file, poi `MILESTONES.md` (cosa fare), poi `PROGRESS.md` (dove siamo). A fine sessione aggiorna `PROGRESS.md`.
> Il prompt standard da incollare per aprire una sessione è in `PROMPT.md`.

## 1. Contesto

**Amelielib** è un'API REST Spring Boot che gestisce una biblioteca: libri, iscritti (members) e prestiti (loans). Stato attuale: **🟢 API + Frontend v2.1.0 (tag `v2.1.0` su `develop`), fasi v2.0 e v2.1 COMPLETATE** (M0–M5 chiuse in S3–S11 con tag `v1.0.0`; fase Frontend FE1–FE5 completata in S13–S17; fase v1.1: **FE6** ordini per colonna, **FE7** copie per libro, **FE8** lingua del libro, **FE9** login e **FE10** i18n IT/EN chiuse in S19–S23; fase v2.0 "Amelielib": **AM1** rename chiusa in S26, **AM2** ruoli/autorizzazione chiusa in S27–S29, **AM3** multi-DB chiusa in S30–S31, **AM4** pannello impostazioni chiusa in S32–S34 (TAM4.1 guard ruoli, TAM4.2 tab Utenti, TAM4.3 tab Database/Avanzate + endpoint avanzate, TAM4.4 pagina Profilo, TAM4.5 i18n/tipi/test), **AV1** avatar utente chiusa in S37, **LE1** estensione prestito chiusa in S39, **AM5** backup export/import chiusa in S43 (migrazione E2E H2→SQLite verificata, release `v2.0.0`); fase v2.1 pianificata in S42 — **AM6** descrizione libro + filtro genere chiusa (S44), **AM7** posizioni chiusa (S45), **AM8** notifica posizione chiusa (S46), **AM9** scorciatoie dashboard chiusa (S47), **AM10** export/import CSV chiusa (S50), **AM11** reset DB chiusa (S55–S56), **AM12** separatore CSV chiusa (S53) — **fase v2.1 COMPLETATA, release `v2.1.0` (S57) + **FE11** i18n 8 lingue chiusa (S59, branch `features/implementazione_fe11`) + **FE12** i18n 10 lingue chiusa (S60, branch `features/implementazione_fe12`) + **AM13** identità app (nome/slogan/logo configurabili) chiusa (S61, branch `features/implementazione_am13`), **AM14** identità app in login chiusa (S62, branch `features/implementazione_am14`), **UX1** ottimizzazioni UX (tab Avanzate + voce ESCI in sidebar) chiusa (S63, branch `features/implementazione_ux1`), **UX1b** menu utente in topbar (logout mobile) chiusa (S64, branch `features/implementazione_ux1b`), **UX2** login (selettore lingua, no hint default, firma autore — rimossa dalla schermata di login in S68/UX2c) + voce Guida (documentazione) + browser embedded Swagger in Avanzate chiusa (S65, branch `features/implementazione_ux2`), **UX3** Prestiti: popup informazioni iscritto/libro chiusa (S67, branch `features/implementazione_ux3`), **S69 (UX2d)**: rimosso il testo "API v1.0.0 · springdoc" dal fondo della sidebar e il pulsante Swagger in Avanzate apre `/swagger-ui.html` in una nuova scheda invece dell'iframe inline**): API compilabile, testata e deployata in Docker; SPA React in `frontend/` servita dallo stesso jar in produzione (same origin, zero CORS).

## 2. Stack

| Componente | Versione | Note |
|---|---|---|
| Java | 17 | target e runtime |
| Spring Boot | 3.2.5 | web + data-jpa + validation + actuator |
| Database | H2 (default), SQLite, PostgreSQL, MySQL | AM3: engine da `data/amelilib-settings.json` (scritto via `PUT /api/admin/settings`, letto all'avvio), profilo Spring (`h2`/`sqlite`/`postgres`/`mysql`) o env; priorità env > file > profilo. H2 file-based `jdbc:h2:file:./data/librarydb` (Docker volume `library-data`); in-memory nei test. Dialetto Hibernate auto-rilevato, tranne SQLite (`hibernate-community-dialects`) |
| Documentazione API | springdoc-openapi 2.5.0 | Swagger UI su `/swagger-ui.html`, spec su `/v3/api-docs` (unica sorgente di verità) |
| Test | spring-boot-starter-test + JaCoCo | 315 test backend (161 frontend); gate ≥ 80% line coverage sui service |
| Build/Deploy | Maven, Docker | jar via spring-boot-maven-plugin; `Dockerfile` multi-stage + `docker-compose.yml` (servizio singolo, healthcheck) |
| Frontend | Vite 6 + React 18 + TS | SPA in `frontend/`; Tailwind CSS + shadcn/ui; TanStack Query; client tipizzato da `/v3/api-docs`; i18n 10 lingue in-house IT/EN/FR/ES/DE/ZH/JA/AR/RU/FA (`src/i18n/`, nessuna dipendenza aggiuntiva, FE10/FE11/FE12); Vitest + Testing Library; in produzione impacchettata nel jar (`classpath:/static`) |

Assenze note (opzioni future, non bloccanti): CI (T5.5), PostgreSQL/Flyway, test in Docker.

## 3. Architettura

```
src/main/java/com/emanuelepaiano/amelilib/
├── LibraryApplication.java       # entry point
├── model/                        # Book, Member, Loan, User (FE9, campo active AM2), Location (AM7) + enum BookStatus/LoanStatus/Role (AM2)
├── repository/                  # 5 interfacce JpaRepository (+ JpaSpecificationExecutor per filtri)
├── service/                    # Book/Member/Loan/User (AM2), Location (AM7) + AuthService (FE9), PasswordHasher, SortSpec, DbSettingsService (AM3), AdvancedSettingsService + LoanPeriodProvider (AM4), BackupService (AM5: export/import atomici), CsvService (AM10: export/import CSV atomici) (@Transactional sui writer)
├── config/                     # DataSeeder (seed admin, FE9), AuthFilter (protezione /api/**, FE9; guard /api/admin/** + utente nella request, AM2), DbSettingsEnvironmentPostProcessor (AM3: legge data/amelilib-settings.json all'avvio, registrato in META-INF/spring.factories)
├── dto/                        # record di richiesta/risposta (i controller non espongono entità JPA)
├── exception/                  # ResourceNotFoundException, BusinessException, UnauthorizedException (FE9), ForbiddenException (AM2), GlobalExceptionHandler
└── controller/                 # 11 classi @RestController (annotazioni @Operation/@Tag per springdoc; + BrandController AM13)
frontend/                      # SPA (Vite + React + TS, Tailwind, TanStack Query) — FE1–FE12 + AV1/LE1/AM4 (login, guard rotte, i18n 10 lingue: `src/i18n/` + selettore in topbar; tab Backup AM5 in Impostazioni)
src/main/resources/
└── application.properties
src/test/java/com/emanuelepaiano/amelilib/   # unit service, slice repository, integrazione API (284 test)
Dockerfile, docker-compose.yml       # deploy single container (healthcheck + volume)
```

Flusso: Controller → Service → Repository → H2. Entità: `Book`, `Member`, `Loan`; i prestiti riferiscono `bookId`/`memberId` (S8) e `LoanResponse` è arricchito con titolo/nome + campo `overdue`. La spec OpenAPI è generata da springdoc; `swagger.yaml` e `docs.html` sono stati eliminati in S11.

## 4. Mappa API completa (v2.1.0)

| Metodo | Endpoint | Note |
|---|---|---|
| GET | `/api/books?title=&language=&genre=&status=&locationId=&page=&size=` | lista paginata con filtri (title/language/genre: sottoset case-insensitive, AM6 — `title` cerca anche nella `description` del libro; locationId: ID esatto della posizione, AM7); arricchita con `locationId`/`locationName` (AM7) |
| GET | `/api/books/{id}` | |
| POST | `/api/books` | validazione Bean; `description` opzionale (AM6); `locationId` opzionale, **400** se la posizione non esiste (AM7) |
| PUT | `/api/books/{id}` | |
| DELETE | `/api/books/{id}` | 400 se ha prestiti associati (anche restituiti, fix S58) |
| GET | `/api/members?firstName=&lastName=&active=&page=&size=` | lista paginata con filtri |
| GET | `/api/members/{id}` | |
| POST | `/api/members` | default: `active=true`, `registrationDate=oggi`; `street`/`zipCode`/`city`/`province` opzionali (indirizzo di domicilio) |
| PUT | `/api/members/{id}` | aggiorna nome/cognome/email/telefono + indirizzo (opzionale, assente → svuotato); `active` opzionale per attivare/disattivare (assente → invariato) |
| DELETE | `/api/members/{id}` | 400 se ha prestiti associati (anche restituiti, fix S58) |
| GET | `/api/members/{id}/loans` | aggiunto S8 (sostituisce l'alias per nome, rimosso in S11) |
| GET | `/api/loans?status=&overdue=&q=&page=&size=` | filtri status/overdue + ricerca `q` (libro/iscritto) |
| GET | `/api/loans/{id}` | |
| POST | `/api/loans` | check-out atomico (libro → CHECKED_OUT); date opzionali, dueDate default = checkout + durata predefinita (configurabile via `/api/admin/advanced`, default 14gg) |
| POST | `/api/loans/{id}/return` | return atomico (libro → AVAILABLE) |
| POST | `/api/loans/{id}/extend` | LE1: estende un prestito attivo a una nuova scadenza — body `dueDate` (obbligatoria); solo prestiti `PENDING` non scaduti, nuova data successiva all'attuale → **400** altrimenti; 404 assente |
| GET | `/api/locations?q=&page=&size=` | AM7 (entrambi i ruoli): elenco paginato, filtro `q` (sottoset case-insensitive su nome/corridio); `display` = "Corridoio A · Scaffale 3" |
| GET | `/api/locations/{id}` | AM7: 404 assente |
| POST | `/api/locations` | AM7: 201; `name` obbligatoria, `corridor` opzionale |
| PUT | `/api/locations/{id}` | AM7: 404 assente; `corridor: null` rimuove il corridio |
| DELETE | `/api/locations/{id}` | AM7: 204; **400** se ci sono libri posizionati; 404 assente |
| POST | `/api/auth/login` | FE9: `username`/`password` → 200 con token (TTL 12h); **401** credenziali errate o utente disattivato; 400 body invalido |
| POST | `/api/auth/logout` | FE9: invalida il token dell'header `Authorization` → 204 |
| POST | `/api/auth/password` | AM2: cambio password del chiamante (`oldPassword`/`newPassword`); **401** vecchia password errata; invalida gli altri token dell'utente (il corrente resta valido) |
| GET | `/api/auth/me` | AV1: dati dell'utente autenticato — `username`/`role`/`avatar` (data URL o null) |
| PUT | `/api/auth/avatar` | AV1: imposta l'avatar — body `avatar` (data URL PNG/JPEG/WebP/GIF, max 256 KB); **400** formato non valido o oversize; 204 |
| DELETE | `/api/auth/avatar` | AV1: rimuove l'avatar → 204 (anche se già assente) |
| GET | `/api/admin/users?q=&page=&size=` | AM2 (solo ADMIN): elenco paginato, filtro `q` sull'username |
| POST | `/api/admin/users` | AM2 (solo ADMIN): 201; `username`/`password`/`role`; **400** username già in uso |
| PUT | `/api/admin/users/{id}` | AM2 (solo ADMIN): `role`/`password` (reset)/`active`; **400** nessun campo / auto-retrogradazione / ultimo ADMIN retrogradato, 404 assente |
| DELETE | `/api/admin/users/{id}` | AM2 (solo ADMIN): 204; **400** ultimo ADMIN, 404 assente |
| GET | `/api/admin/settings` | AM3 (solo ADMIN): configurazione DB corrente (file `data/amelilib-settings.json` o profilo/env); password mascherata |
| PUT | `/api/admin/settings` | AM3 (solo ADMIN): `dbType` (`h2`/`sqlite`/`postgres`/`mysql`) + `host`/`port`/`name`/`username`/`password` oppure `jdbcUrl`; **400** dbType non valido / campi obbligatori mancanti; per postgres/mysql, password assente → mantiene quella già salvata (la GET la restituisce solo mascherata); engine attivo dopo il restart |
| GET | `/api/admin/advanced` | AM4 (solo ADMIN): impostazioni avanzate — `loanDays` (durata predefinita del prestito in giorni, default 14), `csvDelimiter` (separatore di colonne CSV, default `,`) (AM12), `appName` (default `Amelielib`), `appTagline` (default `la libreria di amelie`), `logo` (data URL PNG o `null`) (AM13) |
| PUT | `/api/admin/advanced` | AM4 (solo ADMIN): body `loanDays` (≥ 1, **400** < 1/assente) + `csvDelimiter` opzionale (carattere singolo ≠ `"`/whitespace, **400** se invalido, assente → invariato, AM12) + `appName`/`appTagline` opzionali (non vuoti, max 100/200 caratteri, assenti → invariati, AM13) + `logo` opzionale (data URL PNG, max 256 KB, **400** se invalida, assente → invariato, AM13); attivo per i check-out senza `dueDate` esplicita, per export/import CSV e per la sidebar (AM13); salvato in `data/amelilib-advanced.json` |
| DELETE | `/api/admin/advanced/logo` | AM13 (solo ADMIN): rimuove il logo personalizzato (torna al logo predefinito); 204 anche se già assente; gli altri campi restano invariati |
| GET | `/api/brand` | AM13/AM14 (pubblico, nessun token): identità dell'app — mostrata nella sidebar dopo il login e nella schermata di login prima dell'autenticazione — `name` (default `Amelielib`), `tagline` (default `la libreria di amelie`), `logo` (data URL PNG o `null`) |
| GET | `/api/admin/backup/export` | AM5 (solo ADMIN): backup completo in JSON — books/members/loans/users con ID stabili (utenti con salt/hash + avatar) |
| POST | `/api/admin/backup/import` | AM5 (solo ADMIN): importa un backup JSON — atomico (una riga invalida → **400** con dettaglio per riga, nessun dato importato); ID riassegnati dal DB, riferimenti dei prestiti rimappati |
| POST | `/api/admin/reset` | AM11 (solo ADMIN): azzera tutti i dati di business — elimina in ordine prestiti → libri → iscritti → utenti — e ricrea `admin`/`admin` (subito loggabile); tutti i token di sessione invalidati; i file di configurazione restano invariati; 200 con i conteggi `{loans, books, members, users}` dei record eliminati |
| GET | `/api/export/books` | AM10 (tutti i ruoli autenticati): export CSV di tutti i libri — `text/csv` UTF-8 **con BOM**, tutte le righe, allegato `books-<data>.csv`; colonne `title, author, isbn, publishedDate, genre, language, copies, status, description, location` (display composto) |
| GET | `/api/export/members` | AM10 (tutti i ruoli): export CSV di tutti gli iscritti — colonne `firstName, lastName, email, active, registrationDate` |
| GET | `/api/export/loans` | AM10 (tutti i ruoli): export CSV di tutti i prestiti (solo export) — colonne `bookId, memberId, checkoutDate, dueDate, returnDate, status` |
| POST | `/api/import/books` | AM10 (tutti i ruoli): import CSV multipart (`file`) — **atomico**: una riga invalida → **400** "Riga N: motivo" (max 10 errori) e nessun dato importato; `title`/`author` obbligatorie; date ISO-8601; `copies` ≥ 1; `status` case-insensitive (vuoto → AVAILABLE); `description` max 4000; `location` = display esatto di una posizione esistente (riga in errore se assente); colonne extra (es. `id`) ignorate |
| POST | `/api/import/members` | AM10 (tutti i ruoli): import CSV multipart — atomico; `firstName`/`lastName`/`email` obbligatorie (email validata); `active` true/false case-insensitive (vuoto → true); `registrationDate` ISO-8601 (vuoto → oggi); colonne extra ignorate |

**FE9**: tutti i `/api/**` tranne `POST /api/auth/login` e `GET /api/brand` (AM14: identità dell'app mostrata anche in login) richiedono l'header `Authorization: Bearer <token>` → 401 JSON standard se assente/non valido. Utente di default: `admin`/`admin` (seed al primo avvio; password hash SHA-256 + salt, tabella `app_user`).
**AM2**: gli endpoint `/api/admin/**` richiedono il ruolo `ADMIN` → 403 JSON standard per gli altri ruoli. L'entità `User` ha il campo `active` (gli utenti disattivati non possono più autenticarsi); il cambio ruolo, il reset password, la disattivazione e la delezione invalidano i token in memoria dell'utente. **Guard ultimo Administrator**: la retrogradazione/delezione dell'unico ADMIN e l'auto-retrogradazione → 400 (l'app deve avere sempre almeno un ADMIN).

**Regola**: ogni cambio di endpoint va riflesso in `README.md` e nelle annotazioni `@Operation`/`@Tag` (springdoc, `/v3/api-docs` — unica sorgente di verità) nella stessa sessione.

## 5. Comandi di sviluppo

```bash
mvn spring-boot:run        # avvio locale, http://localhost:8080
mvn test                   # 315 test; `mvn verify` aggiunge il gate JaCoCo (≥ 80% sui service)
mvn -DskipTests package    # jar eseguibile target/amelilib-2.1.0.jar
docker compose up --build  # API completa in container, health su /actuator/health
```

## 6. Stato del codice — nota critica

Stato **🟢 API + Frontend v2.1.0 (tag `v2.1.0` su `develop`), fasi v2.0 e v2.1 COMPLETATE — AM1 rename chiusa (S26), AM2 chiusa (S27–S29), AM3 chiusa (S30–S31), AM4 chiusa (S32–S34: TAM4.1 guard ruoli + TAM4.2 tab Utenti + TAM4.3 tab Database/Avanzate e endpoint `/api/admin/advanced` + TAM4.4 pagina Profilo + TAM4.5 i18n/tipi/test), AV1 avatar chiusa (S37: `User.avatar`, `GET /api/auth/me`, `PUT/DELETE /api/auth/avatar`, Profilo + footer sidebar), LE1 estensione prestito chiusa (S39: `POST /api/loans/{id}/extend` + dialog Estendi in Prestiti), **AM5 backup chiusa (S43: TAM5.1 export/import atomico + TAM5.2 tab Backup in Impostazioni, TAM5.3 migrazione E2E H2→SQLite verificata, TAM5.4 release `v2.0.0`)**; **fase v2.1 COMPLETATA, release `v2.1.0` (S57: pom `2.1.0`, Dockerfile/compose allineati, tag su `develop`) — AM6 chiusa (S44: `Book.description` + filtro `genre`)**, **AM7 chiusa (S45: entità `Location`, `Book.locationId` nullable, CRUD `/api/locations` con guard delete, pagina Posizioni + colonna/combobox in Libri)**, **AM8 chiusa (S46: `LoanResponse.locationName` + pulsante Localizza con popover in Prestiti)**, **AM9 chiusa (S47: card/pannelli dashboard cliccabili → filtri `status`/`overdue` via URL search params in `BooksPage`/`LoansPage`)**, fix extra S47 (selettore righe per pagina 5/10/25/50 nelle tabelle, condivisa e persistita in `localStorage`), **fix S48** (indirizzo di domicilio iscritti `street`/`zipCode`/`city`/`province` opzionale + flag `active` modificabile via `PUT /api/members/{id}`; la ricerca titolo dei libri cerca anche nella `description`), **AM10 chiusa (S50: export CSV UTF-8 con BOM `GET /api/export/books|members|loans` + import CSV atomico `POST /api/import/books|members`, tutti i ruoli autenticati; `CsvToolbar` in Libri/Iscritti/Prestiti)**, **AM11 chiusa (S55–S56: `POST /api/admin/reset` solo ADMIN — azzera i dati di business, ricrea `admin`/`admin`, invalida tutti i token; zona a rischio in Impostazioni → Database con doppia conferma)**, **AM12 chiusa (S53: campo `csvDelimiter` nelle avanzate, nuova interfaccia `CsvConfigProvider`, writer+parser `CsvService` parametrati sul separatore, select nella tab Avanzate)**, **FE11 chiusa (S59: 6 dizionari i18n nuovi `fr/es/de/zh/ja/ar` — 391 chiavi ciascuno, `Lang`/`LANGS`/`getStoredLang` a 8 lingue, `fmtDate` locale-aware per tutte le lingue, nessun cambio API)**, **FE12 chiusa (S60: 2 dizionari i18n nuovi `ru/fa` — 391 chiavi ciascuno, `Lang`/`LANGS`/`getStoredLang` a 10 lingue, `fmtDate` locale-aware: `ru-RU` → gg.mm.aaaa, `fa-IR` con calendario gregoriano e numerazione latina → aaaa/mm/gg, nessun cambio API)**, **AM13 chiusa (S61: identità dell'app — `appName`/`appTagline`/`logo` in `GET/PUT /api/admin/advanced` (default `Amelielib`/`la libreria di amelie`, logo data URL PNG max 256 KB), `DELETE /api/admin/advanced/logo`, `GET /api/brand` per tutti i ruoli autenticati; sidebar mostra logo/nome/slogan dinamici dopo il login, tab Avanzate con campi nome/slogan + upload/rimozione logo PNG, i18n 10 lingue, `name` in `frontend/package.json` → `amelilib-frontend`), **AM14 chiusa (S62: `GET /api/brand` pubblico (nessun token) + logo personalizzato e nome dell'app visibili nella schermata di login)**, **UX1 chiusa (S63: ottimizzazioni UX frontend-only — form Avanzate in 2 sezioni container (Prestiti e CSV; Identità dell'app) con il tasto Salva unico in basso, ESCI come voce di menù con icona log-out sotto Impostazioni in sidebar, +2 chiavi i18n × 10 lingue → 400 chiavi/dizionario, nessun cambio API)**, **UX1b chiusa (S64: logout mobile — menu utente dall'avatar in topbar (visibile solo sotto la sidebar estesa) con Profilo, Impostazioni (solo ADMIN) ed Esci; `popover.tsx` + prop `direction` up/down; nessuna chiave i18n nuova, nessun cambio API)**, **UX2 chiusa (S65: frontend-only — login senza hint delle credenziali di default + selettore di lingua e firma dell'autore (Emanuele Paiano) in schermata (**S66**: firma = solo il nome, link a <https://emanuelepaiano.com> — **S68 (UX2c)**: nome/firma dell'autore rimossi dalla schermata di login); voce **Guida** nel menu utente topbar e nella zona utente sidebar (vicino a Profilo/Impostazioni) → pagina `#/guida` con la documentazione del progetto in iframe (`frontend/public/docs`, servita da `/docs/index.html`, impacchettata nel jar/immagine Docker); tab Avanzate con sezione **Documentazione API** e browser integrato Swagger UI (iframe `/swagger-ui.html`, proxy Vite in dev); +5 chiavi i18n × 10 lingue → 405 chiavi/dizionario (rimossa `login.defaultHint`), nessun cambio API), **UX3 chiusa (S67: Prestiti — click sul nome dell'iscritto → popup con contatti anagrafici + indirizzo di domicilio, click sul titolo del libro → popup con le informazioni del libro; nuovo campo `memberId` in `LoanResponse` (retrocompatibile), hook `useBookDetail`/`useMemberDetail` (lazy fetch), +7 chiavi i18n × 10 lingue → 412 chiavi/dizionario, +3 test frontend)**: backend **315 test** verdi (`mvn verify`, gate JaCoCo OK; la suite usa `app.auth.enabled=false` nella config di test, i test FE9/AM2/AM3/AM4/AV1/AM5/AM10/AM11/AM12/AM13/AM14 abilitano il filtro esplicitamente), frontend **161 test** verdi (Vitest + Testing Library), build `tsc && vite build` verde; `docker compose up --build` funzionante con health `UP`, SPA servita dallo stesso jar su `:8080` (same origin, zero CORS) e persistenza nel volume `library-data` (engine da `data/amelilib-settings.json`). Multi-DB verificato E2E su H2/SQLite/PostgreSQL/MySQL (S31). Defetti storici B-1…B-30 (tutti risolti) in `PROGRESS.md` §2.

## 7. Convenzioni per chi sviluppa

- **Iniezione dipendenzi**: constructor injection, mai `@Autowired` sui campi.
- **Stati**: usare enum (`BookStatus`, `LoanStatus`), mai stringhe magiche.
- **DTO**: le entità JPA non escono dai controller; usare record di richiesta/risposta in `dto/`.
- **Errori**: un unico `@RestControllerAdvice`; eccezioni di dominio `ResourceNotFoundException` (404) e `BusinessException` (400); body JSON `{timestamp, status, error, message}`.
- **Transazioni**: `@Transactional` sui metodi service che scrivono.
- **Validazione**: `spring-boot-starter-validation` + annotazioni sui DTO.
- **Lingua**: identificatori e codice in inglese; commenti, README e doc in italiano.
- **Frontend** *(dal FE1 in poi)*: codice solo in `frontend/` (mai mescolato al backend); **stringhe per l'utente mai hardcoded: sempre dai dizionari `frontend/src/i18n/` (it/en/fr/es/de/zh/ja/ar/ru/fa, FE10/FE11/FE12)** tramite `useI18n()`; tipi API generati da `/v3/api-docs` (niente tipi mantenuti a mano); la SPA non introduce modifiche all'API v1.0.0 (estesa in FE5/FE7/FE8/FE9 per campi/endpoint opzionali, spec springdoc aggiornata).
- **Commit unitari**: una task = un'unità di lavoro verificabile; mai mescolare milestone.
- **Flusso branch per milestone**: ogni milestone si sviluppa su un branch dedicato `features/implementazione_mX` (es. `features/implementazione_m2`; per il frontend `features/implementazione_feX`) staccato da `develop`; tutti i commit della milestone restano su quel branch. A fine milestone, solo se la build è verde e i criteri di accettazione passano, si merge in `develop` e si elimina il branch. `develop` deve restare sempre in uno stato compilabile.

## 8. Regole d'oro

- **Mai** rimuovere o ridenominare un endpoint senza aggiornare `README.md` e le annotazioni OpenAPI (springdoc) nella stessa sessione.
- **Sempre** verificare che `mvn -DskipTests package` passi a fine task backend (per i task frontend: `npm test` + build verde).
- **La spec OpenAPI è quella generata da springdoc** (`/v3/api-docs`): `swagger.yaml` e `docs.html` sono stati eliminati in S11 e non vanno reintrodotti.
- **PostgreSQL/Flyway**: restano opzione futura, da introdurre solo con decisione esplicita documentata (in M4 è stata scelta la persistenza H2 file).
- **Una milestone = un branch**: mai lavorare direttamente su `develop`; il merge avviene solo a milestone verificata (vedi §7 "Flusso branch per milestone").
- Aggiornare `PROGRESS.md` (sessioni + stato task) **prima di terminare la sessione**.
