package escapehub;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
/**
 * Αναζήτηση στο Wikidata σε δύο βήματα:
 * 1. search(όνομα) → βρίσκει τον κωδικό Q (API wbsearchentities)
 * 2. facts(Q-κωδικός) → γέννηση, γονείς, σύζυγος, παιδιά (SPARQL, απάντηση σε CSV)
 */
public class WikidataClient {
    private static final String SEARCH_URL = "https://www.wikidata.org/w/api.php";
    private static final String SPARQL_URL = "https://query.wikidata.org/sparql";
    private static final Pattern ID = Pattern.compile("\"id\":\"(Q\\d+)\"");
    private final Fetcher http; // εβδ. 6: Fetcher αντί για HttpHelper, ώστε τα tests να βάζουν ψεύτικο
    private final SnapshotStore snapshots; // εβδ. 6 (R7): αποθηκευμένες απαντήσεις αν το API δεν απαντά
    public WikidataClient(Fetcher http) {
        this(http, SnapshotStore.empty());
    }
    public WikidataClient(Fetcher http, SnapshotStore snapshots) {
        this.http = http;
        this.snapshots = snapshots;
    }
    /** Η διεύθυνση της αναζήτησης ονόματος (τη χρησιμοποιεί και το RefreshSnapshots). */
    static String searchUrl(String name) {
        return SEARCH_URL + "?action=wbsearchentities&format=json&formatversion=2&language=en&type=item&limit=5"
                + "&search=" + HttpHelper.encode(name.trim());
    }
    /** Η διεύθυνση του SPARQL για τα στοιχεία ενός προσώπου (Q-κωδικός ήδη ελεγμένος). */
    static String factsUrl(String qid) {
        String query = "SELECT ?rel ?value ?valueLabel WHERE { "
                + "VALUES (?p ?rel) { (wdt:P569 \"γέννηση\") (wdt:P22 \"πατέρας\") (wdt:P25 \"μητέρα\") "
                + "(wdt:P26 \"σύζυγος\") (wdt:P40 \"παιδί\") } "
                + "wd:" + qid + " ?p ?value . "
                + "SERVICE wikibase:label { bd:serviceParam wikibase:language \"en\". } }";
        return SPARQL_URL + "?query=" + HttpHelper.encode(query);
    }
    /** Ζωντανή κλήση· αν αποτύχει, η αποθηκευμένη απάντηση (αν υπάρχει), αλλιώς το αρχικό σφάλμα. */
    private String fetch(String url, String accept, String snapshotType, String snapshotQuery) {
        try {
            return http.get(url, accept);
        } catch (ExternalApiException e) {
            String saved = snapshots.get(snapshotType, snapshotQuery);
            if (saved == null) {
                throw e;
            }
            return saved;
        }
    }
    public List<WikidataEntity> search(String name) {
        List<WikidataEntity> result = new ArrayList<>();
        if (name == null || name.isBlank()) {
            return result;
        }
        String json = fetch(searchUrl(name), "application/json", "wikidata-search", name);
        return parseSearch(json);
    }
    /** Ξεχωριστή μέθοδος, ώστε να δοκιμάζεται με έτοιμο κείμενο χωρίς internet. */
    public static List<WikidataEntity> parseSearch(String json) {
        List<WikidataEntity> result = new ArrayList<>();
        Matcher m = ID.matcher(json);
        List<Integer> starts = new ArrayList<>();
        List<String> ids = new ArrayList<>();
        while (m.find()) {
            starts.add(m.start());
            ids.add(m.group(1));
        }
// κάθε αποτέλεσμα είναι το κομμάτι από το ένα "id" μέχρι το επόμενο
        for (int i = 0; i < ids.size(); i++) {
            int end = (i + 1 < starts.size()) ? starts.get(i + 1) : json.length();
            String part = json.substring(starts.get(i), end);
            String label = JsonText.stringField(part, "label");
            String description = JsonText.stringField(part, "description");
            result.add(new WikidataEntity(ids.get(i), label == null ? ids.get(i) : label, description));
        }
        return result;
    }
    public List<String> facts(String qid) {
// Ο κωδικός μπαίνει μέσα στο query, άρα ελέγχουμε ότι είναι σκέτο Q+αριθμός (όχι κείμενο χρήστη).
        if (qid == null || !qid.matches("Q\\d+")) {
            throw new IllegalArgumentException("Άκυρος κωδικός Wikidata: " + qid);
        }
        String csv = fetch(factsUrl(qid), "text/csv", "wikidata-facts", qid);
        return parseFacts(csv);
    }
    /** Διαβάζει το CSV: πρώτη γραμμή επικεφαλίδες, μετά rel,value,valueLabel. */
    public static List<String> parseFacts(String csv) {
        List<String> result = new ArrayList<>();
        String[] lines = csv.split("\\r?\\n");
        for (int i = 1; i < lines.length; i++) {
            if (lines[i].isBlank()) {
                continue;
            }
            String[] cols = splitCsv(lines[i]);
            String relation = cols[0];
            String value = cols.length > 1 ? cols[1] : "";
            String label = cols.length > 2 ? cols[2] : "";
            String shown = label.isEmpty() ? value : label;
            if (shown.matches("\\d{4}-\\d{2}-\\d{2}T.*")) {
                shown = shown.substring(0, 10); // ημερομηνία: κρατάμε μόνο το 1797-08-30
            }
            result.add(relation + ": " + shown);
        }
        return result;
    }
    /** Χωρίζει μια γραμμή CSV στα κόμματα, εκτός από αυτά που είναι μέσα σε εισαγωγικά. */
    private static String[] splitCsv(String line) {
        List<String> cols = new ArrayList<>();
        StringBuilder current = new StringBuilder();
        boolean inQuotes = false;
        for (char c : line.toCharArray()) {
            if (c == '"') {
                inQuotes = !inQuotes;
            } else if (c == ',' && !inQuotes) {
                cols.add(current.toString());
                current.setLength(0);
            } else {
                current.append(c);
            }
        }
        cols.add(current.toString());
        return cols.toArray(new String[0]);
    }
}
