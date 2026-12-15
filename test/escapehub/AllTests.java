package escapehub;
import java.util.List;
/**
 * Όλοι οι έλεγχοι του προγράμματος. ΔΕΝ είναι μέρος του παιχνιδιού:
 * είναι ξεχωριστό πρόγραμμα που ελέγχει ότι οι κλάσεις κάνουν αυτό που πρέπει.
 * Τρέχει στο IntelliJ (πράσινο ▶) και αυτόματα στο GitHub (CI) σε κάθε Pull Request.
 * Αν αποτύχει έστω ένας έλεγχος, τελειώνει με κωδικό 1, οπότε το CI βγάζει ✗.
 */
public class AllTests {
    public static void main(String[] args) {
        answers();
        rules();
        sequence();
        collaborative();
        progress();
        missionFiles();
        teams();
        users();
        hints(); // εβδ. 5 (Α1): έλεγχοι για τα νέα της εβδ. 4
        leaderboard();
        restart();
        StorageTests.run(); // εβδ. 5 (Α2): αποθήκευση και φόρτωση
                            // εβδ. 6: οι νέες κλάσεις tests. Κάθε μέλος φτιάχνει τη δική του κλάση με μέθοδο
                            // public static void run(). Αν η κλάση δεν έχει γίνει ακόμα merge, απλώς παραλείπεται,
                            // οπότε κανείς δεν χρειάζεται να αλλάξει αυτό το αρχείο (και δεν βγαίνουν conflicts).
        runIfPresent("escapehub.OrderTests"); // Β3: ίδια αποστολή με διαφορετικές σειρές (κρίσιμοσενάριο 2)
        runIfPresent("escapehub.ConcurrencyTests"); // Γ1: ταυτόχρονη ενημέρωση ημερολογίου (κρίσιμο σενάριο5)
        runIfPresent("escapehub.ApiFailureTests"); // Δ1: αποτυχία εξωτερικού API (κρίσιμο σενάριο 3)
        runIfPresent("escapehub.SecurityTests"); // Δ2: παράκαμψη κανόνων μέσω HTTP (κρίσιμο σενάριο 4)
        runIfPresent("escapehub.SnapshotTests"); // Α2: snapshots (R7)
        runIfPresent("escapehub.VersionTests"); // Γ3: έκδοση εφαρμογής
        runIfPresent("escapehub.DockerConfigTests"); // Γ2: ρυθμίσεις Docker, /health
        // εβδ. 7
        runIfPresent("escapehub.DependencyTests");   // Γ1: αλληλεξαρτώμενοι γρίφοι (DEPENDS)
        runIfPresent("escapehub.ValidatorTests");    // Γ2: κύκλοι και γρίφοι που δεν ανοίγουν ποτέ
        runIfPresent("escapehub.IntegrationTests");  // Γ3: ολόκληρη αποστολή μέσω HTTP, με αποθήκευση

        System.out.println(Check.summary());
        // εβδ. 6: πάντα System.exit, γιατί κάποια tests ξεκινούν server (π.χ. SecurityTests)
        // και χωρίς αυτό το πρόγραμμα δεν θα τελείωνε ποτέ (το CI θα «κρεμούσε»).
        System.exit(Check.failed() > 0 ? 1 : 0);
    }
    /**
     * Τρέχει τη μέθοδο run() μιας κλάσης tests, αν υπάρχει (εβδ. 6).
     * Αν η run() πετάξει εξαίρεση, μετράει ως αποτυχημένος έλεγχος.
     */
    private static void runIfPresent(String className) {
        Class<?> cls;
        try {
            cls = Class.forName(className);
        } catch (ClassNotFoundException e) {
            System.out.println();
            System.out.println("(" + className + ": δεν υπάρχει ακόμα, παραλείπεται)");
            return;
        }
        try {
            cls.getMethod("run").invoke(null);
        } catch (ReflectiveOperationException e) {
            Throwable cause = e.getCause() != null ? e.getCause() : e;
            Check.isTrue(className + " τελείωσε χωρίς εξαίρεση (" + cause + ")", false);
        }
    }

    // ---------------- Απαντήσεις ----------------
    private static void answers() {
        System.out.println("Απαντήσεις (AnswerNormalizer)");
        Check.equal("κεφαλαία, τόνοι και κενά", "γενευη", AnswerNormalizer.normalize(" ΓΕΝΕΎΗ "));
        Check.isTrue("διπλό κενό στη μέση", AnswerNormalizer.matches("Mary shelley", "Mary Shelley"));
        Check.isTrue("κενή απάντηση δεν ταιριάζει ποτέ", !AnswerNormalizer.matches("", ""));
        Check.isTrue("λάθος απάντηση", !AnswerNormalizer.matches("Byron", "Shelley"));
    }
// ---------------- Κανόνες ξεκλειδώματος ----------------
    /** Μικρή αποστολή για τα tests: γρίφος 1 δίνει το «κλειδί», ο τελικός το απαιτεί. */
    private static Mission smallMission() {
        Mission m = new Mission("test", "Δοκιμή", "Αποστολή για tests", 60);
        m.addPath(new MissionPath("p", "Διαδρομή", "-"));
        m.addEvidence(new Evidence("key", "Κλειδί", "Βρήκατε το κλειδί."));
        m.addEvidence(new Evidence("done", "Τέλος", "Τέλος αποστολής."));
        m.addPuzzle(new TextPuzzle("first", "p", "Πρώτος", "1+1;", List.of(), "key", false, List.of("2",
                "δύο")));
        m.addPuzzle(new TextPuzzle("last", null, "Τελικός", "Χρώμα;", List.of("key"), "done", true,
                List.of("κόκκινο")));
        return m;
    }
    private static void rules() {
        System.out.println("Κανόνες (RuleEngine, GameService)");
        Mission m = smallMission();
        GameService game = new GameService(new AppData());
        GameSession s = new GameSession("TEAM01", m.getId(), 0);
        Check.equal("τελικός κλειδωμένος στην αρχή", PuzzleStatus.LOCKED,
                RuleEngine.status(m.getPuzzle("last"), s));
        Check.equal("απάντηση σε κλειδωμένο → LOCKED", AnswerResult.Outcome.LOCKED,
                game.answer(s, m, "last", "ann", "κόκκινο").getOutcome());
        Check.equal("λάθος απάντηση → WRONG", AnswerResult.Outcome.WRONG,
                game.answer(s, m, "first", "ann", "3").getOutcome());
        Check.equal("το λάθος μετράει", 1, s.getWrongAnswers());
        Check.equal("σωστή απάντηση → SOLVED", AnswerResult.Outcome.SOLVED,
                game.answer(s, m, "first", "ann", "Δύο").getOutcome());
        Check.isTrue("η ομάδα πήρε το κλειδί", s.hasEvidence("key"));
        Check.equal("ο τελικός άνοιξε", PuzzleStatus.AVAILABLE, RuleEngine.status(m.getPuzzle("last"), s));
        Check.equal("ξανά απάντηση → ALREADY_SOLVED", AnswerResult.Outcome.ALREADY_SOLVED,
                game.answer(s, m, "first", "bob", "2").getOutcome());
        game.answer(s, m, "last", "bob", "κόκκινο");
        Check.isTrue("ο τελικός ολοκληρώνει την αποστολή", s.isCompleted());
    }
    // ---------------- Γρίφος σειράς ----------------
    private static void sequence() {
        System.out.println("Γρίφος σειράς (SequencePuzzle)");
        SequencePuzzle p = new SequencePuzzle("seq", "p", "Σειρά", "-", List.of(), null, false,
                List.of("Γ", "Α", "Β"));
        GameSession s = new GameSession("TEAM01", "test", 0);
        Check.equal("σωστό πρώτο βήμα → PARTIAL", AnswerResult.Outcome.PARTIAL, p.check(s, "ann",
                "Γ").getOutcome());
        Check.equal("λάθος βήμα → WRONG", AnswerResult.Outcome.WRONG, p.check(s, "ann", "Β").getOutcome());
        Check.equal("μετά το λάθος, η σειρά ξεκινά από την αρχή", 0, s.getSequenceProgress("seq"));
        p.check(s, "ann", "Γ");
        p.check(s, "bob", "Α");
        Check.equal("όλα τα βήματα → SOLVED", AnswerResult.Outcome.SOLVED, p.check(s, "ann",
                "Β").getOutcome());
        Check.isTrue("οι επιλογές δεν δείχνουν τη σωστή σειρά", !p.options().equals(p.getSteps()));
    }
    // ---------------- Γρίφος συνεργασίας ----------------
    private static void collaborative() {
        System.out.println("Γρίφος συνεργασίας (CollaborativePuzzle)");
        CollaborativePuzzle p = new CollaborativePuzzle("col", null, "Δίσκοι", "-", List.of(), null, true,
                List.of("Shelley", "1816"), 2);
        GameSession s = new GameSession("TEAM01", "test", 0);
        Check.equal("πρώτο κομμάτι → PARTIAL", AnswerResult.Outcome.PARTIAL, p.check(s, "ann", "1 shelley").getOutcome());
                Check.equal("ίδιο μέλος δεύτερη φορά → PARTIAL (όχι λύση)", AnswerResult.Outcome.PARTIAL, p.check(s, "ann", "2 1816").getOutcome());
        Check.equal("λάθος τιμή → WRONG", AnswerResult.Outcome.WRONG, p.check(s, "bob", "2 1817").getOutcome());
                Check.equal("άλλο μέλος, σωστή τιμή → SOLVED", AnswerResult.Outcome.SOLVED,
                        p.check(s, "bob", "2 1816").getOutcome());
    }
    // ---------------- Πρόοδος ----------------
    private static void progress() {
        System.out.println("Πρόοδος (ProgressReport)");
        Mission m = smallMission(); // ποινή 60 δευτ. ανά λάθος
        GameSession s = new GameSession("TEAM01", m.getId(), 0);
        s.addWrongAnswer();
        s.addWrongAnswer();
        s.markSolved("first");
        ProgressReport r = ProgressReport.calculate(s, m, 90_000); // «τώρα» = 90 δευτερόλεπτα μετά
        Check.equal("ποσοστό 1 στους 2", 50, r.getPercent());
        Check.equal("ποινή 2 λάθη × 60", 120L, r.getPenaltySeconds());
        Check.equal("σύνολο 90 + 120", 210L, r.getTotalSeconds());
    }
    // ---------------- Αρχεία αποστολών ----------------
    private static void missionFiles() {
        System.out.println("Αρχεία αποστολών (MissionLoader, MissionValidator)");
        List<Mission> all = MissionLoader.loadFolder("missions");
        Check.isTrue("φορτώθηκαν τουλάχιστον 2 αποστολές", all.size() >= 2);
        for (Mission m : all) {
            Check.isTrue(m.getId() + ": έχει τελικό γρίφο", m.getFinalPuzzle() != null);
        }
        Mission bad = new Mission("bad", "Λάθος", "-", 10);
        bad.addPath(new MissionPath("p", "Π", "-"));
        bad.addPuzzle(new TextPuzzle("x", "p", "Χ", "-", List.of("δεν-υπάρχει"), null, false, List.of("a")));
        Check.throwsError("ο validator βρίσκει άγνωστο στοιχείο και τελικό που λείπει", () ->
                MissionValidator.validate(bad));
    }
    // ---------------- Ομάδες ----------------
    private static void teams() {
        System.out.println("Ομάδες (TeamService)");
        TeamService service = new TeamService(new AppData());
        Team t = service.createTeam("Οι Ρομαντικοί", "ann");
        Check.equal("κωδικός 6 χαρακτήρων", 6, t.getInviteCode().length());
        service.joinTeam(t.getInviteCode().toLowerCase(), "bob");
        Check.isTrue("συμμετοχή και με μικρά γράμματα", t.isMember("bob"));
        Check.throwsError("δεύτερη συμμετοχή απορρίπτεται", () -> service.joinTeam(t.getInviteCode(), "bob"));
        Check.throwsError("άγνωστος κωδικός απορρίπτεται", () -> service.joinTeam("ZZZZZZ", "carl"));
    }
    // ---------------- Χρήστες ----------------
    private static void users() {
        System.out.println("Χρήστες (UserService)");
        UserService service = new UserService(new AppData());
        service.register("ann", "secret1");
        Check.isTrue("σωστός κωδικός → σύνδεση", service.login("ann", "secret1") != null);
        Check.isTrue("λάθος κωδικός → null", service.login("ann", "wrong12") == null);
        Check.throwsError("διπλή εγγραφή απορρίπτεται", () -> service.register("ann", "other12"));
    }
    // ---------------- Υποδείξεις (εβδ. 4) ----------------
    private static void hints() {
        System.out.println("Υποδείξεις (GameService.useHint, ProgressReport)");
        Mission m = smallMission();
        m.addHint("first", "Είναι ζυγός αριθμός.");
        GameService game = new GameService(new AppData());
        GameSession s = new GameSession("TEAM01", m.getId(), 0);
        Check.isTrue("πρώτη φορά: μήνυμα με ποινή", game.useHint(s, m, "first").contains("+2:00"));
        Check.isTrue("δεύτερη φορά: χωρίς ποινή", !game.useHint(s, m, "first").contains("+2:00"));
        Check.equal("μετράει μία υπόδειξη", 1, s.getHintsUsed());
        Check.equal("ποινή 120 δευτ. για την υπόδειξη", 120L, ProgressReport.calculate(s, m,
                0).getPenaltySeconds());
        Check.isTrue("κλειδωμένος γρίφος: όχι υπόδειξη", game.useHint(s, m, "last").startsWith("Αυτός")
                || game.useHint(s, m, "last").startsWith("Πρώτα"));
        Check.equal("ο κλειδωμένος δεν πρόσθεσε ποινή", 1, s.getHintsUsed());
    }
    // ---------------- Κατάταξη (εβδ. 4) ----------------
    private static void leaderboard() {
        System.out.println("Κατάταξη (Leaderboard)");
        Mission m = smallMission();
        AppData data = new AppData();
        data.getTeams().put("FAST01", new Team("Γρήγοροι", "FAST01", "ann"));
        data.getTeams().put("SLOW01", new Team("Αργοί", "SLOW01", "bob"));
        GameSession slow = new GameSession("SLOW01", m.getId(), 0);
        slow.markCompleted(300_000); // 5 λεπτά
        GameSession fast = new GameSession("FAST01", m.getId(), 0);
        fast.markCompleted(60_000); // 1 λεπτό
        GameSession unfinished = new GameSession("TEAM99", m.getId(), 0);
        data.getSessions().put(GameSession.key("SLOW01", m.getId()), slow);
        data.getSessions().put(GameSession.key("FAST01", m.getId()), fast);
        data.getSessions().put(GameSession.key("TEAM99", m.getId()), unfinished);
        List<LeaderboardEntry> list = Leaderboard.forMission(data, m);
        Check.equal("μόνο οι 2 που τελείωσαν", 2, list.size());
        Check.equal("πρώτη η γρηγορότερη", "Γρήγοροι", list.get(0).getTeamName());
        Check.equal("χρόνος ως λεπτά:δευτ.", "1:00", list.get(0).getTimeText());
    }
    // ---------------- Επανεκκίνηση (εβδ. 4) ----------------
    private static void restart() {
        System.out.println("Επανεκκίνηση (GameService.restart)");
        Mission m = smallMission();
        AppData data = new AppData();
        Team t = new Team("Ομάδα", "TEAM01", "ann");
        t.addMember("bob");
        data.getTeams().put("TEAM01", t);
        GameService game = new GameService(data);
        game.startOrResume(t, m, "ann");
        Check.throwsError("μέλος που δεν είναι δημιουργός δεν μπορεί", () -> game.restart(t, m, "bob"));
        Check.equal("η συνεδρία έμεινε", 1, data.getSessions().size());
        game.restart(t, m, "ann");
        Check.equal("ο δημιουργός τη σβήνει", 0, data.getSessions().size());
    }
}
