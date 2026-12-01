
package escapehub;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.util.HashMap;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;

/**
 * Μικρός web server με τον HttpServer που έχει ήδη η Java (χωρίς Spring).
 * Οι σελίδες φτιάχνονται σε Java ως HTML. Οι φόρμες στέλνουν POST και μετά
 * κάνουμε redirect (μοτίβο Post/Redirect/Get), ώστε το F5 να μην ξαναστέλνει την απάντηση.
 *
 * Σύνδεση: μετά το login δίνουμε στον browser ένα τυχαίο cookie (SID).
 * Ο server θυμάται ποιος χρήστης αντιστοιχεί σε κάθε SID.
 *
 * ΕΚΔΟΣΗ Δ1: σύνδεση, εγγραφή, ομάδες, αρχική σελίδα.
 * Οι σελίδες παιχνιδιού (/play, /answer) και αναζήτησης (/search) προστίθενται στο Ε1.
 */
public class WebServer {
    private final AppData data;
    private final DataStore store;
    private final MissionCatalog missions;
    private final UserService userService;
    private final TeamService teamService;
    private final GameService gameService;
    private final Map<String, String> loggedIn = new HashMap<>();
    // SID → username
    private final SecureRandom random = new SecureRandom();

    public WebServer(AppData data, DataStore store, MissionCatalog missions,
                     UserService userService, TeamService teamService,
                     GameService gameService) {
        this.data = data;
        this.store = store;
        this.missions = missions;
        this.userService = userService;
        this.teamService = teamService;
        this.gameService = gameService;
    }

    public void start(int port) throws IOException {
        HttpServer server = HttpServer.create(new InetSocketAddress("localhost", port), 0);
        server.createContext("/", this::handle);
        // Χωρίς executor: όλα τα αιτήματα εξυπηρετούνται ένα-ένα, άρα δεν έχουμε
        // προβλήματα όταν δύο παίκτες απαντούν την ίδια στιγμή.
        server.setExecutor(null);
        server.start();
    }

    // ---------------- Δρομολόγηση ----------------
    private void handle(HttpExchange ex) throws IOException {
        try {
            String path = ex.getRequestURI().getPath();
            String method = ex.getRequestMethod();
            FormData query = new FormData(ex.getRequestURI().getRawQuery());
            String user = currentUser(ex);

            if (method.equals("POST")) {
                FormData form = new FormData(readBody(ex));
                switch (path) {
                    case "/register" -> register(ex, form);
                    case "/login" -> login(ex, form);
                    case "/logout" -> logout(ex);
                    case "/team/create" -> requireUser(ex, user, () -> createTeam(ex, user, form));
                    case "/team/join" -> requireUser(ex, user, () -> joinTeam(ex, user, form));
                    default -> send(ex, 404, "Δεν βρέθηκε");
                }
            } else {
                switch (path) {
                    case "/" -> {
                        if (user == null) {
                            send(ex, 200, loginPage(query.get("msg")));
                        } else {
                            send(ex, 200, homePage(user, query.get("msg")));
                        }
                    }
                    default -> send(ex, 404, HtmlPage.page("Δεν βρέθηκε", user, null,
                            "<div class=\"card\">Η σελίδα δεν υπάρχει. <a href=\"/\">Αρχική</a></div>"));
                }
            }
        } catch (RuntimeException e) {
            // ένα λάθος σε ένα αίτημα δεν πρέπει να ρίξει όλο τον server
            send(ex, 500, HtmlPage.page("Σφάλμα", null,
                    "Σφάλμα: " + e.getMessage(), "<a href=\"/\">Αρχική</a>"));
        } finally {
            ex.close();
        }
    }

    /** Μια ενέργεια που μπορεί να πετάξει IOException (για τα lambdas παραπάνω). */
    private interface Action {
        void run() throws IOException;
    }

    private void requireUser(HttpExchange ex, String user, Action action) throws IOException {
        if (user == null) {
            redirect(ex, "/?msg=" + enc("Πρώτα κάνε σύνδεση."));
        } else {
            action.run();
        }
    }

    // ---------------- Σύνδεση / εγγραφή ----------------
    private void register(HttpExchange ex, FormData form) throws IOException {
        try {
            userService.register(form.get("username"), form.get("password"));
            store.save(data);
            redirect(ex, "/?msg=" + enc("Η εγγραφή έγινε. Τώρα κάνε σύνδεση."));
        } catch (IllegalArgumentException e) {
            redirect(ex, "/?msg=" + enc(e.getMessage()));
        }
    }

    private void login(HttpExchange ex, FormData form) throws IOException {
        User user = userService.login(form.get("username"), form.get("password"));
        if (user == null) {
            redirect(ex, "/?msg=" + enc("Λάθος όνομα ή κωδικός."));
            return;
        }
        byte[] bytes = new byte[16];
        random.nextBytes(bytes);
        String sid = HexFormat.of().formatHex(bytes);
        // τυχαίο, δεν μαντεύεται
        loggedIn.put(sid, user.getUsername());
        // HttpOnly: το JavaScript δεν διαβάζει το cookie. SameSite=Lax: άλλο site δεν στέλνει φόρμες με το cookie μας.
        ex.getResponseHeaders().add("Set-Cookie",
                "SID=" + sid + "; Path=/; HttpOnly; SameSite=Lax");
        redirect(ex, "/");
    }

    private void logout(HttpExchange ex) throws IOException {
        String sid = cookie(ex, "SID");
        if (sid != null) {
            loggedIn.remove(sid);
        }
        ex.getResponseHeaders().add("Set-Cookie", "SID=; Path=/; Max-Age=0");
        redirect(ex, "/");
    }

    // ---------------- Ομάδες ----------------
    private void createTeam(HttpExchange ex, String user, FormData form) throws IOException {
        try {
            Team team = teamService.createTeam(form.get("name"), user);
            store.save(data);
            redirect(ex, "/?msg=" + enc("Η ομάδα δημιουργήθηκε. Κωδικός πρόσκλησης: "
                    + team.getInviteCode()));
        } catch (IllegalArgumentException e) {
            redirect(ex, "/?msg=" + enc(e.getMessage()));
        }
    }

    private void joinTeam(HttpExchange ex, String user, FormData form) throws IOException {
        try {
            Team team = teamService.joinTeam(form.get("code"), user);
            store.save(data);
            redirect(ex, "/?msg=" + enc("Μπήκες στην ομάδα " + team.getName() + "."));
        } catch (IllegalArgumentException e) {
            redirect(ex, "/?msg=" + enc(e.getMessage()));
        }
    }

    // ---------------- Σελίδες ----------------
    private String loginPage(String msg) {
        String body = """
                <div class="grid">
                    <div class="card"><h2>Σύνδεση</h2>
                        <form method="post" action="/login">
                            <p><input name="username" placeholder="Όνομα χρήστη" required></p>
                            <p><input name="password" type="password" placeholder="Κωδικός" required></p>
                            <button>Σύνδεση</button>
                        </form>
                    </div>
                    <div class="card"><h2>Εγγραφή</h2>
                        <form method="post" action="/register">
                            <p><input name="username" placeholder="Όνομα (λατινικά, 3-30)" required></p>
                            <p><input name="password" type="password" placeholder="Κωδικός (6+)" required></p>
                            <button>Εγγραφή</button>
                        </form>
                    </div>
                </div>
                <p class="tag">Για να δοκιμάσεις δύο παίκτες στον ίδιο υπολογιστή, άνοιξε έναν δεύτερο browser ή ένα παράθυρο ανώνυμης περιήγησης.</p>
                """;
        return HtmlPage.page("Σύνδεση", null, msg, body);
    }

    private String homePage(String user, String msg) {
        StringBuilder sb = new StringBuilder();
        sb.append("<div class=\"card\"><h2>Οι ομάδες μου</h2>");
        List<Team> teams = teamService.teamsOf(user);
        if (teams.isEmpty()) {
            sb.append("<p>Δεν είσαι σε καμία ομάδα. Φτιάξε μία ή μπες με κωδικό.</p>");
        }
        for (Team t : teams) {
            sb.append("<h3>").append(HtmlPage.esc(t.getName())).append("</h3>")
                    .append("<p class=\"tag\">Κωδικός πρόσκλησης: <b>")
                    .append(HtmlPage.esc(t.getInviteCode()))
                    .append("</b> · μέλη: ")
                    .append(HtmlPage.esc(String.join(", ", t.getMembers())))
                    .append(" · δημιουργός: ")
                    .append(HtmlPage.esc(t.getOwner())).append("</p><ul>");
            for (Mission m : missions.all()) {
                GameSession s = data.getSessions().get(
                        GameSession.key(t.getInviteCode(), m.getId()));
                String label = s == null ? "Έναρξη"
                        : (s.isCompleted() ? "Ολοκληρώθηκε (δες)" : "Συνέχεια");
                sb.append("<li>").append(HtmlPage.esc(m.getTitle()))
                        .append(" – <a href=\"/play?team=")
                        .append(enc(t.getInviteCode())).append("&mission=")
                        .append(enc(m.getId())).append("\">")
                        .append(label).append("</a></li>");
            }
            sb.append("</ul>");
        }
        sb.append("</div>");
        sb.append("""
                <div class="grid">
                    <div class="card"><h3>Νέα ομάδα</h3>
                        <form method="post" action="/team/create">
                            <input name="name" placeholder="Όνομα ομάδας" required>
                            <button>Δημιουργία</button>
                        </form>
                    </div>
                    <div class="card"><h3>Συμμετοχή με κωδικό</h3>
                        <form method="post" action="/team/join">
                            <input name="code" placeholder="π.χ. DVQMAJ" required>
                            <button>Συμμετοχή</button>
                        </form>
                    </div>
                </div>
                """);
        return HtmlPage.page("Αρχική", user, msg, sb.toString());
    }

    // ---------------- Βοηθητικές HTTP ----------------
    private String currentUser(HttpExchange ex) {
        String sid = cookie(ex, "SID");
        return sid == null ? null : loggedIn.get(sid);
    }

    private String cookie(HttpExchange ex, String name) {
        List<String> headers = ex.getRequestHeaders().get("Cookie");
        if (headers == null) {
            return null;
        }
        for (String header : headers) {
            for (String part : header.split(";")) {
                String[] kv = part.trim().split("=", 2);
                if (kv.length == 2 && kv[0].equals(name)) {
                    return kv[1];
                }
            }
        }
        return null;
    }

    private String readBody(HttpExchange ex) throws IOException {
        try (InputStream in = ex.getRequestBody()) {
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        }
    }

    private void send(HttpExchange ex, int status, String html) throws IOException {
        byte[] bytes = html.getBytes(StandardCharsets.UTF_8);
        ex.getResponseHeaders().set("Content-Type", "text/html; charset=UTF-8");
        ex.sendResponseHeaders(status, bytes.length);
        try (OutputStream out = ex.getResponseBody()) {
            out.write(bytes);
        }
    }

    private void redirect(HttpExchange ex, String location) throws IOException {
        ex.getResponseHeaders().set("Location", location);
        ex.sendResponseHeaders(303, -1);
        // 303 See Other: «πήγαινε σε αυτή τη σελίδα με GET»
    }

    private static String enc(String text) {
        return URLEncoder.encode(text, StandardCharsets.UTF_8);
    }
}
