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
 */
public class WebServer {
    private final AppData data;
    private final DataStore store;
    private final MissionCatalog missions;
    private final UserService userService;
    private final TeamService teamService;
    private final GameService gameService;
    private final SearchService searchService;
    private HttpServer server; // εβδ. 6: για να σταματά (stop)
    private final Map<String, String> loggedIn = new HashMap<>(); // SID → username
    private final SecureRandom random = new SecureRandom();
    public WebServer(AppData data, DataStore store, MissionCatalog missions, UserService userService,
                     TeamService teamService, GameService gameService, SearchService searchService) {
        this.data = data;
        this.store = store;
        this.missions = missions;
        this.userService = userService;
        this.teamService = teamService;
        this.gameService = gameService;
        this.searchService = searchService;
    }
    /** Ξεκινά στο localhost (έτσι το καλούν τα tests). */
    public void start(int port) throws IOException {
        start(ServerConfig.DEFAULT_HOST, port);
    }

    /**
     * Ξεκινά τον server (εβδ. 6: με διεύθυνση).
     * Στον υπολογιστή μας ακούει μόνο στο localhost (κανείς άλλος στο δίκτυο).
     * Μέσα στο Docker πρέπει να ακούει παντού (0.0.0.0), αλλιώς το «ports: 8080:8080» δεν φτάνει στον server.
     */
    public void start(String host, int port) throws IOException {
        server = HttpServer.create(new InetSocketAddress(host, port), 0);
        server.createContext("/", this::handle);
        // Χωρίς executor: όλα τα αιτήματα εξυπηρετούνται ένα-ένα, άρα δεν έχουμε
        // προβλήματα όταν δύο παίκτες απαντούν την ίδια στιγμή.
        server.setExecutor(null);
        server.start();
    }

    /** Σταματά τον server (εβδ. 6). Το χρησιμοποιούν τα tests, ώστε να μη μένει ανοιχτός μετά. */
    public void stop() {
        if (server != null) {
            server.stop(0);
        }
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
                    case "/team/leave" -> requireUser(ex, user, () -> leaveTeam(ex, user, form)); // εβδ. 5
                    case "/answer" -> requireUser(ex, user, () -> answer(ex, user, form));
                    case "/hint" -> requireUser(ex, user, () -> hint(ex, user, form)); // εβδ. 4
                    case "/restart" -> requireUser(ex, user, () -> restart(ex, user, form)); // εβδ. 4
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
                    case "/play" -> requireUser(ex, user, () -> playPage(ex, user, query));
                    case "/search" -> requireUser(ex, user, () -> searchPage(ex, user, query));
                    case "/leaderboard" -> requireUser(ex, user, () -> leaderboardPage(ex, user)); // εβδ. 4
                    case "/profile" -> requireUser(ex, user, () -> profilePage(ex, user)); // εβδ. 5
                    case "/version" -> sendText(ex, Version.current().details());                  // εβδ. 6
                    case "/health" -> sendText(ex, health());                                      // εβδ. 6 (Docker)
                    default -> send(ex, 404, HtmlPage.page("Δεν βρέθηκε", user, null,
                            "<div class=\"card\">Η σελίδα δεν υπάρχει. <a href=\"/\">Αρχική</a></div>"));
                }
            }
        } catch (RuntimeException e) {
// ένα λάθος σε ένα αίτημα δεν πρέπει να ρίξει όλο τον server
            send(ex, 500, HtmlPage.page("Σφάλμα", null, "Σφάλμα: " + e.getMessage(), "<a href=\"/\">Αρχική</a>"));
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
        String sid = HexFormat.of().formatHex(bytes); // τυχαίο, δεν μαντεύεται
        loggedIn.put(sid, user.getUsername());
// HttpOnly: το JavaScript δεν διαβάζει το cookie. SameSite=Lax: άλλο site δεν στέλνει φόρμες με τοcookie μας.
        ex.getResponseHeaders().add("Set-Cookie", "SID=" + sid + "; Path=/; HttpOnly; SameSite=Lax");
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
            redirect(ex, "/?msg=" + enc("Η ομάδα δημιουργήθηκε. Κωδικός πρόσκλησης: " +
                    team.getInviteCode()));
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
    /** Αποχώρηση από ομάδα (εβδ. 5). */
    private void leaveTeam(HttpExchange ex, String user, FormData form) throws IOException {
        try {
            String msg = teamService.leaveTeam(form.get("code"), user);
            store.save(data);
            redirect(ex, "/?msg=" + enc(msg));
        } catch (IllegalArgumentException | IllegalStateException e) {
            redirect(ex, "/?msg=" + enc(e.getMessage()));
        }
    }
    // ---------------- Παιχνίδι ----------------
    private void answer(HttpExchange ex, String user, FormData form) throws IOException {
        Team team = data.getTeams().get(form.get("team"));
        Mission mission = missions.get(form.get("mission"));
        String back = "/play?team=" + enc(form.get("team")) + "&mission=" + enc(form.get("mission"));
        if (team == null || mission == null || !team.isMember(user)) {
            redirect(ex, "/?msg=" + enc("Δεν έχεις πρόσβαση σε αυτή την αποστολή."));
            return;
        }
        GameSession session = gameService.startOrResume(team, mission, user);
        String answer = form.get("answer");
        if (!form.get("part").isEmpty()) {
            answer = form.get("part") + " " + answer; // γρίφος συνεργασίας: "1 Shelley"
        }
        AnswerResult result = gameService.answer(session, mission, form.get("puzzle"), user, answer);
        store.save(data);
        String msg = result.getMessage();
        Puzzle puzzle = mission.getPuzzle(form.get("puzzle"));
        if (result.getOutcome() == AnswerResult.Outcome.SOLVED && puzzle.getRewardEvidence() != null) {
            msg += " Νέο στοιχείο: " + mission.getEvidence(puzzle.getRewardEvidence()).getTitle();
        }
        redirect(ex, back + "&msg=" + enc(msg));
    }
    // ---------------- Υποδείξεις και επανεκκίνηση (εβδ. 4) ----------------
    private void hint(HttpExchange ex, String user, FormData form) throws IOException {
        Team team = data.getTeams().get(form.get("team"));
        Mission mission = missions.get(form.get("mission"));
        String back = "/play?team=" + enc(form.get("team")) + "&mission=" + enc(form.get("mission"));
        if (team == null || mission == null || !team.isMember(user)) {
            redirect(ex, "/?msg=" + enc("Δεν έχεις πρόσβαση σε αυτή την αποστολή."));
            return;
        }
        GameSession session = gameService.startOrResume(team, mission, user);
        String msg = gameService.useHint(session, mission, form.get("puzzle"));
        store.save(data);
        redirect(ex, back + "&msg=" + enc(msg));
    }
    private void restart(HttpExchange ex, String user, FormData form) throws IOException {
        Team team = data.getTeams().get(form.get("team"));
        Mission mission = missions.get(form.get("mission"));
        String back = "/play?team=" + enc(form.get("team")) + "&mission=" + enc(form.get("mission"));
        if (team == null || mission == null || !team.isMember(user)) {
            redirect(ex, "/?msg=" + enc("Δεν έχεις πρόσβαση σε αυτή την αποστολή."));
            return;
        }
        try {
            gameService.restart(team, mission, user);
            store.save(data);
            redirect(ex, back + "&msg=" + enc("Η αποστολή ξεκίνησε από την αρχή."));
        } catch (IllegalStateException e) {
            redirect(ex, back + "&msg=" + enc(e.getMessage()));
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
<button>Σύνδεση</button></form></div>
<div class="card"><h2>Εγγραφή</h2>
<form method="post" action="/register">
<p><input name="username" placeholder="Όνομα (λατινικά, 3-30)" required></p>
<p><input name="password" type="password" placeholder="Κωδικός (6+)" required></p>
<button>Εγγραφή</button></form></div>
</div>
<p class="tag">Για να δοκιμάσεις δύο παίκτες στον ίδιο υπολογιστή, άνοιξε έναν δεύτερο browser
ή ένα παράθυρο ανώνυμης περιήγησης.</p>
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
                    .append("<p class=\"tag\">Κωδικός πρόσκλησης: <b>").append(HtmlPage.esc(t.getInviteCode()))
                    .append("</b> · μέλη: ").append(HtmlPage.esc(String.join(", ", t.getMembers())))
                    .append(" · δημιουργός: ").append(HtmlPage.esc(t.getOwner())).append("</p><ul>");
            for (Mission m : missions.all()) {
                GameSession s = data.getSessions().get(GameSession.key(t.getInviteCode(), m.getId()));
                String label = s == null ? "Έναρξη" : (s.isCompleted() ? "Ολοκληρώθηκε (δες)" : "Συνέχεια");
                sb.append("<li>").append(HtmlPage.esc(m.getTitle()))
                        .append(" <span class=\"tag\">(").append(HtmlPage.esc(m.getDifficulty())).append(")</span>")
                        .append(" – <a href=\"/play?team=")
                        .append(enc(t.getInviteCode())).append("&mission=").append(enc(m.getId())).append("\">")
                        .append(label).append("</a></li>");
            }
            sb.append("</ul>");
// εβδ. 5: αποχώρηση από την ομάδα, με ερώτηση «Σίγουρα;»
            sb.append("<form method=\"post\" action=\"/team/leave\" onsubmit=\"return confirm('Σίγουρα θέλεις να φύγεις από την ομάδα;')\">")
                    .append("<input type=\"hidden\" name=\"code\" value=\"").append(HtmlPage.esc(t.getInviteCode())).append("\">")
                    .append("<button class=\"small\">Αποχώρηση από την ομάδα</button></form>");
        }
        sb.append("</div>");
        sb.append("""
<div class="grid">
<div class="card"><h3>Νέα ομάδα</h3>
<form method="post" action="/team/create"><input name="name" placeholder="Όνομα ομάδας"
required>
<button>Δημιουργία</button></form></div>
<div class="card"><h3>Συμμετοχή με κωδικό</h3>
<form method="post" action="/team/join"><input name="code" placeholder="π.χ. DVQMAJ"
required>
<button>Συμμετοχή</button></form></div>
</div>
""");
        sb.append(searchForm());
        sb.append("<p><a href=\"/leaderboard\">🏆 Κατάταξη ομάδων</a> · <a href=\"/profile\">👤 Το προφίλ μου</a></p>"); // εβδ. 4, 5
        return HtmlPage.page("Αρχική", user, msg, sb.toString());
    }
    private void playPage(HttpExchange ex, String user, FormData query) throws IOException {
        Team team = data.getTeams().get(query.get("team"));
        Mission mission = missions.get(query.get("mission"));
        if (team == null || mission == null || !team.isMember(user)) {
            redirect(ex, "/?msg=" + enc("Δεν έχεις πρόσβαση σε αυτή την αποστολή."));
            return;
        }
        GameSession session = gameService.startOrResume(team, mission, user);
        store.save(data);
        StringBuilder sb = new StringBuilder();
        sb.append("<div class=\"card\"><h1>").append(HtmlPage.esc(mission.getTitle())).append("</h1><p>")
                .append(HtmlPage.esc(mission.getDescription())).append("</p><p class=\"tag\">Ομάδα: ")
                .append(HtmlPage.esc(team.getName())).append("</p>");
        if (session.isCompleted()) {
            sb.append("<h2>🎉 Η αποστολή ολοκληρώθηκε!</h2>");
        }
        sb.append("</div><div class=\"grid\"><div>");
// Γρίφοι ανά διαδρομή, και στο τέλος ο τελικός
        for (MissionPath p : mission.getPaths()) {
            sb.append("<h2>").append(HtmlPage.esc(p.getTitle())).append("</h2><p class=\"tag\">")
                    .append(HtmlPage.esc(p.getDescription())).append("</p>");
            for (Puzzle pz : mission.getPuzzles()) {
                if (p.getId().equals(pz.getPathId())) {
                    sb.append(puzzleCard(team, mission, session, pz));
                }
            }
        }
        sb.append("<h2>Τελικό βήμα</h2>");
        for (Puzzle pz : mission.getPuzzles()) {
            if (pz.getPathId() == null) {
                sb.append(puzzleCard(team, mission, session, pz));
            }
        }
        sb.append("</div><div>");
// Δεξιά στήλη: πρόοδος, ημερολόγιο, αναζήτηση
        sb.append("<div class=\"card\"><h3>Πρόοδος</h3><p>")
                .append(HtmlPage.esc(ProgressReport.of(session, mission).toString()).replace("\n", "<br>"))
                .append("</p></div>");
        sb.append("<div class=\"card\"><h3>Κοινό ημερολόγιο</h3>");
        if (session.getFoundEvidence().isEmpty()) {
            sb.append("<p class=\"tag\">Άδειο ακόμα.</p>");
        }
        for (FoundEvidence f : session.getFoundEvidence()) {
            Evidence ev = mission.getEvidence(f.getEvidenceId());
            sb.append("<p><b>").append(HtmlPage.esc(ev.getTitle())).append("</b>: ").append(HtmlPage.esc(ev.getText()))
                            .append(" <span class=\"tag\">(").append(HtmlPage.esc(f.getFoundBy())).append(")</span></p>");
        }
        sb.append("</div>").append(searchForm()).append("</div></div>");
        sb.append("<p><a href=\"\">↻ Ανανέωση</a> (για να δεις τι έκαναν τα άλλα μέλη) · <a href=\"/\">Αρχική</a>")
                .append(" · <a href=\"/leaderboard\">🏆 Κατάταξη</a></p>");
// εβδ. 4: επανεκκίνηση, μόνο για τον δημιουργό της ομάδας
        if (team.isOwner(user)) {
            sb.append("<form method=\"post\" action=\"/restart\" onsubmit=\"return confirm('Σίγουρα; Θα χαθεί η πρόοδος όλης της ομάδας.')\">")
                    .append("<input type=\"hidden\" name=\"team\" value=\"").append(HtmlPage.esc(team.getInviteCode())).append("\">")
                    .append("<input type=\"hidden\" name=\"mission\" value=\"").append(HtmlPage.esc(mission.getId())).append("\">")
                    .append("<button class=\"small\">Ξεκίνα την αποστολή από την αρχή</button></form>");
        }
        send(ex, 200, HtmlPage.page(mission.getTitle(), user, query.get("msg"), sb.toString()));
    }
    /** Η κάρτα ενός γρίφου: ανάλογα με την κατάσταση και τον τύπο του. */
    private String puzzleCard(Team team, Mission mission, GameSession session, Puzzle pz) {
        PuzzleStatus status = RuleEngine.status(pz, session);
        StringBuilder sb = new StringBuilder();
        sb.append("<div class=\"card ").append(status).append("\"><h3>").append(HtmlPage.esc(pz.getTitle()))
                .append("</h3><p class=\"tag\">").append(HtmlPage.esc(pz.typeName())).append("</p>");
        if (status == PuzzleStatus.SOLVED) {
            sb.append("<p>✓ Λύθηκε</p></div>");
            return sb.toString();
        }
        if (status == PuzzleStatus.LOCKED) {
// εβδ. 7–8: λείπουν στοιχεία ή/και γρίφοι που πρέπει να λυθούν πρώτα (DEPENDS)
            sb.append("<p> Κλειδωμένος</p><ul>");
            List<String> evidence = RuleEngine.missing(pz, session);
            if (!evidence.isEmpty()) {
                sb.append("<li>Λείπουν στοιχεία: ");
                for (int i = 0; i < evidence.size(); i++) {
                    sb.append(i > 0 ? ", " : "").append("<b>")
                            .append(HtmlPage.esc(mission.getEvidence(evidence.get(i)).getTitle())).append("</b>");
                }
                sb.append("</li>");
            }
            List<String> puzzles = RuleEngine.missingPuzzles(pz, session);
            if (!puzzles.isEmpty()) {
                sb.append("<li>Πρώτα λύστε: ");
                for (int i = 0; i < puzzles.size(); i++) {
                    Puzzle before = mission.getPuzzle(puzzles.get(i));
                    String path = before.getPathId() == null ? "" : " (" + mission.getPath(before.getPathId()).g etTitle() + ")";
                    sb.append(i > 0 ? ", " : "").append("<b>").append(HtmlPage.esc(before.getTitle())).append("< /b>")
                            .append(HtmlPage.esc(path));
                }
                sb.append("</li>");
            }
            sb.append("</ul></div>");
            return sb.toString();
        }

        sb.append("<p>").append(HtmlPage.esc(pz.getQuestion())).append("</p>");
        String hidden = "<input type=\"hidden\" name=\"team\" value=\"" + HtmlPage.esc(team.getInviteCode()) +
                "\">"
                + "<input type=\"hidden\" name=\"mission\" value=\"" + HtmlPage.esc(mission.getId()) + "\">"
                + "<input type=\"hidden\" name=\"puzzle\" value=\"" + HtmlPage.esc(pz.getId()) + "\">";
        if (pz instanceof SequencePuzzle seq) {
            sb.append("<p class=\"tag\">Σωστά βήματα μέχρι τώρα: ").append(session.getSequenceProgress(pz.getId()))
                            .append("/").append(seq.getSteps().size()).append(". Πάτα το επόμενο γεγονός:</p>");
            for (String option : pz.options()) {
                sb.append("<form method=\"post\" action=\"/answer\" style=\"display:inline\">").append(hidden)
                        .append("<input type=\"hidden\" name=\"answer\" value=\"").append(HtmlPage.esc(option)).append("\">")
                        .append("<button class=\"small\">").append(HtmlPage.esc(option)).append("</button></form>");
            }
        } else if (pz instanceof CollaborativePuzzle col) {
            Map<Integer, String> done = session.getContributions(pz.getId());
            sb.append("<ul>");
            for (int i = 1; i <= col.getParts().size(); i++) {
                String who = done.get(i);
                sb.append("<li>Κομμάτι ").append(i).append(": ")
                        .append(who == null ? "κενό" : "✓ από " + HtmlPage.esc(who)).append("</li>");
            }
            sb.append("</ul><form method=\"post\" action=\"/answer\">").append(hidden).append("<select name=\"part\">");
            for (int i = 1; i <= col.getParts().size(); i++) {
                sb.append("<option value=\"").append(i).append("\">Κομμάτι ").append(i).append("</option>");
            }
            sb.append("</select> <input name=\"answer\" placeholder=\"Τιμή\" required> <button>Στείλε</button> </form>");
        } else {
            sb.append("<form method=\"post\" action=\"/answer\">").append(hidden)
                    .append("<input name=\"answer\" placeholder=\"Απάντηση\" maxlength=\"200\" required> <button>Στείλε</button></form>");
        }
// εβδ. 4: υπόδειξη. Αν την έχει ήδη δει η ομάδα, φαίνεται, αλλιώς κουμπί.
        String hintText = mission.getHint(pz.getId());
        if (hintText != null && session.hasUsedHint(pz.getId())) {
            sb.append("<p class=\"tag\">💡 ").append(HtmlPage.esc(hintText)).append("</p>");
        } else if (hintText != null) {
            sb.append("<form method=\"post\" action=\"/hint\">").append(hidden)
                    .append("<button class=\"small\">💡 Υπόδειξη (+")
                    .append(ProgressReport.time(ProgressReport.HINT_PENALTY_SECONDS)).append(")</button></form>");
        }
        sb.append("</div>");
        return sb.toString();
    }
    /** Κατάταξη ομάδων για κάθε αποστολή (εβδ. 4). */
    private void leaderboardPage(HttpExchange ex, String user) throws IOException {
        StringBuilder sb = new StringBuilder("<h1>🏆 Κατάταξη</h1>");
        for (Mission m : missions.all()) {
            sb.append("<div class=\"card\"><h2>").append(HtmlPage.esc(m.getTitle())).append("</h2>");
            List<LeaderboardEntry> entries = Leaderboard.forMission(data, m);
            if (entries.isEmpty()) {
                sb.append("<p class=\"tag\">Καμία ομάδα δεν την έχει ολοκληρώσει ακόμα.</p></div>");
                continue;
            }
            sb.append("<table cellpadding=\"6\"><tr><th>#</th><th>Ομάδα</th><th>Χρόνος (με ποινές)</th> <th>Λάθη</th></tr>");
            int place = 1;
            for (LeaderboardEntry e : entries) {
                sb.append("<tr><td>").append(place++).append("</td> <td>").append(HtmlPage.esc(e.getTeamName()))
                                .append("</td><td>").append(e.getTimeText()).append("</td><td>").append(e.getWrongAnswers())
                                .append("</td></tr>");
            }
            sb.append("</table></div>");
        }
        sb.append("<p><a href=\"/\">Αρχική</a></p>");
        send(ex, 200, HtmlPage.page("Κατάταξη", user, null, sb.toString()));
    }
    /** «Το προφίλ μου» (εβδ. 5): στατιστικά από το PlayerStats. */
    private void profilePage(HttpExchange ex, String user) throws IOException {
        PlayerStats stats = PlayerStats.of(data, user);
        StringBuilder sb = new StringBuilder("<h1>👤 ").append(HtmlPage.esc(user)).append("</h1><div class=\"card\"><ul>");
        for (String line : stats.lines()) {
            sb.append("<li>").append(HtmlPage.esc(line)).append("</li>");
        }
        sb.append("</ul></div><p><a href=\"/\">Αρχική</a></p>");
        send(ex, 200, HtmlPage.page("Το προφίλ μου", user, null, sb.toString()));
    }
    private String searchForm() {
        return """
<div class="card"><h3>Αναζήτηση</h3>
<form method="get" action="/search">
<select name="type">
<option value="person">Πρόσωπο (Wikidata)</option>
<option value="book">Βιβλίο (Open Library)</option>
<option value="author">Βιβλίο → συγγραφέας (και οι δύο)</option>
</select>
<input name="q" placeholder="π.χ. Mary Shelley" required>
<button>Αναζήτηση</button></form></div>
""";
    }
    private void searchPage(HttpExchange ex, String user, FormData query) throws IOException {
        String q = query.get("q");
        StringBuilder sb = new StringBuilder("<div class=\"card\"><h2>Αποτελέσματα για «")
                .append(HtmlPage.esc(q)).append("»</h2>");
        try {
            List<String> lines = switch (query.get("type")) {
                case "book" -> searchService.books(q);
                case "author" -> searchService.authorOfBook(q);
                default -> searchService.person(q);
            };
            sb.append("<ul>");
            for (String line : lines) {
                sb.append("<li>").append(HtmlPage.esc(line)).append("</li>");
            }
            sb.append("</ul>");
        } catch (ExternalApiException e) {
            sb.append("<p>Η αναζήτηση απέτυχε: ").append(HtmlPage.esc(e.getMessage()))
                    .append(". Το παιχνίδι συνεχίζει κανονικά, δοκίμασε ξανά σε λίγο.</p>");
        }
        sb.append("<p><a href=\"javascript:history.back()\">← Πίσω</a></p></div>").append(searchForm());
        send(ex, 200, HtmlPage.page("Αναζήτηση", user, null, sb.toString()));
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
    /**
     * Απάντηση του /health (εβδ. 6): το καλεί το Docker (HEALTHCHECK) για να ξέρει ότι η εφαρμογή ζει.
     * Δεν χρειάζεται σύνδεση και δεν δείχνει κανένα προσωπικό στοιχείο: μόνο ότι ο server απαντά
     * και πόσες αποστολές φορτώθηκαν. Ξεκινά πάντα με «OK».
     */
    private String health() {
        return "OK\nαποστολές: " + missions.all().size() + "\nέκδοση: " + Version.current().getVersion() + "\n";
    }

    /** Απλό κείμενο (όχι σελίδα HTML), π.χ. για το /health και το /version (εβδ. 6). */
    private void sendText(HttpExchange ex, String text) throws IOException {
        byte[] bytes = text.getBytes(StandardCharsets.UTF_8);
        ex.getResponseHeaders().set("Content-Type", "text/plain; charset=UTF-8");
        ex.sendResponseHeaders(200, bytes.length);
        try (OutputStream out = ex.getResponseBody()) {
            out.write(bytes);
        }
    }
    private void redirect(HttpExchange ex, String location) throws IOException {
        ex.getResponseHeaders().set("Location", location);
        ex.sendResponseHeaders(303, -1); // 303 See Other: «πήγαινε σε αυτή τη σελίδα με GET»
    }
    private static String enc(String text) {
        return URLEncoder.encode(text, StandardCharsets.UTF_8);
    }
}
