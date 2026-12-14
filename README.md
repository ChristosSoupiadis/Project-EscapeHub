# EscapeHub
Ομαδικό escape room σε Java (εργασία εξαμήνου). Μόνο Java 17+, χωρίς εξωτερικές βιβλιοθήκες.
## Νέες δυνατότητες (Εβδομάδα 4)

- Υποδείξεις στους γρίφους με ποινή 2 λεπτών.
- Κατάταξη ομάδων με βάση τον χρόνο και τις ποινές.
- Επανεκκίνηση αποστολής από τον δημιουργό της ομάδας.
- Αυτόματα tests μέσω GitHub Actions σε κάθε Pull Request.
## Ομάδα
| Μέλος | Όνομα | GitHub | Κύριος τομέας |
|---|---|---|---|
| Α |Χρήστος Σουπιάδης|ChristosSoupiadis| Γρίφοι, Scrum Master εβδ. 1 |
| Β |Αναστασία Τσιολπίδου|cctsl| Χρήστες και ομάδες |
| Γ |Γεωργία-Κυριακή Δημητριάδου|KYRIAKIDIMITRIADOU| Συνεδρία παιχνιδιού και αποθήκευση |
| Δ |Γιώργος Βιτάσκος|gvitaskos| Αποστολές (αρχεία και φόρτωση) |
| Ε |Γιώργος Μακρής|GiorgosMakris| Εξωτερικά APIs και Main |
## Πώς τρέχει
1. IntelliJ: `File → Open` → ο φάκελος του repo.
2. Δεξί κλικ στο `src` → `Mark Directory as → Sources Root`.
3. Άνοιγμα `src/escapehub/Main.java` → πράσινο ▶.
### Με Docker (εβδ. 6), χωρίς IntelliJ
`cp .env.example .env` (Windows: `copy`) → `docker compose up` → **http://localhost:8080** (μαζί με MySQL).
Αναλυτικά στο [docs/docker.md](docs/docker.md).

## Tests
`test/escapehub/AllTests.java`: δεξί κλικ στον φάκελο `test` → `Mark Directory as Test Sources Root`, μετά πράσινο ▶ στο `AllTests`. Τα ίδια tests τρέχουν αυτόματα στο GitHub (CI) σε κάθε Pull Request, μαζί με στατική ανάλυση (Checkstyle). Ποιο test καλύπτει ποιο σενάριο: [docs/testing.md](docs/testing.md).

## Εκδόσεις
Κάθε sprint τελειώνει με tag και GitHub release (π.χ. `v0.6.0`), που φτιάχνει αυτόματα Docker image στο `ghcr.io`. Οι αλλαγές κάθε έκδοσης: [CHANGELOG.md](CHANGELOG.md). Η έκδοση που τρέχει φαίνεται κάτω σε κάθε σελίδα.
## Κανόνες
- Κανείς δεν κάνει push στο `main`. Κάθε task: δικό του branch → Pull Request → 1 review → merge.
- Όνομα branch: `w1-<μέλος>-<τι-κάνει>`, π.χ. `w1-b-users`.
- Πριν ξεκινήσεις κάτι νέο: `git pull` στο `main`.
## Εβδομαδιαίες αναφορές
- [Εβδομάδα 3](docs/week-03.md)
- [Εβδομάδα 4](docs/weekly/week-04.md)
- [Εβδομάδα 5](docs/weekly/week-05.md)
- [Εβδομάδα 6](docs/weekly/week-06.md)

## Τεκμηρίωση
- [Αρχιτεκτονική](docs/architecture.md)
- [Βάση δεδομένων](docs/database.md)
- [Docker](docs/docker.md)
- [Σελίδες και φόρμες του server](docs/endpoints.md)
- [Tests](docs/testing.md)
- [Τεχνικές αποφάσεις (ADRs)](docs/adr/README.md)
- [Definition of Done](docs/definition-of-done.md)
- [Χρήση AI](docs/ai-usage.md)