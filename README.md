# Spring Controller - Gestione Biblioteca

Un'applicazione Spring Boot per la gestione di una biblioteca: libri, iscritti e prestiti.

## Struttura del progetto

```
spring-controller/
├── pom.xml                          # Dipendenze Maven
├── src/main/java/com/example/library/
│   ├── LibraryApplication.java      # Entry point
│   ├── model/
│   │   ├── Book.java                # Libro (id, title, author, isbn, publishedDate, genre, status)
│   │   ├── Member.java              # Iscritto (nome, cognome, email, telefono, registrazione)
│   │   └── Loan.java                # Prestito (bookId, bookTitle, memberName, checkoutDate, dueDate, returnDate, status)
│   ├── repository/
│   │   ├── BookRepository.java
│   │   ├── MemberRepository.java
│   │   └── LoanRepository.java
│   ├── dto/
│   │   ├── BookRequest.java, BookResponse.java
│   │   ├── MemberRequest.java, MemberResponse.java
│   │   └── LoanRequest.java, LoanResponse.java
│   ├── exception/
│   │   ├── ResourceNotFoundException.java
│   │   ├── BusinessException.java
│   │   └── GlobalExceptionHandler.java
│   ├── service/
│   │   ├── BookService.java
│   │   ├── MemberService.java
│   │   └── LoanService.java
│   └── controller/
│       ├── BookController.java
│       ├── MemberController.java
│       └── LoanController.java
└── src/main/resources/
    └── application.properties
```

## API Endpoints

> **Formato delle date**: tutti i campi datati (`publishedDate`, `registrationDate`, `checkoutDate`, `dueDate`, `returnDate`)
> viaggiano nel JSON come stringhe ISO-8601 (`yyyy-MM-dd`) e sono mappati end-to-end
> sull'entità `LocalDate`.

### Libri (Books)

| Metodo | Endpoint | Descrizione |
|--------|----------|-------------|
| GET | `/api/books?title=&status=&page=&size=` | Elenco paginato di libri (filtri: titolo contiene, stato) |
| POST | `/api/books` | Aggiungi un nuovo libro |
| GET | `/api/books/{id}` | Ottieni un libro per ID |
| PUT | `/api/books/{id}` | Aggiorna un libro esistente |
| DELETE | `/api/books/{id}` | Elimina un libro (400 se ha prestiti in corso) |

**Esempio POST libro:**
```json
{
  "title": "Il nome della foresta",
  "author": "Mikhail Bulgakov",
  "isbn": "978-0060978198",
  "publishedDate": "1963-06-01",
  "genre": "Fiction",
  "status": "AVAILABLE"
}
```

### Iscritti (Members)

| Metodo | Endpoint | Descrizione |
|--------|----------|-------------|
| GET | `/api/members?firstName=&lastName=&active=&page=&size=` | Elenco paginato di iscritti (filtri: nome, cognome, attivo) |
| GET | `/api/members/{id}` | Ottieni un iscritto per ID |
| GET | `/api/members/{id}/loans` | Prestiti di un iscritto (sostituisce l'alias deprecato) |
| POST | `/api/members` | Aggiungi un nuovo iscritto |
| PUT | `/api/members/{id}` | Aggiorna un iscritto |
| DELETE | `/api/members/{id}` | Elimina un iscritto (400 se ha prestiti in corso) |

**Esempio POST iscritto:**
```json
{
  "firstName": "Mario",
  "lastName": "Rossi",
  "email": "mario.rossi@example.com",
  "phone": "+39 333 1234567"
}
```

### Prestiti (Loans)

| Metodo | Endpoint | Descrizione |
|--------|----------|-------------|
| GET | `/api/loans?status=&overdue=&page=&size=` | Elenco paginato di prestiti (filtri: stato, `overdue=true` per scaduti) |
| GET | `/api/loans/{id}` | Ottieni un prestito per ID |
| POST | `/api/loans` | Crea un nuovo prestito (check-out) |
| POST | `/api/loans/{id}/return` | Restituisci un prestito |
| GET | `/api/loans/member/{name}` | ⚠️ **DEPRECATO** — usare `GET /api/members/{id}/loans`; rimosso nella release v1.0.0 |

Il check-out è **atomico**: verifica che il libro esista e sia `AVAILABLE` e che
l'iscritto esista e sia attivo, poi imposta il libro a `CHECKED_OUT` e crea il
prestito in una sola transazione. Il return riporta il libro ad `AVAILABLE` nella
stessa transazione.

Il prestito riferisce libro e iscritto **per ID**; `bookTitle` e `memberName`
nella risposta sono derivati in lettura dalle entità. Il campo `overdue` è `true`
quando il prestito è `PENDING` e la scadenza è anteriore a oggi.
Date opzionali al check-out: senza `checkoutDate` si usa oggi; senza `dueDate` si usa
checkout + 14 giorni.

**Esempio POST prestito:**
```json
{
  "bookId": 1,
  "memberId": 1
}
```

## Validazione dei dati

I body di richiesta sono validati con Bean Validation (`spring-boot-starter-validation`).
Un body non valido restituisce **400** con il corpo standard di errore (vedi sotto).

| Risorsa | Campi obbligatori | Regole |
|---------|-------------------|--------|
| Libro | `title`, `author` | non vuoti (`@NotBlank`) |
| Iscritto | `firstName`, `lastName`, `email` | non vuoti (`@NotBlank`); `email` valida (`@Email`) |
| Prestito | `bookId`, `memberId` | non nulli (`@NotNull`) |

> **Risposte di elenco**: gli endpoint `GET /api/books`, `GET /api/members` e
> `GET /api/loans` restituiscono una struttura **paginata** Spring Data `Page`
> (`content`, `totalElements`, `totalPages`, `size`, `number`, …) con
> `page` (default 0) e `size` (default 10).

## Risposte di errore

Gli errori sono gestiti centralmente da un `@RestControllerAdvice` (`GlobalExceptionHandler` nel package `exception/`).
Le risposte di errore usano sempre questo formato JSON:

```json
{
  "timestamp": "2026-11-14T12:00:00.000000",
  "status": 404,
  "error": "Not Found",
  "message": "Libro non trovato con ID 999"
}
```

| Stato | Causa |
|-------|-------|
| 400 | Violazione di una regola di business (libro non disponibile, iscritto inattivo, prestito già restituito, delete con prestiti in corso), body non valido (Bean Validation) o parametro di query non convertibile |
| 404 | Risorsa inesistente (libro, iscritto o prestito con ID non presente) |
| 500 | Errore interno imprevisto |

## Documentazione Swagger/OpenAPI

L'applicazione è configurata con **springdoc-openapi** (versione 2.5.0). La documentazione interattiva è disponibile in due modi:

1. **UI web**: `http://localhost:8080/swagger-ui.html`
2. **JSON spec**: `http://localhost:8080/v3/api-docs`

### Esempio di richiesta Swagger UI
- Vai su `http://localhost:8080/swagger-ui.html`
- Clicca su "Try it out" per testare le API
- I parametri vengono automaticamente generati dalle operazioni REST

### Esempio di specifica OpenAPI (swagger.json)
```json
{
  "openapi": "3.0.2",
  "info": {
    "title": "Spring Controller - Biblioteca",
    "version": "1.0.0"
  },
  "paths": {
    "/api/books": {
      "get": { "summary": "Elenco libri" }
    }
  }
}
```

## Avvio

```bash
cd /Users/emanuelepaiano/Documents/deepseek-harness/default-workspace/spring-controller
mvn spring-boot:run
```

L'applicazione sarà disponibile su `http://localhost:8080`.

## Deploy Docker

L'app è containerizzata con un `Dockerfile` multi-stage (build Maven → runtime
alpine con solo il JRE Temurin 17, utente non root) e avviata con
`docker-compose.yml`:

```bash
docker compose up --build -d
```

- **Health check**: `GET /actuator/health` → `{"status":"UP"}` (esposti anche i
  gruppi `/actuator/health/liveness` e `/actuator/health/readiness`; gli altri
  endpoint actuator restano nascosti).
- **Persistenza**: i dati H2 vivono in un file (`jdbc:h2:file:./data/librarydb`)
  mountato nel volume `library-data` (`/app/data`): sopravvivono a
  `docker compose down && up`. L'URL è overridibile via env
  `SPRING_DATASOURCE_URL`.
- **Swagger UI**: raggiungibile dal container su `http://localhost:8080/swagger-ui.html`.

## Dipendenze principali

- **Spring Boot 3.2.5** - Framework web
- **Spring Data JPA** - Accesso al database H2
- **H2 Database** - Database file-based per persistenza (in-memory per i test)
- **springdoc-openapi** - Documentazione Swagger/OpenAPI automatica
- **spring-boot-starter-actuator** - Health check per il deploy container

## Funzionalità principali

- **Gestione libri**: CRUD completo con stato (AVAILABLE, CHECKED_OUT, RETURNED)
- **Iscritti**: CRUD con data di iscrizione
- **Prestiti**: Creazione, restituzione e ricerca
- **Validazione**: Non è possibile creare un prestito per un libro già in prestito
- **Documentazione**: API interattiva Swagger/OpenAPI
