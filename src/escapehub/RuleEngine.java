package escapehub;

import java.util.ArrayList;
import java.util.List;

/**
 * Όλοι οι κανόνες ξεκλειδώματος σε ένα σημείο (R3, R4):
 *  - λυμένος γρίφος → SOLVED
 *  - λείπει κάποιο απαιτούμενο στοιχείο → LOCKED
 *  - εβδ. 7–8: δεν έχει λυθεί κάποιος γρίφος από τον οποίο εξαρτάται → LOCKED
 *  - αλλιώς → AVAILABLE
 *
 * Η κατάσταση ΔΕΝ αποθηκεύεται πουθενά: υπολογίζεται κάθε φορά από τη συνεδρία.
 * Έτσι δεν μπορεί να «ξεσυγχρονιστεί» και κανείς δεν μπορεί να στείλει από τον browser
 * ότι ένας γρίφος είναι ανοιχτός. Ο server ρωτά πάντα εδώ.
 */
public class RuleEngine {

    private RuleEngine() {
        // μόνο static μέθοδοι
    }

    /**
     * Η κατάσταση ενός γρίφου για αυτή τη συνεδρία.
     *
     * @param puzzle  ο γρίφος
     * @param session η πρόοδος της ομάδας
     * @return SOLVED, LOCKED ή AVAILABLE
     */
    public static PuzzleStatus status(Puzzle puzzle, GameSession session) {
        if (session.isSolved(puzzle.getId())) {
            return PuzzleStatus.SOLVED;
        }
        if (!missing(puzzle, session).isEmpty() || !missingPuzzles(puzzle, session).isEmpty()) {
            return PuzzleStatus.LOCKED;
        }
        return PuzzleStatus.AVAILABLE;
    }

    /** Ποια στοιχεία λείπουν για να ανοίξει ο γρίφος (ids στοιχείων). */
    public static List<String> missing(Puzzle puzzle, GameSession session) {
        List<String> result = new ArrayList<>();
        for (String evidenceId : puzzle.getRequires()) {
            if (!session.hasEvidence(evidenceId)) {
                result.add(evidenceId);
            }
        }
        return result;
    }

    /**
     * Εβδ. 7–8: ποιοι γρίφοι πρέπει ακόμα να λυθούν πριν ανοίξει αυτός (ids γρίφων).
     * Κρατάμε ξεχωριστή μέθοδο από τη missing, γιατί εκείνη επιστρέφει ids ΣΤΟΙΧΕΙΩΝ
     * και ο υπάρχων κώδικας τα μετατρέπει σε τίτλους στοιχείων.
     */
    public static List<String> missingPuzzles(Puzzle puzzle, GameSession session) {
        List<String> result = new ArrayList<>();
        for (String puzzleId : puzzle.getDependsOn()) {
            if (!session.isSolved(puzzleId)) {
                result.add(puzzleId);
            }
        }
        return result;
    }

    /**
     * Εβδ. 7–8: γιατί είναι κλειδωμένος ένας γρίφος, σε μορφή που καταλαβαίνει ο παίκτης.
     * Τη χρησιμοποιούν ο GameService (μήνυμα απάντησης), ο WebServer (κάρτα γρίφου) και η Main (κονσόλα),
     * ώστε το κείμενο να είναι ίδιο παντού.
     * Παράδειγμα: «Λείπουν στοιχεία: [Συγγραφέας] · Πρώτα λύστε: [Η σειρά των γεγονότων]».
     *
     * @return κενό κείμενο αν ο γρίφος δεν είναι κλειδωμένος
     */
    public static String lockReason(Puzzle puzzle, GameSession session, Mission mission) {
        List<String> parts = new ArrayList<>();
        List<String> evidence = new ArrayList<>();
        for (String id : missing(puzzle, session)) {
            Evidence e = mission.getEvidence(id);
            evidence.add(e == null ? id : e.getTitle()); // ο validator εγγυάται ότι υπάρχει, αλλά δεν ρισκάρουμε NPE
        }
        if (!evidence.isEmpty()) {
            parts.add("Λείπουν στοιχεία: " + evidence);
        }
        List<String> puzzles = new ArrayList<>();
        for (String id : missingPuzzles(puzzle, session)) {
            Puzzle p = mission.getPuzzle(id);
            puzzles.add(p == null ? id : p.getTitle());
        }
        if (!puzzles.isEmpty()) {
            parts.add("Πρώτα λύστε: " + puzzles);
        }
        return String.join(" · ", parts);
    }
}
