package escapehub;
import java.util.ArrayList;
import java.util.List;
/**
 * Βασική (abstract) κλάση για όλους τους γρίφους.
 * Κάθε τύπος γρίφου είναι υποκλάση και υλοποιεί με τον δικό του τρόπο τη μέθοδο check (πολυμορφισμός).
 */
public abstract class Puzzle {
    private final String id;
    private final String pathId; // null για τον τελικό γρίφο
    private final String title;
    private final String question;

    private final List<String> requires; // ποια στοιχεία πρέπει να έχει η ομάδα
    private final String rewardEvidence; // ποιο στοιχείο παίρνει όταν τον λύσει
    private final boolean finalStep;

    /**
     * Εβδ. 7 (αλληλεξαρτώμενοι γρίφοι): ποιοι ΑΛΛΟΙ γρίφοι πρέπει να έχουν λυθεί πριν ανοίξει αυτός.
     * Διαφορά από το requires: το requires ζητά στοιχεία (που μπορεί να τα δίνουν διάφοροι γρίφοι),
     * ενώ εδώ ζητάμε συγκεκριμένους γρίφους, ακόμα και από άλλη διαδρομή.
     * Δεν είναι final στον constructor, γιατί οι εξαρτήσεις διαβάζονται από ξεχωριστές γραμμές DEPENDS
     * του αρχείου αποστολής, ΑΦΟΥ έχουν φτιαχτεί όλοι οι γρίφοι. Έτσι δεν αλλάζει κανένας constructor.
     */

    private final List<String> dependsOn = new ArrayList<>();
    protected Puzzle(String id, String pathId, String title, String question,
                     List<String> requires, String rewardEvidence, boolean finalStep) {
        this.id = id;
        this.pathId = pathId;
        this.title = title;
        this.question = question;
        this.requires = new ArrayList<>(requires);
        this.rewardEvidence = rewardEvidence;
        this.finalStep = finalStep;
    }

    /**
     * Ελέγχει μια απάντηση. Κάθε υποκλάση έχει τη δική της λογική.
     */
    public abstract AnswerResult check(GameSession session, String username, String answer);

    /**
     * Όνομα του τύπου για εμφάνιση στον χρήστη.
     */
    public abstract String typeName();

    /**
     * Επιλογές προς εμφάνιση (μόνο ο γρίφος σειράς έχει).
     */
    public List<String> options() {
        return new ArrayList<>();
    }

    public String getId() {
        return id;
    }

    public String getPathId() {
        return pathId;
    }

    public String getTitle() {
        return title;
    }

    public String getQuestion() {
        return question;
    }

    public List<String> getRequires() {
        return new ArrayList<>(requires);
    }

    public String getRewardEvidence() {
        return rewardEvidence;
    }

    public boolean isFinalStep() {
        return finalStep;
    }

    /**
     * Προσθέτει έναν γρίφο που πρέπει να λυθεί πρώτα (εβδ. 7–8).
     * Την καλεί μόνο ο MissionLoader όταν διαβάζει μια γραμμή DEPENDS. Διπλές εξαρτήσεις αγνοούνται.
     *
     * @param puzzleId το id του γρίφου που πρέπει να λυθεί πρώτα
     */
    public void addDependency(String puzzleId) {
        if (!dependsOn.contains(puzzleId)) {
            dependsOn.add(puzzleId);
        }
    }

    /** Οι γρίφοι που πρέπει να λυθούν πρώτα (αντίγραφο, ώστε να μην αλλάζει απ' έξω). Κενή λίστα = καμία εξάρτηση. */
    public List<String> getDependsOn() {
        return new ArrayList<>(dependsOn);
    }
}
