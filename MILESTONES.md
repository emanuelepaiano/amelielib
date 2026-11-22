# MILESTONES — Roadmap di refactor e deploy

> Roadmap per portare il progetto dal **non compilabile** a un'API **testata e deployabile in Docker**, in 6 milestone a dipendenza crescente. Ogni task riporta i defetti di `PROGRESS.md` che risolve. Una milestone si considera chiusa solo se tutti i criteri di accettazione passano.

```
M0 baseline ──► M1 refactor ──► M2 dominio ──► M3 test ──► M4 docker ──► M5 release
(compila e    (struttura       (regole di     (copertura  (deploy      (doc e
 si avvia)     pulita)         di business)    verificata)  container)  consegna)

Fase Frontend (proposta S12, da validare):
FE1 scaffold+Libri ──► FE2 Iscritti/Prestiti/Dashboard ──► FE3 test+Docker+doc

Fase v1.1 (pianificata S18):
FE6 ordini ──► FE7 copie ──► FE8 lingua ──► FE9 login ──► FE10 i18n ──► tag v1.1.0

Fase v2.0 (pianificata S25):
AM1 rename ──► AM2 ruoli/authz ──► AM3 multi-DB ──► AM4 impostazioni UI ──► AM5 backup+release v2.0.0

Fase v2.1 (pianificata S42):
AM6 descrizione+genere ──► AM7 posizioni ──► AM8 notifica posizione ──► AM9 dashboard ──► AM10 CSV ──► AM11 reset ──► AM12 separatore CSV
```

---

## M0 — Baseline compilabile e funzionante 🔴→🟢

**Obiettivo**: far compilare e avviarsi l'app, con tutti gli endpoint esistenti operativi. Nessuna rifattorizzazione estetica: solo riparare.

### Task
- [x] **T0.1** (B-1): creare `src/main/java/com/example/library/model/Book.java` — `@Entity`, campi `id, title, author, isbn, publishedDate (LocalDate), genre, status`; correggere gli import in `BookRepository`, `BookService`, `BookController` a `com.example.library.model.Book`
- [x] **T0.2** (B-4): aggiungere `@Entity` (e `@Table` dove utile) a `Member` e `Loan`
- [x] **T0.3** (B-2, B-6): riscrivere `LoanRepository.findByBookIdAndStatus` → `Optional<Loan> findActiveByBookId(Long bookId)` con query JPQL corretta (parametro o costante, nessun parametro orfano)
- [x] **T0.4** (B-5): correggere la query di ricerca per nome → `LIKE CONCAT('%', :name, '%')`
- [x] **T0.5** (B-2): allineare `LoanService.save` al nuovo repository (check `Optional`, throws su prestito attivo)
- [x] **T0.6** (B-3): correggere i due `catch` in `LoanController` — nel M0 basta restituire `ResponseEntity.badRequest().build()`; la risposta strutturata arriva in M1

### Criteri di accettazione
- [x] `mvn -DskipTests package` termina 0
- [x] `mvn spring-boot:run` avvia senza errori su `:8080`
- [x] CRUD completo di books/members funzionante via Swagger UI (`/swagger-ui.html`)
- [x] `POST /api/loans` + `POST /api/loans/{id}/return` funzionanti; doppio prestito sullo stesso libro → 400

> **Milestone M0: CHIUSA** (verificata in sessione S3, 2026-11-14: build verde, app avviata, tutti i criteri di accettazione soddisfatti via curl + Swagger UI).

**Dipendenze**: nessuna. **Stima**: 1 sessione.

---

## M1 — Refactor strutturale

**Obiettivo**: struttura del codice conforme alle convenzioni di `AGENTS.md` §7. L'API REST esterna non cambia (stessi endpoint, stesso JSON a parità di dati).

### Task
- [x] **T1.1** (B-10): enum `BookStatus` (`AVAILABLE`, `CHECKED_OUT`, `RETURNED`) e `LoanStatus` (`PENDING`, `RETURNED`); `@Enumerated(STRING)` sulle entità; eliminare le stringhe magiche ✅ S4
- [x] **T1.2** (B-11): DTO come `record` in package `dto/` — `BookRequest/BookResponse`, `MemberRequest/MemberResponse`, `LoanRequest/LoanResponse`; mappatura entità↔DTO nei service; i controller smettono di esporre entità JPA ✅ S4
- [x] **T1.3**: constructor injection in tutti i service e controller (togliere `@Autowired` da campi) ✅ S5
- [x] **T1.4** (B-12): package `exception/` — `ResourceNotFoundException` (404), `BusinessException` (400), `GlobalExceptionHandler` con `@RestControllerAdvice` + body JSON `{timestamp, status, error, message}`; i controller non fanno più `try/catch` ✅ S5
- [x] **T1.5**: `spring-boot-starter-validation` in `pom.xml`; `@NotBlank` su title/author/email, `@Email` su email, `@NotNull` sui campi obbligatori; `@Valid` sui body ✅ S7
- [x] **T1.6** (B-14): `BookService.update` → accetta un DTO completo, non 7 parametri ✅ S7
- [x] **T1.7** (B-13): `MemberRepository.findActive()` derivato da `findAllByActive(true)`; `MemberService.findActive` delega al repository ✅ S7
- [x] **T1.8**: `@Transactional` sui service writer; `spring.jpa.show-sql=false` mantenuto ✅ S7
- [x] **T1.9** (B-19): `publishedDate` come `LocalDate` end-to-end (entità, DTO, doc) ✅ S7

### Criteri di accettazione
- [x] `mvn -DskipTests package` verde; nessun `@Autowired` su campi, nessuna stringa di stato, nessun `try/catch` nei controller
- [x] Risorse inesistenti → 404 con body JSON; body invalidi → 400 con body JSON (verificati via Swagger)
- [x] Il JSON in/out degli endpoint è identico al pre-refactor (campo per campo)

> **Milestone M1: CHIUSA** (verificata in sessione S7, 2026-11-14: build verde; 404/400 JSON verificati via curl e Swagger UI; JSON in/out identico campo per campo; nessun `@Autowired` su campi, nessuna stringa di stato, nessun `try/catch` nei controller).

**Dipendenze**: M0. **Stima**: 1-2 sessioni.

---

## M2 — Logica di dominio corretta

**Obiettivo**: le regole di business sono complete e atomiche. L'API può cambiare qui: gli endpoint si normalizzano.

### Task
- [x] **T2.1** (B-9): `Loan` riferisce `bookId`/`memberId` (Long) e smette di duplicare `bookTitle`/`memberName` nel DB; `LoanResponse` arricchito con titoli/nomi in lettura; `GET /api/loans/member/{name}` → `GET /api/members/{id}/loans` (vecchio endpoint mantenuto come alias deprecato, rimosso in M5) ✅ S8
- [x] **T2.2** (B-7): check-out atomico: verifica libro esista → stato `AVAILABLE` → imposta `CHECKED_OUT` + crea prestito in **una transazione**; return: imposta `AVAILABLE` + `returnDate` nella stessa transazione ✅ S8
- [x] **T2.3** (B-8): validazioni di dominio — prestito solo su libri esistenti e disponibili; solo su iscritti esistenti e `active` ✅ S8
- [x] **T2.4**: stato di **overdue**: `LoanResponse.overdue = (status == PENDING && dueDate < today)`; endpoint `GET /api/loans?status=PENDING&overdue=true` (query params) ✅ S8
- [x] **T2.5**: `DELETE` di un libro con prestiti `PENDING` → 400 `BusinessException`; `DELETE` di un iscritto con prestiti attivi → 400 ✅ S8
- [x] **T2.6**: ricerca/paginazione — `GET /api/books?title=&status=&page=&size=` (stesso pattern per members e loans) ✅ S8

### Criteri di accettazione
- [x] Scenario completo via API: crea libro → crea iscritto → check-out (libro passa a CHECKED_OUT) → return (torna AVAILABLE); ogni passo verifica lo stato via `GET`
- [x] Prestito su libro assente/non disponibile o iscritto inattivo → 400
- [x] Eliminare libro/isritto con prestiti attivi → 400
- [x] Paginazione e filtri rispondono correttamente

> **Milestone M2: CHIUSA** (verificata in sessione S8, 2026-11-14: scenario E2E via curl — check-out/return con sincronizzazione stati, 404/400 su libro assente/non disponibile/iscritto inattivo, 400 su delete con prestiti in corso, paginazione e filtri (incluso `overdue`) verificati; doc README/swagger.yaml/docs.html allineate).

**Dipendenze**: M1. **Stima**: 1-2 sessioni.

---

## M3 — Test

**Obiettivo**: il comportamento è bloccato da test; `mvn test` è il gate per ogni modifica futura.

### Task
- [x] **T3.1** (B-16): `spring-boot-starter-test` in `pom.xml`; directory `src/test/java` ✅ S9
- [x] **T3.2**: unit test dei service (Mockito) — copertura di tutte le regole di M2: check-out/return atomici, conflitti, validationi di dominio, overdue ✅ S9
- [x] **T3.3**: test di slice dei repository (`@DataJpaTest`) — query di ricerca, `findActiveByBookId`, `findAllByActive` ✅ S9
- [x] **T3.4**: test di integrazione API (`@SpringBootTest` + `MockMvc`) — un percorso per endpoint: 200/201, 400, 404 con body JSON atteso ✅ S9
- [x] **T3.5**: `jacoco` opzionale in `pom.xml`; soglia suggerita: ≥ 80% line coverage sui service ✅ S9

### Criteri di accettazione
- [x] `mvn test` verde, 0 fallimenti
- [x] Ogni regola di business di M2 ha almeno un test nominativo
- [x] Il percorso E2E "libro → iscritto → check-out → return" è un test eseguibile

> **Milestone M3: CHIUSA** (verificata in sessione S9, 2026-11-14: `mvn verify` verde — 62 test, 0 fallimenti; unit test service (32), slice repository (13), integrazione API (17); JaCoCo line coverage sui service **97,1%** (≥ 80% soglia, check eseguito in fase `verify`; report `target/site/jacoco/index.html`). Test nominativi per ogni regola M2: `loanCheckoutReturnE2E_sincronizzaStati`, conflitti/validazioni, guard delete, overdue, filtri/paginazione.)

**Dipendenze**: M2. **Stima**: 1-2 sessioni.

---

## M4 — Docker e deploy

**Obiettivo**: `docker compose up --build` produce l'API funzionante con dati persistenti e health check.

### Task
- [x] **T4.1** (B-18): `Dockerfile` multi-stage — stage 1: `maven:3.9-eclipse-temurin-17` + `mvn package`; stage 2: runtime lean + solo jar + `EXPOSE 8080`; entrypoint `java -jar` ✅ S10 — *deviazione documentata*: base `alpine:3.22` + `openjdk17-jre-headless` (build musl nativa del repo Alpine) al posto di `eclipse-temurin:17-jre-alpine`: i tarball Temurin "standard" sono glibc e non girano su Alpine, e la base temurin-alpine portava l'immagine oltre il limite di 250 MB. Utente non root (`app`).
- [x] **T4.2**: `.dockerignore` (target/, .git/, .DS_Store, data/, *.md, IDE) ✅ S10
- [x] **T4.3**: `spring-boot-starter-actuator` — endpoint `/actuator/health` esposto, altri endpoint nascosti; gruppi `liveness`/`readiness` ✅ S10
- [x] **T4.4** (B-18): persistenza — H2 file-based (`jdbc:h2:file:./data/librarydb`) con volume Docker `library-data:/app/data`; overridibile via env `SPRING_DATASOURCE_URL` (esplicitato in compose) ✅ S10 — **decisione: H2 file** (semplice, nessun container aggiuntivo); PostgreSQL/Flyway resta opzione futura (T4.5 saltato)
- [ ] **T4.5** (opzionale, solo se scelta PostgreSQL) — saltato: scelta H2 file; il `docker-compose.yml` previsto in T4.6 è il servizio singolo `app` con healthcheck e volume
- [x] **T4.6**: verifica manuale — `docker compose up --build`, `curl /actuator/health` → `UP`, CRUD E2E via container, down/up → dati ancora presenti ✅ S10

### Criteri di accettazione
- [x] Build dell'immagine < 10 min, immagine finale < 250 MB
- [x] `docker compose up --build && curl /actuator/health` → `{"status":"UP"}`
- [x] I dati sopravvivono a `docker compose down && docker compose up`
- [x] Swagger UI raggiungibile a `localhost:8080/swagger-ui.html` dal container

> **Milestone M4: CHIUSA** (verificata in sessione S10, 2026-11-14: `docker compose up --build` verde; `GET /actuator/health` → `{"status":"UP","groups":["liveness","readiness"]}` e container `healthy`; E2E check-out/return via container con doppio-return 400; persistenza verificata con `down`/`up` (volume `library-data`); Swagger UI 200 dal container; immagine reale (push/`docker save`) **≈ 112 MB** < 250 MB — la "virtual size" di `docker images` (369 MB) è l'accounting delle layer non compresse, non la dimensione distribuita.)

**Dipendenze**: M3. **Stima**: 1 sessione (+1 se scelta PostgreSQL).

---

## M5 — Documentazione, igiene e release

**Obiettivo**: chi arriva da zero (umano o agente) può clonare, costruire e operare senza indovinare.

### Task
- [x] **T5.1** (B-15): README riscritto — struttura, setup locale, **setup Docker**, tabella completa endpoint con esempi curl, sezioni test e deployment ✅ S11
- [x] **T5.2** (B-15): `swagger.yaml` e `docs.html` **eliminati**; annotazioni `@Operation`/`@Tag` sui 3 controller; Swagger UI / `/v3/api-docs` è l'unica sorgente di verità ✅ S11
- [x] **T5.3** (B-17): `.gitignore` verificato (`target/`, `data/`, `.DS_Store`, IDE — già creato in S3); `git init`/commit già presenti (ripostoria attiva da S3); **tag `v1.0.0`** ✅ S11
- [x] **T5.4**: rimosso l'alias deprecato `GET /api/loans/member/{name}` (controller, service, test); percorso sconosciuto → 404 JSON nuovo handler `NoResourceFoundException` ✅ S11
- [ ] **T5.5**: opzionale — CI GitHub Actions: saltato (fuori scope della v1.0.0)

### Criteri di accettazione
- [x] Clone fresco → `docker compose up --build` → app UP, zero istruzioni non documentate usate
- [x] Una sola sorgente di verità per l'API (Swagger UI / `/v3/api-docs`)
- [x] `git log` coerente, `.DS_Store` e `target/` fuori dal repo

> **Milestone M5: CHIUSA** (verificata in sessione S11, 2026-11-15: spec springdoc unica con 8 path e 3 tag (Libri, Iscritti, Prestiti); alias deprecato rimosso (404 JSON); `mvn test` verde (61 test); README completo (setup locale/Docker, endpoint, errori, curl, test, deploy); tag `v1.0.0` su `develop`. Nota tecnica: Spring 6.1 lancia `NoResourceFoundException` per i percorsi sconosciuti — gestita esplicitamente come 404 per non essere catturata dall'handler generico 500.)

**Dipendenze**: M4. **Stima**: 1 sessione.

---

## Fase Frontend — SPA web

> Stato: **COMPLETATA** (validata e realizzata in S13–S15, 2026-11-15). Regime identico alle milestone: branch `features/implementazione_feX` staccato da `develop`, commit solo lì, merge in `develop` solo a criteri di accettazione verificati, `PROGRESS.md` aggiornato a fine sessione.

**Obiettivo generale**: una SPA che consuma l'API v1.0.0 **senza modificarla** (la spec `/v3/api-docs` resta unica sorgente di verità), servita dallo stesso jar in produzione (single container, zero CORS).

**Stack proposto**: Vite + React + TypeScript · Tailwind CSS + shadcn/ui · TanStack Query · client tipizzato generato da OpenAPI (openapi-typescript) · Vitest + Testing Library.

### FE1 — Scaffold e CRUD Libri

**Obiettivo**: base navigabile della SPA + CRUD completo libri.

- [x] **TFE1.1**: scaffold Vite + React + TS in `frontend/`; react-router (HashRouter, nessun cambio al backend); `vite.config.ts` con proxy `/api` → `localhost:8080` ✅ S13
- [x] **TFE1.2**: client API tipizzato generato da `/v3/api-docs` (openapi-typescript) + wrapper fetch che mappa gli errori `{timestamp, status, error, message}` in toast ✅ S13
- [x] **TFE1.3**: Tailwind CSS + shadcn/ui — tema con variabili CSS, `cn()`, componenti: Table, Dialog, Badge, Input, Select, Pagination, Button, Sonner ✅ S13
- [x] **TFE1.4**: TanStack Query per lo stato server (cache, refetch, paginazione) ✅ S13
- [x] **TFE1.5**: pagina **Libri** — tabella paginata, filtri `title`/`status`, form create/edit in Dialog, delete con gestione 400/404 ✅ S13

**Criteri di accettazione**
- [x] `npm run dev` (:5173) con backend su :8080: CRUD libri completo via UI (201/200/204, 404 e 400 in toast)
- [x] Tipi del client coerenti con `/v3/api-docs`, rigenerabili con un comando (`npm run gen:types`)
- [x] API v1.0.0 invariata: nessun endpoint modificato

> **Milestone FE1: CHIUSA** (S13, 2026-11-15: commit `745c511`, merge in `develop` `27bfe29`).

**Dipendenze**: nessuna (API chiusa in v1.0.0). **Stima**: 1-2 sessioni.

### FE2 — Iscritti, Prestiti e Dashboard

**Obiettivo**: schermate complete + flussi di business.

- [x] **TFE2.1**: pagina **Iscritti** — tabella con filtri `firstName`/`lastName`/`active`, CRUD, link ai prestiti dell'iscritto (`GET /api/members/{id}/loans`) ✅ S14
- [x] **TFE2.2**: pagina **Prestiti** — tabella con filtri `status`/`overdue`, badge `overdue`, form check-out (libro + iscritto), azione return ✅ S14
- [x] **TFE2.3** (opzionale): pagina **Dashboard** — contatori (libri disponibili, prestiti in corso, overdue) riutilizzando gli endpoint di filtro esistenti ✅ S14

**Criteri di accettazione**
- [x] Scenario E2E via UI: crea libro → crea iscritto → check-out (CHECKED_OUT) → return (AVAILABLE)
- [x] Prestito non valido (libro indisponibile / iscritto inattivo) → toast 400; righe overdue evidenziate
- [x] Paginazione e filtri funzionanti su tutte e 3 le entità

> **Milestone FE2: CHIUSA** (S14, 2026-11-15: commit `5be2110`, merge in `develop` `c987a2e`; fix mobile preview seguito in `4c287f8`).

**Dipendenze**: FE1. **Stima**: 2 sessioni.

### FE3 — Test, Docker e doc

**Obiettivo**: SPA testata, deployata nel singolo container esistente, documentata.

- [x] **TFE3.1**: Vitest + Testing Library — percorsi happy/error per books/members/loans e gestione errori del wrapper fetch ✅ S15
- [x] **TFE3.2**: `Dockerfile` multi-stage (stage `node` → `dist/` copiato in `static/` del jar); `docker-compose.yml` invariato (un solo servizio, same origin, zero CORS) ✅ S15
- [x] **TFE3.3**: README — sezione frontend (setup dev, build, deploy); AGENTS.md aggiornato (stack e convenzioni frontend) ✅ S15

**Criteri di accettazione**
- [x] Test frontend verdi (`npm test`): 27 test in 6 file
- [x] `docker compose up --build` → SPA servita su `:8080` + scenario E2E check-out/return funzionante
- [x] Clone fresco → dev e prod avviabili senza istruzioni non documentate

> **Milestone FE3: CHIUSA** (S15, 2026-11-15: `npm test` 27/27; `npm run build` verde; `docker compose up --build` → `GET /` restituisce la SPA, health `UP`, E2E check-out/return via container (CHECKED_OUT → AVAILABLE, loan RETURNED); igiene: `frontend/.vite/` de-traccato da git).

**Dipendenze**: FE2. **Stima**: 1-2 sessioni.

### FE5 — Ricerca in Prestiti e fix paginazione (fuori roadmap originale, richiesto a S17)

**Obiettivo**: rendere efficiente la tabella Prestiti con molti dati — ricerca per libro/iscritto (con nuovo parametro `q` sull'API) e correzione dei difetti di paginazione (B-23, B-24).

- [x] **TFE5.1** (backend): `GET /api/loans?q=` — ricerca sottoset case-insensitive su titolo/autore del libro o nome/cognome dell'iscritto; query risolve gli ID di `Book`/`Member` e filtra i prestiti (Specification; filtro `overdue` combinato in memoria); spec springdoc e README aggiornati ✅ S17
- [x] **TFE5.2** (frontend): search box in Prestiti (debounce 300 ms, azzera la pagina) + parametro `q` in `useLoans`; tipi client rigenerati da `/v3/api-docs` ✅ S17
- [x] **TFE5.3** (frontend): fix **B-23** — off-by-one in `Pagination.onPage` (il "precedente" era un no-op e il "successivo" saltava una pagina; tutte e 3 le tabelle) e **B-24** — clamp della pagina fuori range in Prestiti (allineato a Libri/Iscritti) ✅ S17
- [x] **TFE5.4**: test — backend 9 nuovi (unit `LoanService` ×4, slice `Book`/`Member` ×4, integrazione ×1), frontend 5 nuovi (`pagination.test.tsx` ×4, ricerca Prestiti ×1) ✅ S17

**Criteri di accettazione**
- [x] `mvn verify` verde: 70 test, gate JaCoCo ≥ 80% sui service soddisfatto
- [x] `npm test` 40/40 + `npm run build` verde
- [x] Ricerca per titolo/autore/nome/cognome verificata via API (curl + test di integrazione), combinabile con `status`/`overdue`
- [x] Paginazione: ‹/› naviga pagina per pagina in tutte le tabelle; pagina fuori range rientra all'ultima

> **Milestone FE5: CHIUSA** (S17, 2026-11-15: `mvn verify` verde (70 test, JaCoCo gate OK), `npm test` 40/40, build verde; verifica live: `GET /api/loans?q=…` per titolo/autore/nome/cognome + `status`, pagina vuota senza match).

**Dipendenze**: FE1–FE4. **Stima**: 1 sessione.

> **Fase Frontend: COMPLETATA** (S13–S17). Nota: l'API è stata ampliata in FE5 con il parametro opzionale `q` su `GET /api/loans` (nessun endpoint rimosso o ridenominato; spec springdoc aggiornata).

---

## Fase v1.1 — Evoluzioni richieste a S18 (FE6–FE10)

> Stato: **COMPLETATA** — FE6 (S19), FE7 (S20), FE8 (S21), FE9 (S22) e FE10 (S23) chiuse; **tag `v1.1.0`** su `develop`. Regime identico alle milestone precedenti: branch `features/implementazione_feX` staccato da `develop`, commit solo lì, merge in `develop` solo a criteri di accettazione verificati, `PROGRESS.md` aggiornato a fine sessione. Queste milestone cambiano l'API (nuovi campi/endpoint) → a chiusura si tagga **`v1.1.0`** su `develop`.

**Ordine consigliato e razionale**: FE6 (ordini, pura) → FE7 (copie, dominio) → FE8 (lingua, stesso modello di FE7) → FE9 (login, trasversale) → FE10 (i18n, tocca tutte le stringhe UI inclusa la login).

### FE6 — Ordini per colonna (Pageable)

**Obiettivo**: ordinare le tabelle (Libri, Iscritti, Prestiti) cliccando sulle intestazioni delle colonne; l'ordinamento è eseguito lato API con `Pageable` (`sort=campo,asc|desc`).

- [x] **TFE6.1** (backend): parametro `sort` opzionale su `GET /api/books`, `/api/members`, `/api/loans` — `PageRequest.of(page, size, Sort)` con whitelist di campi ordinabili per entità (campo non ordinabile → 400 JSON). Campi previsti: books `title, author, publishedDate, status`; members `firstName, lastName, registrationDate, active`; loans `id, checkoutDate, dueDate, returnDate, status` (eventuale `bookTitle`/`memberName` via JOIN solo se richiesto) ✅ S19
- [x] **TFE6.2** (frontend): intestazioni di colonna cliccabili nelle 3 tabelle (ciclo asc → desc → nessuno, indicatore visivo ↑/↓), sort nello `queryKey` TanStack Query, azzeramento di `page` al cambio di ordine ✅ S19
- [x] **TFE6.3**: test (integrazione: ordine asc/desc, campo invalido → 400; frontend: click header → param `sort` + page reset) + spec `@Operation` e README aggiornati ✅ S19

**Criteri di accettazione**
- [x] `GET /api/books?sort=title,desc` (e analoghi) restituisce pagine ordinate; sort invalido → 400
- [x] In UI il click su una colonna ordina la tabella con indicatore persistente tra le navigazioni di pagina
- [x] `mvn verify` + `npm test` + build verdi

> **Milestone FE6: CHIUSA** (S19, 2026-11-16: `mvn verify` verde — 81 test, gate JaCoCo OK; `npm test` 41/41 + build verde; verifica live `sort=title,desc` e 400 su campo non ordinabile. Nota: scoperto e risolto **B-25** — la navigazione tra pagine non avanzava perché il clamp si attivava durante il fetch della nuova pagina (fix: `placeholderData` nei hook).)

**Dipendenze**: nessuna. **Stima**: 1-2 sessioni.

### FE7 — Copie per libro

**Obiettivo**: ogni libro ha un attributo `copies` (numero di copie); la business logic del prestito considera le copie disponibili invece del binario `AVAILABLE`/`CHECKED_OUT`.

**Decisione di design da chiudere in apertura di milestone** (documentare in `PROGRESS.md`): `copies` int ≥ 1 (default 1 per i dati esistenti); regola check-out = `prestiti attivi del libro < copies`; `BookStatus` resta lo stato aggregato del libro (CHECKED_OUT solo se nessuna copia disponibile) oppure si introduce un campo derivato `availableCopies` in `BookResponse`.

- [x] **TFE7.1**: dominio — `Book.copies` (Bean Validation `@Min(1)`), DTO request/response, default 1 sui dati esistenti ✅ S20
- [x] **TFE7.2**: business logic — check-out consentito se `prestiti attivi < copies` (altrimenti 400 "copie non disponibili"); return che libera una copia; stato libro sincronizzato; guard delete invariato (prestiti PENDING) ✅ S20
- [x] **TFE7.3**: UI — colonna "Copie" nella tabella Libri (es. `1/2`), campo copie nel form create/edit (validazione ≥ 1), hint aggiornati nella modale "Nuovo prestito" (solo libri con copie disponibili) ✅ S20
- [x] **TFE7.4**: test (2 copie → 2 check-out simultanei; il terzo → 400; return libera una copia; librerie esistenti con `copies=1` invariati) + spec/README ✅ S20

**Criteri di accettazione**
- [x] Libro con `copies=2`: 2 prestiti attivi possibili, il terzo → 400
- [x] Il return libera una copia (il libro torna disponibile se ne resta almeno una)
- [x] UI mostra copie disponibili/totali; il form valida ≥ 1
- [x] `mvn verify` + `npm test` + build verdi

> **Milestone FE7: CHIUSA** (S20, 2026-11-16: `mvn verify` verde — 93 test, gate JaCoCo OK; `npm test` 42/42 + build verde; verifica live E2E: 1° check-out → `AVAILABLE 2/1`, 2° → `CHECKED_OUT 2/0`, 3° → 400 "non ha copie disponibili (2 di 2 in prestito)", return → `AVAILABLE 2/1`. Decisione di design: `copies` int ≥ 1 con default 1 (righe pre-FE7 con NULL lette come 1), regola di prestito sul conteggio dei PENDING, `BookStatus` aggregato ricalcolato al check-out/return, `availableCopies` derivata in `BookResponse` — dettagli in `PROGRESS.md` §4.)

**Dipendenze**: nessuna (FE8 consigliata subito dopo). **Stima**: 2 sessioni.

### FE8 — Lingua del libro

**Obiettivo**: nuovo campo `Book.language` (es. "Italiano", "English"), modificabile, mostrato e filtrabile.

- [x] **TFE8.1**: dominio — `language` su entità e DTO (opzionale nel request) ✅ S21
- [x] **TFE8.2**: filtro `language` su `GET /api/books` (sottoset case-insensitive, stesso pattern di `title`) + spec `@Operation` ✅ S21
- [x] **TFE8.3**: UI — colonna "Lingua", campo nel form, filtro opzionale nell'header della pagina Libri ✅ S21
- [x] **TFE8.4**: test (CRUD con language + filtro) + README ✅ S21

**Criteri di accettazione**
- [x] CRUD libri con `language`; `GET /api/books?language=it` filtra correttamente
- [x] `mvn verify` + `npm test` + build verdi

> **Milestone FE8: CHIUSA** (S21, 2026-11-16: `mvn verify` verde — 99 test, gate JaCoCo OK; `npm test` 43/43 + build verde; verifica live: create con `language`, `GET /api/books?language=ita` → 1 match, `language=ENG` case-insensitive, combinato con `title`, PUT che aggiorna la lingua. Nota: l'istanza di verifica era su :8081 (in-memory) perché un'istanza obsoleta occupava :8080.)

**Dipendenze**: FE7 (stesso modello, per evitare conflitti). **Stima**: 1 sessione.

### FE9 — Login (default admin/admin)

**Obiettivo**: schermata di login nella SPA con utente di default `admin`/`admin`; endpoint API protetti; sessione persistente.

**Decisione di design (chiusa in S22, dettagli in `PROGRESS.md`)**: auth minima **in-house senza Spring Security/OAuth** — entità `User` in H2 (tabella `app_user`) con seed `admin`/`admin`, password hash SHA-256 + salt per utente; `POST /api/auth/login` → token UUID in memoria (TTL 12h); `POST /api/auth/logout` → invalidazione; `AuthFilter` protegge `/api/**` (tranne il login) con 401 JSON standard; `app.auth.enabled` per disattivare il filtro nella suite di test ermetica. La SPA non modifica gli endpoint esistenti: solo nuove rotte `/api/auth/*`.

- [x] **TFE9.1** (backend): `User` (model + seed), endpoint `login`/`logout`, validazione token su `/api/**`, 401 gestito dal `GlobalExceptionHandler` ✅ S22
- [x] **TFE9.2** (frontend): schermata login (redirect a `#/login` se non autenticato), token persistito in `localStorage`, 401 → redirect alla login, pulsante di logout in sidebar; il wrapper `api.ts` invia l'header ✅ S22
- [x] **TFE9.3**: test (login 200/401, endpoint protetto senza token → 401 / con token → 200, logout che invalida; frontend: flusso login e pagina protetta) + README (credenziali di default documentate) ✅ S22

**Criteri di accettazione**
- [x] Apertura fresca dell'app senza sessione → schermata login; `admin`/`admin` → app utilizzabile
- [x] Credenziali errate → 401 + messaggio; il refresh mantiene la sessione; il logout riporta alla login
- [x] `mvn verify` + `npm test` + build verdi

> **Milestone FE9: CHIUSA** (S22, 2026-11-16: `mvn verify` verde — **118 test**, gate JaCoCo OK; `npm test` **51/51** + build verde; verifica live via container `docker compose up --build`: SPA servita su `:8080`, 401 JSON senza token, login `admin`/`admin` → 200 + token, 401 credenziali errate con messaggio, 200/201 con token, logout 204 → 401. Note: login fallito → 401 (allineato al criterio), token in memoria → a ogni restart la sessione va rifatta; container su fuso CET vs host CEST (cosmetico). Merge in `develop`.)

**Dipendenze**: FE6–FE8 (consigliato avere il dominio stabile prima). **Stima**: 2 sessioni.

### FE10 — i18n multilingua

**Obiettivo**: UI multilingua (IT/EN) con selettore di lingua; tutte le stringhe per l'utente esternalizzate.

- [x] **TFE10.1**: approccio — contesto in-house leggero (scelta documentata in `PROGRESS.md`, senza dipendenza i18next) con `it.json`/`en.json` in `frontend/src/i18n/`; `I18nProvider` + hook `useI18n()` (`t(key, params?)` con interpolazione `{{…}}`); selettore IT/EN nella topbar; scelta persistita in `localStorage` (`lib-lang`); default italiano ✅ S23
- [x] **TFE10.2**: estrazione di tutte le stringhe UI (sidebar, topbar, pagine, form, dialog, toast, stati vuoti, paginazione, selettore) inclusa la schermata login di FE9; date che rispettano la locale (`fmtDate(iso, lang)` in `format.ts`: `it-IT`/`en-GB` day-first); messaggi fallback del wrapper `api.ts` nella lingua persistita ✅ S23
- [x] **TFE10.3**: test (cambio lingua che cambia le label, default `it`, persistenza, interpolazione; `i18n.test.tsx` + caso locale in `format.test.ts`) + README (sezione "Lingua dell'interfaccia" con procedura per aggiungere una lingua) ✅ S23

**Criteri di accettazione**
- [x] Il selettore IT/EN cambia tutte le label della UI (nessuna stringa hardcoded nei componenti — verificato con grep: restano solo stringhe in test, commenti e tipi generati)
- [x] `npm test` (56 test) + build verdi

> **Milestone FE10: CHIUSA** (S23, 2026-11-16: i18n in-house senza dipendenze — dizionari `it.json`/`en.json` (chiavi tipate da `it.json`), `I18nProvider` + `useI18n()`, selettore in topbar, scelta persistita (`lib-lang`, default `it`), date `it-IT`/`en-GB`; tutte le stringhe UI esternalizzate (pagine, sidebar, topbar, dialog, toasts, paginazione, login); `npm test` 56/56 + build verdi; topbar: nome utente dalla sessione al posto del nome hardcoded del mockup.)

**Dipendenze**: FE9 (anche la schermata login va tradotta). **Stima**: 2 sessioni.

> **Chiusura fase: ESEGUITA (S23)** — FE6–FE10 completi → **release `v1.1.0`**: tag `v1.1.0` su `develop`, versione pom `1.1.0`, README/AGENTS/PROGRESS allineati, `mvn -DskipTests package` + rebuild Docker verificata.

---

## Fase v2.0 — "Amelielib" (AM1–AM5)

> Stato: **COMPLETATA** (pianificata S25, 2026-11-16): **AM1** chiusa (S26), **AM2** chiusa (S27–S29), **AM3** chiusa (S30–S31), **AM4** chiusa (S32–S34), **AV1** chiusa (S37), **LE1** chiusa (S39), **AM5** chiusa (S43); **tag `v2.0.0` su `develop`**. Regime identico alle fasi precedenti: branch `features/implementazione_amX` staccato da `develop`, commit solo lì, merge in `develop` solo a criteri di accettazione verificati, `PROGRESS.md` aggiornato a fine sessione. A chiusura si tagga **`v2.0.0`** su `develop`.

**Decisioni di design (chiusure S25; dettagli in `PROGRESS.md`)**:
- **Rename**: solo nome applicativo/jar/doc/UI. Il package Java `com.example.library` resta invariato (decisione esplicita).
- **Multi-DB**: cambio database = nuova configurazione + restart dell'app (l'`EntityManagerFactory` si costruisce all'avvio; nessun live switch). I dati esistenti si portano via export/import JSON (AM5).
- **Config DB fuori dal database di business**: `data/amelilib-settings.json` (sovrascrivibile via env per Docker), letto all'avvio.
- **Ruoli**: enum `Role {ADMIN, OPERATOR}` — Operator = CRUD libri/iscritti/prestiti + cambio password propria; Administrator = tutto + `/api/admin/**` (CRUD utenti, config DB, avanzate, backup). Guard: ultimo ADMIN non eliminabile/retrogradabile; al cambio ruolo/delezione si invalidano i token dell'utente.
- **"Avanzate"**: durata predefinita del prestito + config DB (+ backup in AM5). Flyway resta fuori scope; `ddl-auto=update` su tutti e 4 i DB (decisione esplicita, §8).
- **Backup (AM5, decisione S43)**: l'import è atomico (una riga invalida → 400, nessun dato scritto) e gli ID sono riassegnati dal DB di destinazione. Gli **utenti sono identificati dall'username**: se esiste già nel database viene aggiornato (salt/hash/ruolo/attivo/avatar/createdAt) — necessario perché la migrazione tra engine parte da un DB di destinazione che ha già l'`admin` di seed (trovato durante la verifica E2E TAM5.3). Libri/iscritti/prestiti vengono sempre aggiunti, mai sovrascritti.

### AM1 — Rename "Amelielib"

**Obiettivo**: l'app è identificata come "Amelielib" ovunque (config, artifact, doc, UI); API e codice invariati.

- [x] **TAM1.1**: `spring.application.name=amelilib` in `application.properties` ✅ S26
- [x] **TAM1.2**: `artifactId` in `pom.xml` `spring-controller` → `amelilib` (jar `amelilib-<version>.jar`); aggiornati i riferimenti nel `Dockerfile` (riga `COPY` jar) e nell'immagine di `docker-compose.yml` ✅ S26
- [x] **TAM1.3**: frontend — `common.brand`/`login.title` in `it.json`/`en.json` → "Amelielib"; titolo di `frontend/index.html` ✅ S26
- [x] **TAM1.4**: titoli README/AGENTS/PROMPT/MILESTONES aggiornati; `mvn -DskipTests package` + `mvn test` + `npm test` + build verdi ✅ S26

**Criteri di accettazione**
- [x] "Amelielib" visibile nella SPA (sidebar, login) e nei doc; nessuna variazione funzionale (tutti i test verdi)

> **Milestone AM1: CHIUSA** (S26, 2026-11-16: `spring.application.name=amelilib`, artifactId `amelilib` (jar `amelilib-1.1.0.jar`), Dockerfile/compose allineati, brand "Amelielib" in `it.json`/`en.json` + titolo `index.html`, titoli README/AGENTS/PROMPT aggiornati; `mvn verify` verde (118 test, gate JaCoCo OK), `npm test` 56/56 + build verdi; package Java `com.example.library` invariato per decisione di design S25).

**Dipendenze**: nessuna. **Stima**: 1 sessione.

### AM2 — Ruoli e autorizzazione (backend)

**Obiettivo**: l'API distingue Operator e Administrator: Operator = CRUD + cambio password; Administrator = gestione utenti.

- [x] **TAM2.1**: enum `Role` (`ADMIN`, `OPERATOR`) su `User` con `@Enumerated(STRING)`; migrazione dei valori esistenti (oggi stringa `"ADMIN"`); `DataSeeder` aggiornato ✅ S27
- [x] **TAM2.2**: `ForbiddenException` (403) + handler in `GlobalExceptionHandler`; `AuthFilter` espone l'utente autenticato alla request; regole: `/api/admin/**` solo ADMIN, CRUD libri/iscritti/prestiti a entrambi i ruoli ✅ S27
- [x] **TAM2.3**: `POST /api/auth/password` (self): vecchia password + nuova; invalida gli altri token dell'utente (il corrente resta valido); 401 se la vecchia password è errata ✅ S28
- [x] **TAM2.4**: gestione utenti — `GET /api/admin/users` (paginato), `POST /api/admin/users` (username/password/role), `PUT /api/admin/users/{id}` (role, reset password, attivo/inattivo), `DELETE /api/admin/users/{id}` ✅ S28 — `User.active` (righe pre-AM2 con NULL → attive; login degli inattivi rifiutato con 401)
- [x] **TAM2.5**: guard — ultimo ADMIN non eliminabile/retrogradabile (400), auto-retrogradazione → 400; invalidazione dei token dell'utente al cambio ruolo/delezione ✅ S29 (l'invalidazione era già in TAM2.4; aggiunto `UserRepository.countByRole` + guard in `UserService.update/delete` + utente corrente dalla request nel controller)
- [x] **TAM2.6**: test (Operator su `/api/admin/**` → 403, Admin → 200; cambio password 200/400/401; guard ultimo admin) + spec springdoc e README ✅ S29 (+5 test: auto-retrogradazione 400, demotion 2° admin 200, delete ultimo admin 400, cambio password 400 Bean Validation, guard ultimo admin con auth disabilitata; `@Operation`/README/AGENTS allineati)

**Criteri di accettazione**
- [x] Operator: CRUD OK, `/api/admin/**` → 403; Admin: CRUD utenti OK
- [x] Cambio password funzionante; ultimo admin non rimuovibile/retrogradabile
- [x] `mvn verify` verde, spec e README aggiornati

> **Milestone AM2: CHIUSA** (S29, 2026-11-17: `mvn verify` verde — **131 test**, gate JaCoCo OK; guard ultimo Administrator (auto-retrogradazione e retrogradazione/delezione dell'unico ADMIN → 400, l'app mantiene sempre almeno un ADMIN); Operator 403 su `/api/admin/**` e CRUD utenti Admin verificati; cambio password 200/400/401; spec springdoc, README e AGENTS.md allineati).

**Dipendenze**: AM1. **Stima**: 2 sessioni.

### AM3 — Supporto multi-database (SQLite/PostgreSQL/MySQL)

**Obiettivo**: l'app gira su H2 (default), SQLite, PostgreSQL o MySQL; l'amministratore cambia la configurazione via API.

- [x] **TAM3.1**: driver `org.xerial:sqlite-jdbc`, `org.postgresql:postgresql`, `com.mysql:mysql-connector-j` (runtime) nel `pom.xml`; profili `h2` (default) / `sqlite` / `postgres` / `mysql`; rimossa `spring.jpa.database-platform` hardcodata (dialetto auto-rilevato da Hibernate) ✅ S30 (commit `3092868`)
- [x] **TAM3.2**: `data/amelilib-settings.json` — dbType + connessione (host/port/name/user/password o jdbcUrl), letto all'avvio e scritto al save; sovrascrivibile via env per Docker; la config resta sempre fuori dal DB di business ✅ S30 (`DbSettingsEnvironmentPostProcessor` + `DbSettingsService`; priorità env > file > profilo; dialetto SQLite via `hibernate-community-dialects`)
- [x] **TAM3.3**: API `GET /api/admin/settings` / `PUT /api/admin/settings` (solo ADMIN; password mascherata nella risposta) ✅ S30
- [x] **TAM3.4**: verifica E2E su ogni engine: H2 default, SQLite file, PostgreSQL e MySQL (docker); persistenza dati tra restart; suite test invariata (H2 in-memory come test DB) ✅ S31
- [x] **TAM3.5**: doc — README (profili, env, procedura cambio DB) e AGENTS.md §2 (stack) ✅ S30–S31 (sezioni README/AGENTS scritte in S30; allineamento finale e conteggi in S31)

**Criteri di accettazione**
- [x] L'app si avvia su ciascuno dei 4 engine con `/actuator/health` → UP e persistenza dati (S31: E2E H2/SQLite/PostgreSQL/MySQL, dati sopravvissuti al restart su tutti e 4)
- [x] Cambio config DB via API funzionante; switch engine = config + restart (documentato) (S31: H2 → `PUT /api/admin/settings` postgres → restart → boot PostgreSQL; idem per MySQL)
- [x] `mvn verify` verde (S31: 162 test, gate JaCoCo OK)

> **Milestone AM3: CHIUSA** (S31, 2026-11-17: E2E verificato su tutti e 4 gli engine — H2 (default, file), SQLite (file settings), PostgreSQL e MySQL (Docker): in ogni caso health `UP`, scenario libro/iscritto/prestito/return, dati persistenti tra restart; switch engine via `PUT /api/admin/settings` + restart verificato per PG e MySQL; fix **B-28** (URL derivato nella risposta settings per file senza `jdbcUrl`); `mvn verify` 162 test verdi, gate JaCoCo OK; doc README/AGENTS allineate).

**Dipendenze**: AM2. **Stima**: 2-3 sessioni.

### AM4 — Pannello impostazioni e profilo (frontend)

**Obiettivo**: la SPA gestisce utenti, config DB e avanzate in base al ruolo.

- [x] **TAM4.1**: guard per ruolo — nav "Impostazioni" nascosta a Operator, route guard, 403 → toast + redirect ✅ S32
- [x] **TAM4.2**: pagina **Impostazioni** (solo Admin) — tab **Utenti**: CRUD utenti (lista, crea, edit ruolo/password, elimina) ✅ S32
- [x] **TAM4.3**: tab **Database** (scelta H2/SQLite/Postgres/MySQL + campi di connessione, save con avviso "richiede restart") e tab **Avanzate** (durata predefinita del prestito) ✅ S33 (nuovo endpoint backend `GET/PUT /api/admin/advanced` — `loanDays` ≥ 1, salvata in `data/amelilib-advanced.json`, usata dal `LoanService` per la `dueDate` di default; `PUT /api/admin/settings`: password omessa → mantiene quella già salvata, utile perché la GET la restituisce mascherata)
- [x] **TAM4.4**: pagina **Profilo** (tutti i ruoli): form di cambio password ✅ S33 (route `/profilo`, voce nav per tutti i ruoli, `POST /api/auth/password` esistente in AM2; 401 vecchia password errata → toast)
- [x] **TAM4.5**: i18n (chiavi it/en nuove), tipi rigenerati da `/v3/api-docs`, test UI (visibilità per ruolo, 403) ✅ S34

**Criteri di accettazione**
- [x] E2E via UI: Admin crea un Operator → l'Operator login vede solo CRUD + Profilo, senza Impostazioni (S34: E2E live — Admin crea Operator 201, Operator 403 su `/api/admin/**` e CRUD OK; visibilità UI coperta da `App.test.tsx`)
- [x] Le tab Impostazioni salvano config DB e avanzate; test UI + build verdi (S34: `SettingsPage.test.tsx` 9 test, `npm test` 73/73 + build verdi, `mvn verify` 175 test)

> **Milestone AM4: CHIUSA** (S34, 2026-11-17: guard per ruolo + tab Utenti/Database/Avanzate + pagina Profilo; tipi rigenerati da spec live, i18n completo, test UI 73 + build verdi, `mvn verify` 175 test; E2E live ruoli verificato).

**Dipendenze**: AM2, AM3. **Stima**: 2-3 sessioni.

### AV1 — Avatar utente (fuori roadmap originale, richiesta a S37)

**Obiettivo**: ogni utente può avere un'immagine avatar opzionale; se assente, l'UI mostra l'iniziale del nome (come oggi).

**Decisione di design (S37)**: l'avatar è un **data URL base64** (PNG/JPEG/WebP/GIF, max 256 KB) persistito su `User.avatar` (TEXT) — nessun file su disco, quindi funziona identicamente su tutti e 4 gli engine (H2/SQLite/PostgreSQL/MySQL) e nell'export/import di AM5; gestione self-service in Profilo (non serve un endpoint admin dedicato).

- [x] **TAV1.1** (backend): `User.avatar`; `GET /api/auth/me` (username/ruolo/avatar), `PUT /api/auth/avatar` (data URL; 400 tipo non supportato/oversize), `DELETE /api/auth/avatar`; validazione in `AuthService` + spec springdoc e README ✅ S37
- [x] **TAV1.2** (frontend): pagina Profilo — sezione avatar (visualizzazione immagine/iniziale, caricamento con validazione client tipo/dimensione, rimozione); footer sidebar mostra l'immagine se presente; hook `use-me` (query + mutazioni con invalidazione); i18n it/en; tipi rigenerati da `/v3/api-docs`; test UI ✅ S37

**Criteri di accettazione**
- [x] Impostazione/rimozione dell'avatar via UI funzionante; se assente compare l'iniziale; file non valido → toast 400 (S37: E2E live `me`/`PUT`/`DELETE` verificati su istanza sandbox; `mvn verify` 190 test, `npm test` 80 + build verdi)

**Dipendenze**: FE9 (auth). **Stima**: 1-2 sessioni.

### LE1 — Estensione del prestito (fuori roadmap originale, richiesta in S39)

**Obiettivo**: l'operatore può estendere la data di scadenza di un prestito ancora attivo, senza bisogno di renderlo e ricrearlo.

**Decisione di design (S39)**: nuovo endpoint `POST /api/loans/{id}/extend` con body `dueDate` obbligatoria; vincoli: solo prestiti `PENDING` (400 se già restituito), prestito non scaduto (400 se `dueDate < oggi`), nuova data successiva all'attuale (400); lo stato del libro non cambia (la copia resta in prestito fino al return). Nessun nuovo campo su `Loan`.

- [x] **TLE1.1** (backend): `POST /api/loans/{id}/extend` — `dto/LoanExtendRequest` (`dueDate` `@NotNull`), `LoanService.extend` (404 assente, 400 già restituito / scaduto / data non successiva), `@Operation` springdoc + README ✅ S39
- [x] **TLE1.2** (frontend): pulsante **Estendi** sulle righe `PENDING` di Prestiti + dialog con la nuova data (preimpostata con la scadenza attuale), toast di conferma/errore, hook `use-loans` (mutazione `extend`), i18n it/en, tipi client rigenerati da `/v3/api-docs` ✅ S39
- [x] **TLE1.3**: test — backend 5 test di integrazione (200 con nuova scadenza, 400 già restituito, 400 scaduto, 400 data non successiva, 400 Bean Validation), frontend 2 test (estensione con toast, 400 con toast + dialog aperto) ✅ S39

**Criteri di accettazione**
- [x] Estensione funzionante via API e UI; i 4 casi 400 e il 404 sono verificati dai test (S39: `mvn verify` 195 test, `npm test` 83 + build verdi)

**Dipendenze**: nessuna (FE2). **Stima**: 1 sessione.

### AM5 — Backup import/export e release v2.0

**Obiettivo**: i dati si esportano/importano (anche per la migrazione tra engine di DB); release `v2.0.0`.

- [x] **TAM5.1**: `GET /api/admin/backup/export` (JSON: books, members, loans, users con ID stabili) e `POST /api/admin/backup/import` (solo ADMIN; validazione JSON → 400) ✅ S43
- [x] **TAM5.2**: frontend — tab **Backup** in Impostazioni (download file JSON, upload file, conferma) ✅ S43
- [x] **TAM5.3**: flusso di migrazione DB: export → cambio engine (restart) → import — verificato E2E (es. H2 → SQLite o PostgreSQL) ✅ S43
- [x] **TAM5.4**: release `v2.0.0` — tag su `develop`, versione pom, README/AGENTS/PROGRESS allineati, rebuild Docker + verifica health ✅ S43

**Criteri di accettazione**
- [x] Export → cambio engine → import conserva i dati (verificato E2E)
- [x] Clone → `docker compose up --build` → UP; `mvn verify` + `npm test` + build verdi

> **Milestone AM5: CHIUSA** (S43, 2026-11-17: TAM5.1/TAM5.2 export/import atomico + tab Backup; TAM5.3 migrazione E2E H2→SQLite verificata live — 2 libri/2 iscritti/1 prestito/2 utenti conservati, salt/hash migrati (login operatore OK), riferimenti prestiti rimappati, fix upsert username (decisione di design: il DB di destinazione ha già l'`admin` di seed); TAM5.4 release **`v2.0.0`** — pom `2.0.0`, Dockerfile/compose allineati, doc allineate, tag `v2.0.0` su `develop`, rebuild Docker + health verificati. **Fase v2.0 "Amelielib": COMPLETATA**).

**Dipendenze**: AM3, AM4. **Stima**: 1-2 sessioni.

> **Totale fase v2.0: ~8-11 sessioni → chiusura con tag `v2.0.0`.**

---

## Fase v2.1 — Nuove funzionalità (richieste a S42, 2026-11-17)

> Stato: **COMPLETATA** (pianificata S42, dopo la chiusura di AM5 — tag `v2.0.0`): **AM6 chiusa (S44), AM7 chiusa (S45), AM8 chiusa (S46), AM9 chiusa (S47), AM10 chiusa (S50), AM11 chiusa (S55–S56), AM12 chiusa (S53)**. Regime identico alle fasi precedenti: branch `features/implementazione_amX` staccato da `develop`, commit solo lì, merge in `develop` solo a criteri di accettazione verificati, `PROGRESS.md` aggiornato a fine sessione. Ordine proposto: **AM5 → AM6 → AM7 → AM8 → AM9 → AM10 → AM11 → AM12** (AM8 dipende da AM7; AM10 dopo AM6/AM7 perché il CSV deve includere i nuovi campi; AM11 prima di AM12, essendo l'operazione più distruttiva; AM12 dipende da AM10). A chiusura della fase si propone il tag **`v2.1.0`**.
>
> **Decisioni di design per i punti 6 e 7 — CHIUSE in S42 con l'utente**: posizione **nullable senza record di default** (AM7); notifica al checkout via **pulsante "Localizza"** sulla riga del prestito (AM8). Ruoli CSV (AM10): export/import disponibili a tutti i ruoli autenticati.

### AM6 — Descrizione del libro e ricerca per genere

**Obiettivo**: (1) nuovo campo opzionale `description` (riassunto/recensione) sul libro, modificabile e mostrato; (2) ricerca/filtro dei libri per genere.

Nota di contesto: `Book.genre` esiste già (entità, DTO, colonna e campo form in UI) — manca solo il filtro API. `description` è completamente nuovo.

- [x] **TAM6.1** (backend): `Book.description` `String` opzionale (`@Size(max = 4000)`, colonna `@Column(length = 4000)`), presente nei DTO request/response; nuovo filtro `GET /api/books?genre=` (sottoset case-insensitive, stesso pattern di `language`); `genre` aggiunto alla whitelist sort; spec springdoc e README aggiornati ✅ S44
- [x] **TAM6.2** (frontend): textarea "Descrizione" nel form libro (create/edit, max 4000 caratteri client-side); colonna "Descrizione" in tabella (testo troncato con ellipsis + tooltip, `hidden mob:table-cell`); filtro **Genere** nell'header della pagina Libri (sottoset, debounce 300 ms come lingua); i18n it/en; tipi client rigenerati da `/v3/api-docs` ✅ S44
- [x] **TAM6.3**: test (CRUD con description, `@Size` oltre 4000 → 400; filtro `genre` case-insensitive, combinabile con `title`; sort `genre`; frontend: campo nel form, colonna, filtro) + doc ✅ S44

**Criteri di accettazione**
- [x] CRUD libri con `description`; i libri senza descrizione restano NULL e la UI mostra "—"
- [x] `GET /api/books?genre=fant` restituisce i libri Fantasy; combinabile con gli altri filtri
- [x] `mvn verify` + `npm test` + build verdi

> **Milestone AM6: CHIUSA** (S44, 2026-11-18: `Book.description` (max 4000, NULL se assente) nei DTO + colonna troncata in UI, filtro `GET /api/books?genre=` (sottoset case-insensitive) + `genre` ordinabile, textarea nel form libro; `mvn verify` verde — **215 test** (gate JaCoCo OK), `npm test` **89/89** + build verde; verifica live: `genre=fant` (2 match), `genre=fantasc` case-insensitive, `sort=genre,desc`, CRUD description via API).

**Dipendenze**: AM5. **Stima**: 1 sessione.

### AM7 — Posizioni dei libri (scaffali/corridoi)

**Obiettivo**: nuova tabella `Location` (posizione: scaffale/corridio) in associazione **molti-a-uno** con i libri, utile per biblioteche grandi; per le piccole biblioteche l'uso è opzionale.

**Decisioni di design (proposte S42, da validare in apertura di milestone)**:
- Entità `Location` (tabella `location`): `id`, `name` (obbligatoria, es. "Scaffale 3"), `corridor` (opzionale, es. "Corridoio A"); display composto **"Corridoio A · Scaffale 3"**.
- `Book.locationId` **nullable — decisione chiusa (S42)**: **nessun record generico di default**; i libri esistenti restano senza posizione (display "—"). Alternative scartate: auto-creare "Area generale" all'avvio (dati inventati da migrare) o posizione obbligatoria (frizione per le piccole biblioteche).
- `BookRequest.locationId` opzionale; `BookResponse.locationName` = stringa composta (`null` se il libro non ha posizione).
- CRUD posizioni: `GET /api/locations?q=&page=&size=` (sottoset su name/corridor), `POST /api/locations`, `PUT /api/locations/{id}`, `DELETE /api/locations/{id}` (**400 se libri si riferiscono** — stesso guard pattern di libri/iscritti). Ruoli: **entrambi** (l'OPERATOR piazza i libri in scaffale).
- Filtro libri per posizione: `GET /api/books?locationId=` (id esatto; UI: combobox posizioni, riuso del componente `combobox.tsx`).
- UI: voce nav **Posizioni** (tabella paginata + dialog CRUD); pagina Libri: colonna "Posizione" + combobox nel form (opzione "—").

- [x] **TAM7.1** (backend): entità `Location` + repository, `Book.locationId`, CRUD `/api/locations` (400 delete con libri posizionati), `locationName` derivata in `BookResponse`, filtro `locationId` su `GET /api/books` + spec springdoc e README ✅ S45
- [x] **TAM7.2** (frontend): pagina **Posizioni** (CRUD) + voce nav; Libri: colonna "Posizione" + combobox nel form; i18n it/en; tipi rigenerati da `/v3/api-docs` ✅ S45
- [x] **TAM7.3**: test (CRUD posizioni, delete con libri → 400, libro con/senza posizione, filtro `locationId`; frontend: pagina Posizioni + colonna/form) + doc ✅ S45

**Criteri di accettazione**
- [x] CRUD posizioni via API e UI; delete di una posizione con libri → 400
- [x] Libro con posizione: la colonna mostra "Corridoio A · Scaffale 3"; senza: "—"
- [x] `GET /api/books?locationId=1` filtra correttamente
- [x] `mvn verify` + `npm test` + build verdi

> **Milestone AM7: CHIUSA** (S45, 2026-11-18: entità `Location` (tabella `location`, `name` obbligatoria + `corridor` opzionale, display composto "Corridoio A · Scaffale 3"), `Book.locationId` nullable senza record di default, CRUD `/api/locations` (filtro `q` su nome/corridio, delete con guard 400), `locationId`/`locationName` in `BookResponse` + filtro `GET /api/books?locationId=`; frontend: pagina **Posizioni** (CRUD + search `q` debounced), voce nav a entrambi i ruoli, colonna "Posizione" in Libri + combobox nel form; `mvn verify` verde — **242 test** (gate JaCoCo OK), `npm test` **97/97** + build verdi; verifica live: CRUD posizioni, delete con libri → 400, display composto, filtro `locationId`, `q` case-insensitive su nome e corridio. Fix test S45: filtro `q` positions reso ermetico (dati univoci, B-30) + build TS (tipi opzionali `LocationResponse`).)

**Dipendenze**: AM5. **Stima**: 2 sessioni.

### AM8 — Notifica della posizione al check-out

**Obiettivo**: dopo il prestito di un libro con posizione (AM7), l'operatore sa subito dove trovarlo senza cercare.

**Decisione di design (chiusa S42 con l'utente)**: nessun toast né colonna automatica — **pulsante "Localizza" sulla riga del prestito** che apre un popover con la posizione ("Corridoio A · Scaffale 3") oppure il messaggio "Posizione non registrata" se il libro non ce l'ha. Per alimentare il popover, `LoanResponse.locationName` viene comunque arricchita in lettura (stesso pattern di `bookTitle`/`memberName`, `null` se assente).

- [x] **TAM8.1** (backend): enrichment `locationName` in `LoanResponse` (listing e dettaglio) + test ✅ S46
- [x] **TAM8.2** (frontend): pulsante "Localizza" sulle righe di Prestiti + popover (posizione o "Posizione non registrata"); i18n it/en; tipi rigenerati + test UI ✅ S46

**Criteri di accettazione**
- [x] `GET /api/loans` restituisce `locationName` quando il libro ce l'ha, `null` altrimenti
- [x] Il pulsante "Localizza" mostra la posizione nel popover; libro senza posizione → messaggio "Posizione non registrata"
- [x] `mvn verify` + `npm test` + build verdi

> **Milestone AM8: CHIUSA** (S46, 2026-11-18: `LoanResponse.locationName` arricchito in listing e dettaglio (stesso pattern batch di `bookTitle`/`memberName`, null se il libro non ha posizione; `LoanService` dipende da `LocationRepository`), `@Operation` e README aggiornati; frontend: pulsante **Localizza** su ogni riga di Prestiti + popover (posizione o "Posizione non registrata") via nuovo `components/ui/popover.tsx` (chiudi a click fuori/Escape), i18n it/en (4 chiavi `loans.localize*`), tipi rigenerati da `/v3/api-docs` live; `mvn verify` verde — **246 test** (gate JaCoCo OK), `npm test` **99/99** + build verdi; verifica live (istanza :8090): checkout con posizione → `locationName: "Corridoio Z · Scaffale Z"` in POST/GET/listing, libro senza posizione → null. Nota: durante la sessione `mvn verify` ha dato sporadici `NoClassDefFoundError` causati dal Eclipse JDT Language Server (VS Code) che riscrive `target/classes` in parallelo al surefire — fattore ambientale, risolto con un riesecuzione; nessun difetto di codice.)

**Dipendenze**: AM7. **Stima**: 1 sessione.

### AM9 — Dashboard: i riquadri sono scorciatoie

**Obiettivo**: i widget della dashboard funzionano da pulsanti che portano alla tabella corrispondente con il filtro già impostato (es. click su "Disponibili" → tabella Libri con filtro Stato = Disponibile).

**Decisioni di design (proposte S42)**:
- Navigazione via **URL search params** (HashRouter): il filtro diventa parte dell'URL → condivisibile, persistente e testabile.
- Mappatura: "Libri in catalogo" → `/libri`; "Disponibili" → `/libri?status=AVAILABLE`; "Prestiti in corso" → `/prestiti?status=PENDING`; "Scaduti" → `/prestiti?status=PENDING&overdue=true`; pannello "Prestiti recenti" → `/prestiti`; pannello "Da richiamare" → `/prestiti?status=PENDING&overdue=true`.
- `BooksPage`/`LoansPage`: i filtri `status` (e `overdue` su Prestiti) derivano dai **URL params** (fonte di verità unica; il cambio filtro dalla pagina aggiorna l'URL, reset della pagina al cambio); la ricerca testuale resta locale. Le card/pannelli diventano `<button>` con affordance visiva (hover + freccia).

- [x] **TAM9.1**: card dashboard cliccabili (4 card + 2 pannelli) con le navigazioni sopra; affordance visiva ✅ S47
- [x] **TAM9.2**: `BooksPage`/`LoansPage` leggono/scrivono `status`/`overdue` da `useSearchParams` (sync con i filtri esistenti) ✅ S47
- [x] **TAM9.3**: i18n + test UI (click card → naviga con i params; pagina applica il filtro letto dall'URL) ✅ S47

**Criteri di accettazione**
- [x] Click "Disponibili" → tabella Libri con il filtro Stato = Disponibile già applicato; il filtro cambiato in pagina riflette l'URL
- [x] `npm test` + build verdi

> **Milestone AM9: CHIUSA** (S47, 2026-11-18: le 4 card e i 2 pannelli della Dashboard sono cliccabili (affordance hover + freccia `IconArrowUpRight`): "Libri in catalogo" → `/libri`, "Disponibili" → `/libri?status=AVAILABLE`, "Prestiti in corso" → `/prestiti?status=PENDING`, "Scaduti" → `/prestiti?status=PENDING&overdue=true`, pannello "Prestiti recenti" → `/prestiti`, pannello "Attenzione" → `/prestiti?status=PENDING&overdue=true`; `BooksPage`/`LoansPage`: filtri `status` (+ `overdue` su Prestiti) derivati da `useSearchParams` — l'URL è la fonte di verità unica, il cambio filtro aggiorna l'URL (parametro rimosso se "tutti") e la pagina applica il filtro letto dall'URL; ricerca testuale resta locale; nessuna nuova stringa per l'utente (i18n invariato); test: 5 nuovi (3 navigazioni dashboard + 2 sync bidirezionale URL↔filtri, probe `useLocation`) e render pagine avvolte in `MemoryRouter`; `npm test` **106/106** + build verdi; verifica live: SPA servita e endpoint target verificati).

**Dipendenze**: nessuna (frontend puro). **Stima**: 1 sessione.

### FIX S48 — Indirizzo di domicilio iscritti e ricerca per descrizione (fuori roadmap, richiesta a S48)

**Obiettivo**: (1) campi opzionali per l'indirizzo di domicilio degli iscritti (`street`, `zipCode`, `city`, `province`); (2) il flag `active` dell'iscritto, presente nel modello ma non modificabile, diventa modificabile via `PUT /api/members/{id}`; (3) la ricerca dei libri (`GET /api/books?title=`) matcha anche il campo `description`.

- [x] **T48.1** (backend): `Member.street/zipCode/city/province` opzionali (entità + DTO, `@Size` 200/10/100/10); `MemberService.update` accetta il `MemberRequest` completo — indirizzo opzionale (assente/null → svuotato) e `active` modificabile (assente → invariato); backup export/import (AM5) portato ai nuovi campi; filtro `title` dei libri = OR title/description (sottoset case-insensitive); `@Operation` springdoc + README ✅ S48
- [x] **T48.2** (frontend): Iscritti — sezione "Indirizzo di domicilio (facoltativo)" nel form create/edit + selettore **Stato** (Attivo/Inattivo) + colonna **Indirizzo** (display composto, "—" se assente); placeholder/aria ricerca Libri → "Cerca per titolo o descrizione"; i18n it/en; tipi rigenerati da `/v3/api-docs` ✅ S48
- [x] **T48.3**: test — backend +7 (unit `MemberService` ×3, slice `BookRepository` ×2, integrazione ×2) → **253 test** `mvn verify` verde (gate JaCoCo OK); frontend +3 (`MembersPage.test.tsx`) → **112 test** verdi + build verde; verifica live su istanza :8081 ✅ S48

**Criteri di accettazione**
- [x] Iscritto creato/modificato con indirizzo opzionale; `active` attivabile/disattivabile via UI e API (assente → invariato)
- [x] `GET /api/books?title=<termine>` restituisce i libri che lo contengono nel titolo **o** nella descrizione
- [x] `mvn verify` + `npm test` + build verdi (S48: 253 / 112 / verde)

> **Fix S48: CHIUSO** (S48, 2026-11-18: branch `feature/member-address-active` — backend della sessione precedente interrotta completato e verificato, frontend + test + doc aggiunti; merge in `develop`).

**Dipendenze**: nessuna. **Stima**: 1 sessione.

### AM10 — Esportazione CSV e importazione tabelle

**Obiettivo**: esportare le tabelle (libri, iscritti, prestiti) in singoli file CSV e importare singoli CSV per libri e iscritti.

**Decisioni di design (ruoli chiusi S42: export/import a tutti i ruoli autenticati)**:
- **Export** (tutti i ruoli autenticati): `GET /api/export/books`, `GET /api/export/members`, `GET /api/export/loans` → `Content-Type: text/csv`, **UTF-8 con BOM** (compatibilità Excel con accenti), tutte le righe (no paginazione), streaming.
- **Import** (tutti i ruoli; conferma esplicita in UI): `POST /api/import/books`, `POST /api/import/members` (multipart `file`). **Atomico**: tutte le righe o nessuna; errore → 400 con dettaglio per riga ("Riga N: motivo"). La colonna `id` è ignorata (righe nuove); date ISO-8601; `status`/`active` case-insensitive.
- **Colonne = nomi canonici in inglese, stabili e non tradotti** (round-trip identico in entrambe le lingue UI):
  - books: `title, author, isbn, publishedDate, genre, language, copies, status, description, location` — `location` = stringa composta "Corridoio A · Scaffale 3"; all'import: match esatto, riga in errore se la posizione non esiste
  - members: `firstName, lastName, email, active, registrationDate`
  - loans (solo export): `bookId, memberId, checkoutDate, dueDate, returnDate, status`
- **UI**: toolbar in Libri/Iscritti/Prestiti — pulsante **Esporta CSV** (download blob client-side) su tutte e 3 le pagine; pulsante **Importa CSV** (file input + dialog di conferma con conteggio righe, toast di successo/errore) **solo su Libri e Iscritti**. i18n it/en.

- [x] **TAM10.1** (backend): endpoint export (3) + import (2) con parsing e validazione riga-per-riga, risposta CSV in streaming; `@Operation` springdoc + README ✅ S50
- [x] **TAM10.2** (frontend): pulsanti Esporta/Importa, download client-side, dialog import con conferma, toast; i18n it/en ✅ S50
- [x] **TAM10.3**: test (export: header + righe + BOM; import: file valido, riga invalida → 400 con la riga indicata e nessun dato importato, file vuoto → 400, round-trip books; frontend: export genera il download, import con/esito errore) + doc ✅ S50

**Criteri di accettazione**
- [x] I 3 export restituiscono CSV UTF-8 con header e tutte le righe, apribili in Excel senza problemi di encoding (S50: BOM `\uFEFF` + `text/csv;charset=UTF-8` + escaping RFC-4180 verificati dai test)
- [x] Import CSV libri/iscritti funzionante; riga invalida → nessun dato importato + messaggio che indica la riga (S50: import atomico `@Transactional`, 400 con "Riga N: motivo" e max 10 errori nel messaggio)
- [x] `mvn verify` + `npm test` + build verdi (S50: `mvn verify` **284 test** gate JaCoCo OK, `npm test` **124/124**, build verde)

**Dipendenze**: AM6, AM7 (le colonne CSV includono i nuovi campi `description` e `location`). **Stima**: 2 sessioni.

> **Milestone AM10: CHIUSA** (S50, 2026-11-18: ripresa della sessione interrotta — backend `CsvService`/`CsvController` già scritto, aggiunti il fix dei test e i mancanti: export CSV UTF-8 con BOM (tutte le righe, ordinate per ID, escaping RFC-4180, allegato `books/members/loans-<data>.csv`) su `GET /api/export/books|members|loans`; import atomico multipart su `POST /api/import/books|members` (validazione riga-per-riga, 400 "Riga N: motivo" max 10 errori, `location` = match esatto sul display, colonne extra ignorate, multipart 10 MB); handler `MissingServletRequestPartException` → 400; frontend: `CsvToolbar` (pulsanti Esporta/Importa CSV, download client-side, dialog import con conteggio righe, toasts) su Libri/Iscritti/Prestiti (import solo Libri e Iscritti), `countCsvRows` + `apiText`/FormData nel wrapper `api.ts`, i18n it/en; tipi rigenerati da `/v3/api-docs` live; `mvn verify` verde — **284 test** (gate JaCoCo OK), `npm test` **124/124** + build verdi).

### AM11 — Reset del database (Impostazioni → Database)

**Obiettivo**: l'amministratore può azzerare tutti i dati dal pannello Impostazioni → tab Database, in un contenitore a parte, con warning esplicito; dopo il reset l'unico utente è `admin`/`admin`.

**Decisioni di design (proposte S42)**:
- `POST /api/admin/reset` (**solo ADMIN**; 403 per gli altri ruoli, 401 senza token): `@Transactional` — elimina i dati di business in ordine `loans → books → members → users`, poi **ricrea l'utente `admin` con password `admin`** (nuovo salt/hash, stessa logica del `DataSeeder`) nella stessa transazione → subito loggabile. La configurazione (file `data/amelilib-settings.json` / `data/amelilib-advanced.json`) è **fuori** dal database di business e non viene toccata.
- **UI**: tab Database, contenitore separato **"Zona a rischio"** (bordo rosso): tasto rosso **Reset database** → dialog di warning (elenca cosa viene cancellato, inclusi gli utenti) + **conferma digitando "RESET"** → toast di successo. i18n it/en.

- [x] **TAM11.1** (backend): `POST /api/admin/reset` + `@Operation` springdoc + README (403 Operator documentato) ✅ S55
- [x] **TAM11.2** (frontend): zona a rischio nella tab Database, dialog con digitazione di "RESET", toast; i18n it/en ✅ S55
- [x] **TAM11.3**: test (reset → 200 + tabelle business vuote + login `admin`/`admin` immediato; OPERATOR → 403; senza token → 401) + doc ✅ S56 (backend: `ResetApiIntegrationTest` 3 test — 200 con conteggi + tabelle business vuote + unico utente `admin` + token pre-reset invalidi + login `admin`/`admin` immediato, OPERATOR → 403, senza token → 401; frontend: `SettingsPage.test.tsx` +3 — zona a rischio, doppia conferma (pulsante disabilitato finché non digiti "RESET"), 200 → toast + dialog chiuso, errore → toast + dialog aperto)

**Criteri di accettazione**
- [x] Dopo il reset: nessun libro/iscritto/prestito/utente residuo; login `admin`/`admin` funziona subito (S56: `resetDaAdmin_200ETableBusinessVuoteEAdminSubitoLoggabile` — totalElements 0 su books/members/loans, unico utente `admin`, token pre-reset → 401, login immediato OK; utenti eliminati non si autenticano)
- [x] L'azione richiede doppia conferma (dialog + digitazione) e solo l'ADMIN può vederla e avviarla (S56: frontend — pulsante conferma disabilitato finché non digiti "RESET", solo nella tab Database raggiungibile dagli ADMIN (guard `RequireAdmin` + 403 testati in S32/S34); backend — OPERATOR → 403, senza token → 401)
- [x] `mvn verify` + `npm test` + build verdi (S56: `mvn verify` **300 test** gate JaCoCo OK, `npm test` **133/133**, build verde)

> **Milestone AM11: CHIUSA** (S56, 2026-11-19: TAM11.3 — `ResetApiIntegrationTest` (3 test: 200 + conteggi + tabelle business vuote + unico utente `admin` subito loggabile + token pre-reset invalidati, OPERATOR → 403, senza token → 401) + test UI della zona a rischio (doppia conferma con digitazione "RESET", 200 → toast + dialog chiuso, errore → toast + dialog aperto). **Fase v2.1: tutti i task AM6–AM12 completati → release `v2.1.0` (S57: pom `2.1.0`, Dockerfile/compose allineati, tag `v2.1.0` su `develop`).**

**Dipendenze**: AM5 (per ultima, a sistema stabile). **Stima**: 1 sessione.

### AM12 — Separatore CSV configurabile (impostazioni avanzate)

**Obiettivo**: il carattere separatore di colonne dell'export/import CSV (oggi virgola hardcodata in `CsvService`) diventa configurabile dalle impostazioni avanzate, così da importare/esportare CSV con un separatore diverso (es. `;`, comune in Excel e nelle localizzazioni).

**Decisioni di design (da validare in apertura di milestone)**:
- Nuovo campo `csvDelimiter` in `GET/PUT /api/admin/advanced`: carattere singolo, esclusi `"` e spazi/a capo (il quoting RFC-4180 resta basato su `"`); default `,` (backward-compatibile: senza il campo l'export non cambia).
- `CsvService` usa il separatore dalle avanzate sia per l'**export** (writer) sia per l'**import** (parser) → il round-trip export→import resta sempre coerente dentro la stessa app.
- Nessun cambio di `Content-Type`, BOM, nomi di allegato o regole di validazione dell'import; le colonne restano canoniche.
- UI (tab Avanzate, solo Admin): campo separatore CSV (input carattere singolo o select `,`/`;`/tab); i18n it/en; tipi rigenerati da `/v3/api-docs`.
- PUT: `csvDelimiter` opzionale (assente → invariato, stesso pattern di `active`/campi utente).

- [x] **TAM12.1** (backend): `csvDelimiter` in `AdvancedSettings` (default `,`) + validazione (1 carattere, ≠ `"`/whitespace); `CsvService` export/import usano il valore delle avanzate; `@Operation` springdoc + README ✅ S53
- [x] **TAM12.2** (frontend): tab Avanzate — campo separatore CSV (select virgola/punto e virgola + validazione client carattere singolo), i18n it/en, tipi rigenerati ✅ S53
- [x] **TAM12.3**: test (backend: PUT avanzate con `;` → 200, export con `;`, import di file `;` funzionante, delimitatore invalido → 400, default `,` quando assente; frontend: campo nella tab Avanzate) + doc ✅ S53

**Criteri di accettazione**
- [x] `PUT /api/admin/advanced` con `csvDelimiter` valida (e con o senza `loanDays`) → 200; separatore invalido → 400 (S53: test di integrazione `adminSalvaCsvDelimiter_200EExportImportLoUsano` + `adminSalvaCsvDelimiterNonValido_400`)
- [x] Con `csvDelimiter=";"`: gli export CSV usano `;` e l'import di un file `;` funziona (atomico, stesse regole); senza campo il formato resta virgola (esportazioni esistenti invariate) (S53: round-trip export→import con `;` nei test unit)
- [x] `mvn verify` + `npm test` + build verdi (S53: `mvn verify` **297 test** gate JaCoCo OK, `npm test` **130/130**, build verde)

**Dipendenze**: AM10. **Stima**: 1 sessione.

> **Milestone AM12: CHIUSA** (S53, 2026-11-18: `csvDelimiter` in `GET/PUT /api/admin/advanced` (default `,`; carattere singolo ≠ `"`/whitespace, 400 se invalido; assente nel PUT → invariato), nuova interfaccia `CsvConfigProvider` (stesso pattern di `LoanPeriodProvider`) implementata da `AdvancedSettingsService`; `CsvService` writer+parser usano il separatore configurato (round-trip export→import coerente); frontend: select virgola/punto e virgola nella tab Avanzate (il tab è escluso: il server rifiuta i whitespace), i18n it/en, tipi rigenerati da spec live; `mvn verify` verde — **297 test** (gate JaCoCo OK), `npm test` **130/130** + build verde).

> **Totale fase v2.1: ~9 sessioni (AM6 1 + AM7 2 + AM8 1 + AM9 1 + AM10 2 + AM11 1 + AM12 1), dopo la chiusura di AM5 (tag `v2.0.0`) → chiusura con il tag proposto `v2.1.0`.**

### FE11 — i18n: nuove lingue (fuori roadmap, richiesta in S59)

**Obiettivo**: estendere l'i18n dell'interfaccia da IT/EN a **8 lingue**: francese, spagnolo, tedesco, cinese, giapponese, arabo.

**Decisioni di design (S59)**:
- Un dizionario JSON per lingua in `frontend/src/i18n/` (`fr.json`/`es.json`/`de.json`/`zh.json`/`ja.json`/`ar.json`), stesse 391 chiavi di `it.json` (dizionario di riferimento); completezza garantita dal tipo `Record<Lang, Record<MessageKey, string>>` (la build tsc fallisce se manca una chiave).
- `Lang` a 8 valori e `LANGS` a 8 voci in `index.tsx` con esonimi nativi (Italiano/English/Français/Español/Deutsch/中文/日本語/العربية); `getStoredLang` valida il valore persistito in `lib-lang` contro `LANGS`.
- `fmtDate` locale-aware per tutte le lingue (`LOCALES`: `it-IT`, `en-GB`, `fr-FR`, `es-ES`, `de-DE`, `zh-CN`, `ja-JP`, `ar-u-nu-latn` — l'arabo usa la numerazione latina per coerenza con le altre lingue UI).
- Nessun cambio API; il selettore in topbar è invariato nel codice (si amplia da solo con `LANGS`). **Il layout RTL per l'arabo non è implementato** (follow-up opzionale).

- [x] **TFE11.1**: 6 nuovi dizionari (391 chiavi ciascuno, allineati su `it.json`) ✅ S59
- [x] **TFE11.2**: `index.tsx` (`Lang`, `LANGS`, `DICTS`, `getStoredLang`), `format.ts` (map `LOCALES`), `SettingsPage.tsx` (prop `lang: Lang`) ✅ S59
- [x] **TFE11.3**: test (selettore fr/de, persistenza `ja`, `getStoredLang` valore invalido, `translate` in 8 lingue, locale date fr/es/de/zh/ja/ar) + doc README/AGENTS/PROGRESS ✅ S59

**Criteri di accettazione**
- [x] UI disponibile in tutte le 8 lingue con selettore e persistenza funzionanti; `npm test` **137/137** verdi + `npm run build` verde (S59)

> **Milestone FE11: CHIUSA** (S59, 2026-11-19: 8 lingue UI (IT/EN/FR/ES/DE/中文/日本語/العربية) — 6 dizionari nuovi (391 chiavi ciascuno), `Lang`/`LANGS`/`getStoredLang` aggiornati, `fmtDate` locale-aware per tutte le lingue (arabo con numerazione latina); `npm test` **137/137** + build verdi; nessun cambio API; branch `features/implementazione_fe11`). **Nota**: layout RTL arabo non implementato (follow-up opzionale).

**Dipendenze**: FE10. **Stima**: 1 sessione (effettiva: 1).

### FE12 — i18n: nuove lingue (fuori roadmap, richiesta in S60)

**Obiettivo**: estendere l'i18n dell'interfaccia da 8 a **10 lingue**: russo, persiano.

**Decisioni di design (S60)**:
- Un dizionario JSON per lingua in `frontend/src/i18n/` (`ru.json`/`fa.json`), stesse 391 chiavi di `it.json` (dizionario di riferimento); completezza garantita dal tipo `Record<Lang, Record<MessageKey, string>>` (la build tsc fallisce se manca una chiave).
- `Lang` a 10 valori e `LANGS` a 10 voci in `index.tsx` con esonimi nativi (…/Русский/فارسی); `getStoredLang` valida il valore persistito in `lib-lang` contro `LANGS`.
- `fmtDate` locale-aware per tutte le lingue (`LOCALES` aggiunte: `ru-RU` → `gg.mm.aaaa`; `fa-IR-u-ca-gregory-nu-latn` → `aaaa/mm/gg` con calendario gregoriano — il default del locale persiano è il calendario jalali — e numerazione latina per coerenza con l'arabo).
- Nessun cambio API; il selettore in topbar è invariato nel codice (si amplia da solo con `LANGS`). **Il layout RTL per arabo/persiano non è implementato** (follow-up opzionale).

- [x] **TFE12.1**: 2 nuovi dizionari `ru.json`/`fa.json` (391 chiavi ciascuno, allineati su `it.json`) ✅ S60
- [x] **TFE12.2**: `index.tsx` (`Lang`, `LANGS`, `DICTS`, `getStoredLang`), `format.ts` (map `LOCALES`) ✅ S60
- [x] **TFE12.3**: test (selettore `ru`, persistenza `fa`, `getStoredLang` valore `ru`, `translate` in 10 lingue, locale date `ru`/`fa`) + doc README/AGENTS/PROGRESS ✅ S60

**Criteri di accettazione**
- [x] UI disponibile in tutte le 10 lingue con selettore e persistenza funzionanti; `npm test` **139/139** verdi + `npm run build` verde (S60)

> **Milestone FE12: CHIUSA** (S60, 2026-11-19: 10 lingue UI (IT/EN/FR/ES/DE/中文/日本語/العربية/Русский/فارسی) — 2 dizionari nuovi (391 chiavi ciascuno), `Lang`/`LANGS`/`getStoredLang` aggiornati, `fmtDate` locale-aware (russo `gg.mm.aaaa`, persiano calendario gregoriano + numerazione latina `aaaa/mm/gg`); `npm test` **139/139** + build verdi; nessun cambio API; branch `features/implementazione_fe12`). **Nota**: layout RTL arabo/persiano non implementato (follow-up opzionale).

**Dipendenze**: FE11. **Stima**: 1 sessione (effettiva: 1).

### AM13 — Identità dell'app: nome, slogan e logo configurabili (fuori roadmap, richiesta in S61)

**Obiettivo**: dopo il login la sidebar mostra sotto il logo un **nome** e una **slogan** dell'app, configurabili in Impostazioni → Avanzate (default `Amelielib` / `la libreria di amelie`), e dà la possibilità di **cambiare il logo con una PNG**. Il nome `spring-controller` residuo nel `frontend/package.json` viene rinominato in `amelilib-frontend`.

**Decisioni di design (S61)**:
- I brand restano nelle impostazioni avanzate (`data/amelilib-advanced.json`, fuori dal DB di business): `appName`/`appTagline` (assenti nel PUT → invariati; validati dal service: non vuoti, max 100/200 caratteri) e `logo` (data URL **PNG** solo, max 256 KB dopo il decoding — stesso limite dell'avatar AV1).
- **`GET /api/brand`** (tutti i ruoli autenticati, NON `/api/admin/**`) restituisce `{name, tagline, logo}` con i default applicati server-side: la sidebar lo usa dopo il login (l'endpoint richiede autenticazione, quindi la schermata di login resta con l'identità i18n di sempre).
- **`DELETE /api/admin/advanced/logo`** (solo ADMIN) rimuove il logo (204 idempotente, come `DELETE /api/auth/avatar`); gli altri campi restano invariati.
- Frontend: `useBrand()` (query `['brand']`) nella sidebar (logo `<img>` se configurato, altrimenti icona predefinita; nome/slogan con fallback `Amelielib`/`la libreria di amelie` durante il caricamento); tab Avanzate: campi Nome app/Slogan + upload PNG (validazione client PNG + 256 KB) + tasto Rimuovi logo; `useSaveAdvanced`/`useRemoveLogo` invalidano anche la query `['brand']`. Le chiavi i18n `common.brand`/`common.brandTagline` sono rimosse (sostituite dai dati dinamici); +9 chiavi `settings.adv.*` per le 10 lingue (398 chiavi/dizionario).

- [x] **TAM13.1**: backend — `AdvancedSettingsService` (`appName`/`appTagline`/`logo`/`removeLogo`/`brand()`, default `Amelielib`/`la libreria di amelie`, `MAX_LOGO_BYTES` 256 KB, `isValidLogo`), DTO `AdvancedSettingsRequest`/`Response` + `BrandResponse`, `BrandController` (`GET /api/brand`), `AdvancedController` (`DELETE /api/admin/advanced/logo`), spec springdoc aggiornata ✅ S61
- [x] **TAM13.2**: test — `AdvancedSettingsServiceTest` (+7: brand default, round-trip, preservazione, validazioni nome/slogan/logo, removeLogo) + `BrandApiIntegrationTest` (+4: 401 senza token, 200 default, 200 per OPERATOR, rimozione logo idempotente) + `AdvancedApiIntegrationTest` (+1: logo non valido 400; assert brand nei default) ✅ S61
- [x] **TAM13.3**: frontend — sidebar brand dinamico, `use-brand.ts`/`useRemoveLogo`, tab Avanzate (nome/slogan/logo PNG + rimozione), i18n 10 lingue, `frontend/package.json` → `amelilib-frontend`, tipi rigenerati da `/v3/api-docs` (istanza temporanea :8090 in-memory), test (+7: sidebar brand ×2, Avanzate ×5) + doc README/AGENTS/MILESTONES/PROGRESS ✅ S61

**Criteri di accettazione**
- [x] Sidebar mostra `Amelielib` / `la libreria di amelie` di default e riflette nome/slogan/logo salvati in Impostazioni → Avanzate (tutti i ruoli); upload PNG max 256 KB con rimozione; logo non PNG/oversize → 400; `mvn verify` **315 test** verdi (gate JaCoCo OK), `npm test` **146/146** + build verdi (S61)

> **Milestone AM13: CHIUSA** (S61, 2026-11-20: `appName`/`appTagline`/`logo` in `GET/PUT /api/admin/advanced` (default `Amelielib` / `la libreria di amelie`; logo data URL PNG max 256 KB), `DELETE /api/admin/advanced/logo`, `GET /api/brand` (tutti i ruoli autenticati); sidebar con logo/nome/slogan dinamici, tab Avanzate con nome/slogan + upload/rimozione logo PNG, i18n 10 lingue (398 chiavi/dizionario), `name` in `frontend/package.json` → `amelilib-frontend`; `mvn verify` **315 test** verdi + `npm test` **146/146** + build verdi; branch `features/implementazione_am13`).

**Dipendenze**: AM4 (impostazioni avanzate), AV1 (pattern data URL). **Stima**: 1 sessione (effettiva: 1).

---

### AM14 — Identità dell'app nella schermata di login (fuori roadmap, richiesta in S62)

**Obiettivo**: il logo personalizzato e il nome dell'app configurati in Impostazioni → Avanzate (AM13) sono visibili anche nella **schermata di login**, prima di entrare nell'app.

**Decisioni di design (S62)**:
- **`GET /api/brand` diventa pubblico** (nessun token): il brand non contiene dati sensibili (nome/slogan/logo dell'app, già esposti nella sidebar) e la schermata di login li mostra prima dell'autenticazione. Whitelist `AuthFilter`: `/api/auth/login` + `/api/brand`.
- Frontend: `LoginPage` usa l'hook esistente `useBrand()` (il wrapper `api()` allega `Authorization` solo se c'è una sessione): logo personalizzato come `<img>` (altrimenti icona predefinita) e titolo `brand.name` con fallback `t('login.title')` durante il caricamento/in caso di errore; il sottotitolo resta la stringa i18n "Accedi per continuare".
- Nessun nuovo endpoint né cambio di schema: cambia solo la description di `GET /api/brand` nella spec springdoc (tipi frontend rigenerati).

- [x] **TAM14.1**: backend — `AuthFilter` (whitelist `/api/brand`), `BrandController` javadoc/description springdoc aggiornati ✅ S62
- [x] **TAM14.2**: test — `BrandApiIntegrationTest` (il test 401 senza token sostituito da `brandSenzaToken_200Pubblico`) ✅ S62
- [x] **TAM14.3**: frontend — `LoginPage` con logo/nome dinamici, test (+2: logo custom, fallback icona di default) + doc README/AGENTS/MILESTONES/PROGRESS ✅ S62

**Criteri di accettazione**
- [x] Logo personalizzato (Impostazioni → Avanzate) e nome configurati visibili nella schermata di login prima dell'ingresso; `mvn test` **315 test** verdi, `npm test` **148/148** + build verdi (S62)

> **Milestone AM14: CHIUSA** (S62, 2026-11-20: `GET /api/brand` pubblico (nessun token) — la schermata di login mostra il logo personalizzato (o icona di default) e il nome dell'app configurato; backend **315 test** + frontend **148 test** verdi, build verdi; branch `features/implementazione_am14`).

**Dipendenze**: AM13 (identità dell'app). **Stima**: 1 sessione (effettiva: 1).

---

### UX1 — Ottimizzazioni UX: tab Avanzate + voce ESCI in sidebar (fuori roadmap, richiesta in S63)

**Obiettivo**: migliorare l'usabilità della SPA — (1) riorganizzare il form Impostazioni → Avanzate in sezioni container con il tasto Salva in basso, (2) trasformare il pulsante **Esci** del footer sidebar in una voce di menù con icona sotto la voce Impostazioni.

**Decisioni di design (S63)**:
- **Tab Avanzate**: due sezioni in container — **Prestiti e CSV** (durata predefinita del prestito + separatore colonne CSV) e **Identità dell'app** (nome, slogan, logo) — con un solo tasto **Salva** in fondo alla pagina che valida e invia tutti i campi (prima il tasto stava a metà form, davanti ai campi di identità che però il PUT già includeva).
- **ESCI**: `<button>` nella zona utente della sidebar (sotto Impostazioni, stesso stile delle voci secondarie: icona log-out + etichetta; solo icona sotto `side` non estesa), rimosso dal footer che resta con avatar/username/ruolo. Non entra in `NAV_ITEMS`/`MobileNav`: è un'azione, non una rotta.
- i18n: 2 chiavi nuove `settings.adv.section.loansCsv`/`settings.adv.section.identity` in tutte le 10 lingue (400 chiavi/dizionario); l'etichetta ESCI riusa la chiave esistente `common.logout`.
- Nessun cambio API.

- [x] **TUX1.1**: frontend — `SettingsPage.tsx` `AdvancedTab` in 2 sezioni container + Salva unico in basso, i18n ×10 ✅ S63
- [x] **TUX1.2**: frontend — `IconLogout` in `icons.tsx` + `LogoutRow` in `sidebar.tsx` sotto Impostazioni, pulsante rimosso dal footer ✅ S63
- [x] **TUX1.3**: test + doc — +3 test frontend (sezioni Avanzate; ESCI renderizzato nella zona utente; click → `POST /api/auth/logout`), README/AGENTS/MILESTONES/PROGRESS allineati ✅ S63

**Criteri di accettazione**
- [x] Form Avanzate organizzato in sezioni con Salva in basso; ESCI voce di menù con icona sotto Impostazioni; `npm test` **151/151** + build verdi (S63)

> **Milestone UX1: CHIUSA** (S63, 2026-11-20: lavoro frontend-only, nessun cambio API; frontend **151 test** verdi, build verde; branch `features/implementazione_ux1`).

**Dipendenze**: nessuna. **Stima**: 1 sessione (effettiva: 1).

---

### UX1b — Menu utente in topbar: logout mobile (fuori roadmap, richiesta in S64)

**Obiettivo**: dare un punto di accesso al **logout nella versione mobile/compatta** — sotto i 861px il footer della sidebar (dove UX1 ha messo la voce Esci) non è visibile e il bottom bar contiene solo rotte.

**Decisioni di design (S64)**:
- **Menu utente dall'avatar in topbar** (opzione scelta dall'utente tra topbar/bottom bar/profilo): avatar `h-8 w-8` (componente `Avatar` AV1) come trigger, visibile solo sotto la sidebar estesa (`side:hidden` — sopra gli 861px il footer sidebar mostra già utente + Esci, nessuna duplicazione).
- Il menu (`Popover`) mostra username/ruolo (come il footer) + righe **Profilo**, **Impostazioni** (solo ADMIN) ed **Esci** (separata da una riga, stesso stile delle voci secondarie sidebar).
- `popover.tsx`: nuova prop `direction: 'up' | 'down'` — default `'up'` (comportamento AM8 invariato); `'down'` per i trigger in alto, dove l'apertura verso l'alto uscirebbe dal viewport.
- Nessuna chiave i18n nuova: riusate `nav.profile`, `nav.settings`, `common.logout`, `common.menu`.

- [x] **TUX1b.1**: frontend — `topbar.tsx` menu utente dall'avatar (Profilo/Impostazioni/Esci) + `popover.tsx` prop `direction` ✅ S64
- [x] **TUX1b.2**: test + doc — `topbar.test.tsx` nuovo (+3: menu ADMIN completo, OPERATOR senza Impostazioni, click Esci → `POST /api/auth/logout`), README/AGENTS/MILESTONES/PROGRESS allineati ✅ S64

**Criteri di accettazione**
- [x] Logout raggiungibile in versione mobile via menu topbar; `npm test` **154/154** + build verdi (S64)

> **Milestone UX1b: CHIUSA** (S64, 2026-11-20: frontend-only, nessun cambio API; frontend **154 test** verdi, build verde; branch `features/implementazione_ux1b`).

**Dipendenze**: UX1 (voce Esci in sidebar), AV1 (avatar). **Stima**: 1 sessione (effettiva: 1).

---

### UX2 — login (lingua, no hint, autore) + Guida (documentazione) + browser embedded Swagger (fuori roadmap, richiesta in S65)

**Obiettivo**: cinque richieste UX (S65): (1) browser embedded nel frontend per la Swagger UI, voce da Impostazioni → Avanzate; (2) voce **Guida** nella barra vicino a Profilo/Impostazioni che mostra la documentazione in `docs/` (copiata nell'immagine Docker); (3) nome **Emanuele Paiano** come autore del progetto; (4) togliere l'indicazione "utente di default admin/admin" dalla schermata di login; (5) dropdown della lingua anche in login.

**Decisioni di design (S65)**:
- **Guida**: `NavItem` nella zona utente della sidebar (icona `IconHelp`, `to: /guida`, visibile a tutti i ruoli) + `MenuRow` nel menu utente della topbar (mobile). Nuova `GuidePage` sulla rotta `/guida` (protetta) che inquadra la documentazione in un iframe su `/docs/index.html`. La documentazione si sposta da `docs/` (root) a **`frontend/public/docs`** — Vite la copia in `dist/`, quindi finisce impacchettata nel jar e nell'immagine Docker (servita dal container su `/docs/index.html`; unica sorgente di verità).
- **Swagger**: nuova sezione "Documentazione API" nella tab **Avanzate** di Impostazioni con pulsante toggle che apre/chiude un iframe su `/swagger-ui.html` (same origin in produzione; in dev proxy Vite `/swagger-ui` → `:8080`).
- **Login**: rimosso il suggerimento delle credenziali di default (l'utente `admin`/`admin` resta creato dal seed API, ma non è più mostrato in schermata); aggiunto il `LanguageSelect` esistente (FE10) alla card di login + riga di firma "Progetto di Emanuele Paiano". L'autore è citato anche in `README.md` (testata), `frontend/package.json` (`author`) e `pom.xml` (`developers`).
- i18n: +6 chiavi × 10 lingue (`nav.guide`, `settings.adv.section.docs`, `settings.adv.docsHint`, `settings.adv.docsOpen`, `settings.adv.docsClose`, `login.author`), rimossa `login.defaultHint` → **405 chiavi/dizionario**.

- [x] **TUX2.1**: frontend — login: rimosso il hint delle credenziali di default, aggiunto selettore di lingua + firma dell'autore (Emanuele Paiano); i18n ×10; autore in README/package.json/pom.xml ✅ S65
- [x] **TUX2.2**: frontend — Guida: voce in topbar (menu utente) + zona utente sidebar, rotta `/guida` con `GuidePage` (iframe della documentazione), `docs/` → `frontend/public/docs` (pacchettata in dist → jar → immagine Docker) ✅ S65
- [x] **TUX2.3**: frontend — browser embedded Swagger in Impostazioni → Avanzate (iframe `/swagger-ui.html`) + proxy Vite per lo sviluppo ✅ S65
- [x] **TUX2.4**: test + doc — +4 test (`GuidePage` nuovo, sidebar, topbar, settings), README/AGENTS/MILESTONES/PROGRESS allineati ✅ S65
- [x] **TUX2.5 (S69/UX2d)**: follow-up utente — rimosso il testo "API v1.0.0 · springdoc" dal footer della sidebar; il pulsante Swagger in Avanzate apre `/swagger-ui.html` in una **nuova scheda** (`window.open`, target `_blank`) invece dell'iframe inline (rimossi stato `swaggerOpen` e iframe; i18n: −2 chiavi `common.apiVersion`/`settings.adv.docsClose` → **409 chiavi/dizionario**) ✅ S69

**Criteri di accettazione**
- [x] `npm test` **158/158** + build verde; documentazione presente in `dist/docs` (e quindi nell'immagine Docker) (S65)

> **Milestone UX2: CHIUSA** (S65, 2026-11-21: frontend-only, nessun cambio API; frontend **158 test** verdi, build verde; branch `features/implementazione_ux2`).

**Dipendenze**: UX1/UX1b (struttura dei menu), FE10 (i18n + `LanguageSelect`). **Stima**: 1 sessione (effettiva: 1).

---

### UX3 — Popup informazioni iscritto/libro in Prestiti (fuori roadmap, richiesta in S67)

**Obiettivo**: nella tabella Prestiti, cliccando sul **nome di un iscritto** si apre un popup con i **contatti anagrafici e l'indirizzo** dell'iscritto; cliccando sul **titolo di un libro** si apre un popup con le **informazioni sul libro**.

**Decisioni di design (S67)**:
- **`memberId` in `LoanResponse`** (backend, campo nuovo retrocompatibile): l'enrichment dei prestiti espone già `bookTitle`/`memberName`; con `memberId` il popup può chiamare `GET /api/members/{id}` (il `bookId` c'era già per i libri). `@Operation` e README aggiornati.
- **Lazy fetch dei dettagli**: nuovi hook `useBookDetail(id)` (`use-books.ts`) e `useMemberDetail(id)` (`use-members.ts`) — TanStack Query abilitato solo quando il popup è aperto, `staleTime` 30 s (riaprire la stessa riga non rifà il fetch).
- **`LoansPage`**: titolo del libro e nome dell'iscritto diventano pulsanti (sottolineato tratteggiato, `aria-label` per lo screen reader) che aprono due `Dialog` con griglia etichetta/valore `DetailGrid`: libro (autore, ISBN, genere, lingua, data di pubblicazione, copie disponibili/totali, stato, posizione, descrizione) e iscritto (sezioni **Contatti**: email, telefono, stato, data di registrazione + **Indirizzo di domicilio**: via, CAP, città, provincia — fallback "Indirizzo non registrato").
- i18n: +7 chiavi × 10 lingue (`loans.detailBookTitle`, `loans.detailMemberTitle`, `loans.detailContacts`, `loans.detailAddressTitle`, `loans.detailNoAddress`, `loans.detailBookAria`, `loans.detailMemberAria`) → **412 chiavi/dizionario**.

- [x] **TUX3.1**: backend — `memberId` in `LoanResponse` + enrichment + `@Operation`/README aggiornati ✅ S67
- [x] **TUX3.2**: frontend — `useBookDetail`/`useMemberDetail` + titolo/nome cliccabili in `LoansPage` + 2 popup (informazioni libro, contatti + indirizzo iscritto) + i18n ×10 + tipi rigenerati ✅ S67
- [x] **TUX3.3**: test + doc — +3 test `LoansPage` (popup libro, popup iscritto, fallback no indirizzo), assertion `memberId` nei test di enrichment backend, README/AGENTS/MILESTONES/PROGRESS allineati ✅ S67

**Criteri di accettazione**
- [x] `mvn test` **315/315** + `npm test` **161/161** + build verdi; `memberId` verificato nell'API live (S67)

> **Milestone UX3: CHIUSA** (S67, 2026-11-22: piccolo cambio backend (nuovo campo `memberId` in `LoanResponse`) + popup frontend; branch `features/implementazione_ux3`).

**Dipendenze**: AM8 (enrichment prestiti), FE10 (i18n), FE9 (auth). **Stima**: 1 sessione (effettiva: 1).

---

## Piano operativo

| Milestone | Defetti risolti | Stima | Gate (DoD) |
|---|---|---|---|
| M0 Baseline | B-1…B-6 | 1 sessione | `mvn package` verde + CRUD via Swagger |
| M1 Refactor | B-10…B-14, B-19 | 1-2 sessioni | Convenzioni §7 rispettate, API invariata |
| M2 Dominio | B-7…B-9 | 1-2 sessioni | Scenari E2E verificati via API |
| M3 Test | B-16 | 1-2 sessioni | `mvn test` verde |
| M4 Docker | B-18 | 1 (+1) sessione | Health UP, dati persistenti |
| M5 Release | B-15, B-17 | 1 sessione | Clone→deploy da zero senza guide |
| FE1 Scaffold+Libri ✅ | — | 1-2 sessioni | CRUD libri via UI |
| FE2 Iscritti/Prestiti ✅ | — | 2 sessioni | Scenario E2E via UI |
| FE3 Test/Docker/Doc ✅ | — | 1-2 sessioni | SPA nel container + test verdi |
| FE4 Ricerca nel check-out ✅ | — | 1 sessione | Combobox libri/iscritti nella modale |
| FE5 Ricerca Prestiti + fix paginazione ✅ | B-23, B-24 | 1 sessione | `q` su `/api/loans` + pager corretto |
| FE6 Ordini per colonna ✅ | — | 1-2 sessioni | `sort` Pageable + header cliccabili |
| FE7 Copie per libro ✅ | — | 2 sessioni | prestito multi-copia (`copies`) |
| FE8 Lingua libro ✅ | — | 1 sessione | campo `language` + filtro |
| FE9 Login admin ✅ | B-26 | 2 sessioni | auth minima, admin/admin |
| FE10 i18n IT/EN ✅ | — | 2 sessioni | stringhe esternalizzate + selettore |
| AM1 Rename Amelielib ✅ | — | 1 sessione | brand rinominato, API/codice invariati |
| AM2 Ruoli e autorizzazione ✅ | — | 2 sessioni | 403 per ruolo + CRUD utenti + cambio password + guard ultimo admin |
| AM3 Multi-DB SQLite/PG/MySQL ✅ | B-28 | 2-3 sessioni | 4 engine E2E (H2/SQLite/PG/MySQL) + settings API + doc |
| AM4 Pannello impostazioni+profilo ✅ | — | 2-3 sessioni | UI per ruolo, tab Utenti/Database/Avanzate |
| AV1 Avatar utente ✅ | — | 1-2 sessioni | avatar opzionale per utente (self-service) |
| LE1 Estensione prestito ✅ | — | 1 sessione | `POST /api/loans/{id}/extend` + dialog Estendi in Prestiti |
| AM5 Backup + release v2.0.0 ✅ | — | 1-2 sessioni | export/import + tag `v2.0.0` |
| AM6 Descrizione libro + filtro genere ✅ | — | 1 sessione | campo `description` + `GET /api/books?genre=` |
| AM7 Posizioni libri ✅ | — | 2 sessioni | entità `Location` 1-a-molti + `Book.locationId` |
| AM8 Notifica posizione al checkout ✅ | — | 1 sessione | `locationName` in `LoanResponse` + pulsante "Localizza" |
| AM9 Dashboard scorciatoie ✅ | — | 1 sessione | card/pannelli cliccabili → filtri via URL params |
| AM10 Export/Import CSV ✅ | — | 2 sessioni | export 3 tabelle + import CSV libri/iscritti |
| AM11 Reset database ✅ | — | 1 sessione | `POST /api/admin/reset` + zona a rischio UI |
| AM12 Separatore CSV (avanzate) ✅ | — | 1 sessione | `csvDelimiter` via `/api/admin/advanced` (writer + parser) |
| FE11 i18n nuove lingue (FR/ES/DE/ZH/JA/AR) ✅ | — | 1 sessione | 8 lingue UI (dizionari + selettore + date locale-aware), nessun cambio API |
| FE12 i18n nuove lingue (RU/FA) ✅ | — | 1 sessione | 10 lingue UI, nessun cambio API |
| AM13 Identità app (nome/slogan/logo) ✅ | — | 1 sessione | brand dinamico in sidebar + nome/slogan/logo PNG via avanzate |
| AM14 Identità app in login ✅ | — | 1 sessione | logo/nome configurati visibili nella schermata di login (`GET /api/brand` pubblico) |
| UX1 Ottimizzazioni UX (Avanzate + ESCI) ✅ | — | 1 sessione | form Avanzate in sezioni con Salva in basso + ESCI voce di menù in sidebar |
| UX1b Menu utente in topbar (logout mobile) ✅ | — | 1 sessione | avatar in topbar → Profilo/Impostazioni/Esci, visibile sotto la sidebar estesa |
| UX2 Login (lingua/no hint/autore) + Guida + Swagger embedded ✅ | — | 1 sessione | Guida in-app (`/docs`) + browser Swagger in Avanzate + selettore lingua in login |
| UX3 Popup informazioni iscritto/libro in Prestiti ✅ | — | 1 sessione | click su nome/titolo in Prestiti → popup contatti+indirizzo iscritto e informazioni libro (`memberId` in `LoanResponse`) |

**Totale: 6-9 sessioni (M0–M5, chiuse) + 5 sessioni per la fase Frontend (S13–S17, completata) + ~8-9 sessioni per la fase v1.1 (FE6–FE10, pianificata in S18) → chiusura con tag `v1.1.0`.**

**Fase v2.0: COMPLETATA (tag `v2.0.0` su `develop`). Fase v2.1 (AM6–AM12, pianificata S42, AM12 aggiunta S53): COMPLETATA — AM6 (S44), AM7 (S45), AM8 (S46), AM9 (S47), AM10 (S50), AM11 (S55–S56) e AM12 (S53) chiuse → **release `v2.1.0`** (S57: pom `2.1.0`, Dockerfile/compose allineati, tag `v2.1.0` su `develop`, rebuild Docker + verifica health).**

**FE11 (fuori fase, richiesta in S59): CHIUSA (S59)** — i18n a 8 lingue (IT/EN/FR/ES/DE/中文/日本語/العربية), nessun cambio API, branch `features/implementazione_fe11`; layout RTL arabo non implementato (follow-up opzionale).

**FE12 (fuori fase, richiesta in S60): CHIUSA (S60)** — i18n a 10 lingue (+ Русский/فارسی), nessun cambio API, branch `features/implementazione_fe12`; layout RTL arabo/persiano non implementato (follow-up opzionale).

**AM13 (fuori fase, richiesta in S61): CHIUSA (S61)** — identità dell'app: nome/slogan configurabili in Impostazioni → Avanzate (default `Amelielib` / `la libreria di amelie`) mostrati sotto il logo nella sidebar dopo il login (`GET /api/brand`), logo personalizzabile con PNG (max 256 KB, `DELETE /api/admin/advanced/logo`), `name` in `frontend/package.json` → `amelilib-frontend`; backend 315 + frontend 146 test verdi; branch `features/implementazione_am13`.

**AM14 (fuori fase, richiesta in S62): CHIUSA (S62)** — identità dell'app nella schermata di login: `GET /api/brand` **pubblico** (nessun token, whitelist `AuthFilter`) e la schermata di login mostra il logo personalizzato (o icona di default) e il nome dell'app configurati in Impostazioni → Avanzate, anche prima dell'autenticazione; backend 315 + frontend 148 test verdi, build verdi; branch `features/implementazione_am14`.

**UX1 (fuori fase, richiesta in S63): CHIUSA (S63)** — ottimizzazioni UX frontend-only: tab Avanzate riorganizzata in 2 sezioni container (Prestiti e CSV; Identità dell'app) con il tasto Salva unico in basso; ESCI trasformato in voce di menù con icona log-out nella zona utente della sidebar (sotto Impostazioni), rimosso dal footer; i18n 10 lingue (400 chiavi/dizionario); frontend 151 test verdi, build verde; branch `features/implementazione_ux1`.

**UX1b (fuori fase, richiesta in S64): CHIUSA (S64)** — logout raggiungibile in versione mobile: menu utente dall'avatar in topbar (visibile solo sotto la sidebar estesa) con username/ruolo + Profilo, Impostazioni (solo ADMIN) ed Esci; `popover.tsx` + prop `direction` (`up`/`down`); nessuna chiave i18n nuova; frontend 154 test verdi, build verde; branch `features/implementazione_ux1b`.

**UX3 (fuori fase, richiesta in S67): CHIUSA (S67)** — nella tabella Prestiti il click sul nome dell'iscritto apre un popup con i contatti anagrafici e l'indirizzo di domicilio dell'iscritto e il click sul titolo del libro apre un popup con le informazioni del libro; backend: nuovo campo `memberId` in `LoanResponse` (retrocompatibile) per abilitare `GET /api/members/{id}`; frontend: hook `useBookDetail`/`useMemberDetail` (lazy fetch) + titolo/nome cliccabili in `LoansPage` (2 `Dialog` con griglia etichetta/valore); i18n 10 lingue (412 chiavi/dizionario); backend 315 + frontend 161 test verdi, build verdi; branch `features/implementazione_ux3`.

**UX2 (fuori fase, richiesta in S65; follow-up S66/S68): CHIUSA (S65)** — login senza hint delle credenziali di default, con selettore di lingua e firma dell'autore (Emanuele Paiano, citato anche in README/package.json/pom.xml; **S66: la firma è solo il nome, come link a <https://emanuelepaiano.com>** — **S68 (UX2c): nome/firma dell'autore rimossi dalla schermata di login**); voce **Guida** nel menu utente topbar e nella zona utente sidebar (vicino a Profilo/Impostazioni) → pagina `#/guida` che mostra la documentazione del progetto in iframe (`docs/` → `frontend/public/docs`, impacchettata nel jar/immagine Docker, servita su `/docs/index.html`); tab Avanzate con sezione **Documentazione API** e browser embedded della Swagger UI (iframe `/swagger-ui.html`, proxy Vite in dev); i18n 10 lingue (405 chiavi/dizionario, rimossa `login.defaultHint`); nessun cambio API; frontend 158 test verdi, build verde; branch `features/implementazione_ux2`.

### Regole operative
- Una sessione = un massimo di 2 task; mai saltare milestone (le dipendenze sono reali: il test di M3 presuppone gli enum di M1).
- A fine sessione: spuntare i task qui, aggiungere la riga in `PROGRESS.md` §3, aggiornare §1/§2 se il set di file cambia.
- Se una milestone si rivela più grande del previsto, si spezza in task più piccoli qui dentro — non si allarga in silenzio.
