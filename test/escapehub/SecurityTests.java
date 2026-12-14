
package escapehub;

import java.io.IOException;
import java.net.ServerSocket;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.StringJoiner;

public class SecurityTests {

    private static final String MISSION = "villa-diodati";
    private static AppData data;
    private static String base;

    private static final HttpClient CLIENT = HttpClient.newHttpClient();

    private SecurityTests() {
    }

    public static void run() {
        System.out.println();
        System.out.println("Παράκαμψη κανόνων μέσω HTTP (WebServer)");

        try {
            startServer();
            bypassAttempts();
        } catch (IOException | InterruptedException e) {
            Check.isTrue("ο server απάντησε (" + e + ")", false);
        }
    }

    private static void startServer() throws IOException {

        data = new AppData();

        MissionCatalog missions =
                new MissionCatalog(MissionLoader.loadFolder("missions"));

        DataStore noSave = new DataStore("data/security-test.dat") {
            @Override
            public void save(AppData d) {
            }
        };

        Fetcher offline = (url, accept) -> {
            throw new ExternalApiException("χωρίς internet στα tests");
        };

        WebServer web = new WebServer(
                data,
                noSave,
                missions,
                new UserService(data),
                new TeamService(data),
                new GameService(data),
                new SearchService(
                        new WikidataClient(offline),
                        new OpenLibraryClient(offline)));

        int port;

        try (ServerSocket free = new ServerSocket(0)) {
            port = free.getLocalPort();
        }

        web.start(port);
        base = "http://localhost:" + port;
    }

    private static void bypassAttempts()
            throws IOException, InterruptedException {

        for (String user : new String[]{"ann", "bob", "eve"}) {
            post("/register", null,
                    Map.of("username", user, "password", "secret1"));
        }

        String ann = login("ann");
        String bob = login("bob");
        String eve = login("eve");

        Check.isTrue("η σύνδεση δίνει cookie",
                ann != null && bob != null && eve != null);

        post("/team/create", ann, Map.of("name", "Ρομαντικοί"));

        String team = data.getTeams().keySet().iterator().next();

        post("/team/join", bob, Map.of("code", team));

        String key = GameSession.key(team, MISSION);

        // 1. Χωρίς σύνδεση
        HttpResponse<String> r =
                post("/answer", null,
                        answer(team, "book-author", "Mary Shelley"));

        Check.isTrue("χωρίς σύνδεση → επιστροφή στη σύνδεση",
                r.statusCode() == 303
                        && r.headers().firstValue("Location")
                        .orElse("").startsWith("/?msg="));

        Check.isTrue("χωρίς σύνδεση → καμία συνεδρία",
                !data.getSessions().containsKey(key));

        // 2. Ψεύτικο cookie
        post("/answer", "0123456789abcdef0123456789abcdef",
                answer(team, "book-author", "Mary Shelley"));

        Check.isTrue("ψεύτικο cookie → καμία συνεδρία",
                !data.getSessions().containsKey(key));

        // 3. Παίκτης εκτός ομάδας
        post("/answer", eve,
                answer(team, "book-author", "Mary Shelley"));

        Check.isTrue("ξένος παίκτης → καμία συνεδρία για την ομάδα",
                !data.getSessions().containsKey(key));

        // 4. Κλειδωμένος γρίφος
        post("/answer", ann,
                answer(team, "book-author-born", "1797"));

        GameSession s = data.getSessions().get(key);

        Check.isTrue("κλειδωμένος γρίφος με σωστή απάντηση → ΔΕΝ λύνεται",
                s != null && !s.isSolved("book-author-born"));

        Check.isTrue("κλειδωμένος γρίφος → κανένα νέο στοιχείο",
                s != null && s.getFoundEvidence().isEmpty());

        // 5. Τελικός γρίφος χωρίς στοιχεία
        Map<String, String> part1 =
                answer(team, "archive-final", "Shelley");

        Map<String, String> part2 =
                answer(team, "archive-final", "1816");

        post("/answer", ann, with(part1, "part", "1"));
        post("/answer", bob, with(part2, "part", "2"));

        Check.isTrue("τελικός χωρίς τα στοιχεία → η αποστολή ΔΕΝ ολοκληρώνεται",
                !s.isCompleted());

        Check.isTrue("τελικός χωρίς τα στοιχεία → ΔΕΝ λύνεται",
                !s.isSolved("archive-final"));

        // 6. Άγνωστος γρίφος
        r = post("/answer", ann,
                answer(team, "den-yparxei", "x"));

        Check.isTrue("άγνωστος γρίφος → σελίδα σφάλματος, όχι επιτυχία",
                r.statusCode() >= 400);

        Check.equal("ο server απαντά κανονικά μετά το σφάλμα",
                200, get("/", ann).statusCode());

        // 7. Restart από απλό μέλος
        post("/answer", ann,
                answer(team, "book-author", "Mary Shelley"));

        post("/restart", bob,
                Map.of("team", team, "mission", MISSION));

        Check.isTrue("restart από απλό μέλος → η πρόοδος μένει",
                data.getSessions().containsKey(key)
                        && data.getSessions().get(key).isSolved("book-author"));
    }

    private static Map<String, String> answer(
            String team, String puzzle, String text) {

        return Map.of(
                "team", team,
                "mission", MISSION,
                "puzzle", puzzle,
                "answer", text);
    }

    private static Map<String, String> with(
            Map<String, String> form, String name, String value) {

        Map<String, String> copy = new java.util.HashMap<>(form);
        copy.put(name, value);
        return copy;
    }

    private static String login(String user)
            throws IOException, InterruptedException {

        HttpResponse<String> r = post(
                "/login", null,
                Map.of("username", user, "password", "secret1"));

        String header = r.headers()
                .firstValue("Set-Cookie").orElse("");

        return header.startsWith("SID=")
                ? header.substring(4, header.indexOf(';'))
                : null;
    }

    private static HttpResponse<String> post(
            String path, String sid, Map<String, String> form)
            throws IOException, InterruptedException {

        StringJoiner body = new StringJoiner("&");

        for (Map.Entry<String, String> e : form.entrySet()) {
            body.add(
                    URLEncoder.encode(e.getKey(), StandardCharsets.UTF_8)
                            + "="
                            + URLEncoder.encode(e.getValue(), StandardCharsets.UTF_8));
        }

        HttpRequest.Builder b = HttpRequest.newBuilder(
                        URI.create(base + path))
                .header("Content-Type",
                        "application/x-www-form-urlencoded")
                .POST(HttpRequest.BodyPublishers.ofString(body.toString()));

        if (sid != null) {
            b.header("Cookie", "SID=" + sid);
        }

        return CLIENT.send(b.build(),
                HttpResponse.BodyHandlers.ofString());
    }

    private static HttpResponse<String> get(String path, String sid)
            throws IOException, InterruptedException {

        HttpRequest.Builder b =
                HttpRequest.newBuilder(URI.create(base + path)).GET();

        if (sid != null) {
            b.header("Cookie", "SID=" + sid);
        }

        return CLIENT.send(b.build(),
                HttpResponse.BodyHandlers.ofString());
    }
}
