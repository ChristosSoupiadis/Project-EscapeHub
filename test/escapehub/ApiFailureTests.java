
package escapehub;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;

public class ApiFailureTests {

    private ApiFailureTests() {
    }

    public static void run() {
        System.out.println();
        System.out.println("Αποτυχία εξωτερικού API (HttpHelper, clients, SearchService)");

        HttpServer fake;

        try {
            fake = startFakeServer();
        } catch (IOException e) {
            Check.isTrue("ξεκίνησε ο ψεύτικος server (" + e.getMessage() + ")", false);
            return;
        }

        try {
            String base = "http://localhost:" + fake.getAddress().getPort();
            httpErrors(base);
            unexpectedData();
            searchServiceFailures();
        } finally {
            fake.stop(0);
        }
    }

    private static HttpServer startFakeServer() throws IOException {
        HttpServer server = HttpServer.create(
                new InetSocketAddress("localhost", 0), 0);

        server.createContext("/ok",
                ex -> reply(ex, 200, "{\"docs\":[]}"));

        server.createContext("/down",
                ex -> reply(ex, 503, "Service Unavailable"));

        server.createContext("/busy",
                ex -> reply(ex, 429, "Too Many Requests"));

        server.createContext("/slow", ex -> {
            try {
                Thread.sleep(1500);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
            reply(ex, 200, "αργά");
        });

        server.setExecutor(
                java.util.concurrent.Executors.newCachedThreadPool());

        server.start();
        return server;
    }

    private static void reply(HttpExchange ex, int code, String body)
            throws IOException {

        byte[] bytes = body.getBytes(StandardCharsets.UTF_8);

        ex.sendResponseHeaders(code, bytes.length);

        try (OutputStream out = ex.getResponseBody()) {
            out.write(bytes);
        }
    }

    private static void httpErrors(String base) {

        HttpHelper http = new HttpHelper(Duration.ofMillis(400), 0);

        Check.equal("κανονική απάντηση 200",
                "{\"docs\":[]}",
                http.get(base + "/ok", "application/json"));

        Check.isTrue("503 → φιλικό μήνυμα με τον κωδικό",
                messageOf(() -> http.get(base + "/down", "text/plain"))
                        .contains("503"));

        Check.isTrue("429 → μήνυμα «πάρα πολλά αιτήματα»",
                messageOf(() -> http.get(base + "/busy", "text/plain"))
                        .contains("πάρα πολλά"));

        long start = System.currentTimeMillis();

        String slow = messageOf(
                () -> http.get(base + "/slow", "text/plain"));

        long took = System.currentTimeMillis() - start;

        Check.isTrue("αργή υπηρεσία → μήνυμα «άργησε»",
                slow.contains("άργησε"));

        Check.isTrue("το timeout δεν περιμένει την αργή απάντηση (" + took + " ms)",
                took < 1400);

        String noServer = messageOf(
                () -> http.get("http://localhost:1/", "text/plain"));

        Check.isTrue("χωρίς σύνδεση → ExternalApiException και όχι κρασάρισμα",
                noServer.contains("σύνδεση"));
    }

    private static String messageOf(Runnable code) {
        try {
            code.run();
            return "";
        } catch (ExternalApiException e) {
            return e.getMessage();
        }
    }

    private static void unexpectedData() {

        Check.isTrue("Open Library: σελίδα HTML αντί για JSON → ExternalApiException",
                messageOf(() ->
                        OpenLibraryClient.parse("<html>Maintenance</html>"))
                        .contains("απρόσμενη"));

        Check.equal("Open Library: βιβλίο χωρίς τίτλο παραλείπεται",
                1,
                OpenLibraryClient.parse(
                        "{\"docs\":[{\"author_name\":[\"X\"]},{\"title\":\"Dracula\"}]}"
                ).size());

        Check.equal("Wikidata: απάντηση χωρίς αποτελέσματα → κενή λίστα",
                0,
                WikidataClient.parseSearch(
                        "{\"error\":\"κάτι πήγε στραβά\"}").size());

        Check.equal("Wikidata: CSV μόνο με επικεφαλίδες → κενή λίστα",
                0,
                WikidataClient.parseFacts("rel,value,valueLabel\n").size());

        Check.equal("Wikidata: γραμμή CSV με μία στήλη δεν σπάει",
                1,
                WikidataClient.parseFacts("rel,value,valueLabel\nγέννηση\n").size());
    }

    private static void searchServiceFailures() {

        Fetcher down = (url, accept) -> {
            throw new ExternalApiException(
                    "η υπηρεσία απάντησε με σφάλμα 503");
        };

        SearchService broken = new SearchService(
                new WikidataClient(down),
                new OpenLibraryClient(down));

        Check.isTrue("βιβλίο με πεσμένο API → ExternalApiException",
                messageOf(() -> broken.books("Dracula")).contains("503"));

        Check.isTrue("πρόσωπο με πεσμένο API → ExternalApiException",
                messageOf(() -> broken.person("Bram Stoker")).contains("503"));

        Fetcher empty = (url, accept) ->
                url.contains("openlibrary")
                        ? "{\"docs\":[]}"
                        : "{\"search\":[]}";

        SearchService nothing = new SearchService(
                new WikidataClient(empty),
                new OpenLibraryClient(empty));

        Check.equal("κανένα βιβλίο → μήνυμα για τον παίκτη",
                List.of("Δεν βρέθηκε βιβλίο."),
                nothing.books("asdfgh"));

        Check.equal("κανένα πρόσωπο → μήνυμα για τον παίκτη",
                List.of("Δεν βρέθηκε κανείς."),
                nothing.person("asdfgh"));

        Check.equal("κενή αναζήτηση: καμία κλήση, κανένα σφάλμα",
                List.of("Δεν βρέθηκε βιβλίο."),
                broken.books(" "));
    }
}
