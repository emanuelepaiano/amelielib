# spring-controller — API REST Biblioteca

API REST Spring Boot per la gestione di una biblioteca: **libri**, **iscritti** e **prestiti**.

- **Java 17** · **Spring Boot 3.2.5** · **Spring Data JPA** · **H2** (file-based per il deploy, in-memory per i test) · **springdoc-openapi 2.5.0** · **Maven**
- **Versione**: 1.0.0 (tag `v1.0.0`)

## Struttura del progetto

```
src/main/java/com/example/library/
├── LibraryApplication.java       # entry point
├── model/                        # entità JPA: Book, Member, Loan + enum BookStatus, LoanStatus
├── dto/                          # record di richiesta/risposta (le entità non escono dai controller)
├── repository/                   # 3 interfacce JpaRepository (+ JpaSpecificationExecutor)
├── service/                      # logica di dominio, @Transactional sui writer
├── controller/                   # 3@RestController, constructor injection
└── exception/                    # GlobalExceptionHandler (@RestControllerAdvice)
src/main/resources/application.properties
src/test/java/…                   # unit test (Mockito), slice (@DataJpaTest), integrazione (MockMvc)
Dockerfile · docker-compose.yml · .dockerignore
```

## Setup locale

```bash
mvn spring-boot:run        # app su http://localhost:8080
```

- **Swagger UI**: <http://localhost:8080/swagger-ui.html> — è l'unica fonte di verità della spec (JSON su `/v3/api-docs`).
- **H2 console** (solo dev): <http://localhost:8080/h2-console>, JDBC URL `jdbc:h2:file:./data/librarydb`.
- Le date in input/output sono **ISO-8601** (`yyyy-MM-dd`).

## Endpoint

Elenco completo con stati HTTP attesi. Gli elenchi restituiscono un oggetto `Page`
(`content`, `totalElements`, `totalPages`, `number`, `size`, …) con `page` (default 0)
e `size` (default 10).

### Libri

| Metodo | Path | Note |
|---|---|---|
| GET | `/api/books` | filtri: `title` (sottoset, case-insensitive), `status`; paginato |
| GET | `/api/books/{id}` | 404 se assente |
| POST | `/api/books` | 201; `title`/`author` obbligatori |
| PUT | `/api/books/{id}` | 404 se assente |
| DELETE | `/api/books/{id}` | 204; 404 se assente; **400 se ha prestiti PENDING** |

### Iscritti

| Metodo | Path | Note |
|---|---|---|
| GET | `/api/members` | filtri: `firstName`, `lastName` (sottoset), `active`; paginato |
| GET | `/api/members/{id}` | 404 se assente |
| GET | `/api/members/{id}/loans` | lista (non paginata) dei prestiti dell'iscritto |
| POST | `/api/members` | 201; `firstName`/`lastName`/`email` (valida) obbligatori; default `active=true`, `registrationDate`=oggi |
| PUT | `/api/members/{id}` | 404 se assente |
| DELETE | `/api/members/{id}` | 204; 404 se assente; **400 se ha prestiti PENDING** |

### Prestiti

| Metodo | Path | Note |
|---|---|---|
| GET | `/api/loans` | filtri: `status` (PENDING, RETURNED), `overdue=true`; paginato |
| GET | `/api/loans/{id}` | arricchito: `bookTitle`, `memberName`, `overdue` |
| POST | `/api/loans` | 201; `bookId`/`memberId` obbligatori; default `checkoutDate`=oggi, `dueDate`=oggi+14gg; il libro passa a `CHECKED_OUT`. 404 libro/iscritto assenti, 400 iscritto inattivo, 400 libro già in prestito |
| POST | `/api/loans/{id}/return` | il libro torna `AVAILABLE`, `returnDate` impostato; 400 se già restituito |

### Operativo

| Metodo | Path | Note |
|---|---|---|
| GET | `/actuator/health` | `{"status":"UP","groups":["liveness","readiness"]}`; usato dal healthcheck del container (gli altri endpoint actuator sono nascosti) |

## Errori

Tutti gli errori hanno lo stesso corpo JSON:

```json
{
  "timestamp": "2026-11-14T12:00:00.000+00:00",
  "status": 400,
  "error": "Bad Request",
  "message": "Dati di richiesta non validi: title (titolo obbligatorio)"
}
```

| Status | Causa |
|---|---|
| 400 | Validazione Bean (`Dati di richiesta non validi: campo (motivo)`); query param enum non valido (`Parametro status non valido: FOO`); regole di dominio (libro già in prestito, iscritto inattivo, delete con prestiti in corso, doppio return) |
| 404 | `Libro non trovato`, `Iscritto non trovato`, `Prestito non trovato` |
| 500 | Errore interno imprevisto |

## Esempi curl

```bash
# Crea un libro
curl -X POST localhost:8080/api/books -H 'Content-Type: application/json' \
  -d '{"title":"Dune","author":"Frank Herbert","isbn":"9780441172719","publishedDate":"1965-08-01","genre":"Fantasy"}'

# Crea un iscritto
curl -X POST localhost:8080/api/members -H 'Content-Type: application/json' \
  -d '{"firstName":"Mario","lastName":"Rossi","email":"mario@example.com"}'

# Check-out (libro 1, iscritto 1)
curl -X POST localhost:8080/api/loans -H 'Content-Type: application/json' -d '{"bookId":1,"memberId":1}'

# Elenco prestiti in scadenza
curl 'localhost:8080/api/loans?status=PENDING&overdue=true'

# Restituzione
curl -X POST localhost:8080/api/loans/1/return

# Libri disponibili con filtro per titolo
curl 'localhost:8080/api/books?title=Dune&status=AVAILABLE'

# Health
curl localhost:8080/actuator/health
```

## Test

```bash
mvn test        # 61 test: unit (Mockito), slice (@DataJpaTest), integrazione (@SpringBootTest + MockMvc)
mvn verify      # aggiunge il report JaCoCo e il check ≥ 80% line coverage sui service
```

Report di copertura: `target/site/jacoco/index.html`.

## Deploy Docker

```bash
docker compose up --build -d
```

- **Immagine**: build multi-stage (`Dockerfile`) — stage di build Maven, runtime Alpine con solo il JRE 17 headless, utente non root; dimensione reale ≈ 112 MB.
- **Health check**: `GET /actuator/health` (configurato in `docker-compose.yml`, gruppo `liveness`/`readiness`).
- **Persistenza**: H2 file-based (`jdbc:h2:file:./data/librarydb`) in un volume Docker (`library-data` → `/app/data`): i dati sopravvivono a `docker compose down && docker compose up`. L'URL è overridibile via env `SPRING_DATASOURCE_URL` (PostgreSQL è un'evoluzione futura).
- **Swagger UI** raggiungibile dal container su <http://localhost:8080/swagger-ui.html>.

## Convenzioni di sviluppo (estratto da AGENTS.md)

- Constructor injection (mai `@Autowired` sui campi); stati come enum, mai stringhe magiche.
- Le entità JPA non escono dai controller: solo record DTO, con Bean Validation sui request.
- Un unico `@RestControllerAdvice` per gli errori; `@Transactional` sui writer.
- Ogni cambio di endpoint va riflesso nella spec springdoc nella stessa sessione (Swagger UI è l'unica fonte di verità).
- Flusso git: una milestone = un branch `features/implementazione_mX` da `develop`; merge in `develop` solo a `mvn -DskipTests package` e criteri di accettazione verdi.

## Roadmap / stato

Vedi `MILESTONES.md` (roadmap M0–M5, tutte chiuse) e `PROGRESS.md` (log di sessione, defetti, stato).
