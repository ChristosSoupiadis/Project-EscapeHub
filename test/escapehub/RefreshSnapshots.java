package escapehub;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.time.LocalDate;
/**
 * Εργαλείο για την ομάδα (εβδ. 6, Α2). ΔΕΝ είναι μέρος του παιχνιδιού και ΔΕΝ τρέχει στο CI.
 * Ξαναζητά από τα πραγματικά APIs κάθε αναζήτηση που υπάρχει στον φάκελο snapshots/
 * και γράφει την καινούρια απάντηση στο ίδιο αρχείο (μαζί με την ημερομηνία).
 * Τρέχει με το πράσινο ▶ και χρειάζεται internet. Μετά: Build → AllTests → commit τα αρχεία.
 */
public class RefreshSnapshots {
    public static void main(String[] args) throws IOException {
        HttpHelper http = new HttpHelper(); // κανονικό timeout και 1 αίτημα/δευτ. (σεβόμαστε τα όρια)
        SnapshotStore store = SnapshotStore.loadFolder("snapshots");
        for (SnapshotStore.Snapshot s : store.all()) {
            String url;
            String accept = "application/json";
            switch (s.getType()) {
                case "openlibrary-search" -> url = OpenLibraryClient.searchUrl(s.getQuery());
                case "wikidata-search" -> url = WikidataClient.searchUrl(s.getQuery());
                case "wikidata-facts" -> {
                    url = WikidataClient.factsUrl(s.getQuery());
                    accept = "text/csv";
                }
                default -> {
                    System.out.println("Άγνωστος τύπος, παραλείπεται: " + s.getFile());
                    continue;
                }
            }
            try {
                String body = http.get(url, accept);
                String text = "# Αποθηκευμένη απάντηση API (R7). Ξαναγράφεται με το RefreshSnapshots.\n"
                        + "type=" + s.getType() + "\n"
                        + "query=" + s.getQuery() + "\n"
                        + "puzzles=" + String.join(",", s.getPuzzles()) + "\n"
                        + "saved=" + LocalDate.now() + "\n"
                        + "---\n"
                        + body;
                Files.writeString(s.getFile(), text, StandardCharsets.UTF_8);
                System.out.println("✓ " + s.getFile());
            } catch (ExternalApiException e) {
                System.out.println("✗ " + s.getFile() + ": " + e.getMessage() + " (το αρχείο δεν άλλαξε)");
            }
        }
        System.out.println("Τέλος. Τρέξε το AllTests για να δεις ότι οι απαντήσεις των γρίφων ταιριάζουν ακόμα.");
    }
}
