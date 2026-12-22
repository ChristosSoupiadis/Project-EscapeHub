package escapehub;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

/**
 * Έλεγχοι για τους αλληλεξαρτώμενους γρίφους (εβδ. 7–8, Γ1).
 *
 * Μικρή αποστολή για τα tests, με δύο διαδρομές:
 * <pre>
 *   διαδρομή «a»:  a1 (δίνει key)  →  a2 (θέλει key)
 *   διαδρομή «b»:  b1               b2 (DEPENDS: a1)   ← εξάρτηση από ΑΛΛΗ διαδρομή
 *   τελικός:       last (DEPENDS: a2, b2)
 * </pre>
 * Ελέγχουμε τη φόρτωση από αρχείο (γραμμή DEPENDS), τον RuleEngine (LOCKED/AVAILABLE),
 * το μήνυμα για τον παίκτη και ότι ο GameService δεν αφήνει να λυθεί κλειδωμένος γρίφος.
 */
public class DependencyTests {

    private DependencyTests() {
    }

    public static void run() {
        System.out.println();
        System.out.println("Αλληλεξαρτώμενοι γρίφοι (DEPENDS, RuleEngine)");
        Mission m = load(SAMPLE);
        if (m == null) {
            return;
        }
        loading(m);
        rules(m);
        answers(m);
        realMissions();
    }

    /** Το αρχείο της μικρής αποστολής. Οι γραμμές DEPENDS μπαίνουν μετά τα PUZZLE. */
    private static final String SAMPLE = String.join("\n",
            "MISSION|deps|Εξαρτήσεις|Αποστολή για tests|60",
            "PATH|a|Διαδρομή Α|-",
            "PATH|b|Διαδρομή Β|-",
            "EVIDENCE|key|Κλειδί|-",
            "EVIDENCE|e-a2|Α2|-",
            "EVIDENCE|e-b2|Β2|-",
            "EVIDENCE|done|Τέλος|-",
            "PUZZLE|TEXT|a1|a|Πρώτος Α|1+1;|-|key|no|2|-",
            "PUZZLE|TEXT|a2|a|Δεύτερος Α|2+2;|key|e-a2|no|4|-",
            "PUZZLE|TEXT|b1|b|Πρώτος Β|3+3;|-|-|no|6|-",
            "PUZZLE|TEXT|b2|b|Δεύτερος Β|4+4;|-|e-b2|no|8|-",
            "PUZZLE|TEXT|last|-|Τελικός|5+5;|-|done|yes|10|-",
            "# εξάρτηση από άλλη διαδρομή, και τελικός που θέλει δύο γρίφους",
            "DEPENDS|b2|a1",
            "DEPENDS|last|a2, b2");

    /**
     * Γράφει το κείμενο σε προσωρινό αρχείο και το φορτώνει με τον πραγματικό MissionLoader.
     * Λάθη του αρχείου (IllegalStateException) περνούν στον καλούντα, ώστε να τα ελέγχει το throwsError.
     */
    static Mission load(String text) {
        try {
            Path file = Files.createTempFile("mission", ".txt");
            Files.writeString(file, text, StandardCharsets.UTF_8);
            try {
                return MissionLoader.loadFile(file);
            } finally {
                Files.deleteIfExists(file);
            }
        } catch (IOException e) {
            Check.isTrue("προσωρινό αρχείο αποστολής (" + e.getMessage() + ")", false);
            return null;
        }
    }

    private static void loading(Mission m) {
        Check.equal("το DEPENDS διαβάστηκε (b2 → a1)", List.of("a1"), m.getPuzzle("b2").getDependsOn());
        Check.equal("λίστα με κόμμα και κενά (last → a2, b2)", List.of("a2", "b2"), m.getPuzzle("last").getDependsOn());
        Check.equal("γρίφος χωρίς DEPENDS → κενή λίστα", List.of(), m.getPuzzle("a1").getDependsOn());
        Check.throwsError("DEPENDS πριν από το PUZZLE του γρίφου → λάθος με αριθμό γραμμής",
                () -> load("MISSION|x|X|-|60\nPATH|p|P|-\nDEPENDS|q1|q0\nPUZZLE|TEXT|q1|p|Τ|Ε;|-|-|yes|1|-"));
    }

    private static void rules(Mission m) {
        GameSession s = new GameSession("TEAM01", m.getId(), 0);
        Puzzle b2 = m.getPuzzle("b2");
        Check.equal("b2 κλειδωμένος στην αρχή (θέλει τον a1)", PuzzleStatus.LOCKED, RuleEngine.status(b2, s));
        Check.equal("missingPuzzles λέει ποιος λείπει", List.of("a1"), RuleEngine.missingPuzzles(b2, s));
        Check.equal("missing (στοιχεία) κενό για τον b2", List.of(), RuleEngine.missing(b2, s));
        Check.equal("μήνυμα για τον παίκτη με τον ΤΙΤΛΟ του γρίφου", "Πρώτα λύστε: [Πρώτος Α]", RuleEngine.lockReason(b2, s, m));

        s.markSolved("a1");
        s.addEvidence("key", "ann", 1);
        Check.equal("μόλις λυθεί ο a1, ο b2 ανοίγει", PuzzleStatus.AVAILABLE, RuleEngine.status(b2, s));
        Check.equal("ανοιχτός γρίφος → κενό μήνυμα κλειδώματος", "", RuleEngine.lockReason(b2, s, m));

        Puzzle last = m.getPuzzle("last");
        Check.equal("ο τελικός θέλει ακόμα a2 και b2", List.of("a2", "b2"), RuleEngine.missingPuzzles(last, s));
        s.markSolved("a2");
        Check.equal("λείπει μόνο ο b2", List.of("b2"), RuleEngine.missingPuzzles(last, s));
    }

    private static void answers(Mission m) {
        GameService game = new GameService(new AppData());
        GameSession s = new GameSession("TEAM01", m.getId(), 0);

        AnswerResult locked = game.answer(s, m, "b2", "ann", "8"); // σωστή απάντηση, αλλά ο a1 δεν έχει λυθεί
        Check.equal("σωστή απάντηση σε γρίφο με ανεκπλήρωτο DEPENDS → LOCKED", AnswerResult.Outcome.LOCKED, locked.getOutcome());
        Check.isTrue("το μήνυμα λέει ποιον γρίφο να λύσουν πρώτα", locked.getMessage().contains("Πρώτος Α"));
        Check.isTrue("ο b2 ΔΕΝ λύθηκε", !s.isSolved("b2"));
        Check.equal("το LOCKED δεν μετράει ως λάθος (καμία ποινή)", 0, s.getWrongAnswers());

        game.answer(s, m, "a1", "ann", "2");
        Check.equal("μετά τον a1, η ίδια απάντηση λύνει τον b2", AnswerResult.Outcome.SOLVED,
                game.answer(s, m, "b2", "bob", "8").getOutcome());

        // Όλη η αποστολή με σωστή σειρά (πρώτα η διαδρομή Β, για να φανεί ότι περιμένει την Α): πρέπει να ολοκληρώνεται
        GameSession full = new GameSession("TEAM02", m.getId(), 0);
        for (String id : List.of("b1", "b2", "a1", "a2", "b2", "last")) { // ο πρώτος b2 απορρίπτεται (LOCKED), ο δεύτερος λύνεται
            TextPuzzle p = (TextPuzzle) m.getPuzzle(id);
            game.answer(full, m, id, "ann", p.getAcceptedAnswers().get(0));
        }
        Check.isTrue("ολόκληρη η αποστολή ολοκληρώνεται όταν τηρηθούν οι εξαρτήσεις", full.isCompleted());
    }

    /** Οι πραγματικές αποστολές πρέπει να φορτώνουν χωρίς λάθη (και όσες έχουν γραμμές DEPENDS). */
    private static void realMissions() {
        int withDepends = 0;
        for (Mission mission : MissionLoader.loadFolder("missions")) {
            for (Puzzle p : mission.getPuzzles()) {
                if (!p.getDependsOn().isEmpty()) {
                    withDepends++;
                }
            }
        }
        // αν κάποιο DEPENDS ήταν λάθος, η loadFolder θα είχε πετάξει εξαίρεση (μετράει ως αποτυχία)
        Check.isTrue("οι αποστολές του φακέλου φορτώνουν (γρίφοι με DEPENDS: " + withDepends + ")", true);
    }
}
