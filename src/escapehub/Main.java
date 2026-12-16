package escapehub;
import java.util.ArrayList;
import java.util.List;
import java.util.Scanner;
/**
 * Το σημείο εκκίνησης του προγράμματος (η μοναδική main).
 * Εδώ υπάρχει μόνο το μενού της κονσόλας: διαβάζει τι πληκτρολογεί ο χρήστης
 * και καλεί τις κλάσεις service. Η λογική του παιχνιδιού είναι στις άλλες κλάσεις.
 */
public class Main {
    private static final Scanner in = new Scanner(System.in);
    private static DataStore store;
    private static AppData data;
    private static MissionCatalog missions;
    private static UserService userService;
    private static TeamService teamService;
    private static GameService gameService;
    private static SearchService searchService;
    private static User currentUser = null;
    /** Οι ρυθμίσεις του server (εβδ. 6): τρόπος λειτουργίας, διεύθυνση, θύρα. */
    private static ServerConfig config;

    public static void main(String[] args) {
        // Εβδ. 6: ρυθμίσεις από τις μεταβλητές περιβάλλοντος (Docker) σε ένα σημείο
        config = ServerConfig.fromEnvironment(args);

        // Εβδ. 6: «--health» = έλεγχος υγείας για το Docker (HEALTHCHECK). Απαντά και τελειώνει αμέσως,
        // πριν φορτωθούν αποστολές και βάση, ώστε να είναι γρήγορος.
        if (List.of(args).contains("--health")) {
            System.exit(HealthCheck.run(config));
        }
        // Εβδ. 6: «--check-release v0.6.0» = έλεγχος πριν από release (SemVer + CHANGELOG), για το GitHub Actions
        int releaseArg = List.of(args).indexOf("--check-release");
        if (releaseArg >= 0) {
            System.exit(Version.checkRelease(releaseArg + 1 < args.length ? args[releaseArg + 1] : null));
        }

// 1. Φόρτωση αποστολών. Αν κάποιο αρχείο είναι λάθος, το πρόγραμμα σταματά εδώ.
        try {
            missions = new MissionCatalog(MissionLoader.loadFolder("missions"));
        } catch (IllegalStateException e) {
            System.out.println("Λάθος στα αρχεία αποστολών:\n" + e.getMessage());
            return;
        }
// 2. Φόρτωση αποθηκευμένων δεδομένων (χρήστες, ομάδες, συνεδρίες).
        store = new DataStore("data/escapehub.dat");
        data = store.load();
// 3. Δημιουργία των services.
        userService = new UserService(data);
        teamService = new TeamService(data);
        gameService = new GameService(data);
        HttpHelper http = new HttpHelper();
// εβδ. 6 (R7): αν το Wikidata ή το Open Library δεν απαντά, χρησιμοποιούνται οι αποθηκευμένες απαντήσεις
        SnapshotStore snapshots = SnapshotStore.loadFolder("snapshots");
        searchService = new SearchService(new WikidataClient(http, snapshots), new OpenLibraryClient(http, snapshots));
        System.out.println("=== " + Version.current().text() + " ==="); // εβδ. 6: ποια έκδοση τρέχει
        System.out.println("Φορτώθηκαν " + missions.all().size() + " αποστολές.");
        System.out.println("Αποθήκευση: " + store.describe()); // εβδ. 5: βάση MySQL ή αρχείο
        System.out.println("Αποθηκευμένες απαντήσεις APIs (snapshots): " + snapshots.size()); // εβδ. 6
        System.out.println("Server: " + config.describe()); // εβδ. 6
        for (String warning : config.getWarnings()) {
            System.out.println("Προσοχή: " + warning);
        }

        // 4. Εβδ. 6 (Docker): με «--web» ή ESCAPEHUB_MODE=web ξεκινά κατευθείαν ο server,
        //    χωρίς ερωτήσεις, γιατί μέσα στο container δεν υπάρχει κανείς να πληκτρολογήσει.
        if (config.isWebOnly()) {
            runWebServer(false);
            return;
        }

        // 5. Πώς θέλει να παίξει ο χρήστης;
        System.out.println();
        System.out.println("1. Παιχνίδι στον browser (" + config.browserUrl() + ")");
        System.out.println("2. Παιχνίδι στην κονσόλα");
        if (ask("Επιλογή").equals("1")) {
            runWebServer(true);
            return;
        }

        boolean running = true;
        while (running) {
            if (currentUser == null) {
                running = guestMenu();
            } else {
                userMenu();
            }
        }
        System.out.println("Αντίο!");
    }
    // ---------------- Browser ----------------
    /**
     * Ξεκινά τον web server.
     * @param interactive true από το μενού (σταματά με Enter), false στο Docker (τρέχει μέχρι να σταματήσει το container)
     */
    private static void runWebServer(boolean interactive) {
        WebServer web = new WebServer(data, store, missions, userService, teamService, gameService, searchService);
        try {
            web.start(config.getHost(), config.getPort());
        } catch (java.io.IOException e) {
            System.out.println("Δεν ξεκίνησε ο server: " + e.getMessage());
            System.out.println("Μήπως τρέχει ήδη το πρόγραμμα; Κλείσε το άλλο (κόκκινο τετράγωνο) και ξαναπροσπάθησε.");
            if (!interactive) {
                System.exit(1); // στο Docker: το container σταματά με σφάλμα, ώστε να φαίνεται
            }
            return;
        }
        System.out.println();
        System.out.println("Ο server τρέχει. Άνοιξε στον browser:  " + config.browserUrl());
        if (!interactive) {
            // Ο server συνεχίζει σε δικό του νήμα. Η main τελειώνει, το πρόγραμμα όχι.
            return;
        }
        System.out.println("Για δεύτερο παίκτη: άλλος browser ή παράθυρο ανώνυμης περιήγησης.");
        System.out.println("Πάτα Enter εδώ για να σταματήσει.");
        in.nextLine();
        System.exit(0);
    }
    // ---------------- Μενού χωρίς σύνδεση ----------------
    private static boolean guestMenu() {
        System.out.println();
        System.out.println("1. Εγγραφή");
        System.out.println("2. Σύνδεση");
        System.out.println("0. Έξοδος");
        String choice = ask("Επιλογή");
        try {
            switch (choice) {
                case "1" -> {
                    String username = ask("Όνομα χρήστη");
                    String password = ask("Κωδικός");
                    userService.register(username, password);
                    save();
                    System.out.println("Η εγγραφή έγινε. Τώρα κάνε σύνδεση.");
                }
                case "2" -> {
                    String username = ask("Όνομα χρήστη");
                    String password = ask("Κωδικός");
                    currentUser = userService.login(username, password);
                    if (currentUser == null) {
                        System.out.println("Λάθος όνομα ή κωδικός.");
                    } else {
                        System.out.println("Καλώς ήρθες, " + currentUser.getUsername() + "!");
                    }
                }
                case "0" -> {
                    return false;
                }
                default -> System.out.println("Άγνωστη επιλογή.");
            }
        } catch (IllegalArgumentException | IllegalStateException e) {
            System.out.println("Σφάλμα: " + e.getMessage());
        }
        return true;
    }
    // ---------------- Μενού συνδεδεμένου χρήστη ----------------
    private static void userMenu() {
        System.out.println();
        System.out.println("--- " + currentUser.getUsername() + " ---");
        System.out.println("1. Νέα ομάδα");
        System.out.println("2. Συμμετοχή σε ομάδα με κωδικό");
        System.out.println("3. Οι ομάδες μου");
        System.out.println("4. Παίξε αποστολή");
        System.out.println("5. Αναζήτηση σε Wikidata / Open Library");
        System.out.println("6. Κατάταξη ομάδων");
        System.out.println("7. Το προφίλ μου");
        System.out.println("8. Αποχώρηση από ομάδα");
        System.out.println("9. Αποσύνδεση (για να μπει άλλο μέλος)");
        String choice = ask("Επιλογή");
        try {
            switch (choice) {
                case "1" -> {
                    Team team = teamService.createTeam(ask("Όνομα ομάδας"), currentUser.getUsername());
                    save();
                    System.out.println("Η ομάδα δημιουργήθηκε. Κωδικός πρόσκλησης: " + team.getInviteCode());
                }
                case "2" -> {
                    Team team = teamService.joinTeam(ask("Κωδικός πρόσκλησης"), currentUser.getUsername());
                    save();
                    System.out.println("Μπήκες στην ομάδα " + team.getName() + ".");
                }
                case "3" -> showMyTeams();
                case "4" -> chooseAndPlay();
                case "5" -> searchMenu();
                case "6" -> showLeaderboard();
                case "7" -> showProfile(); // εβδ. 5
                case "8" -> leaveTeam(); // εβδ. 5
                case "9" -> {
                    currentUser = null;
                    System.out.println("Αποσυνδέθηκες.");
                }
                default -> System.out.println("Άγνωστη επιλογή.");
            }
        } catch (IllegalArgumentException | IllegalStateException e) {
            System.out.println("Σφάλμα: " + e.getMessage());
        }
    }
    private static void showMyTeams() {
        List<Team> teams = teamService.teamsOf(currentUser.getUsername());
        if (teams.isEmpty()) {
            System.out.println("Δεν είσαι σε καμία ομάδα.");
            return;
        }
        for (Team t : teams) {
            System.out.println("- " + t.getName() + " (κωδικός " + t.getInviteCode() + ") μέλη: " +
                    t.getMembers()
                    + ", δημιουργός: " + t.getOwner());
        }
    }
    private static void chooseAndPlay() {
        List<Team> teams = teamService.teamsOf(currentUser.getUsername());
        if (teams.isEmpty()) {
            System.out.println("Πρώτα φτιάξε ή μπες σε μια ομάδα.");
            return;
        }
        Team team = pick("Διάλεξε ομάδα", teams);
        List<Mission> all = missions.all();
        Mission mission = pick("Διάλεξε αποστολή", all);
        GameSession session = gameService.startOrResume(team, mission, currentUser.getUsername());
        save();
        playLoop(team, session, mission);
    }
    /** «Το προφίλ μου» (εβδ. 5). */
    private static void showProfile() {
        System.out.println("--- Προφίλ: " + currentUser.getUsername() + " ---");
        for (String line : PlayerStats.of(data, currentUser.getUsername()).lines()) {
            System.out.println(" " + line);
        }
    }
    /** Αποχώρηση από ομάδα (εβδ. 5). Οι εξαιρέσεις πιάνονται στο userMenu. */
    private static void leaveTeam() {
        List<Team> teams = teamService.teamsOf(currentUser.getUsername());
        if (teams.isEmpty()) {
            System.out.println("Δεν είσαι σε καμία ομάδα.");
            return;
        }
        Team team = pick("Από ποια ομάδα θέλεις να φύγεις", teams);
        if (ask("Σίγουρα; (ν/ο)").equalsIgnoreCase("ν")) {
            System.out.println(teamService.leaveTeam(team.getInviteCode(), currentUser.getUsername()));
            save();
        }
    }
    /** Κατάταξη ομάδων για κάθε αποστολή (εβδ. 4). */
    private static void showLeaderboard() {
        for (Mission m : missions.all()) {
            System.out.println("--- " + m.getTitle() + " ---");
            List<LeaderboardEntry> entries = Leaderboard.forMission(data, m);
            if (entries.isEmpty()) {
                System.out.println(" (καμία ομάδα δεν την έχει ολοκληρώσει ακόμα)");
            }
            for (int i = 0; i < entries.size(); i++) {
                System.out.println(" " + (i + 1) + ". " + entries.get(i));
            }
        }
    }
    // ---------------- Το παιχνίδι ----------------
    private static void playLoop(Team team, GameSession session, Mission mission) {
        while (true) {
            showBoard(session, mission);
            System.out.println("Γράψε τον αριθμό γρίφου για να απαντήσεις, Η = ημερολόγιο, Π = πρόοδος, Α = αναζήτηση,");
                    System.out.println("Υ = υπόδειξη (+2:00), Ρ = ξεκίνα από την αρχή, 0 = πίσω");
            String choice = ask("Επιλογή").toUpperCase();
            if (choice.equals("0")) {
                return;
            } else if (choice.equals("Υ") || choice.equals("Y")) {
                Puzzle puzzle = puzzleByNumber(mission, ask("Αριθμός γρίφου"));
                if (puzzle == null) {
                    System.out.println("Δεν υπάρχει τέτοιος γρίφος.");
                } else {
                    System.out.println(">> " + gameService.useHint(session, mission, puzzle.getId()));
                    save();
                }
            } else if (choice.equals("Ρ") || choice.equals("R")) {
                if (ask("Σίγουρα; Θα χαθεί η πρόοδος όλης της ομάδας (ν/ο)").equalsIgnoreCase("ν")) {
                    gameService.restart(team, mission, currentUser.getUsername()); // πετάει εξαίρεση αν δενείσαι δημιουργός
                    save();
                    System.out.println("Η αποστολή ξεκίνησε από την αρχή. Διάλεξέ την ξανά από το μενού (4).");
                    return;
                }
            } else if (choice.equals("Η") || choice.equals("H")) {
                showEvidence(session, mission);
            } else if (choice.equals("Π") || choice.equals("P")) {
                System.out.println(ProgressReport.of(session, mission));
            } else if (choice.equals("Α") || choice.equals("A")) {
                searchMenu();
            } else {
                Puzzle puzzle = puzzleByNumber(mission, choice);
                if (puzzle == null) {
                    System.out.println("Δεν υπάρχει τέτοιος γρίφος.");
                } else {
                    answerPuzzle(session, mission, puzzle);
                }
            }
        }
    }
    /** Δείχνει διαδρομές και γρίφους με την κατάστασή τους. */
    private static void showBoard(GameSession session, Mission mission) {
        System.out.println();
        System.out.println("##### " + mission.getTitle() + " #####");
        System.out.println(mission.getDescription());
        int number = 1;
        for (Puzzle p : mission.getPuzzles()) {
            PuzzleStatus status = RuleEngine.status(p, session);
            String where = p.getPathId() == null ? "Τελικό" : mission.getPath(p.getPathId()).getTitle();
            System.out.printf("%d. [%s] %-10s %s%n", number, statusSymbol(status), where, p.getTitle());
            if (status == PuzzleStatus.LOCKED) {
            // εβδ. 7–8: στοιχεία που λείπουν ή/και γρίφοι που πρέπει να λυθούν πρώτα
                System.out.println(" " + RuleEngine.lockReason(p, session, mission));
            }
            number++;
        }
        if (session.isCompleted()) {
            System.out.println("*** Η αποστολή ολοκληρώθηκε! ***");
        }
    }
    private static void answerPuzzle(GameSession session, Mission mission, Puzzle puzzle) {
        System.out.println();
        System.out.println(puzzle.getTitle() + " (" + puzzle.typeName() + ")");
        System.out.println(puzzle.getQuestion());
        String answer;
        if (puzzle instanceof SequencePuzzle seq) {
            System.out.println("Πρόοδος σειράς: " + session.getSequenceProgress(puzzle.getId()) + "/" +
                    seq.getSteps().size());
            List<String> options = puzzle.options();
            for (int i = 0; i < options.size(); i++) {
                System.out.println(" " + (i + 1) + ") " + options.get(i));
            }
            int n = askNumber("Ποιο είναι το επόμενο γεγονός", options.size());
            answer = options.get(n - 1);
        } else if (puzzle instanceof CollaborativePuzzle col) {
            System.out.println("Δίσκοι που έχουν γυρίσει: " +
                    session.getContributions(puzzle.getId()).keySet());
            int part = askNumber("Ποιον δίσκο γυρίζεις (1-" + col.getParts().size() + ")",
                    col.getParts().size());
            answer = part + " " + ask("Τιμή");
        } else {
            answer = ask("Απάντηση");
        }
        AnswerResult result = gameService.answer(session, mission, puzzle.getId(), currentUser.getUsername(),
                answer);
        save();
        System.out.println(">> " + result.getMessage());
        if (result.getOutcome() == AnswerResult.Outcome.SOLVED && puzzle.getRewardEvidence() != null) {
            Evidence ev = mission.getEvidence(puzzle.getRewardEvidence());
            System.out.println(">> Νέο στοιχείο στο ημερολόγιο: " + ev.getTitle() + " - " + ev.getText());
        }
    }
    private static void showEvidence(GameSession session, Mission mission) {
        System.out.println("--- Κοινό ημερολόγιο ομάδας ---");
        if (session.getFoundEvidence().isEmpty()) {
            System.out.println("(άδειο)");
        }
        for (FoundEvidence f : session.getFoundEvidence()) {
            Evidence ev = mission.getEvidence(f.getEvidenceId());
            System.out.println("- " + ev.getTitle() + ": " + ev.getText() + " [βρέθηκε από " + f.getFoundBy()
                    + "]");
        }
    }
    // ---------------- Αναζήτηση ----------------
    private static void searchMenu() {
        System.out.println("1. Αναζήτηση προσώπου στο Wikidata");
        System.out.println("2. Αναζήτηση βιβλίου στο Open Library");
        System.out.println("3. Βιβλίο → συγγραφέας → στοιχεία από Wikidata (και οι δύο πηγές)");
        String choice = ask("Επιλογή");
        try {
            List<String> lines = switch (choice) {
                case "1" -> searchService.person(ask("Όνομα"));
                case "2" -> searchService.books(ask("Τίτλος"));
                case "3" -> searchService.authorOfBook(ask("Τίτλος"));
                default -> List.of("Άγνωστη επιλογή.");
            };
            lines.forEach(line -> System.out.println(" " + line));
        } catch (ExternalApiException e) {
            System.out.println("Η αναζήτηση απέτυχε: " + e.getMessage());
            System.out.println("Το παιχνίδι συνεχίζει κανονικά. Δοκίμασε ξανά σε λίγο.");
        }
    }
    // ---------------- Βοηθητικές ----------------
    private static String ask(String prompt) {
        System.out.print(prompt + ": ");
        if (!in.hasNextLine()) {
            System.exit(0); // τέλος εισόδου
        }
        return in.nextLine().trim();
    }
    private static int askNumber(String prompt, int max) {
        while (true) {
            String text = ask(prompt);
            try {
                int n = Integer.parseInt(text);
                if (n >= 1 && n <= max) {
                    return n;
                }
            } catch (NumberFormatException ignored) {
// θα ξαναρωτήσουμε
            }
            System.out.println("Δώσε αριθμό από 1 έως " + max + ".");
        }
    }
    private static <T> T pick(String prompt, List<T> items) {
        for (int i = 0; i < items.size(); i++) {
            System.out.println((i + 1) + ". " + items.get(i));
        }
        return items.get(askNumber(prompt, items.size()) - 1);
    }
    private static Puzzle puzzleByNumber(Mission mission, String text) {
        try {
            int n = Integer.parseInt(text);
            if (n >= 1 && n <= mission.getPuzzles().size()) {
                return mission.getPuzzles().get(n - 1);
            }
        } catch (NumberFormatException ignored) {
// όχι αριθμός
        }
        return null;
    }
    private static String statusSymbol(PuzzleStatus status) {
        return switch (status) {
            case LOCKED -> "κλειδωμένος";
            case AVAILABLE -> "ανοιχτός ";
            case SOLVED -> "λύθηκε ";
        };
    }
    private static List<String> titlesOf(Mission mission, List<String> evidenceIds) {
        List<String> titles = new ArrayList<>();
        for (String id : evidenceIds) {
            titles.add(mission.getEvidence(id).getTitle());
        }
        return titles;
    }
    private static void save() {
        store.save(data);
    }
}
