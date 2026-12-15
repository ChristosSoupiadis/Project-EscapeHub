package escapehub;

import java.util.List;

/**
 * Έλεγχοι για τον «χάρτη» της αποστολής (MissionGraph) και τους νέους ελέγχους του MissionValidator (εβδ. 7–8, Γ2).
 *
 * Κάθε test γράφει μια μικρή αποστολή με ΕΝΑ σκόπιμο λάθος και ελέγχει ότι ο validator το βρίσκει
 * με κατανοητό μήνυμα. Η ιδέα: ένα λάθος στο αρχείο αποστολής πρέπει να φαίνεται όταν ξεκινά το πρόγραμμα,
 * όχι όταν μια ομάδα «κολλήσει» στη μέση του παιχνιδιού.
 */
public class ValidatorTests {

    private ValidatorTests() {
    }

    /** Οι κοινές γραμμές όλων των δοκιμαστικών αποστολών: μία διαδρομή και τα στοιχεία. */
    private static final String HEAD = String.join("\n",
            "MISSION|v|Validator|Αποστολή για tests|60",
            "PATH|p|Διαδρομή|-",
            "EVIDENCE|e1|Ένα|-",
            "EVIDENCE|e2|Δύο|-",
            "EVIDENCE|done|Τέλος|-",
            "");

    public static void run() {
        System.out.println();
        System.out.println("Έλεγχος αποστολών: εξαρτήσεις, κύκλοι, γρίφοι που δεν ανοίγουν (MissionGraph, MissionValidator)");
        graphOfGoodMission();
        errors();
        realMissions();
    }

    /** Σωστή αποστολή: ο γράφος και η σειρά λύσης βγαίνουν όπως περιμένουμε. */
    private static void graphOfGoodMission() {
        Mission m = DependencyTests.load(HEAD + String.join("\n",
                "PUZZLE|TEXT|x|p|Χ|-|-|e1|no|1|-",
                "PUZZLE|TEXT|y|p|Υ|-|e1|e2|no|1|-",
                "PUZZLE|TEXT|z|p|Ζ|-|-|-|no|1|-",
                "PUZZLE|TEXT|fin|-|Τέλος|-|e2|done|yes|1|-",
                "DEPENDS|fin|z"));
        MissionGraph g = new MissionGraph(m);
        Check.equal("ο y χρειάζεται τον x (μέσω του στοιχείου e1)", List.of("x"), g.needsOf("y"));
        Check.equal("ο fin χρειάζεται z (DEPENDS) και y (στοιχείο e2)", List.of("z", "y"), g.needsOf("fin"));
        Check.equal("κανένας κύκλος", List.of(), g.findCycle());
        // ο x δίνει το e1 που ανοίγει αμέσως τον y (στον ίδιο γύρο), ο z δεν θέλει τίποτα, ο fin θέλει e2 και z
        Check.equal("σειρά λύσης: x, y, z, fin", List.of("x", "y", "z", "fin"), g.solveOrder());
        Check.equal("όλοι ανοίγουν κάποια στιγμή", List.of(), g.unreachable());
    }

    /** Κάθε αποστολή έχει ένα σκόπιμο λάθος. Ο validator πρέπει να το βρει με σωστό μήνυμα. */
    private static void errors() {
        expectError("εξάρτηση από τον εαυτό του", "εξαρτάται από τον εαυτό του",
                "PUZZLE|TEXT|x|p|Χ|-|-|-|no|1|-",
                "PUZZLE|TEXT|fin|-|Τέλος|-|-|done|yes|1|-",
                "DEPENDS|x|x");

        expectError("εξάρτηση από άγνωστο γρίφο", "άγνωστο γρίφο nope",
                "PUZZLE|TEXT|x|p|Χ|-|-|-|no|1|-",
                "PUZZLE|TEXT|fin|-|Τέλος|-|-|done|yes|1|-",
                "DEPENDS|x|nope");

        expectError("εξάρτηση από τον τελικό", "εξαρτάται από τον τελικό",
                "PUZZLE|TEXT|x|p|Χ|-|-|-|no|1|-",
                "PUZZLE|TEXT|fin|-|Τέλος|-|-|done|yes|1|-",
                "DEPENDS|x|fin");

        // a → b → a: κανένας δεν ανοίγει ποτέ
        expectError("κύκλος δύο γρίφων με DEPENDS", "κύκλος εξαρτήσεων: a → b → a",
                "PUZZLE|TEXT|a|p|Α|-|-|-|no|1|-",
                "PUZZLE|TEXT|b|p|Β|-|-|-|no|1|-",
                "PUZZLE|TEXT|fin|-|Τέλος|-|-|done|yes|1|-",
                "DEPENDS|a|b",
                "DEPENDS|b|a");

        // κύκλος «κρυμμένος» στα στοιχεία: ο a θέλει το e2 που το δίνει μόνο ο b, και ο b θέλει το e1 που το δίνει μόνο ο a
        expectError("κύκλος μέσω στοιχείων (χωρίς DEPENDS)", "κύκλος εξαρτήσεων",
                "PUZZLE|TEXT|a|p|Α|-|e2|e1|no|1|-",
                "PUZZLE|TEXT|b|p|Β|-|e1|e2|no|1|-",
                "PUZZLE|TEXT|fin|-|Τέλος|-|-|done|yes|1|-");

        // κύκλος που ανακατεύει DEPENDS και στοιχείο: a —DEPENDS→ b —θέλει e1 που δίνει μόνο ο→ a
        expectError("κύκλος με DEPENDS + στοιχείο", "κύκλος εξαρτήσεων",
                "PUZZLE|TEXT|a|p|Α|-|-|e1|no|1|-",
                "PUZZLE|TEXT|b|p|Β|-|e1|-|no|1|-",
                "PUZZLE|TEXT|fin|-|Τέλος|-|-|done|yes|1|-",
                "DEPENDS|a|b");

        expectError("στοιχείο που δεν το δίνει κανένας", "το στοιχείο e2 το ζητά κάποιος γρίφος, αλλά δεν το δίνει κανένας",
                "PUZZLE|TEXT|x|p|Χ|-|e2|-|no|1|-",
                "PUZZLE|TEXT|fin|-|Τέλος|-|-|done|yes|1|-");

        // Ο validator μαζεύει ΟΛΑ τα απλά λάθη μαζί, ώστε να τα διορθώσεις με μία ματιά
        String both = errorOf(HEAD + String.join("\n",
                "PUZZLE|TEXT|x|p|Χ|-|-|-|no|1|-",
                "PUZZLE|TEXT|y|p|Υ|-|-|-|no|1|-",
                "PUZZLE|TEXT|fin|-|Τέλος|-|-|done|yes|1|-",
                "DEPENDS|x|x",
                "DEPENDS|y|nope"));
        Check.isTrue("δύο λάθη → και τα δύο στο ίδιο μήνυμα", both.contains("τον εαυτό του") && both.contains("nope"));
    }

    /** Οι πραγματικές αποστολές: σωστές, και η σειρά του MissionGraph τις λύνει ολόκληρες. */
    private static void realMissions() {
        for (Mission m : MissionLoader.loadFolder("missions")) {
            MissionGraph g = new MissionGraph(m);
            Check.equal(m.getId() + ": όλοι οι γρίφοι ανοίγουν κάποια στιγμή", List.of(), g.unreachable());
            Check.equal(m.getId() + ": η σειρά λύσης περιέχει όλους τους γρίφους", m.getPuzzles().size(), g.solveOrder().size());
        }
    }

    // ---------------- βοηθητικά ----------------

    private static void expectError(String name, String expectedText, String... puzzleLines) {
        String message = errorOf(HEAD + String.join("\n", puzzleLines));
        if (!message.contains(expectedText)) {
            System.out.println("      περίμενα κείμενο: «" + expectedText + "»   βρήκα: «" + message + "»");
        }
        Check.isTrue(name + " → «" + expectedText + "»", message.contains(expectedText));
    }

    /** Το μήνυμα λάθους της φόρτωσης, ή "" αν η αποστολή φορτώθηκε χωρίς λάθος. */
    private static String errorOf(String missionText) {
        try {
            DependencyTests.load(missionText);
            return "";
        } catch (IllegalStateException e) {
            return e.getMessage();
        }
    }
}