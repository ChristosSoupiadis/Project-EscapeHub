
# Αρχιτεκτονική του EscapeHub

Ένα πρόγραμμα Java 17+ με **μία `main`** και κλάσεις οργανωμένες σε **στρώματα**.
Κάθε στρώμα χρησιμοποιεί μόνο το από κάτω του, οπότε μια αλλαγή μένει σε ένα σημείο:
π.χ. η MySQL (εβδ. 5) άλλαξε μόνο το στρώμα «Αποθήκευση».

```text
┌──────────────────────────── Παρουσίαση ────────────────────────────┐
│ Main (κονσόλα)       WebServer + HtmlPage + FormData (browser)      │
└───────────────┬────────────────────────────────────┬────────────────┘
                │       καλούν τις ΙΔΙΕΣ μεθόδους    │
┌───────────────▼──────────── Λογική (services) ─────▼────────────────┐
│ UserService · TeamService · GameService · SearchService             │
│ RuleEngine · ProgressReport · Leaderboard · PlayerStats             │
└───────┬─────────────────────┬─────────────────────────┬─────────────┘
        │                     │                         │
┌───────▼───── Μοντέλο ───────▼──┐ ┌── Αποστολές ──────▼─┐ ┌── Εξωτερικά APIs ──┐
│ User · Team · GameSession     │ │ MissionLoader       │ │ WikidataClient     │
│ FoundEvidence · AppData       │ │ MissionValidator    │ │ OpenLibraryClient  │
│ Mission · Puzzle (+4 τύποι)   │ │ MissionCatalog      │ │ HttpHelper·JsonText│
└───────────────┬───────────────┘ │ missions/*.txt      │ └───────────────────┘
                │                └─────────────────────┘
┌───────────────▼────────────────────────────────────────────────────┐
│                         Αποθήκευση                                  │
│ DataStore ──► MySqlStore (MySQL, JDBC) αν υπάρχει db.properties     │
│          └─► αρχείο data/escapehub.dat αλλιώς / αν αποτύχει η MySQL │
└────────────────────────────────────────────────────────────────────┘
```

## Τα στρώματα

| Στρώμα | Κλάσεις | Ευθύνη |
|---|---|---|
| **Παρουσίαση** | `Main`, `WebServer`, `HtmlPage`, `FormData` | Διαβάζει τι θέλει ο παίκτης και δείχνει αποτελέσματα. Δεν έχει κανόνες παιχνιδιού. |
| **Λογική** | `UserService`, `TeamService`, `GameService`, `SearchService`, `RuleEngine`, `ProgressReport`, `Leaderboard`, `PlayerStats` | Οι κανόνες: ποιος μπαίνει σε ομάδα, πότε ξεκλειδώνει γρίφος, ποινές, κατάταξη. |
| **Μοντέλο** | `User`, `Team`, `GameSession`, `FoundEvidence`, `AppData`, `Mission`, `MissionPath`, `Evidence`, `Puzzle` και υποκλάσεις | Τα δεδομένα και απλές πράξεις πάνω τους. |
| **Αποστολές** | `MissionLoader`, `MissionValidator`, `MissionCatalog` | Διαβάζουν και ελέγχουν τα `missions/*.txt` στην εκκίνηση. |
| **Εξωτερικά APIs** | `WikidataClient`, `OpenLibraryClient`, `HttpHelper`, `JsonText` | Αιτήματα HTTP με όριο 1/δευτ. και timeout 5΄΄. |
| **Αποθήκευση** | `DataStore`, `MySqlStore` | Φόρτωση στην εκκίνηση, αποθήκευση μετά από κάθε αλλαγή. |

## Σχεδιαστικές επιλογές

- **Ίδια λογική για κονσόλα και browser:** ο `WebServer` και η `Main` καλούν τα ίδια services. Ό,τι παίζεται στο ένα, παίζεται και στο άλλο, με τα ίδια δεδομένα.

- **Πολυμορφισμός στους γρίφους:** η `Puzzle` είναι abstract με μέθοδο `check(...)`. Κάθε τύπος (`TextPuzzle`, `ExternalDataPuzzle`, `SequencePuzzle`, `CollaborativePuzzle`) ελέγχει μόνος του την απάντηση, και το `GameService` δεν χρειάζεται `if` ανά τύπο.

- **Η κατάσταση ελέγχεται πάντα στον server:** το `GameService.answer` ρωτά τον `RuleEngine` πριν δεχτεί απάντηση, οπότε κλειδωμένος γρίφος δεν λύνεται ούτε με «πειραγμένη» φόρμα (R3).

- **Αποστολές ως δεδομένα:** νέα αποστολή = νέο αρχείο κειμένου, χωρίς Java (R9). Νέος **τύπος** γρίφου θέλει Java.

- **Σταθερές απαντήσεις:** οι απαντήσεις των γρίφων με εξωτερικά δεδομένα είναι γραμμένες στο αρχείο (snapshot, R7), ώστε το παιχνίδι να μη χαλάει αν αλλάξει το Wikidata ή πέσει το internet.

- **Μία πόρτα για την αποθήκευση:** όλοι καλούν `store.save(data)`. Γι' αυτό η MySQL μπήκε χωρίς να αλλάξει κανένα άλλο στρώμα, και αν δεν υπάρχει MySQL το παιχνίδι συνεχίζει με αρχείο.

## Ροή μιας απάντησης (browser)

1. Φόρμα → `POST /answer` → `WebServer.answer` διαβάζει με `FormData` ομάδα, αποστολή, γρίφο, απάντηση.
2. Έλεγχος ότι ο χρήστης είναι μέλος της ομάδας.
3. `GameService.answer` → `RuleEngine.status` (κλειδωμένος;) → `puzzle.check(...)` → ενημέρωση `GameSession`.
4. `DataStore.save(data)` → MySQL ή αρχείο.
5. Redirect στη σελίδα του παιχνιδιού με το μήνυμα (Post/Redirect/Get).
