# Amelielib — API REST Biblioteca + SPA

API REST Spring Boot per la gestione di una biblioteca: **libri**, **iscritti** e **prestiti**, con SPA web che la consuma.

**Autore del progetto**: **Emanuele Paiano**

- **Backend**: **Java 17** · **Spring Boot 3.2.5** · **Spring Data JPA** · **H2** (file-based per il deploy, in-memory per i test) · **springdoc-openapi 2.5.0** · **Maven**
- **Frontend**: **Vite** · **React 18** · **TypeScript** · **Tailwind CSS** · **TanStack Query** · client tipizzato generato da `/v3/api-docs` (openapi-typescript) · **Vitest** + Testing Library
- **Versione**: **v2.1.0** (API + frontend, fase v2.0 "Amelielib" e fase v2.1 complete: AM1 rename, AM2 ruoli/autorizzazione, AM3 multi-DB, AM4 pannello impostazioni, AM5 backup export/import, AV1 avatar, LE1 estensione prestito, AM6 descrizione + filtro genere, AM7 posizioni, AM8 notifica posizione, AM9 scorciatoie dashboard, AM10 export/import CSV, AM11 reset database, AM12 separatore CSV configurabile; tag `v2.1.0` su `develop`)

## Struttura del progetto

```
src/main/java/com/emanuelepaiano/amelilib/
├── LibraryApplication.java       # entry point
├── model/                        # entità JPA: Book, Member, Loan, User + enum BookStatus, LoanStatus, Role
├── dto/                          # record di richiesta/risposta (le entità non escono dai controller)
├── repository/                   # 4 interfacce JpaRepository (+ JpaSpecificationExecutor)
├── service/                      # logica di dominio, @Transactional sui writer
├── controller/                   # 8 @RestController, constructor injection
└── exception/                    # GlobalExceptionHandler (@RestControllerAdvice)
src/main/resources/application.properties
src/test/java/…                   # unit test (Mockito), slice (@DataJpaTest), integrazione (MockMvc)
frontend/                        # SPA (Vite + React + TS, Tailwind, TanStack Query)
├── public/docs/                # documentazione del progetto (Guida, impacchettata in dist)
├── src/pages/                   # Dashboard, Libri, Iscritti, Prestiti
├── src/hooks/                  # query/mutazioni TanStack Query per entità
├── src/components/ui/          # componenti stile shadcn (Button, Dialog, Table, Badge, …)
├── src/client/types.ts         # tipi generati da /v3/api-docs (npm run gen:types)
└── scripts/generate-types.mjs  # rigenerazione dei tipi dall'API live
Dockerfile · docker-compose.yml · .dockerignore
```

## Setup locale

```bash
# Backend (primo)
mvn spring-boot:run        # app su http://localhost:8080

# Frontend (secondo terminale)
cd frontend
npm install
npm run dev                # SPA su http://localhost:5173 (proxy /api → :8080)
```

- **Swagger UI**: <http://localhost:8080/swagger-ui.html> — è l'unica fonte di verità della spec (JSON su `/v3/api-docs`).
- **H2 console** (solo dev): <http://localhost:8080/h2-console>, JDBC URL `jdbc:h2:file:./data/librarydb`.
- Le date in input/output sono **ISO-8601** (`yyyy-MM-dd`).

## Endpoint

Elenco completo con stati HTTP attesi. Gli elenchi restituiscono un oggetto `Page`
(`content`, `totalElements`, `totalPages`, `number`, `size`, …) con `page` (default 0)
e `size` (default 10). L'ordinamento si controlla con il parametro opzionale
`sort=campo` oppure `sort=campo,asc|desc` (campi ordinabili per entità:
libri `title, author, publishedDate, status` · iscritti `firstName, lastName,
registrationDate, active` · prestiti `id, checkoutDate, dueDate, returnDate, status`);
campo o direzione non valida → 400.

### Libri

| Metodo | Path | Note |
|---|---|---|
| GET | `/api/books` | filtri: `title` (sottoset, case-insensitive — cerca anche nella `description` del libro), `language`, `genre` (sottoset, case-insensitive), `status`, `locationId` (ID esatto della posizione, AM7); ordine: `sort` (campi `title, author, publishedDate, genre, status`); paginato; arricchito: `locationId`, `locationName` (display composto, AM7) |
| GET | `/api/books/{id}` | 404 se assente |
| POST | `/api/books` | 201; `title`/`author` obbligatori; `copies` opzionale (≥ 1, default 1, FE7); `language` opzionale (es. "Italiano", FE8); `description` opzionale (riassunto/recensione, max 4000 caratteri, AM6); `locationId` opzionale (posizione esistente, **400 se assente dal DB**, AM7) |
| PUT | `/api/books/{id}` | 404 se assente |
| DELETE | `/api/books/{id}` | 204; 404 se assente; **400 se ha prestiti associati (anche restituiti, fix S58)** |

### Iscritti

| Metodo | Path | Note |
|---|---|---|
| GET | `/api/members` | filtri: `firstName`, `lastName` (sottoset), `active`; ordine: `sort` (campi `firstName, lastName, registrationDate, active`); paginato |
| GET | `/api/members/{id}` | 404 se assente |
| GET | `/api/members/{id}/loans` | lista (non paginata) dei prestiti dell'iscritto |
| POST | `/api/members` | 201; `firstName`/`lastName`/`email` (valida) obbligatori; `street`/`zipCode`/`city`/`province` opzionali (indirizzo di domicilio); default `active=true`, `registrationDate`=oggi |
| PUT | `/api/members/{id}` | 404 se assente; aggiorna nome/cognome/email/telefono e l'indirizzo di domicilio (opzionale, assente → svuotato); `active` opzionale per attivare/disattivare l'iscritto (assente → invariato) |
| DELETE | `/api/members/{id}` | 204; 404 se assente; **400 se ha prestiti associati (anche restituiti, fix S58)** |

### Prestiti

| Metodo | Path | Note |
|---|---|---|
| GET | `/api/loans` | filtri: `status` (PENDING, RETURNED), `overdue=true`, `q` (cerca per titolo/autore del libro o nome/cognome dell'iscritto, sottoset case-insensitive); ordine: `sort` (campi `id, checkoutDate, dueDate, returnDate, status`); paginato. Ogni prestito è arricchito con `bookTitle`, `memberName` e `locationName` (display della posizione del libro, AM7; `null` se il libro non ne ha) e espone `memberId` per il dettaglio dell'iscritto (UX3) |
| GET | `/api/loans/{id}` | arricchito: `bookTitle`, `memberName`, `memberId` (dettaglio iscritto, UX3), `locationName` (posizione del libro, `null` se assente), `overdue` |
| POST | `/api/loans` | 201; `bookId`/`memberId` obbligatori; default `checkoutDate`=oggi, `dueDate`=oggi + durata predefinita del prestito (configurabile via `PUT /api/admin/advanced`, default 14gg). FE7: prestito consentito finché i prestiti attivi (PENDING) sono < `copies` del libro; il libro è `CHECKED_OUT` solo se nessuna copia è disponibile (altrove resta `AVAILABLE`). 404 libro/iscritto assenti, 400 iscritto inattivo, 400 senza copie disponibili |
| POST | `/api/loans/{id}/return` | il libro torna `AVAILABLE`, `returnDate` impostato; 400 se già restituito |
| POST | `/api/loans/{id}/extend` | LE1: estende un prestito attivo a una nuova scadenza — body `dueDate` (obbligatoria); solo prestiti `PENDING` non scaduti e nuova data successiva all'attuale → **400** altrimenti; 404 se il prestito è assente |

### Posizioni (AM7)

CRUD delle posizioni dei libri (scaffali/corridoi); disponibile a entrambi i ruoli.
`Book.locationId` è nullable — nessun record di default, i libri possono restare senza posizione.

| Metodo | Path | Note |
|---|---|---|
| GET | `/api/locations` | filtri: `q` (sottoset case-insensitive su nome o corridio); paginato; `display` = stringa composta "Corridoio A · Scaffale 3" |
| GET | `/api/locations/{id}` | 404 se assente |
| POST | `/api/locations` | 201; `name` obbligatoria (es. "Scaffale 3"), `corridor` opzionale (es. "Corridoio A") |
| PUT | `/api/locations/{id}` | 404 se assente; `corridor: null` rimuove il corridio |
| DELETE | `/api/locations/{id}` | 204; 404 se assente; **400 se ci sono libri posizionati** |

### Operativo

| Metodo | Path | Note |
|---|---|---|
| GET | `/actuator/health` | `{"status":"UP","groups":["liveness","readiness"]}`; usato dal healthcheck del container (gli altri endpoint actuator sono nascosti) |

### Autenticazione (FE9)

| Metodo | Path | Note |
|---|---|---|
| POST | `/api/auth/login` | 200: `token` (valido 12 ore), `username`, `role`, `expiresAt`; **401** credenziali errate o utente disattivato; 400 body invalido |
| POST | `/api/auth/logout` | 204; invalida il token dell'header `Authorization` (401 se il token non è valido) |
| POST | `/api/auth/password` | AM2: cambia la password **del chiamante** (body `oldPassword`/`newPassword`); 200 al successo, **401** se la vecchia password è errata; invalida gli altri token dell'utente (il corrente resta valido) |
| GET | `/api/auth/me` | AV1: dati dell'utente autenticato: `username`, `role`, `avatar` (data URL o `null` se assente) |
| PUT | `/api/auth/avatar` | AV1: imposta l'avatar del chiamante — body `avatar` (data URL base64 `data:image/png|jpeg|webp|gif;base64,…`, max 256 KB); 204; **400** tipo non supportato, base64 non valido o immagine oltre il limite |
| DELETE | `/api/auth/avatar` | AV1: rimuove l'avatar del chiamante → 204 (anche se già assente) |

### Gestione utenti (AM2, solo Administrator)

| Metodo | Path | Note |
|---|---|---|
| GET | `/api/admin/users` | elenco paginato; filtro `q` (username, sottoset case-insensitive); risposta `id, username, role, active, createdAt` |
| POST | `/api/admin/users` | 201; `username`/`password`/`role` (`ADMIN`/`OPERATOR`) obbligatori; **400** se l'username è già in uso |
| PUT | `/api/admin/users/{id}` | aggiorna uno o più campi: `role`, `password` (reset), `active`; 200; **400** se nessun campo è presente, se c'è un'auto-retrogradazione o la retrogradazione dell'ultimo Administrator, 404 se l'utente è assente |
| DELETE | `/api/admin/users/{id}` | 204; **400** se è l'ultimo Administrator, 404 se l'utente è assente |

### Impostazioni database (AM3, solo Administrator)

| Metodo | Path | Note |
|---|---|---|
| GET | `/api/admin/settings` | configurazione database corrente: dal file `data/amelilib-settings.json` se presente, altrimenti dal profilo/env attivo; la password è mascherata (`••••••`) |
| PUT | `/api/admin/settings` | salva la configurazione: `dbType` (`h2`, `sqlite`, `postgres`, `mysql`) + `host`/`port`/`name`/`username`/`password` oppure `jdbcUrl` esplicito; **400** se `dbType` non valido o campi obbligatori mancanti per postgres/mysql. Per postgres/mysql, se la password non è fornita si mantiene quella già salvata (utile perché la GET la restituisce solo mascherata). Il nuovo engine è attivo **dopo il restart** dell'app |

### Impostazioni avanzate (AM4, solo Administrator)

| Metodo | Path | Note |
|---|---|---|
| GET | `/api/admin/advanced` | impostazioni avanzate correnti: `loanDays` (durata predefinita del prestito in giorni, default 14), `csvDelimiter` (separatore di colonne dei CSV, default `,`), `appName` (default `Amelielib`), `appTagline` (default `la libreria di amelie`), `logo` (data URL PNG o `null`) (AM13) |
| PUT | `/api/admin/advanced` | body `loanDays` (≥ 1) + `csvDelimiter` opzionale (carattere singolo, diverso da `"` e da spazi/a capo; assente → invariato) + `appName`/`appTagline` opzionali (AM13: non vuoti, max 100/200 caratteri, assenti → invariati) + `logo` opzionale (AM13: data URL PNG, max 256 KB, assente → invariato, **400** se non valida); i nuovi valori sono attivi per i check-out **senza `dueDate` esplicita**, per l'export/import CSV e per la sidebar (AM13); salvato in `data/amelilib-advanced.json` (fuori dal DB di business) |
| DELETE | `/api/admin/advanced/logo` | AM13: rimuove il logo personalizzato (torna al logo predefinito); 204 anche se già assente; gli altri campi restano invariati |

### Identità dell'app (AM13/AM14, pubblico)

| Metodo | Path | Note |
|---|---|---|
| GET | `/api/brand` | **pubblico (nessun token, AM14)**: nome e slogan dell'app mostrati sotto il logo nella sidebar dopo il login e nella schermata di login prima dell'autenticazione — `name` (default `Amelielib`) e `tagline` (default `la libreria di amelie`), sempre valorizzati, + `logo` (data URL PNG personalizzata o `null` = logo predefinito). Configurabile in Impostazioni → Avanzate (solo Administrator) |

### Backup (AM5, solo Administrator)

| Metodo | Path | Note |
|---|---|---|
| GET | `/api/admin/backup/export` | backup completo in JSON: `books`, `members`, `loans`, `users` con gli ID correnti (stabili). I prestiti riferiscono gli ID del backup; gli utenti includono salt e hash SHA-256 della password (mai in chiaro) e l'eventuale avatar |
| POST | `/api/admin/backup/import` | importa un backup JSON — **atomico**: se anche una sola riga è invalida → **400** con il dettaglio per riga e nessun dato viene importato. Le entità vengono create con gli ID riassegnati dal database; i riferimenti dei prestiti (bookId/memberId) sono rimappati sugli ID importati (l'import funziona anche su un DB non vuoto: libri/iscritti/prestiti vengono aggiunti, mai sovrascritti). Gli utenti sono identificati dall'username: se esiste già nel database viene **aggiornato** (salt/hash/ruolo/attivo/avatar/createdAt) — necessario per la migrazione tra engine (il DB di destinazione ha già l'`admin` di seed) |

Flusso di migrazione tra database (con AM3): esporta il backup → cambia l'engine
(`PUT /api/admin/settings` + restart) → importa il backup.

### Reset del database (AM11, solo Administrator)

| Metodo | Path | Note |
|---|---|---|
| POST | `/api/admin/reset` | azzera tutti i dati di business — elimina in ordine prestiti → libri → iscritti → utenti — e ricrea l'utente di default `admin`/`admin` (subito loggabile). La configurazione in file (`data/amelilib-settings.json`, `data/amelilib-advanced.json`) resta invariata. Tutti i token di sessione vengono invalidati. 200 con i conteggi dei record eliminati `{loans, books, members, users}`; solo ADMIN (403 per gli altri ruoli, 401 senza token) |

### CSV (AM10, tutti i ruoli autenticati)

| Metodo | Path | Note |
|---|---|---|
| GET | `/api/export/books` | export CSV di **tutti i libri** (no paginazione, ordinate per ID) — `Content-Type: text/csv`, **UTF-8 con BOM** (compatibilità Excel con gli accenti), allegato `books-<data>.csv`. Colonne: `title, author, isbn, publishedDate, genre, language, copies, status, description, location` (`location` = display composto della posizione, vuoto se assente) |
| GET | `/api/export/members` | export CSV di **tutti gli iscritti** — colonne: `firstName, lastName, email, active, registrationDate` |
| GET | `/api/export/loans` | export CSV di **tutti i prestiti** (solo export) — colonne: `bookId, memberId, checkoutDate, dueDate, returnDate, status` |
| POST | `/api/import/books` | import CSV dei libri (multipart, parte `file`) — **atomico**: se anche una riga è invalida → **400** con il dettaglio per riga ("Riga N: motivo", la riga 1 è l'intestazione) e nessun dato viene importato. `title` e `author` obbligatorie; `publishedDate`/date ISO-8601; `copies` intero ≥ 1 (vuoto → 1); `status` AVAILABLE/CHECKED_OUT/RETURNED case-insensitive (vuoto → AVAILABLE); `description` max 4000 caratteri; `location` = display esatto di una posizione esistente (vuoto → nessuna); le colonne extra (es. `id`) sono ignorate |
| POST | `/api/import/members` | import CSV degli iscritti — stesse regole atomiche. `firstName`, `lastName` e `email` obbligatorie (email validata); `active` true/false case-insensitive (vuoto → true); `registrationDate` ISO-8601 (vuoto → oggi); le colonne extra sono ignorate |

I nomi delle colonne sono **canonici in inglese, stabili e non tradotti** (il round-trip
export → import è identico indipendentemente dalla lingua dell'interfaccia). Il
**separatore di colonne** è configurabile nelle impostazioni avanzate
(`csvDelimiter` via `/api/admin/advanced`, default virgola): export e import lo
usano entrambi, così il round-trip resta coerente (utili per file Excel con
separatore `;`). La SPA mostra i pulsanti **Esporta CSV** (tutte e 3 le pagine
Libri/Iscritti/Prestiti) e **Importa CSV** (solo Libri e Iscritti) con download
client-side e dialog di conferma con il conteggio delle righe.

**Tutti i `/api/**` tranne `POST /api/auth/login` e `GET /api/brand` (AM14:
identità dell'app mostrata anche nella schermata di login) richiedono l'header**
`Authorization: Bearer <token>` — token assente o non valido → 401 JSON standard.
Gli endpoint `/api/admin/**` richiedono il ruolo **`ADMIN`** — gli altri ruoli
ricevono 403 JSON standard. Cambi di ruolo, reset password, disattivazione o
delezione di un utente invalidano i suoi token in memoria. **Guard ultimo
Administrator** (AM2): la retrogradazione o la delezione dell'unico ADMIN
restante è rifiutata con 400, così come l'auto-retrogradazione di un
amministratore — l'app deve avere sempre almeno un Administrator.
Utente di default: **`admin`/`admin`** (creato automaticamente al primo avvio; la
password è conservata come hash SHA-256 con salt, tabella `app_user`). I token vivono
in memoria sul server: a ogni restart dell'app la sessione va rifatta.

## Database e profili (AM3)

L'app gira su **H2 (default)**, **SQLite**, **PostgreSQL** o **MySQL**.
La scelta avviene a startup, in questo ordine di priorità:

1. **Variabili d'ambiente** — `SPRING_DATASOURCE_URL`, `SPRING_DATASOURCE_DRIVER_CLASS_NAME`,
   `SPRING_DATASOURCE_USERNAME`/`PASSWORD` (e, per i profili, `SPRING_PROFILES_ACTIVE`).
   Per un override completo servono tutti i campi della connessione: un override
   parziale (es. solo l'URL) combina valori di fonti diverse e può rompere il boot.
2. **File `data/amelilib-settings.json`** — scritto da `PUT /api/admin/settings`,
   letto all'avvio (fuori dal database di business; nel container vive nel volume
   `library-data`): `{"dbType": "postgres", "host": "db", "port": 5432, "name": "amelilib",
   "username": "amelilib", "password": "…", "jdbcUrl": "jdbc:postgresql://db:5432/amelilib"}`
   (l'`jdbcUrl` è sempre derivato e salvato da `PUT /api/admin/settings`).
3. **Profilo Spring attivo** — `application-h2.properties` (default),
   `application-sqlite.properties`, `application-postgres.properties`,
   `application-mysql.properties`.

**Cambiare engine = nuova configurazione + restart** (l'`EntityManagerFactory` si
costruisce all'avvio; nessun live switch). Per migrare i dati tra engine: export
JSON (AM5) → cambio engine → import. I dati restano nel volume Docker
`library-data` (`./data/`) anche tra i restart. Il dialetto Hibernate è
auto-rilevato dall'URL JDBC, tranne SQLite che usa il dialetto della
`hibernate-community-dialects` (non presente nel core di Hibernate 6.4).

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
| 400 | Validazione Bean (`Dati di richiesta non validi: campo (motivo)`); query param enum non valido (`Parametro status non valido: FOO`); regole di dominio (senza copie disponibili, iscritto inattivo, delete con prestiti in corso, doppio return); `sort` non valido (campo/direzione); guard ultimo Administrator: auto-retrogradazione o retrogradazione/delezione dell'unico ADMIN (AM2); impostazioni database invalide: `dbType` non valido o campi obbligatori mancanti per postgres/mysql (AM3); impostazioni avanzate: separatore CSV non valido, nome/slogan vuoti o oltre il limite, logo non PNG o oltre 256 KB (AM4/AM12/AM13) |
| 401 | Non autenticato: token assente/invalido su un endpoint protetto, oppure credenziali errate al login (FE9), vecchia password errata nel cambio password (AM2) |
| 403 | Ruolo insufficiente: endpoint `/api/admin/**` con un ruolo diverso da `ADMIN` (AM2) |
| 404 | `Libro non trovato`, `Iscritto non trovato`, `Prestito non trovato`, `Utente non trovato` |
| 500 | Errore interno imprevisto |

## Esempi curl

> **FE9**: gli esempi sotto richiedono l'header `Authorization: Bearer <token>`
> (ottenuto dal login). Il login è l'unico endpoint pubblico.

```bash
# Login (FE9): ottieni il token
curl -X POST localhost:8080/api/auth/login -H 'Content-Type: application/json' \
  -d '{"username":"admin","password":"admin"}'

# Crea un libro
curl -X POST localhost:8080/api/books -H 'Content-Type: application/json' \
  -d '{"title":"Dune","author":"Frank Herbert","isbn":"9780441172719","publishedDate":"1965-08-01","genre":"Fantasy"}'

# Crea un iscritto
curl -X POST localhost:8080/api/members -H 'Content-Type: application/json' \
  -d '{"firstName":"Mario","lastName":"Rossi","email":"mario@example.com"}'

# Crea un iscritto con indirizzo di domicilio (opzionale) e stato inattivo
curl -X POST localhost:8080/api/members -H 'Content-Type: application/json' \
  -d '{"firstName":"Anna","lastName":"Neri","email":"anna@example.com","street":"Via Torino 5","zipCode":"10100","city":"Torino","province":"TO","active":false}'

# Check-out (libro 1, iscritto 1)
curl -X POST localhost:8080/api/loans -H 'Content-Type: application/json' -d '{"bookId":1,"memberId":1}'

# Elenco prestiti in scadenza
curl 'localhost:8080/api/loans?status=PENDING&overdue=true'

# Cerca i prestiti per libro o iscritto (sottoset, case-insensitive)
curl 'localhost:8080/api/loans?q=Dune'

# Restituzione
curl -X POST localhost:8080/api/loans/1/return

# Libri disponibili con filtro per titolo
curl 'localhost:8080/api/books?title=Dune&status=AVAILABLE'

# Libri ordinati per titolo in ordine decrescente
curl 'localhost:8080/api/books?sort=title,desc'

# Libri in una determinata lingua (sottoset, case-insensitive) — FE8
curl 'localhost:8080/api/books?language=ita'

# Libri di un genere (sottoset, case-insensitive) — AM6
curl 'localhost:8080/api/books?genre=fant'

# Cerca i libri per titolo o descrizione (sottoset, case-insensitive)
curl 'localhost:8080/api/books?title=zanzibar'

# Crea una posizione e assegna un libro (AM7)
curl -X POST localhost:8080/api/locations -H 'Content-Type: application/json' \
  -d '{"name":"Scaffale 3","corridor":"Corridoio A"}'
curl 'localhost:8080/api/books?locationId=1'
curl -X POST localhost:8080/api/books -H 'Content-Type: application/json' \
  -d '{"title":"Dune","author":"Frank Herbert","locationId":1}'

# Crea un libro con 3 copie (FE7)
curl -X POST localhost:8080/api/books -H 'Content-Type: application/json' \
  -d '{"title":"Dune","author":"Frank Herbert","copies":3}'

# Health
curl localhost:8080/actuator/health

# Logout (FE9): invalida il token
curl -X POST localhost:8080/api/auth/logout -H "Authorization: Bearer <token>"

# Cambia la password del chiamante (AM2)
curl -X POST localhost:8080/api/auth/password -H "Authorization: Bearer <token>" \
  -H 'Content-Type: application/json' -d '{"oldPassword":"admin","newPassword":"nuova"}'

# Dati dell'utente autenticato (AV1): username, ruolo, avatar
curl localhost:8080/api/auth/me -H "Authorization: Bearer <token>"

# Imposta l'avatar del chiamante (AV1): data URL base64, PNG/JPEG/WebP/GIF, max 256 KB
curl -X PUT localhost:8080/api/auth/avatar -H "Authorization: Bearer <token>" \
  -H 'Content-Type: application/json' \
  -d '{"avatar":"data:image/png;base64,iVBORw0KGgo…"}'

# Rimuove l'avatar (AV1)
curl -X DELETE localhost:8080/api/auth/avatar -H "Authorization: Bearer <token>"

# Crea un utente (AM2, solo ADMIN)
curl -X POST localhost:8080/api/admin/users -H "Authorization: Bearer <token>" \
  -H 'Content-Type: application/json' -d '{"username":"mario","password":"pw123","role":"OPERATOR"}'

# Elenco utenti (AM2, solo ADMIN)
curl 'localhost:8080/api/admin/users?q=mar' -H "Authorization: Bearer <token>"

# Impostazioni database correnti (AM3, solo ADMIN)
curl 'localhost:8080/api/admin/settings' -H "Authorization: Bearer <token>"

# Cambia il database: PostgreSQL (AM3) — attivo dopo il restart
curl -X PUT localhost:8080/api/admin/settings -H "Authorization: Bearer <token>" \
  -H 'Content-Type: application/json' \
  -d '{"dbType":"postgres","host":"db.lab","port":5433,"name":"lib","username":"u1","password":"pw1"}'

# Impostazioni avanzate (AM4, solo ADMIN): durata predefinita del prestito
# + separatore CSV (AM12) + nome/slogan/logo dell'app (AM13, opzionali)
curl 'localhost:8080/api/admin/advanced' -H "Authorization: Bearer <token>"
curl -X PUT localhost:8080/api/admin/advanced -H "Authorization: Bearer <token>" \
  -H 'Content-Type: application/json' \
  -d '{"loanDays":21,"csvDelimiter":";","appName":"Amelielib","appTagline":"la libreria di amelie"}'

# Identità dell'app (AM13/AM14): endpoint pubblico (nessun token) — sidebar dopo il login + schermata di login
curl 'localhost:8080/api/brand'
# Rimuove il logo personalizzato (AM13, solo ADMIN)
curl -X DELETE localhost:8080/api/admin/advanced/logo -H "Authorization: Bearer <token>"

# Backup (AM5, solo ADMIN): esporta tutti i dati in un file JSON
curl 'localhost:8080/api/admin/backup/export' -H "Authorization: Bearer <token>" -o backup.json
# …dopo il cambio engine (PUT /api/admin/settings + restart), importa il backup
curl -X POST localhost:8080/api/admin/backup/import -H "Authorization: Bearer <token>" \
  -H 'Content-Type: application/json' \
  --data-binary @backup.json

# Reset del database (AM11, solo ADMIN): azzera prestiti/libri/iscritti/utenti, ricrea admin/admin
curl -X POST localhost:8080/api/admin/reset -H "Authorization: Bearer <token>"

# Export CSV (AM10): tutte le righe, UTF-8 con BOM
curl 'localhost:8080/api/export/books' -H "Authorization: Bearer <token>" -o books.csv
# Import CSV (AM10): atomico, una riga invalida → 400 senza dati importati
curl -X POST localhost:8080/api/import/books -H "Authorization: Bearer <token>" \
  -F 'file=@books.csv'
```

## Test

```bash
mvn test        # 315 test: unit (Mockito), slice (@DataJpaTest), integrazione (@SpringBootTest + MockMvc)
mvn verify      # aggiunge il report JaCoCo e il check ≥ 80% line coverage sui service
```

Report di copertura: `target/site/jacoco/index.html`.

## Frontend (SPA)

SPA in `frontend/` che consuma l'API: Dashboard, Libri, Iscritti, Prestiti, Posizioni (AM7) — CRUD con filtri e paginazione, ricerca in tutte le tabelle (per i prestiti via `GET /api/loans?q=`), **ordinamento per colonna** (click sull'intestazione: ciclo asc → desc → nessuno, eseguito lato API via `sort`), colonna **Copie** (`disponibili/totale`) con campo `copies` nel form libro (FE7), colonna/filtro **Lingua** (FE8), colonna **Posizione** e combobox posizione nel form libro (AM7), pagina **Posizioni** (CRUD scaffoldali/corridoi, AM7), pulsante **Localizza** sulla riga del prestito con popover della posizione del libro (AM8), **scorciatoie dashboard** — le card e i pannelli della Dashboard navigano alla tabella corrispondente con il filtro già impostato (es. "Disponibili" → `/libri?status=AVAILABLE`; i filtri `status`/`overdue` di Libri/Prestiti sono letti e aggiornati nell'URL, condivisibili) (AM9), **righe per pagina configurabili** — selettore (5/10/25/50) nella barra di paginazione di ogni tabella, scelta condivisa e ricordata tra le sessioni, flussi check-out/return, selettori con ricerca (combobox) nella modale "Nuovo prestito" (solo libri con copie disponibili), evidenziazione overdue, tema chiaro/scuro. **FE9**: schermata di **login** (l'utente di default `admin`/`admin` viene creato al primo avvio, ma la schermata non ne fa più riferimento — UX2) con token persistito in `localStorage`; senza sessione attiva l'app riporta a `#/login`, un 401 dalla API fa lo stesso; voce di menù **Esci** con icona log-out nella zona utente della sidebar, sotto Impostazioni (UX1, S63 — prima pulsante nel footer, dove resta solo avatar/username/ruolo); nella versione mobile/compatta (sotto gli 861px) l'avatar nella topbar apre un **menu utente** con Profilo, Impostazioni (solo Administrator) ed Esci (UX1b, S64). **FE10**: UI **multilingua** con selettore nella topbar (vedi sotto). **FE11**: estesa a **8 lingue** — IT/EN/FR/ES/DE/中文/日本語/العربية — con date formattate per locale. **FE12**: estesa a **10 lingue** — aggiunte Русский e فارسی (persiano) — con date formattate per locale (il persiano usa il calendario gregoriano e la numerazione latina). **AM13**: **identità dell'app** — la sidebar mostra sotto il logo il nome e lo slogan dell'app (`GET /api/brand`, default `Amelielib` / `la libreria di amelie`) e il logo personalizzato se configurato (PNG); in **Impostazioni → Avanzate** l'Administrator può cambiare nome, slogan e logo (upload PNG max 256 KB, rimozione con tasto dedicato). **AM14**: **identità dell'app in login** — `GET /api/brand` è **pubblico** (nessun token) e la schermata di login mostra, prima dell'ingresso, il logo personalizzato (o l'icona di default) e il nome dell'app configurato. **UX2**: la schermata di login ha anche il **selettore di lingua** (FE10); la **firma dell'autore** (il nome **Emanuele Paiano** come link al sito <https://emanuelepaiano.com>) è stata **rimossa dalla schermata di login** in **UX2c** (S68); la voce **Guida** (icona domanda) è nel menu utente della topbar e nella zona utente della sidebar, vicino a Profilo e Impostazioni: apre la pagina `#/guida` che mostra la documentazione del progetto in un browser interno (iframe su `/docs/index.html`); la tab **Impostazioni → Avanzate** ha una sezione **Documentazione API** il cui pulsante **Apri Swagger** apre la Swagger UI (`/swagger-ui.html`) in una **nuova scheda del browser** (dal S69/UX2d: prima era un browser integrato in iframe).

### Sviluppo locale

```bash
# terminale 1 — backend su :8080
mvn spring-boot:run

# terminale 2 — SPA su :5173 (Vite proxya /api → :8080)
cd frontend
npm install
npm run dev
```

Apri <http://localhost:5173>.

### Lingua dell'interfaccia (FE10/FE11/FE12, i18n)

Tutte le stringhe per l'utente (sidebar, topbar, pagine, form, toast, stati vuoti, paginazione, schermata di login) sono esternalizzate in **10 dizionari JSON**: `frontend/src/i18n/it.json` (di riferimento), `en.json`, `fr.json`, `es.json`, `de.json`, `zh.json`, `ja.json`, `ar.json`, `ru.json`, `fa.json` — 398 chiavi ciascuno (la completezza degli altri dizionari è verificata dalla build, che li tipa sulle chiavi di `it.json`). Il modulo `frontend/src/i18n/index.tsx` espone il provider (`I18nProvider`) e l'hook `useI18n()` → `{ lang, setLang, t }`, dove `t(key, params?)` traduce la chiave (es. `t('loans.createdMsg', { title, name, date })`, interpolazione `{{…}}`).

- **Selettore**: nella topbar, accanto al toggle del tema; le opzioni mostrano l'esonimo (Italiano / English / Français / Español / Deutsch / 中文 / 日本語 / العربية / Русский / فارسی).
- **Default**: italiano; la scelta è persistita in `localStorage` (chiave `lib-lang`, validata sul set delle 10 lingue) e sopravvive al refresh.
- **Date**: `fmtDate(iso, lang)` in `frontend/src/lib/format.ts` formatta secondo la locale UI (`it-IT`, `en-GB`, `fr-FR`, `es-ES` → `gg/mm/aaaa`, `de-DE`/`ru-RU` → `gg.mm.aaaa`, `zh-CN`/`ja-JP` → `aaaa/mm/gg`, `ar-u-nu-latn` con numerazione latina, `fa-IR` con calendario gregoriano — il default è il calendario jalali persiano — e numerazione latina → `aaaa/mm/gg`); day-first per it/en/fr/es/ar.
- **Messaggi di errore del wrapper fetch** (`frontend/src/lib/api.ts`) usano la lingua persistita (niente contesto React necessario).
- **Nota RTL**: l'interfaccia resta `dir="ltr"` anche in arabo e persiano (layout non specchiato) — follow-up opzionale.

**Aggiungere una lingua**: (1) copiare `it.json` in `xx.json` e tradurre tutti i valori (le chiavi restano identiche — gli altri dizionari sono tipati sulle chiavi di `it.json`, la build verifica la completezza); (2) aggiungere la lingua al tipo `Lang`, alla costante `LANGS` (la label dell'esonimo compare nel selettore) e a `DICTS` in `frontend/src/i18n/index.tsx`; (3) aggiungere la locale alla map `LOCALES` in `frontend/src/lib/format.ts` se il formato date cambia.

### Tipi generati dalla spec

`frontend/src/client/types.ts` è generato da `/v3/api-docs` (openapi-typescript, nessun tipo mantenuto a mano). Con il backend in esecuzione:

```bash
cd frontend
npm run gen:types
```

### Test e build del frontend

```bash
cd frontend
npm test        # Vitest + Testing Library: percorsi happy/error delle pagine + wrapper fetch
npm run build   # tsc (tipi) + vite build → dist/
```

### Produzione locale (senza Docker)

```bash
cd frontend && npm run build
cd ..
cp -r frontend/dist static
SPRING_WEB_RESOURCES_STATIC_LOCATIONS=file:./static mvn spring-boot:run
# SPA su http://localhost:8080
```

## Deploy Docker

```bash
docker compose up --build -d
```

- **Immagine**: build multi-stage (`Dockerfile`) — stage frontend (Node → `dist/`), stage Maven, runtime Alpine con solo il JRE 17 headless, utente non root.
- **SPA**: in produzione è servita dallo stesso container su <http://localhost:8080> (resorse statiche in `/app/static`, same origin, zero CORS); il `docker-compose.yml` resta invariato (un solo servizio).
- **Health check**: `GET /actuator/health` (configurato in `docker-compose.yml`, gruppo `liveness`/`readiness`).
- **Persistenza**: H2 file-based (`jdbc:h2:file:./data/librarydb`) in un volume Docker (`library-data` → `/app/data`): i dati sopravvivono a `docker compose down && docker compose up`. **AM3**: engine selezionabile tra H2/SQLite/PostgreSQL/MySQL — via `PUT /api/admin/settings` (file `data/amelilib-settings.json` nel volume), profili Spring o variabili d'ambiente (vedi sezione "Database e profili").
- **Swagger UI** raggiungibile dal container su <http://localhost:8080/swagger-ui.html> (e, dall'UX2, anche da Impostazioni → Avanzate, che la apre in una nuova scheda — S69).
- **Documentazione**: la documentazione del progetto è impacchettata nell'immagine (`frontend/public/docs` → `dist/docs` → jar) e servita dal container su <http://localhost:8080/docs/index.html>; è il contenuto della voce **Guida** nell'app.

## Convenzioni di sviluppo (estratto da AGENTS.md)

- Constructor injection (mai `@Autowired` sui campi); stati come enum, mai stringhe magiche.
- Le entità JPA non escono dai controller: solo record DTO, con Bean Validation sui request.
- Un unico `@RestControllerAdvice` per gli errori; `@Transactional` sui writer.
- Ogni cambio di endpoint va riflesso nella spec springdoc nella stessa sessione (Swagger UI è l'unica fonte di verità).
- Flusso git: una milestone = un branch `features/implementazione_mX` da `develop`; merge in `develop` solo a `mvn -DskipTests package` e criteri di accettazione verdi.

## Roadmap / stato

Vedi `MILESTONES.md` (roadmap M0–M5 chiuse, fase Frontend FE1–FE5 + fase v1.1 FE6–FE10) e `PROGRESS.md` (log di sessione, defetti, stato).
