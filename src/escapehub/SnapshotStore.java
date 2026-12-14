package escapehub;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
/**
 * Αποθηκευμένες απαντήσεις των εξωτερικών APIs (snapshots), εβδ. 6 – R7.
 *
 * Κάθε αρχείο στον φάκελο snapshots/ είναι η απάντηση του API για ΜΙΑ αναζήτηση:
 * <pre>
 * type=openlibrary-search (ή wikidata-search, wikidata-facts)
 * query=The Modern Prometheus (ό,τι γράφει ο παίκτης· για wikidata-facts ο κωδικός Q)
 * puzzles=book-author (ποιοι γρίφοι στηρίζονται σε αυτή την απάντηση)
 * saved=2026-12-12 (πότε αποθηκεύτηκε)
 * ---
 * ...η απάντηση του API ακριβώς όπως ήρθε (JSON ή CSV)...
 * </pre>
 * Χρησιμοποιούνται με δύο τρόπους:
 * 1. Αν το API δεν απαντά, οι clients δίνουν το snapshot, οπότε ο γρίφος λύνεται και χωρίς internet.
 * 2. Το SnapshotTests ελέγχει ότι η σωστή απάντηση κάθε γρίφου υπάρχει πράγματι μέσα στα δεδομένα της πηγής.
 */
public class SnapshotStore {
    /** Ένα αποθηκευμένο αρχείο. */
    public static final class Snapshot {
        private final String type;
        private final String query;
        private final List<String> puzzles;
        private final String saved;
        private final String body;
        private final Path file;
        Snapshot(String type, String query, List<String> puzzles, String saved, String body, Path file) {
            this.type = type;
            this.query = query;
            this.puzzles = puzzles;
            this.saved = saved;
            this.body = body;
            this.file = file;
        }
        public String getType() {
            return type;
        }
        public String getQuery() {
            return query;
        }
        public List<String> getPuzzles() {
            return new ArrayList<>(puzzles);
        }
        public String getSaved() {
            return saved;
        }
        public String getBody() {
            return body;
        }
        public Path getFile() {
            return file;
        }
    }
    private final Map<String, Snapshot> byKey = new HashMap<>();
    /** Χωρίς snapshots (π.χ. στα tests που θέλουν να δουν το σφάλμα του API). */
    public static SnapshotStore empty() {
        return new SnapshotStore();
    }
    /** Διαβάζει όλα τα .txt του φακέλου. Αν ο φάκελος δεν υπάρχει, επιστρέφει άδειο store. */
    public static SnapshotStore loadFolder(String folder) {
        SnapshotStore store = new SnapshotStore();
        Path dir = Path.of(folder);
        if (!Files.isDirectory(dir)) {
            return store;
        }
        try (DirectoryStream<Path> files = Files.newDirectoryStream(dir, "*.txt")) {
            for (Path file : files) {
                store.add(parse(file, Files.readString(file, StandardCharsets.UTF_8)));
            }
        } catch (IOException e) {
            System.out.println("Προσοχή: δεν διαβάστηκαν τα snapshots (" + e.getMessage() + ").");
        }
        return store;
    }
    /** Διαβάζει ένα αρχείο: γραμμές key=value μέχρι το «---», μετά η απάντηση. */
    static Snapshot parse(Path file, String text) {
        String normalized = text.replace("\r\n", "\n");
        int separator = normalized.indexOf("\n---\n");
        if (separator < 0) {
            throw new IllegalStateException(file + ": λείπει η γραμμή --- πριν από την απάντηση");
        }
        Map<String, String> header = new HashMap<>();
        for (String line : normalized.substring(0, separator).split("\n")) {
            if (line.isBlank() || line.startsWith("#")) {
                continue;
            }
            String[] kv = line.split("=", 2);
            if (kv.length == 2) {
                header.put(kv[0].trim(), kv[1].trim());
            }
        }
        String type = header.get("type");
        String query = header.get("query");
        if (type == null || query == null) {
            throw new IllegalStateException(file + ": χρειάζονται τα πεδία type= και query=");
        }
        List<String> puzzles = new ArrayList<>();
        for (String p : header.getOrDefault("puzzles", "").split(",")) {
            if (!p.isBlank()) {
                puzzles.add(p.trim());
            }
        }
        String body = normalized.substring(separator + "\n---\n".length());
        return new Snapshot(type, query, puzzles, header.getOrDefault("saved", "?"), body, file);
    }
    private void add(Snapshot s) {
        byKey.put(key(s.getType(), s.getQuery()), s);
    }
    /** Κεφαλαία, τόνοι και κενά δεν μετράνε: «the modern prometheus» = «The Modern Prometheus». */
    private static String key(String type, String query) {
        return type + "|" + AnswerNormalizer.normalize(query);
    }
    /** Η αποθηκευμένη απάντηση για αυτή την αναζήτηση, ή null αν δεν υπάρχει. */
    public String get(String type, String query) {
        Snapshot s = byKey.get(key(type, query));
        return s == null ? null : s.getBody();
    }
    public List<Snapshot> all() {
        return new ArrayList<>(byKey.values());
    }
    public int size() {
        return byKey.size();
    }
}

