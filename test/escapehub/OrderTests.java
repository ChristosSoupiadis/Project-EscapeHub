package escapehub;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
/**
 * Κρίσιμο σενάριο 2 της εκφώνησης (εβδ. 6, Β3): η ΙΔΙΑ αποστολή ολοκληρώνεται με διαφορετικές σειρές.
 * Για κάθε αποστολή του φακέλου missions/ παίζουμε ολόκληρο το παιχνίδι τρεις φορές, με δύο παίκτες:
 *  1. διαδρομές με τη σειρά του αρχείου (π.χ. Α → Β → Γ)
 *  2. διαδρομές ανάποδα (Γ → Β → Α)
 *  3. «ανακατεμένα»: ένας γρίφος από κάθε διαδρομή εναλλάξ
 * Κάθε φορά η αποστολή πρέπει να ολοκληρώνεται, με όλους τους γρίφους λυμένους.
 */
public class OrderTests {
    private OrderTests() {

    }

    public static void run() {
        System.out.println();
        System.out.println("Ολοκλήρωση με διαφορετικές σειρές (GameService, RuleEngine)");
        for (Mission m : MissionLoader.loadFolder("missions")) {
            List<String> paths = new ArrayList<>();
            for (MissionPath p : m.getPaths()) {
                paths.add(p.getId());
            }
            List<String> reversed = new ArrayList<>(paths);
            Collections.reverse(reversed);
            GameSession first = play(m, paths, false);
            GameSession second = play(m, reversed, false);
            GameSession mixed = play(m, paths, true);
            Check.isTrue(m.getId() + ": ολοκληρώνεται με σειρά " + paths, first.isCompleted());
            Check.isTrue(m.getId() + ": ολοκληρώνεται με σειρά " + reversed, second.isCompleted());
            Check.isTrue(m.getId() + ": ολοκληρώνεται με ανακατεμένη σειρά", mixed.isCompleted());
            Check.equal(m.getId() + ": λύθηκαν όλοι οι γρίφοι και στις τρεις", List.of(m.getPuzzles().size(),
                            m.getPuzzles().size(), m.getPuzzles().size()),
                    List.of(first.getSolvedCount(), second.getSolvedCount(), mixed.getSolvedCount()));
            Check.equal(m.getId() + ": καμία λάθος απάντηση (οι κανόνες δεν εξαρτώνται από τη σειρά)", 0,
                    first.getWrongAnswers() + second.getWrongAnswers() + mixed.getWrongAnswers());
        }
    }

    /**
     * Παίζει την αποστολή με αυτή τη σειρά διαδρομών και επιστρέφει τη συνεδρία.
     * mixed=false: τελειώνει μια διαδρομή πριν πάει στην επόμενη.
     * mixed=true: σε κάθε γύρο λύνει έναν μόνο ανοιχτό γρίφο από κάθε διαδρομή.
     */
    private static GameSession play(Mission m, List<String> pathOrder, boolean mixed) {
        GameService game = new GameService(new AppData());
        GameSession s = new GameSession("TEAM01", m.getId(), 0);
        boolean progress = true;
        int rounds = 0;
        while (progress && rounds++ < 100) { // όριο: αν κάτι δεν λύνεται, το test αποτυγχάνει αντί να «κολλήσει»
            progress = false;
            for (String path : pathOrder) {
                for (Puzzle p : m.getPuzzles()) {
                    if (path.equals(p.getPathId()) && RuleEngine.status(p, s) == PuzzleStatus.AVAILABLE) {
                        solve(game, s, m, p);
                        progress = true;
                        if (mixed) {
                            break; // ένας γρίφος από αυτή τη διαδρομή, μετά η επόμενη διαδρομή
                        }
                    }
                }
            }
        }
// ο τελικός γρίφος (και όσοι δεν ανήκουν σε διαδρομή)
        for (Puzzle p : m.getPuzzles()) {
            if (RuleEngine.status(p, s) == PuzzleStatus.AVAILABLE) {
                solve(game, s, m, p);
            }
        }
        return s;
    }

    /**
     * Δίνει τη σωστή απάντηση, ανάλογα με τον τύπο του γρίφου (δύο παίκτες: ann και bob).
     */
    private static void solve(GameService game, GameSession s, Mission m, Puzzle p) {
        if (p instanceof TextPuzzle text) { // και ExternalDataPuzzle (είναι TextPuzzle)
            game.answer(s, m, p.getId(), "ann", text.getAcceptedAnswers().get(0));
        } else if (p instanceof SequencePuzzle seq) {
            for (String step : seq.getSteps()) {
                game.answer(s, m, p.getId(), "bob", step);
            }
        } else if (p instanceof CollaborativePuzzle col) {
            List<String> parts = col.getParts();
            for (int i = 0; i < parts.size(); i++) {
// κάθε κομμάτι από διαφορετικό μέλος: ann, bob, μέλος3, ...
                String player = i == 0 ? "ann" : i == 1 ? "bob" : "member" + (i + 1);
                game.answer(s, m, p.getId(), player, (i + 1) + " " + parts.get(i));
            }
        }
    }
}
