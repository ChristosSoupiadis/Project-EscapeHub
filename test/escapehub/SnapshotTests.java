package escapehub;

import java.util.ArrayList;
import java.util.List;
/**
 * Έλεγχοι για τα snapshots (εβδ. 6, Α2 – R7). Δεν καλούν κανένα ζωντανό API.
 * 1. Κάθε γρίφος με εξωτερικά δεδομένα έχει snapshot, και η σωστή απάντησή του υπάρχει μέσα σε αυτό.
 * Έτσι αποδεικνύουμε ότι οι απαντήσεις στα αρχεία αποστολών ταιριάζουν με τα δεδομένα των πηγών.
 * 2. Όταν το API είναι πεσμένο, οι clients δίνουν την αποθηκευμένη απάντηση.
 */
public class SnapshotTests {
    private SnapshotTests() {
    }
    public static void run() {
        System.out.println();
        System.out.println("Snapshots (SnapshotStore, R7)");
        SnapshotStore store = SnapshotStore.loadFolder("snapshots");
        Check.isTrue("ο φάκελος snapshots έχει αρχεία", store.size() > 0);
        everyExternalPuzzleIsCovered(store);
        offlineFallback(store);
    }
    private static void everyExternalPuzzleIsCovered(SnapshotStore store) {
        for (Mission mission : MissionLoader.loadFolder("missions")) {
            for (Puzzle p : mission.getPuzzles()) {
                if (!(p instanceof ExternalDataPuzzle puzzle)) {
                    continue;
                }
                String text = readable(store, puzzle.getId());
                if (text.isEmpty()) {
                    Check.isTrue(puzzle.getId() + ": υπάρχει snapshot (puzzles=" + puzzle.getId() + ")", false);
                    continue;
                }
                boolean found = false;
                for (String answer : puzzle.getAcceptedAnswers()) {
                    if (AnswerNormalizer.normalize(text).contains(AnswerNormalizer.normalize(answer))) {
                        found = true;
                        break;
                    }
                }
                Check.isTrue(puzzle.getId() + ": η σωστή απάντηση υπάρχει στα δεδομένα της πηγής", found);
            }
        }
    }
    /** Το κείμενο που θα έβλεπε ο παίκτης από όλα τα snapshots ενός γρίφου (με τους ίδιους parsers). */
    private static String readable(SnapshotStore store, String puzzleId) {
        List<String> lines = new ArrayList<>();
        for (SnapshotStore.Snapshot s : store.all()) {
            if (!s.getPuzzles().contains(puzzleId)) {
                continue;
            }
            switch (s.getType()) {
                case "openlibrary-search" -> {
                    for (Book b : OpenLibraryClient.parse(s.getBody())) {
                        lines.add(b.toString());
                    }
                }
                case "wikidata-search" -> {
                    for (WikidataEntity e : WikidataClient.parseSearch(s.getBody())) {
                        lines.add(e.toString());
                    }
                }
                case "wikidata-facts" -> lines.addAll(WikidataClient.parseFacts(s.getBody()));
                default -> Check.isTrue(s.getFile() + ": γνωστός τύπος (" + s.getType() + ")", false);
            }
        }
        return String.join("\n", lines);
    }
    private static void offlineFallback(SnapshotStore store) {
        Fetcher down = (url, accept) -> {
            throw new ExternalApiException("δεν υπάρχει σύνδεση");
        };
        OpenLibraryClient openLibrary = new OpenLibraryClient(down, store);
        WikidataClient wikidata = new WikidataClient(down, store);
        SearchService search = new SearchService(wikidata, openLibrary);
        List<Book> books = openLibrary.search("the modern PROMETHEUS ");
        Check.isTrue("χωρίς internet: βιβλίο από snapshot (κεφαλαία/κενά δεν μετράνε)",
                !books.isEmpty() && books.get(0).getAuthor().contains("Shelley"));
        Check.isTrue("χωρίς internet: βιβλίο → συγγραφέας → Wikidata (και οι δύο πηγές)",
                String.join(" ", search.authorOfBook("The Modern Prometheus")).contains("1797"));
        Check.isTrue("χωρίς internet: στοιχεία προσώπου από snapshot",
                String.join(" ", search.person("Bram Stoker")).contains("Florence Balcombe"));
        String message;
        try {
            openLibrary.search("βιβλίο που δεν έχει snapshot");
            message = "";
        } catch (ExternalApiException e) {
            message = e.getMessage();
        }
        Check.isTrue("χωρίς snapshot: το αρχικό σφάλμα φτάνει στον παίκτη", message.contains("σύνδεση"));
        Fetcher live = (url, accept) -> "{\"docs\":[{\"title\":\"Ζωντανό\",\"author_name\":[\"API\"]}]}";
        Check.equal("όταν το API απαντά, προτιμάται η ζωντανή απάντηση", "Ζωντανό",
                new OpenLibraryClient(live, store).search("The Modern Prometheus").get(0).getTitle());
    }
}
