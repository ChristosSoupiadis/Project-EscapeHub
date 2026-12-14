package escapehub;

import java.io.IOException;
import java.net.ServerSocket;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;

/**
 * Έλεγχοι για όσα χρειάζεται η εφαρμογή για να τρέξει σε Docker (εβδ. 6, Γ2):
 * ρυθμίσεις από μεταβλητές περιβάλλοντος, σελίδα /health, έλεγχος υγείας, και τα ίδια τα αρχεία Docker.
 * Το ίδιο το Docker δεν χρειάζεται για αυτά τα tests: τρέχουν παντού (IntelliJ, GitHub Actions).
 */
public class DockerConfigTests {

    private DockerConfigTests() {
    }

    public static void run() {
        System.out.println();
        System.out.println("Docker: ρυθμίσεις, /health, αρχεία");
        defaults();
        dockerSettings();
        wrongValues();
        healthEndpoint();
        dockerFiles();
    }

    /** Χωρίς μεταβλητές (IntelliJ): μενού, localhost, 8080. Όπως πριν από το Docker. */
    private static void defaults() {
        ServerConfig c = ServerConfig.from(Map.of(), List.of());
        Check.isTrue("χωρίς μεταβλητές → μενού", !c.isWebOnly());
        Check.equal("χωρίς μεταβλητές → localhost", "localhost", c.getHost());
        Check.equal("χωρίς μεταβλητές → θύρα 8080", 8080, c.getPort());
        Check.isTrue("χωρίς μεταβλητές → καμία προειδοποίηση", c.getWarnings().isEmpty());
        Check.equal("διεύθυνση για τον browser", "http://localhost:8080", c.browserUrl());
        Check.isTrue("«--web» στη γραμμή εντολών → κατευθείαν server",
                ServerConfig.from(Map.of(), List.of("--web")).isWebOnly());
    }

    /** Οι τιμές που βάζει το Dockerfile. */
    private static void dockerSettings() {
        ServerConfig c = ServerConfig.from(
                Map.of("ESCAPEHUB_MODE", "web", "ESCAPEHUB_HOST", "0.0.0.0", "ESCAPEHUB_PORT", "8080"), List.of());
        Check.isTrue("ESCAPEHUB_MODE=web → κατευθείαν server", c.isWebOnly());
        Check.equal("ESCAPEHUB_HOST=0.0.0.0", "0.0.0.0", c.getHost());
        Check.equal("στο 0.0.0.0 ο browser ανοίγει το localhost", "http://localhost:8080", c.browserUrl());
        Check.isTrue("περιγραφή για τα logs", c.describe().contains("0.0.0.0:8080"));

        ServerConfig other = ServerConfig.from(Map.of("ESCAPEHUB_PORT", " 9090 ", "ESCAPEHUB_MODE", "WEB"), List.of());
        Check.equal("άλλη θύρα (με κενά γύρω)", 9090, other.getPort());
        Check.isTrue("ESCAPEHUB_MODE με κεφαλαία", other.isWebOnly());
        Check.isTrue("ESCAPEHUB_MODE=menu → μενού",
                !ServerConfig.from(Map.of("ESCAPEHUB_MODE", "menu"), List.of()).isWebOnly());
    }

    /** Λάθος τιμές: δεν σταματά, χρησιμοποιεί την προεπιλογή και γράφει προειδοποίηση. */
    private static void wrongValues() {
        ServerConfig text = ServerConfig.from(Map.of("ESCAPEHUB_PORT", "οκτώ"), List.of());
        Check.equal("θύρα που δεν είναι αριθμός → 8080", 8080, text.getPort());
        Check.isTrue("…με προειδοποίηση", text.getWarnings().get(0).contains("δεν είναι αριθμός"));

        ServerConfig big = ServerConfig.from(Map.of("ESCAPEHUB_PORT", "70000"), List.of());
        Check.equal("θύρα εκτός ορίων → 8080", 8080, big.getPort());
        Check.isTrue("…με προειδοποίηση", big.getWarnings().get(0).contains("εκτός ορίων"));
        Check.equal("θύρα 0 → 8080", 8080, ServerConfig.from(Map.of("ESCAPEHUB_PORT", "0"), List.of()).getPort());

        ServerConfig mode = ServerConfig.from(Map.of("ESCAPEHUB_MODE", "webb"), List.of());
        Check.isTrue("τυπογραφικό λάθος στο MODE → μενού", !mode.isWebOnly());
        Check.isTrue("…με προειδοποίηση", mode.getWarnings().get(0).contains("άγνωστη τιμή"));

        ServerConfig host = ServerConfig.from(Map.of("ESCAPEHUB_HOST", "http://0.0.0.0"), List.of());
        Check.equal("διεύθυνση με «http://» → localhost", "localhost", host.getHost());
        Check.equal("κενή μεταβλητή = σαν να μην υπάρχει", 8080,
                ServerConfig.from(Map.of("ESCAPEHUB_PORT", "  "), List.of()).getPort());
    }

    /** Ο πραγματικός server απαντά στο /health, και ο έλεγχος υγείας το καταλαβαίνει. */
    private static void healthEndpoint() {
        try {
            int port;
            try (ServerSocket free = new ServerSocket(0)) {
                port = free.getLocalPort();
            }
            AppData data = new AppData();
            DataStore noSave = new DataStore("data/docker-test.dat") {
                @Override
                public void save(AppData d) {
                }
            };
            // Η αναζήτηση δεν χρησιμοποιείται σε αυτό το test: κανένα αίτημα δεν φτάνει στο internet
            HttpHelper http = new HttpHelper();
            MissionCatalog missions = new MissionCatalog(MissionLoader.loadFolder("missions"));
            WebServer web = new WebServer(data, noSave, missions, new UserService(data), new TeamService(data),
                    new GameService(data), new SearchService(new WikidataClient(http), new OpenLibraryClient(http)));
            web.start("localhost", port);

            String base = "http://localhost:" + port;
            Check.isTrue("ο server είναι υγιής", HealthCheck.check(base + "/health") == null);
            String body = new String(java.net.URI.create(base + "/health").toURL().openStream().readAllBytes(), StandardCharsets.UTF_8);
            Check.isTrue("το /health ξεκινά με OK", body.startsWith("OK"));
            Check.isTrue("το /health λέει πόσες αποστολές φορτώθηκαν",
                    body.contains("αποστολές: " + missions.all().size()));
            Check.isTrue("το /health δεν χρειάζεται σύνδεση και δεν δείχνει χρήστες", !body.contains("password"));
            Check.isTrue("σελίδα που δεν υπάρχει → ο έλεγχος αποτυγχάνει",
                    HealthCheck.check(base + "/den-yparxei") != null);
            web.stop(); // αλλιώς ο server μένει ανοιχτός και το AllTests δεν τελειώνει ποτέ

            int closed;
            try (ServerSocket free = new ServerSocket(0)) {
                closed = free.getLocalPort(); // κλείνει αμέσως: εκεί δεν ακούει κανείς
            }
            String problem = HealthCheck.check("http://localhost:" + closed + "/health");
            Check.isTrue("server που δεν τρέχει → «δεν απαντά»", problem != null && problem.contains("δεν απαντά"));
        } catch (IOException e) {
            Check.isTrue("εκκίνηση server για το /health (" + e.getMessage() + ")", false);
        }
    }

    /** Τα αρχεία Docker υπάρχουν και έχουν όσα χρειάζονται (ώστε κανείς να μην τα «σπάσει» κατά λάθος). */
    private static void dockerFiles() {
        Path dockerfile = Path.of("Dockerfile");
        if (!Files.exists(dockerfile)) {
            return; // τα tests τρέχουν από άλλο φάκελο
        }
        try {
            String df = Files.readString(dockerfile, StandardCharsets.UTF_8);
            Check.isTrue("Dockerfile: δύο στάδια (JDK για build, JRE για εκτέλεση)",
                    df.contains("17-jdk AS build") && df.contains("17-jre"));
            Check.isTrue("Dockerfile: HEALTHCHECK με το --health", df.contains("HEALTHCHECK") && df.contains("--health"));
            Check.isTrue("Dockerfile: δεν τρέχει ως root", df.contains("USER escapehub"));
            Check.isTrue("Dockerfile: ακούει σε όλες τις διευθύνσεις", df.contains("ESCAPEHUB_HOST=0.0.0.0"));

            String ignore = Files.readString(Path.of(".dockerignore"), StandardCharsets.UTF_8);
            for (String secret : List.of(".env", "db.properties")) {
                Check.isTrue(".dockerignore: το " + secret + " δεν μπαίνει στο image", ignore.lines().anyMatch(secret::equals));
            }
            String gitignore = Files.readString(Path.of(".gitignore"), StandardCharsets.UTF_8);
            Check.isTrue(".gitignore: το .env δεν ανεβαίνει στο GitHub", gitignore.lines().anyMatch(".env"::equals));

            String compose = Files.readString(Path.of("docker-compose.yml"), StandardCharsets.UTF_8);
            Check.isTrue("compose: η εφαρμογή περιμένει τη βάση", compose.contains("service_healthy"));
            Check.isTrue("compose: κανένας κωδικός γραμμένος μέσα (μόνο ${...} από το .env)",
                    !compose.contains("change-me") && compose.contains("${DB_PASSWORD"));
        } catch (IOException e) {
            Check.isTrue("ανάγνωση αρχείων Docker (" + e.getMessage() + ")", false);
        }
    }
}
