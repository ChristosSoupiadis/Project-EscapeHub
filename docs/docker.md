# Docker

Με το Docker το EscapeHub τρέχει **μαζί με MySQL** σε οποιονδήποτε υπολογιστή, με μία εντολή,
χωρίς IntelliJ, χωρίς εγκατάσταση Java ή MySQL.

## Τι χρειάζεται
[Docker Desktop](https://www.docker.com/products/docker-desktop/) (Windows/Mac) ή Docker Engine (Linux).
Στα Windows: μετά την εγκατάσταση ανοίγεις το Docker Desktop και περιμένεις να γράψει «Engine running».

## Εκτέλεση (από τον φάκελο του repo)
```
copy .env.example .env        (Windows)     ή     cp .env.example .env     (Mac/Linux)
docker compose up --build
```
Άνοιξε **http://localhost:8080**. Σταματά με `Ctrl+C`. Τα δεδομένα μένουν (volume `db-data`).
Για να σβηστούν όλα: `docker compose down -v`.

## Τι υπάρχει πού
| Αρχείο | Τι κάνει |
|---|---|
| `Dockerfile` | Δύο στάδια: μεταγλώττιση με JDK 17, εκτέλεση με JRE 17 + driver MySQL |
| `.dockerignore` | Ό,τι δεν μπαίνει στο image (tests, docs, `.env`, `db.properties`) |
| `docker-compose.yml` | Δύο υπηρεσίες: `db` (MySQL 8.4) και `app` (το παιχνίδι), που ξεκινά όταν η βάση είναι έτοιμη |
| `.env.example` | Πρότυπο για τους κωδικούς. Το `.env` δεν ανεβαίνει στο GitHub. |
| `src/escapehub/ServerConfig.java` | Διαβάζει και ελέγχει τις μεταβλητές `ESCAPEHUB_*` |
| `src/escapehub/HealthCheck.java` | Ο έλεγχος υγείας που καλεί το Docker (`Main --health`) |
| `test/escapehub/DockerConfigTests.java` | Tests για ρυθμίσεις, `/health` και τα αρχεία Docker (χωρίς Docker) |

## Μεταβλητές περιβάλλοντος της εφαρμογής
| Μεταβλητή | Τιμή στο Docker | Χωρίς Docker (IntelliJ) |
|---|---|---|
| `ESCAPEHUB_MODE` | `web`: ξεκινά κατευθείαν ο server, χωρίς μενού | δεν ορίζεται: μενού 1/2 |
| `ESCAPEHUB_HOST` | `0.0.0.0`: δέχεται συνδέσεις από έξω από το container | `localhost` |
| `ESCAPEHUB_PORT` | `8080` | `8080` |
| `DB_URL`, `DB_USER`, `DB_PASSWORD` | σύνδεση στην υπηρεσία `db` | δεν ορίζονται: `db.properties` ή αρχείο |

Λάθος τιμή (π.χ. `ESCAPEHUB_PORT=οκτώ`) δεν ρίχνει την εφαρμογή: χρησιμοποιείται η προεπιλογή
και στα logs γράφεται `Προσοχή: ESCAPEHUB_PORT=οκτώ: δεν είναι αριθμός, χρησιμοποιείται 8080`.

## Έλεγχος υγείας
| Διεύθυνση / εντολή | Τι δείχνει |
|---|---|
| http://localhost:8080/health | `OK` και πόσες αποστολές φορτώθηκαν. Δεν χρειάζεται σύνδεση. |
| `docker compose ps` | στη στήλη STATUS: `healthy` ή `unhealthy` |
| `docker compose logs app` | ό,τι τυπώνει η εφαρμογή (αποθήκευση, ρυθμίσεις, προειδοποιήσεις) |

Το Docker καλεί κάθε 30 δευτερόλεπτα `java -cp out escapehub.Main --health`. Αν 3 φορές στη σειρά
δεν πάρει `OK`, το container γίνεται `unhealthy`.

## Ασφάλεια
- Η εφαρμογή τρέχει μέσα στο container ως χρήστης `escapehub`, **όχι ως root**.
- Κωδικοί μόνο στο `.env` (τοπικά). Το `.env` και το `db.properties` δεν μπαίνουν ούτε στο GitHub (`.gitignore`)
  ούτε στο image (`.dockerignore`). Το ελέγχει και το test `DockerConfigTests`.

## Συχνά προβλήματα
- **«port is already allocated»**: τρέχει ήδη το παιχνίδι από το IntelliJ. Σταμάτησέ το (κόκκινο τετράγωνο).
- **«Αντέγραψε το .env.example σε .env»**: λείπει το αρχείο `.env`.
- **`unhealthy` στο `docker compose ps`**: `docker compose logs app`. Συνήθως η εφαρμογή δεν βρίσκει τη βάση
  (λάθος `DB_PASSWORD` στο `.env` μετά την πρώτη εκκίνηση: `docker compose down -v` και ξανά `up`).