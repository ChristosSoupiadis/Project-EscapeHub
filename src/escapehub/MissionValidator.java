
package escapehub;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Ελέγχει ότι μια αποστολή είναι σωστή πριν ξεκινήσει το πρόγραμμα.
 * Μαζεύει ΟΛΑ τα λάθη και τα δείχνει μαζί.
 */
public class MissionValidator {

    private MissionValidator() {
    }

    public static void validate(Mission m) {
        List<String> errors = new ArrayList<>();
        Set<String> ids = new HashSet<>();
        int finals = 0;

        if (m.getPaths().isEmpty()) {
            errors.add("δεν υπάρχει καμία διαδρομή");
        }

        for (Puzzle p : m.getPuzzles()) {
            String where = "γρίφος " + p.getId() + ": ";

            if (!ids.add(p.getId())) {
                errors.add(where + "διπλό id");
            }

            if (p.getPathId() != null
                    && m.getPath(p.getPathId()) == null) {
                errors.add(where + "άγνωστη διαδρομή " + p.getPathId());
            }

            for (String req : p.getRequires()) {
                if (m.getEvidence(req) == null) {
                    errors.add(where + "απαιτεί άγνωστο στοιχείο " + req);
                }
            }

            if (p.getRewardEvidence() != null
                    && m.getEvidence(p.getRewardEvidence()) == null) {
                errors.add(where + "δίνει άγνωστο στοιχείο "
                        + p.getRewardEvidence());
            }

            if (p.isFinalStep()) {
                finals++;
            }

            checkType(p, where, errors);
        }

        // εβδ. 5: δυσκολία μόνο από τις επιτρεπτές
        if (!Mission.DIFFICULTIES.contains(m.getDifficulty())) {
            errors.add("άγνωστη δυσκολία «" + m.getDifficulty()
                    + "» (επιτρέπονται: " + Mission.DIFFICULTIES + ")");
        }

        // εβδ. 4: κάθε υπόδειξη πρέπει να αφορά γρίφο που υπάρχει
        for (String puzzleId : m.getHintPuzzleIds()) {
            if (m.getPuzzle(puzzleId) == null) {
                errors.add("υπόδειξη για άγνωστο γρίφο " + puzzleId);
            }
        }

        if (finals != 1) {
            errors.add("πρέπει να υπάρχει ακριβώς ένας τελικός γρίφος "
                    + "(βρέθηκαν " + finals + ")");
        }
          // εβδ. 7–8: αλληλεξαρτώμενοι γρίφοι
        checkDependencies(m, errors);

        if (!errors.isEmpty()) {
            throw new IllegalStateException(
                    "Αποστολή " + m.getId() + ":\n - "
                            + String.join("\n - ", errors));
        }
    }

    /**
     * Εβδ. 7–8: έλεγχοι για τις εξαρτήσεις ανάμεσα στους γρίφους.
     * Πρώτα τα απλά λάθη (άγνωστος γρίφος, εξάρτηση από τον εαυτό του). Μόνο αν δεν υπάρχουν,
     * κοιτάμε όλη την αποστολή ως γράφο (MissionGraph): κύκλοι, στοιχεία που δεν δίνει κανείς,
     * γρίφοι που δεν ανοίγουν ποτέ. Έτσι ένα λάθος στο αρχείο φαίνεται με την εκκίνηση του προγράμματος
     * και όχι όταν μια ομάδα «κολλήσει» στη μέση της αποστολής.
     */
    private static void checkDependencies(Mission m, List<String> errors) {
        boolean simpleErrors = false;
        for (Puzzle p : m.getPuzzles()) {
            for (String other : p.getDependsOn()) {
                if (other.equals(p.getId())) {
                    errors.add("γρίφος " + p.getId() + ": εξαρτάται από τον εαυτό του");
                    simpleErrors = true;
                } else if (m.getPuzzle(other) == null) {
                    errors.add("γρίφος " + p.getId() + ": εξαρτάται από άγνωστο γρίφο " + other);
                    simpleErrors = true;
                } else if (m.getPuzzle(other).isFinalStep()) {
                    errors.add("γρίφος " + p.getId() + ": εξαρτάται από τον τελικό γρίφο " + other
                            + " (μετά τον τελικό η αποστολή έχει ήδη τελειώσει)");
                    simpleErrors = true;
                }
            }
        }
        if (simpleErrors || !errors.isEmpty()) {
            return; // ο γράφος έχει νόημα μόνο όταν όλα τα ids είναι σωστά
        }

        MissionGraph graph = new MissionGraph(m);
        for (String evidence : graph.evidenceNobodyGives()) {
            errors.add("το στοιχείο " + evidence + " το ζητά κάποιος γρίφος, αλλά δεν το δίνει κανένας");
        }
        List<String> cycle = graph.findCycle();
        if (!cycle.isEmpty()) {
            errors.add("κύκλος εξαρτήσεων: " + String.join(" → ", cycle) + " (κανένας από αυτούς δεν θα ανοίξει ποτέ)");
            return; // οι γρίφοι του κύκλου θα έβγαιναν και «δεν ανοίγουν ποτέ»: φτάνει ένα μήνυμα
        }
        for (String id : graph.unreachable()) {
            errors.add("γρίφος " + id + ": δεν ανοίγει ποτέ, όποια σειρά κι αν ακολουθήσει η ομάδα");
        }
    }

    /** Έλεγχοι που εξαρτώνται από τον τύπο του γρίφου. */
    private static void checkType(
            Puzzle p, String where, List<String> errors) {

        if (p instanceof ExternalDataPuzzle ext) {
            if (ext.getAcceptedAnswers().isEmpty()) {
                errors.add(where
                        + "δεν έχει αποδεκτές απαντήσεις (snapshot)");
            }

            if (!ext.getSource().equals("wikidata")
                    && !ext.getSource().equals("openlibrary")) {
                errors.add(where + "άγνωστη πηγή " + ext.getSource());
            }

        } else if (p instanceof TextPuzzle text) {
            if (text.getAcceptedAnswers().isEmpty()) {
                errors.add(where + "δεν έχει απάντηση");
            }

        } else if (p instanceof SequencePuzzle seq) {
            List<String> steps = seq.getSteps();

            if (steps.size() < 2) {
                errors.add(where + "χρειάζονται τουλάχιστον 2 βήματα");
            }

            List<String> sorted = new ArrayList<>(steps);
            Collections.sort(sorted);

            if (sorted.equals(steps)) {
                errors.add(where
                        + "η σωστή σειρά είναι ίδια με την αλφαβητική "
                        + "(ο γρίφος θα λυνόταν μόνος του)");
            }

        } else if (p instanceof CollaborativePuzzle col) {
            if (col.getRequiredContributors() < 2) {
                errors.add(where
                        + "η συνεργασία θέλει τουλάχιστον 2 μέλη");
            }

            if (col.getParts().size() < col.getRequiredContributors()) {
                errors.add(where
                        + "λιγότερα κομμάτια από τα απαιτούμενα μέλη");
            }
        }
    }
}
