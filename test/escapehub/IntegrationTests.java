package escapehub;

import java.io.IOException;
import java.net.ServerSocket;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.StringJoiner;

/**
 * Integration test ολόκληρης αποστολής (εβδ. 7–8, Γ3). Ζητείται από την εκφώνηση για το Sprint 3.
 *
 * Τα unit tests ελέγχουν κάθε κλάση μόνη της. Εδώ ελέγχουμε ότι ΟΛΑ μαζί δουλεύουν όπως θα τα
 * χρησιμοποιούσαν πραγματικοί παίκτες, μέσα από τον browser (HTTP):
 *  1. ο πραγματικός WebServer ξεκινά σε ελεύθερη θύρα, με αποθήκευση σε προσωρινό αρχείο,
 *  2. δύο παίκτες κάνουν εγγραφή, σύνδεση, ομάδα, συμμετοχή με κωδικό,
 *  3. παίζουν ΟΛΗ την αποστολή «Villa Diodati» με POST, όπως οι φόρμες της σελίδας (μία υπόδειξη, ένα λάθος),
 *  4. ελέγχουμε ολοκλήρωση, κατάταξη, πρόοδο,
 *  5. «κλείνουμε» το πρόγραμμα: δεύτερος server διαβάζει το ίδιο αρχείο → όλα είναι εκεί.
 * Κανένα αίτημα δεν βγαίνει στο internet (ψεύτικος Fetcher) και δεν αγγίζουμε τη βάση MySQL κανενός (DataStore.fileOnly).
 */
public class IntegrationTests {

    private static final String MISSION = "villa-diodati";
    private static final String TEAM_NAME = "Ρομαντικοί";

    private IntegrationTests() {
    }

    public static void run() {
        System.out.println();
        System.out.println("Integration: ολόκληρη αποστολή μέσω HTTP, με αποθήκευση και επανεκκίνηση");
        try {
            Path dataFile = Files.createTempFile("escapehub-it", ".dat");
            Files.delete(dataFile); // ο DataStore ξεκινά «από το μηδέν» αν το αρχείο δεν υπάρχει
            fullGame(dataFile);
            afterRestart(dataFile);
            Files.deleteIfExists(dataFile);
        } catch (IOException | InterruptedException e) {
            Check.isTrue("integration test χωρίς σφάλμα (" + e + ")", false);
        }
    }

    // ===================== 1–4: ένα ολόκληρο παιχνίδι =====================

    private static void fullGame(Path dataFile) throws IOException, InterruptedException {
        MissionCatalog missions = new MissionCatalog(MissionLoader.loadFolder("missions"));
        Mission mission = missions.get(MISSION);
        DataStore store = DataStore.fileOnly(dataFile.toString());
        AppData data = store.load();
        Browser web = start(data, store, missions);

        // ---- 2. εγγραφή, σύνδεση, ομάδα ----
        web.post("/register", null, form("username", "ann", "password", "secret1"));
        web.post("/register", null, form("username", "bob", "password", "secret2"));
        String ann = web.login("ann", "secret1");
        String bob = web.login("bob", "secret2");
        Check.isTrue("δύο παίκτες συνδέθηκαν (cookie)", ann != null && bob != null);

        web.post("/team/create", ann, form("name", TEAM_NAME));
        String team = data.getTeams().keySet().iterator().next();
        web.post("/team/join", bob, form("code", team));
        Check.equal("η ομάδα έχει 2 μέλη", 2, data.getTeams().get(team).getMembers().size());

        HttpResponse<String> home = web.get("/", bob);
        Check.isTrue("η αρχική του bob δείχνει την ομάδα και την αποστολή",
                home.body().contains(TEAM_NAME) && home.body().contains(mission.getTitle()));

        // ---- 3. μία υπόδειξη, ένα λάθος, και μετά όλοι οι γρίφοι με σωστή σειρά ----
        String first = new MissionGraph(mission).solveOrder().get(0);
        web.post("/hint", ann, form("team", team, "mission", MISSION, "puzzle", first));
        web.post("/answer", bob, answer(team, first, "σίγουρα λάθος"));

        for (String puzzleId : new MissionGraph(mission).solveOrder()) {
            solveThroughHttp(web, team, mission.getPuzzle(puzzleId), ann, bob);
        }

        // ---- 4. τι βλέπουν οι παίκτες ----
        GameSession session = data.getSessions().get(GameSession.key(team, MISSION));
        Check.isTrue("η αποστολή ολοκληρώθηκε", session != null && session.isCompleted());
        Check.equal("λύθηκαν όλοι οι γρίφοι", mission.getPuzzles().size(), session.getSolvedCount());
        Check.equal("μετρήθηκε 1 λάθος", 1, session.getWrongAnswers());
        Check.equal("μετρήθηκε 1 υπόδειξη", 1, session.getHintsUsed());
        Check.isTrue("και οι δύο παίκτες βρήκαν στοιχεία", foundBy(session, "ann") && foundBy(session, "bob"));

        HttpResponse<String> play = web.get("/play?team=" + team + "&mission=" + MISSION, bob);
        Check.isTrue("η σελίδα της αποστολής δείχνει όλους τους γρίφους λυμένους",
                count(play.body(), "✓ Λύθηκε") == mission.getPuzzles().size());

        HttpResponse<String> board = web.get("/leaderboard", ann);
        Check.isTrue("η ομάδα εμφανίζεται στην κατάταξη", board.body().contains(TEAM_NAME));
        Check.equal("το προφίλ ανοίγει κανονικά", 200, web.get("/profile", bob).statusCode());
    }

    /** Δίνει τη σωστή απάντηση ενός γρίφου μέσω HTTP, όπως οι φόρμες της σελίδας. */
    private static void solveThroughHttp(Browser web, String team, Puzzle p, String ann, String bob)
            throws IOException, InterruptedException {
        if (p instanceof TextPuzzle text) {                       // και ExternalDataPuzzle
            web.post("/answer", ann, answer(team, p.getId(), text.getAcceptedAnswers().get(0)));
        } else if (p instanceof SequencePuzzle seq) {
            for (String step : seq.getSteps()) {                  // ένα κουμπί ανά βήμα, με τη σωστή σειρά
                web.post("/answer", bob, answer(team, p.getId(), step));
            }
        } else if (p instanceof CollaborativePuzzle col) {
            List<String> parts = col.getParts();
            for (int i = 0; i < parts.size(); i++) {              // κάθε κομμάτι από διαφορετικό μέλος
                Map<String, String> f = answer(team, p.getId(), parts.get(i));
                f.put("part", String.valueOf(i + 1));
                web.post("/answer", i % 2 == 0 ? ann : bob, f);
            }
        }
    }

    // ===================== 5: επανεκκίνηση =====================

    /** Νέος server, νέο AppData, ΙΔΙΟ αρχείο: όπως όταν ξανανοίγουμε το πρόγραμμα. */
    private static void afterRestart(Path dataFile) throws IOException, InterruptedException {
        MissionCatalog missions = new MissionCatalog(MissionLoader.loadFolder("missions"));
        DataStore store = DataStore.fileOnly(dataFile.toString());
        AppData data = store.load();
        Check.isTrue("το αρχείο δεδομένων γράφτηκε", Files.exists(dataFile));
        Check.equal("μετά την επανεκκίνηση: 2 χρήστες", 2, data.getUsers().size());

        String team = data.getTeams().keySet().iterator().next();
        GameSession s = data.getSessions().get(GameSession.key(team, MISSION));
        Check.isTrue("μετά την επανεκκίνηση: η αποστολή είναι ακόμα ολοκληρωμένη", s != null && s.isCompleted());
        Check.equal("μετά την επανεκκίνηση: η υπόδειξη μετράει ακόμα", 1, s == null ? -1 : s.getHintsUsed());

        Browser web = start(data, store, missions);
        String ann = web.login("ann", "secret1");
        Check.isTrue("μετά την επανεκκίνηση: σύνδεση με τον ίδιο κωδικό", ann != null);
        Check.isTrue("μετά την επανεκκίνηση: η ομάδα στην κατάταξη", web.get("/leaderboard", ann).body().contains(TEAM_NAME));
    }

    // ===================== βοηθητικά =====================

    private static Browser start(AppData data, DataStore store, MissionCatalog missions) throws IOException {
        Fetcher offline = (url, accept) -> {
            throw new ExternalApiException("χωρίς internet στα tests");
        };
        WebServer server = new WebServer(data, store, missions, new UserService(data), new TeamService(data),
                new GameService(data), new SearchService(new WikidataClient(offline), new OpenLibraryClient(offline)));
        int port;
        try (ServerSocket free = new ServerSocket(0)) {
            port = free.getLocalPort();
        }
        server.start(port);
        return new Browser("http://localhost:" + port);
    }

    private static boolean foundBy(GameSession s, String user) {
        for (FoundEvidence f : s.getFoundEvidence()) {
            if (f.getFoundBy().equals(user)) {
                return true;
            }
        }
        return false;
    }

    private static int count(String text, String part) {
        int n = 0;
        for (int i = text.indexOf(part); i >= 0; i = text.indexOf(part, i + 1)) {
            n++;
        }
        return n;
    }

    private static Map<String, String> answer(String team, String puzzle, String text) {
        return form("team", team, "mission", MISSION, "puzzle", puzzle, "answer", text);
    }

    /** Πεδία φόρμας ανά ζεύγη: form("όνομα", "τιμή", "όνομα2", "τιμή2", ...). */
    private static Map<String, String> form(String... pairs) {
        Map<String, String> f = new LinkedHashMap<>();
        for (int i = 0; i + 1 < pairs.length; i += 2) {
            f.put(pairs[i], pairs[i + 1]);
        }
        return f;
    }

    /** Ένας πολύ απλός «browser»: στέλνει φόρμες και κρατά το cookie σύνδεσης που του δίνουμε. */
    private static final class Browser {
        private final String base;
        private final HttpClient client = HttpClient.newHttpClient(); // δεν ακολουθεί τα 303: τα βλέπουμε όπως είναι

        Browser(String base) {
            this.base = base;
        }

        /** Σύνδεση: επιστρέφει την τιμή του cookie SID, ή null αν απέτυχε. */
        String login(String user, String password) throws IOException, InterruptedException {
            HttpResponse<String> r = post("/login", null, form("username", user, "password", password));
            String header = r.headers().firstValue("Set-Cookie").orElse("");
            return header.startsWith("SID=") ? header.substring(4, header.indexOf(';')) : null;
        }

        HttpResponse<String> post(String path, String sid, Map<String, String> fields) throws IOException, InterruptedException {
            StringJoiner body = new StringJoiner("&");
            for (Map.Entry<String, String> e : fields.entrySet()) {
                body.add(URLEncoder.encode(e.getKey(), StandardCharsets.UTF_8) + "="
                        + URLEncoder.encode(e.getValue(), StandardCharsets.UTF_8));
            }
            HttpRequest.Builder b = HttpRequest.newBuilder(URI.create(base + path))
                    .header("Content-Type", "application/x-www-form-urlencoded")
                    .POST(HttpRequest.BodyPublishers.ofString(body.toString()));
            return send(b, sid);
        }

        HttpResponse<String> get(String path, String sid) throws IOException, InterruptedException {
            return send(HttpRequest.newBuilder(URI.create(base + path)).GET(), sid);
        }

        private HttpResponse<String> send(HttpRequest.Builder b, String sid) throws IOException, InterruptedException {
            if (sid != null) {
                b.header("Cookie", "SID=" + sid);
            }
            return client.send(b.build(), HttpResponse.BodyHandlers.ofString());
        }
    }
}