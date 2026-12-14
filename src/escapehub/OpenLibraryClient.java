package escapehub;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
/** Αναζήτηση βιβλίων στο Open Library (openlibrary.org/search.json). */
public class OpenLibraryClient {
    private static final String SEARCH_URL = "https://openlibrary.org/search.json";
    private static final Pattern OBJECT = Pattern.compile("\\{[^{}]*\\}"); // ένα αντικείμενο χωρίς άλλα μέσατου
    private final Fetcher http; // εβδ. 6: Fetcher αντί για HttpHelper, ώστε τα tests να βάζουν ψεύτικο
    private final SnapshotStore snapshots; // εβδ. 6 (R7): αποθηκευμένες απαντήσεις αν το API δεν απαντά
    public OpenLibraryClient(Fetcher http) {
        this(http, SnapshotStore.empty());
    }
    public OpenLibraryClient(Fetcher http, SnapshotStore snapshots) {
        this.http = http;
        this.snapshots = snapshots;
    }
    /** Η διεύθυνση της αναζήτησης (τη χρησιμοποιεί και το RefreshSnapshots). */
    static String searchUrl(String query) {
// ζητάμε μόνο τα πεδία που χρειαζόμαστε → μικρότερη απάντηση
        return SEARCH_URL + "?limit=5&fields=title,author_name,first_publish_year&q=" +
                HttpHelper.encode(query.trim());
    }
    public List<Book> search(String query) {
        if (query == null || query.isBlank()) {
            return new ArrayList<>(); // κενή αναζήτηση: καμία κλήση
        }
        String json;
        try {
            json = http.get(searchUrl(query), "application/json");
        } catch (ExternalApiException e) {
            json = snapshots.get("openlibrary-search", query); // R7: η αποθηκευμένη απάντηση, αν υπάρχει
            if (json == null) {
                throw e;
            }
        }
        return parse(json);
    }
    public static List<Book> parse(String json) {
        List<Book> books = new ArrayList<>();
        int docs = json.indexOf("\"docs\"");
        if (docs < 0) {
            throw new ExternalApiException("απρόσμενη απάντηση από το Open Library");
        }
        Matcher m = OBJECT.matcher(json.substring(docs));
        while (m.find()) {
            String doc = m.group();
            String title = JsonText.stringField(doc, "title");
            if (title == null) {
                continue;
            }
            List<String> authors = JsonText.stringArray(doc, "author_name");
            String author = authors.isEmpty() ? null : authors.get(0);
            books.add(new Book(title, author, JsonText.numberField(doc, "first_publish_year")));
        }
        return books;
    }
}
