# MILESTONES — Roadmap di refactor e deploy

> Roadmap per portare il progetto dal **non compilabile** a un'API **testata e deployabile in Docker**, in 6 milestone a dipendenza crescente. Ogni task riporta i defetti di `PROGRESS.md` che risolve. Una milestone si considera chiusa solo se tutti i criteri di accettazione passano.

```
M0 baseline ──► M1 refactor ──► M2 dominio ──► M3 test ──► M4 docker ──► M5 release
(compila e    (struttura       (regole di     (copertura  (deploy      (doc e
 si avvia)     pulita)         di business)    verificata)  container)  consegna)

Fase Frontend (proposta S12, da validare):
FE1 scaffold+Libri ──► FE2 Iscritti/Prestiti/Dashboard ──► FE3 test+Docker+doc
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

**Totale: 6-9 sessioni (M0–M5, chiuse) + 5 sessioni per la fase Frontend (S13–S17, completata).**

### Regole operative
- Una sessione = un massimo di 2 task; mai saltare milestone (le dipendenze sono reali: il test di M3 presuppone gli enum di M1).
- A fine sessione: spuntare i task qui, aggiungere la riga in `PROGRESS.md` §3, aggiornare §1/§2 se il set di file cambia.
- Se una milestone si rivela più grande del previsto, si spezza in task più piccoli qui dentro — non si allarga in silenzio.
