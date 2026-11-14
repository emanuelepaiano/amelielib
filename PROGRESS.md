# PROGRESS — Stato attuale del progetto

> Aggiornato: **2026-11-14** — ultima analisi completa della repo.
> Regola: ogni sessione aggiorna questo file (nuova riga in §3 + stato task) prima di terminare.

## 1. Inventario dei file

| File | Ruolo | Stato |
|---|---|---|
| `pom.xml` | Build, dipendenze | ⚠️ `spring-boot-starter-parent` ripristinato (S3); manca `starter-test`, `starter-validation`, `actuator` |
| `LibraryApplication.java` | Entry point | ✅ OK |
| `model/Book.java` | Entità libro | ✅ `@Entity` nel package corretto (S3) |
| `model/Member.java` | Entità iscritto | ✅ `@Entity` (S3) |
| `model/Loan.java` | Entità prestito | ✅ `@Entity` (S3) |
| `repository/BookRepository.java` | JpaRepository | ✅ import corretto (S3) |
| `repository/MemberRepository.java` | JpaRepository | ✅ OK |
| `repository/LoanRepository.java` | JpaRepository | ✅ query JPQL corrette, `Optional<Loan>` (S3) |
| `service/BookService.java` | Logica libri | ✅ compila; `update` con 7 parametri (B-14) e `@Autowired` su campo (M1) |
| `service/MemberService.java` | Logica iscritti | ⚠️ `findActive` filtra in memoria (B-13) |
| `service/LoanService.java` | Logica prestiti | ✅ errore tipi risolto; stato libro non sincronizzato (B-7, M2) |
| `controller/BookController.java` | REST libri | ⚠️ inietta campi `@Autowired`; usa l'entità come DTO |
| `controller/MemberController.java` | REST iscritti | ⚠️ idem |
| `controller/LoanController.java` | REST prestiti | ✅ compila; `try/catch` da rimuovere in M1 |
| `application.properties` | Config H2 | ✅ OK per dev |
| `swagger.yaml` | Spec OpenAPI statica | ⚠️ **non collegata a springdoc** (non viene usata dall'app) |
| `README.md` / `docs.html` | Documentazione | ⚠️ incompleti/incoerenti |
| `.gitignore` | Esclusioni repo | ✅ creato S3 (`target/`, `.DS_Store`, `data/`, IDE) |
| — | Test, Docker, CI, repository git | 🔴 **assenti** |

**Stato complessivo: 🟢 COMPILA E AVVIA** — M0 chiusa (S3, 2026-11-14); restano i defetti B-7…B-22 (vedi §2).

## 2. Defetti noti (in ordine di gravità)

| ID | Gravità | Posizione | Descrizione | Milestone | Stato |
|---|---|---|---|---|---|
| B-1 | 🔴 compile | `model/Book.java` | Entità `Book` inesistente; importata con package sbagliato (`com.example.library.Book`) da `BookRepository:3`, `BookService:3`, `BookController:3` | M0 | ✅ risolto S3 |
| B-2 | 🔴 compile | `LoanService.java:27-28` | `Loan existing = loanRepository.findByBookIdAndStatus(...)`: il repository restituisce `List<Loan>`, assegnato a `Loan` | M0 | ✅ risolto S3 |
| B-3 | 🔴 compile | `LoanController.java:41,55` | `ResponseEntity.badRequest().body(e.getMessage())` (String) in metodi che dichiarano `ResponseEntity<Loan>` | M0 | ✅ risolto S3 |
| B-4 | 🔴 runtime | `model/Member.java`, `model/Loan.java` | Manca l'annotazione `@Entity`: anche compilando, Hibernate non li riconosce | M0 | ✅ risolto S3 |
| B-5 | 🔴 runtime | `LoanRepository.java:15` | `LIKE %:name%` non è JPQL valida → errore di parsing al boot | M0 | ✅ risolto S3 |
| B-6 | 🟠 logica | `LoanRepository.java:12-13` | `@Query` fija `status = 'PENDING'` ma il parametro `status` è ignorato; ritorna `List` dove serve uno stato singolo | M0 | ✅ risolto S3 |
| B-7 | 🟠 logica | `LoanService.java:25-46` | Il check-out non imposta `Book.status = CHECKED_OUT`; il return non ripristina `AVAILABLE` | M2 | 🔴 aperto |
| B-8 | 🟠 logica | `LoanService.java` | Nessun controllo che il libro esista o che l'iscritto sia attivo prima di creare il prestito | M2 | 🔴 aperto |
| B-9 | 🟠 design | `model/Loan.java:11-13` | `bookTitle`/`memberName` come stringhe invece di riferimento a `Book`/`Member` (dati duplicati e mai coerenti) | M2 | 🔴 aperto |
| B-10 | 🟠 design | tutto | Stati come stringhe magiche (`"PENDING"`, `"AVAILABLE"`, …); nessun enum | M1 | 🔴 aperto |
| B-11 | 🟠 design | controller | Entità JPA usate direttamente come body JSON; nessun DTO, nessuna validazione Bean | M1 | 🔴 aperto |
| B-12 | 🟡 robustezza | — | Nessuna gestione globale degli errori: eccezioni non gestite → 500 senza corpo utile | M1 | 🔴 aperto |
| B-13 | 🟡 qualità | `MemberService.java:46-50` | `findActive` = `findAll()` + filtro Java (carica tutto, non scala) | M1 | 🔴 aperto |
| B-14 | 🟡 qualità | `BookService.java:28-29` | `update` con 7 parametri singoli: fragilità e firma illeggibile | M1 | 🔴 aperto |
| B-15 | 🟡 docs | `swagger.yaml`, `docs.html`, `README.md` | Spec statica non usata da springdoc; `docs.html`/README incompleti (manca `GET /api/loans/{id}`, alcuni DELETE); `docs.html` cita "OpenAPI 3.0.1", springdoc genera 3.0.x | M5 | 🔴 aperto |
| B-16 | 🟡 dev | `pom.xml` | Nessun `spring-boot-starter-test`, nessun test `src/test` | M3 | 🔴 aperto |
| B-17 | 🟡 dev | — | `.gitignore` creato in S3; resta `git init` + commit + tag `v1.0.0` | M5 | 🟡 parziale |
| B-18 | 🟡 deploy | — | Nessun Dockerfile/compose; H2 in-memory: i dati spariscono a ogni restart del container | M4 | 🔴 aperto |
| B-19 | 🟡 tipizzazione | `Book` (docs), `publishedDate` | Nelle doc la data è stringa; `Member.registrationDate` è `LocalDate`: incoerente | M1 | 🔴 aperto |
| B-20 | 🔴 compile | `BookService.java:29,37` | `update` dichiara `String publishedDate` ma l'entità usa `LocalDate` (e il controller passa `LocalDate`): errore di tipo | M0 | ✅ risolto S3 |
| B-21 | 🔴 build | `pom.xml` | Manca `<parent> spring-boot-starter-parent`: versioni delle dipendenze Spring non gestite, Maven non legge nemmeno il POM | M0 | ✅ risolto S3 |
| B-22 | 🟠 logica | `model/Member.java:18` | Il costruttore vuoto di `Member` non imposta i default: via `POST /api/members` gli iscritti nascono `active=false` e `registrationDate=null` (il default `active=true` esiste solo nel costruttore con argomenti) | M1 | 🔴 aperto |

## 3. Log sessioni

| Data | Sessione | Attività | Esito |
|---|---|---|---|
| 2026-11-14 | S1 (modello base) | Creazione AGENTS/PROGRESS/MILESTONES iniziali | ✅ ma analisi superficiale |
| 2026-11-14 | S2 (analisi completa) | Lettura di tutti i 18 file; individuati B-1…B-19; riscritti i 3 file guida con roadmap refactor + Docker | ✅ |
| 2026-11-14 | S3 (M0 baseline) | T0.1–T0.6 completati + B-20/B-21 (indocumentati, trovati durante la build); build verde, boot verificato, CRUD books/members + loans (doppio prestito → 400, return, cerca per nome) testati via curl e Swagger UI. **M0 dichiarata chiusa** (tutti i criteri di accettazione soddisfatti). Nota: i 6 task di M0 sono atomici per la compilazione e la milestone è stimata "1 sessione": eseguiti tutti insieme, coerentemente con MILESTONES.md. Creato anche `.gitignore` (prima parte di B-17, anticipato su richiesta; `git init` resta in M5). | ✅ |

## 4. Prossimi passi (ordine vincolato da MILESTONES.md)

1. ~~**M0 — Baseline compilabile**~~ ✅ chiusa (S3).
2. **M1 — Refactor strutturale**: enum, DTO, constructor injection, `@RestControllerAdvice`, validazione, `@Transactional`, query corrette (+ B-22 default di `Member`).
3. **M2 — Logica di dominio**: sincronizzazione stati, riferimenti Libro/Iscritto, overdue.
4. **M3 — Test**: `starter-test`, unit + integration, `mvn test` verde.
5. **M4 — Docker**: Dockerfile multi-stage, compose, actuator health, persistenza dati.
6. **M5 — Doc e release**: README, spec allineata, `.gitignore`, git init.

**Definizione di fatto (DoD) per ogni task**: codice compilato, task verificabile con un comando o una chiamata API, doc aggiornate se cambia un endpoint, `PROGRESS.md` aggiornato.
