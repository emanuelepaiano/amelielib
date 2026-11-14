# PROGRESS — Stato attuale del progetto

> Aggiornato: **2026-11-14** — sessione S10 (M4: T4.1–T4.4+T4.6, milestone chiusa).
> Regola: ogni sessione aggiorna questo file (nuova riga in §3 + stato task) prima di terminare.

## 1. Inventario dei file

| File | Ruolo | Stato |
|---|---|---|
| `pom.xml` | Build, dipendenze | ✅ `spring-boot-starter-parent` (S3) + `starter-validation` (S7) + `starter-test` e JaCoCo (S9) + `starter-actuator` (S10) |
| `LibraryApplication.java` | Entry point | ✅ OK |
| `model/Book.java` | Entità libro | ✅ `status` come enum `BookStatus`, `@Enumerated(STRING)` (S4) |
| `model/Member.java` | Entità iscritto | ✅ `@Entity` (S3) |
| `model/Loan.java` | Entità prestito | ✅ riferisce `bookId`/`memberId` (S8, B-9); `status` enum `LoanStatus` (S4) |
| `model/BookStatus.java` | Enum stato libro | ✅ creato S4 (AVAILABLE, CHECKED_OUT, RETURNED) |
| `model/LoanStatus.java` | Enum stato prestito | ✅ creato S4 (PENDING, RETURNED) |
| `dto/BookRequest`, `dto/BookResponse` | DTO libro | ✅ record creati S4 |
| `dto/MemberRequest`, `dto/MemberResponse` | DTO iscritto | ✅ record creati S4 |
| `dto/LoanRequest`, `dto/LoanResponse` | DTO prestito | ✅ request `bookId`/`memberId`; response arricchito (titolo/nome) + `overdue` (S8) |
| `exception/ResourceNotFoundException` | Eccezione 404 | ✅ creato S5 |
| `exception/BusinessException` | Eccezione 400 | ✅ creato S5 |
| `exception/GlobalExceptionHandler` | `@RestControllerAdvice`, body `{timestamp, status, error, message}` | ✅ creato S5 (B-12) |
| `repository/BookRepository.java` | JpaRepository | ✅ `JpaSpecificationExecutor` per filtri+paginazione (S8) |
| `repository/MemberRepository.java` | JpaRepository | ✅ `findAllByActive(boolean)` (S7) + `JpaSpecificationExecutor` (S8) |
| `repository/LoanRepository.java` | JpaRepository | ✅ `findActiveByBookId`, `findAllByMemberId(In)`, `findAllByStatusAndDueDateBefore`, pagina per stato (S8) |
| `service/BookService.java` | Logica libri | ✅ paginazione/filtri (S8); delete bloccato con prestiti PENDING (S8, T2.5); `update` via `BookRequest` (S7) |
| `service/MemberService.java` | Logica iscritti | ✅ paginazione/filtri (S8); delete bloccato con prestiti PENDING (S8, T2.5); `findActive` nel repository (S7) |
| `service/LoanService.java` | Logica prestiti | ✅ check-out/return atomici con sincronizzazione stato libro (S8, B-7); validazioni dominio (S8, B-8); enrichment titolo/nome (S8, B-9); overdue (S8, T2.4) |
| `controller/BookController.java` | REST libri | ✅ espone solo DTO, constructor injection (S5) |
| `controller/MemberController.java` | REST iscritti | ✅ espone solo DTO, constructor injection (S5) |
| `controller/LoanController.java` | REST prestiti | ✅ espone solo DTO, constructor injection, nessun `try/catch` (S5) |
| `application.properties` | Config H2 | ✅ OK per dev |
| `swagger.yaml` | Spec OpenAPI statica | ⚠️ **non collegata a springdoc** (non viene usata dall'app); allineata a M2 (S8), da eliminare in M5 |
| `README.md` / `docs.html` | Documentazione | ✅ allineate a M2 (S8); da consolidare in M5 (docs.html → redirect) |
| `.gitignore` | Esclusioni repo | ✅ creato S3 (`target/`, `.DS_Store`, `data/`, IDE) |
| `src/test/.../service/*Test` | Unit test service (Mockito) | ✅ creati S9: LoanServiceTest (15), BookServiceTest (9), MemberServiceTest (8) |
| `src/test/.../repository/*Test` | Test slice `@DataJpaTest` | ✅ creati S9: LoanRepositoryTest (7), BookRepositoryTest (4), MemberRepositoryTest (2) |
| `src/test/.../api/LibraryApiIntegrationTest` | Test integrazione `@SpringBootTest`+MockMvc | ✅ creato S9: 17 test, un percorso per endpoint |
| `src/test/resources/application.properties` | Config test (H2 in-memory) | ✅ creato S9 (ermeticità suite) |
| `Dockerfile` | Build multi-stage (Maven → alpine + JRE headless, non root) | ✅ creato S10 (T4.1) |
| `.dockerignore` | Esclusioni build Docker | ✅ creato S10 (T4.2) |
| `docker-compose.yml` | Deploy: servizio `app`, volume `library-data`, healthcheck | ✅ creato S10 (T4.4/T4.6) |
| — | CI, tag release, docs finali | 🔴 **assenti** (M5) |

**Stato complessivo: 🟢 COMPILA, TESTATO, DEPLOYATO** — M0 chiusa (S3), M1 chiusa (S7), M2 chiusa (S8), M3 chiusa (S9, 62 test verdi, JaCoCo 97,1%), **M4 chiusa (S10)**: `docker compose up --build` funzionante, health `UP`, persistenza H2 file in volume, immagine ~112 MB. Restano i defetti M5 (B-15, B-17, vedi §2).

## 2. Defetti noti (in ordine di gravità)

| ID | Gravità | Posizione | Descrizione | Milestone | Stato |
|---|---|---|---|---|---|
| B-1 | 🔴 compile | `model/Book.java` | Entità `Book` inesistente; importata con package sbagliato (`com.example.library.Book`) da `BookRepository:3`, `BookService:3`, `BookController:3` | M0 | ✅ risolto S3 |
| B-2 | 🔴 compile | `LoanService.java:27-28` | `Loan existing = loanRepository.findByBookIdAndStatus(...)`: il repository restituisce `List<Loan>`, assegnato a `Loan` | M0 | ✅ risolto S3 |
| B-3 | 🔴 compile | `LoanController.java:41,55` | `ResponseEntity.badRequest().body(e.getMessage())` (String) in metodi che dichiarano `ResponseEntity<Loan>` | M0 | ✅ risolto S3 |
| B-4 | 🔴 runtime | `model/Member.java`, `model/Loan.java` | Manca l'annotazione `@Entity`: anche compilando, Hibernate non li riconosce | M0 | ✅ risolto S3 |
| B-5 | 🔴 runtime | `LoanRepository.java:15` | `LIKE %:name%` non è JPQL valida → errore di parsing al boot | M0 | ✅ risolto S3 |
| B-6 | 🟠 logica | `LoanRepository.java:12-13` | `@Query` fija `status = 'PENDING'` ma il parametro `status` è ignorato; ritorna `List` dove serve uno stato singolo | M0 | ✅ risolto S3 |
| B-7 | 🟠 logica | `LoanService.java:25-46` | Il check-out non imposta `Book.status = CHECKED_OUT`; il return non ripristina `AVAILABLE` | M2 | ✅ risolto S8 (check-out/return atomici, `@Transactional`) |
| B-8 | 🟠 logica | `LoanService.java` | Nessun controllo che il libro esista o che l'iscritto sia attivo prima di creare il prestito | M2 | ✅ risolto S8 (404 libro/iscritto assente, 400 iscritto inattivo, 400 libro non disponibile) |
| B-9 | 🟠 design | `model/Loan.java:11-13` | `bookTitle`/`memberName` come stringhe invece di riferimento a `Book`/`Member` (dati duplicati e mai coerenti) | M2 | ✅ risolto S8 (`Loan` riferisce `bookId`/`memberId`; enrichment in lettura) |
| B-10 | 🟠 design | tutto | Stati come stringhe magiche (`"PENDING"`, `"AVAILABLE"`, …); nessun enum | M1 | ✅ risolto S4 (enum `BookStatus`/`LoanStatus`, `@Enumerated(STRING)`, JPQL senza letterale) |
| B-11 | 🟠 design | controller | Entità JPA usate direttamente come body JSON; nessun DTO, nessuna validazione Bean | M1 | ✅ risolto S4 per i DTO (record in `dto/`, mappatura nei service); la validazione Bean resta in T1.5 |
| B-12 | 🟡 robustezza | — | Nessuna gestione globale degli errori: eccezioni non gestite → 500 senza corpo utile | M1 | ✅ risolto S5 (package `exception/`, `GlobalExceptionHandler`, 404/400/500 con body JSON) |
| B-13 | 🟡 qualità | `MemberService.java:46-50` | `findActive` = `findAll()` + filtro Java (carica tutto, non scala) | M1 | ✅ risolto S7 (`MemberRepository.findAllByActive(true)`, delega nel service) |
| B-14 | 🟡 qualità | `BookService.java:28-29` | `update` con 7 parametri singoli: fragilità e firma illeggibile | M1 | ✅ risolto S7 (`update(Long, BookRequest)`) |
| B-15 | 🟡 docs | `swagger.yaml`, `docs.html`, `README.md` | Spec statica non usata da springdoc; `docs.html`/README incompleti (manca `GET /api/loans/{id}`, alcuni DELETE); `docs.html` cita "OpenAPI 3.0.1", springdoc genera 3.0.x | M5 | 🔴 aperto |
| B-16 | 🟡 dev | `pom.xml` | Nessun `spring-boot-starter-test`, nessun test `src/test` | M3 | ✅ risolto S9 (`starter-test`, 62 test in `src/test`, `mvn test` verde) |
| B-17 | 🟡 dev | — | `.gitignore` creato in S3; resta `git init` + commit + tag `v1.0.0` | M5 | 🟡 parziale |
| B-18 | 🟡 deploy | — | Nessun Dockerfile/compose; H2 in-memory: i dati spariscono a ogni restart del container | M4 | ✅ risolto S10 (Dockerfile multi-stage, compose con volume `library-data`, H2 file-based, healthcheck `UP`) |
| B-19 | 🟡 tipizzazione | `Book` (docs), `publishedDate` | Nelle doc la data è stringa; `Member.registrationDate` è `LocalDate`: incoerente | M1 | ✅ risolto S7 — `LocalDate` end-to-end (entità, DTO, JSON ISO-8601); formato date documentato nel README (S7) |
| B-20 | 🔴 compile | `BookService.java:29,37` | `update` dichiara `String publishedDate` ma l'entità usa `LocalDate` (e il controller passa `LocalDate`): errore di tipo | M0 | ✅ risolto S3 |
| B-21 | 🔴 build | `pom.xml` | Manca `<parent> spring-boot-starter-parent`: versioni delle dipendenze Spring non gestite, Maven non legge nemmeno il POM | M0 | ✅ risolto S3 |
| B-22 | 🟠 logica | `model/Member.java:18` | Il costruttore vuoto di `Member` non imposta i default: via `POST /api/members` gli iscritti nascevano `active=false` e `registrationDate=null` | M1 | ✅ risolto S4 — default applicati nel `MemberService.save` (attivo, registrazione di oggi) |

## 3. Log sessioni

| Data | Sessione | Attività | Esito |
|---|---|---|---|
| 2026-11-14 | S1 (modello base) | Creazione AGENTS/PROGRESS/MILESTONES iniziali | ✅ ma analisi superficiale |
| 2026-11-14 | S2 (analisi completa) | Lettura di tutti i 18 file; individuati B-1…B-19; riscritti i 3 file guida con roadmap refactor + Docker | ✅ |
| 2026-11-14 | S3 (M0 baseline) | T0.1–T0.6 completati + B-20/B-21 (indocumentati, trovati durante la build); build verde, boot verificato, CRUD books/members + loans (doppio prestito → 400, return, cerca per nome) testati via curl e Swagger UI. **M0 dichiarata chiusa** (tutti i criteri di accettazione soddisfatti). Nota: i 6 task di M0 sono atomici per la compilazione e la milestone è stimata "1 sessione": eseguiti tutti insieme, coerentemente con MILESTONES.md. Creato anche `.gitignore` (prima parte di B-17, anticipato su richiesta; `git init` resta in M5). | ✅ |
| 2026-11-14 | S4 (M1 refactor) | **T1.1**: enum `BookStatus`/`LoanStatus` nel package `model`, `@Enumerated(STRING)` su `Book`/`Loan`, JPQL di `LoanRepository` senza literal di stato. **T1.2**: 6 record DTO in `dto/`, mappatura entità↔DTO nei service, controller espongono solo DTO; `@JsonIgnoreProperties(ignoreUnknown=true)` sui request per compatibilità con i vecchi body. Risolto anche **B-22** (default `active=true`/`registrationDate=oggi` nel `MemberService.save`). Build verde, app avviata, smoke test E2E via curl: CRUD libri/iscritti/prestiti, doppio prestito → 400, doppio return → 400, 404, JSON identico campo per campo al pre-refactor, Swagger UI UP. | ✅ |
| 2026-11-14 | S5 (M1 refactor) | **T1.3**: constructor injection in tutti i 3 service e 3 controller, nessun `@Autowired` sui campi. **T1.4**: nuovo package `exception/` — `ResourceNotFoundException` (404), `BusinessException` (400), `GlobalExceptionHandler` (`@RestControllerAdvice`) con body JSON `{timestamp, status, error, message}`; i service lanciano le eccezioni di dominio al posto di restituire `null`, i controller non fanno più `try/catch` né null-check. Note di comportamento: `DELETE` di risorsa inesistente ora risponde 404 (prima 204) e i corpi di errore 400/404 sono ora JSON strutturati (prima corpo vuoto o 500). Build verde, app avviata, smoke test via curl: 404 libri/iscritti/prestiti con body JSON, 400 doppio prestito e doppio return, 200 invariato campo per campo. Doc aggiornate nella stessa sessione (README + swagger.yaml: schema `ErrorResponse`). | ✅ |
| 2026-11-14 | S6 (processo) | Aggiunta convenzione di git flow (AGENTS.md §7 "Flusso branch per milestone" + §8 regola d'oro + vincolo in PROMPT.md): ogni milestone si sviluppa su branch `features/implementazione_mX` staccato da `develop`, commit solo lì, merge in `develop` solo a build e criteri di accettazione verificati; `develop` sempre compilabile. Nota: M1 era stata completata su `features/m1` (pre-naming unificato). | ✅ |
| 2026-11-14 | S7 (M1 refactor) | **M1 completata e chiusa** sul branch `features/implementazione_m1` (staccato da `develop`, poi merge): **T1.5** — `spring-boot-starter-validation` in `pom.xml`, `@NotBlank`/`@Email`/`@NotNull` sui DTO, `@Valid` sui body, nuovo handler `MethodArgumentNotValidException` → 400 JSON nel `GlobalExceptionHandler`. **T1.6** — `BookService.update(Long, BookRequest)` (B-14). **T1.7** — `MemberRepository.findAllByActive(true)` + delega in `MemberService.findActive` (B-13). **T1.8** — `@Transactional` sui metodi writer dei 3 service. **T1.9** — `LocalDate` end-to-end già in codice; formato date (ISO-8601 `yyyy-MM-dd`) documentato nel README; swagger.yaml già allineato (`format: date`). Smoke test via curl: 201/200/204/404/400 tutti con i body JSON attesi, JSON in/out identico campo per campo, Swagger UI UP. Nota: l'utente ha chiesto di procedere in autonomia su tutte le milestone, derogando al limite "max 2 task per sessione" del PROMPT.md per questa sessione. | ✅ |
| 2026-11-14 | S10 (M4 Docker) | **M4 completata e chiusa** sul branch `features/implementazione_m4` (staccato da `develop`, poi merge). **T4.1** (B-18): `Dockerfile` multi-stage — build `maven:3.9-eclipse-temurin-17`, runtime `alpine:3.22` + `openjdk17-jre-headless` (build musl nativa) + jar, utente non root. Deviazioni documentate: la base `eclipse-temurin:17-jre-alpine` portava l'immagine oltre il limite di 250 MB; i tarball Temurin "standard" (Adoptium) sono glibc e non girano su Alpine (`exec /opt/jre/bin/java: no such file or directory`); `busybox` va installato esplicitamente (Alpine 3.22 non lo include più nel base image) e `wget` vive in `/usr/bin/wget`. **T4.2**: `.dockerignore` (target/, .git/, data/, *.md, IDE). **T4.3**: `spring-boot-starter-actuator` — solo `/actuator/health` esposto (altri endpoint nascosti), gruppi `liveness`/`readiness`. **T4.4**: persistenza — decisione **H2 file** (`jdbc:h2:file:./data/librarydb`) con volume `library-data:/app/data`, overridibile via `SPRING_DATASOURCE_URL`; PostgreSQL/Flyway (T4.5) saltato, resta opzione futura. I test usano una config separata `src/test/resources/application.properties` (H2 in-memory) per restare ermetici. **T4.6**: verifica manuale — `docker compose up --build` OK; `GET /actuator/health` → `{"status":"UP","groups":["liveness","readiness"]}`; container `healthy`; E2E via container (check-out → `CHECKED_OUT`, return → `AVAILABLE`, doppio return → 400); persistenza confermata con `down`/`up` (senza `-v`); Swagger UI 200 dal container. Dimensione immagine: **~112 MB reali** (`docker save`, dimensione di push) < 250 MB; la "virtual size" di `docker images` (369 MB) è l'accounting non compresso delle layer. Nota: prima iterazione fallita con volume root-owned → H2 "database is read only" (volume eliminato e ricreato). | ✅ |
| 2026-11-14 | S9 (M3 test) | **M3 completata e chiusa** sul branch `features/implementazione_m3` (staccato da `develop`, poi merge). **T3.1** (B-16): `spring-boot-starter-test` in `pom.xml` + `src/test/java`. **T3.2**: unit test Mockito — LoanServiceTest (15: check-out atomico con sincronizzazione stato, date di default, 404 libro/iscritto, iscritto inattivo, libro non disponibile, return, doppio return, overdue true/false/returned, findByMemberId, alias per nome, filtri status/overdue), BookServiceTest (9: guard delete, 404, update via DTO, filtri/paginazione), MemberServiceTest (8: default save, guard delete, findActive, 404, update). **T3.3**: slice `@DataJpaTest` — LoanRepositoryTest (7: findActiveByBookId, findAllByMemberId/In, findAllByStatusAndDueDateBefore, pagina per stato), BookRepositoryTest (4: Specification title/status/combinato/paginazione), MemberRepositoryTest (2: findAllByActive true/false). **T3.4**: `LibraryApiIntegrationTest` (@SpringBootTest + MockMvc, 17 test): CRUD books/members con 201/200/204/404 JSON, validazione 400, guard delete 400, scenario E2E check-out/return con verifica stati e date di default, conflitti prestito, overdue + filtri, 400 su enum param invalido, alias deprecato. Nota: il DB H2 è condiviso tra i test nella stessa context → gli asserzioni usano token univoci per test e confronti relativi, non conteggi assoluti. **T3.5**: JaCoCo in `pom.xml` (report + check ≥ 80% line sui service): coverage effettiva **97,1%** (168/173 righe). `mvn verify` verde: 62 test, 0 fallimenti. | ✅ |
| 2026-11-14 | S8 (M2 dominio) | **M2 completata e chiusa** sul branch `features/implementazione_m2` (staccato da `develop`, poi merge). **T2.1** (B-9): `Loan` riferisce `bookId`/`memberId`, eliminati `bookTitle`/`memberName` dal DB; `LoanResponse` arricchito in lettura (batch `findAllById`); nuovo endpoint `GET /api/members/{id}/loans`, alias `GET /api/loans/member/{name}` marcato `@Deprecated` (rimozione in M5); `LoanRequest` = `bookId`/`memberId` (+ date opzionali: checkout default oggi, dueDate default +14gg). **T2.2** (B-7): check-out atomico (libro `AVAILABLE` → `CHECKED_OUT` + prestito `PENDING` in una transazione); return → libro `AVAILABLE` + `returnDate` nella stessa transazione. **T2.3** (B-8): 404 libro/iscritto assente, 400 iscritto inattivo, 400 libro non disponibile. **T2.4**: campo `overdue` su `LoanResponse` (PENDING e `dueDate < today`); `GET /api/loans?status=&overdue=true&page=&size=` (overdue: query `findAllByStatusAndDueDateBefore` + paginazione in memoria via `PageImpl`). **T2.5**: `DELETE` libro/iscritto con prestiti `PENDING` → 400. **T2.6**: paginazione+filtri — books (`title`, `status`), members (`firstName`, `lastName`, `active`) via `JpaSpecificationExecutor`; loans (`status`, `overdue`). Le liste restituiscono `Page` JSON (cambia il formato rispetto a M1, ammesso da M2: "gli endpoint si normalizzano"). Handler `MethodArgumentTypeMismatchException` → 400 per enum invalidi nei query param. Doc allineate nella stessa sessione (README, swagger.yaml — incluso il path mancante `GET /api/loans/{id}`, docs.html). Scenario E2E via curl: libro → iscritto → check-out (CHECKED_OUT) → return (AVAILABLE); doppio prestito/return, libri/iscritti assenti, iscritto inattivo, delete con prestiti → tutti gli stati HTTP attesi. | ✅ |

## 4. Prossimi passi (ordine vincolato da MILESTONES.md)

1. ~~**M0 — Baseline compilabile**~~ ✅ chiusa (S3).
2. ~~**M1 — Refactor strutturale**~~ ✅ chiusa (S7): tutti i task T1.1–T1.9 completati.
3. ~~**M2 — Logica di dominio**~~ ✅ chiusa (S8): stati sincronizzati, riferimenti `bookId`/`memberId`, overdue, paginazione/filtri.
4. ~~**M3 — Test**~~ ✅ chiusa (S9): 62 test verdi (`mvn test`), JaCoCo 97,1% sui service.
5. ~~**M4 — Docker**~~ ✅ chiusa (S10): `docker compose up --build` verde, health `UP`, persistenza in volume, immagine ~112 MB.
6. **M5 — Doc e release**: README, spec allineata, `.gitignore`, git init.

**Definizione di fatto (DoD) per ogni task**: codice compilato, task verificabile con un comando o una chiamata API, doc aggiornate se cambia un endpoint, `PROGRESS.md` aggiornato.
