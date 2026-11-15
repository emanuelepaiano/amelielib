# AGENTS — Manuale operativo per agenti di sviluppo

> **File di ingresso per ogni sessione.** Prima di scrivere codice: leggi questo file, poi `MILESTONES.md` (cosa fare), poi `PROGRESS.md` (dove siamo). A fine sessione aggiorna `PROGRESS.md`.
> Il prompt standard da incollare per aprire una sessione è in `PROMPT.md`.

## 1. Contesto

**spring-controller** è un'API REST Spring Boot che gestisce una biblioteca: libri, iscritti (members) e prestiti (loans). Stato attuale: **il progetto non compila** (vedi §6 e `PROGRESS.md`); il lavoro in corso è un refactor in 6 milestone, dalla baseline compilabile fino al deploy Docker.

## 2. Stack

| Componente | Versione | Note |
|---|---|---|
| Java | 17 | target e runtime |
| Spring Boot | 3.2.5 | web + data-jpa |
| Database | H2 in-memory | `jdbc:h2:mem:librarydb`, console attiva su `/h2-console` |
| Documentazione API | springdoc-openapi 2.5.0 | Swagger UI su `/swagger-ui.html`, spec su `/v3/api-docs` |
| Build | Maven | `pom.xml`, jar via spring-boot-maven-plugin |
| Frontend *(proposta FE1–FE3, S12)* | Vite + React + TS | SPA in `frontend/`; Tailwind CSS + shadcn/ui; TanStack Query; client tipizzato da `/v3/api-docs` |

Assenza da segnalare: nessun test, nessuna validazione Bean, nessun actuator, nessun Dockerfile, nessun `.gitignore`.

## 3. Architettura

```
src/main/java/com/example/library/
├── LibraryApplication.java       # entry point
├── model/                        # Member, Loan  ⚠️ Book MANCANTE
├── repository/                  # 3 interfacce JpaRepository
├── service/                    # 3 classi @Service
└── controller/                 # 3 classi @RestController
frontend/                      # ⏳ proposto S12 (fase FE1–FE3): SPA Vite + React + TS
src/main/resources/
├── application.properties
└── swagger.yaml                # ⚠️ NON collegato a springdoc (non viene usato)
```

Flusso: Controller → Service → Repository → H2. Entità: `Book` (mancante), `Member`, `Loan`. I prestiti oggi collegano libro e iscritto con **stringhe** (`bookTitle`, `memberName`) invece di riferimenti: da correggere nel refactor.

## 4. Mappa API completa

| Metodo | Endpoint | Stato docs |
|---|---|---|
| GET | `/api/books` | README + swagger.yaml ✅ |
| GET | `/api/books/{id}` | solo swagger.yaml (mancante in README/docs.html) |
| POST | `/api/books` | ✅ |
| PUT | `/api/books/{id}` | ✅ |
| DELETE | `/api/books/{id}` | README ✅, docs.html ❌ |
| GET/POST | `/api/members` | ✅ |
| GET/PUT/DELETE | `/api/members/{id}` | docs.html parziale |
| GET/POST | `/api/loans` | ✅ |
| GET | `/api/loans/{id}` | ⚠️ presente nel codice, mancante in tutte le docs |
| POST | `/api/loans/{id}/return` | ✅ |
| GET | `/api/loans/member/{name}` | ✅ |

**Regola**: ogni cambio di endpoint va riflesso in README.md, swagger.yaml e (se resta) docs.html nella stessa sessione.

## 5. Comandi di sviluppo

```bash
mvn spring-boot:run        # avvio locale, http://localhost:8080
mvn test                   # test (oggi: nessun test presente)
mvn -DskipTests package    # jar eseguibile target/spring-controller-1.0.0.jar
docker compose up --build  # (dopo la Milestone M4)
```

## 6. Stato del codice — nota critica

Il progetto **non compila oggi**. Errori bloccanti (dettagli e riferimenti in `PROGRESS.md` §2):

1. `Book.java` non esiste (importato da 3 file col path sbagliato `com.example.library.Book`).
2. `LoanService:27` — assegna `List<Loan>` a variabile `Loan`.
3. `LoanController:41,55` — `ResponseEntity.badRequest().body(String)` in metodi che dichiarano `ResponseEntity<Loan>`.
4. `Member.java` e `Loan.java` — **mancano `@Entity`**: anche compilando, JPA non li gestisce.

Inoltre query JPQL rotta (`LIKE %:name%`), logica di stato libro/prestito non sincronizzata, gestione errori assente, zero test.

## 7. Convenzioni per chi sviluppa

- **Iniezione dipendenze**: constructor injection, mai `@Autowired` sui campi (il codice attuale usa i campi: da rifattorizzare in M1).
- **Stati**: usare enum (`BookStatus`, `LoanStatus`), mai stringhe magiche.
- **DTO**: le entità JPA non escono dai controller; usare record di richiesta/risposta (M1).
- **Errori**: un unico `@RestControllerAdvice`; eccezioni di dominio `ResourceNotFoundException` (404) e `BusinessException` (400).
- **Transazioni**: `@Transactional` sui metodi service che scrivono.
- **Validazione**: `spring-boot-starter-validation` + annotazioni sui DTO.
- **Lingua**: identificatori e codice in inglese; commenti, README e doc in italiano.
- **Frontend** *(dal FE1 in poi)*: codice solo in `frontend/` (mai mescolato al backend); etichette e messaggi per l'utente in italiano; tipi API generati da `/v3/api-docs` (niente tipi mantenuti a mano); la SPA non introduce modifiche all'API v1.0.0.
- **Commit unitari**: una task = un'unità di lavoro verificabile; mai mescolare milestone.
- **Flusso branch per milestone**: ogni milestone si sviluppa su un branch dedicato `features/implementazione_mX` (es. `features/implementazione_m2`) staccato da `develop`; tutti i commit della milestone restano su quel branch. A fine milestone, solo se `mvn -DskipTests package` è verde e i criteri di accettazione passano, si merge in `develop` e si elimina il branch. `develop` deve restare sempre in uno stato compilabile. (Nota: M1 è stata completata su `features/m1`; da M2 in poi si usa il naming unificato `features/implementazione_mX`.)

## 8. Regole d'oro

- **Mai** rimuovere/ridenominare un endpoint senza aggiornare tutte le 3 fonti di documentazione.
- **Sempre** verificare che `mvn -DskipTests package` passi a fine task.
- **Non** toccare `swagger.yaml` come sorgente di verità: la spec reale è quella generata da springdoc (`/v3/api-docs`); in M1-M5 il file yaml va rallineato o eliminato a favore delle annotazioni.
- **Non** introdurre PostgreSQL o Flyway prima di M4: sono decisi lì, con la scelta del dato persistente per Docker.
- **Una milestone = un branch**: mai lavorare direttamente su `develop`; il merge avviene solo a milestone verificata (vedi §7 "Flusso branch per milestone").
- Aggiornare `PROGRESS.md` (sessioni + stato task) **prima di terminare la sessione**.
