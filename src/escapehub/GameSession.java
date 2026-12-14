package escapehub;

import java.io.Serializable;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Η κοινή κατάσταση μιας ομάδας σε μια αποστολή (R2, R4).
 * Όλα τα μέλη βλέπουν και αλλάζουν το ίδιο αντικείμενο.
 *
 * Εβδ. 6: οι μέθοδοι που διαβάζουν ή αλλάζουν λίστες/σύνολα είναι synchronized.
 * Έτσι, αν δύο παίκτες γράψουν την ίδια στιγμή στο κοινό ημερολόγιο (δύο νήματα),
 * δεν χάνεται καμία εγγραφή και δεν μπαίνει τίποτα δύο φορές (κρίσιμο σενάριο 5).
 */
public class GameSession implements Serializable {

    private static final long serialVersionUID = 1L;

    private final String teamCode;
    private final String missionId;
    private final long startedAt;
    private long completedAt = 0;          // 0 = δεν έχει ολοκληρωθεί
    private int wrongAnswers = 0;

    private final Set<String> solvedPuzzles = new HashSet<>();
    private final List<FoundEvidence> foundEvidence = new ArrayList<>();
    private final Map<String, Integer> sequenceProgress = new HashMap<>();
    private final Map<String, Map<Integer, String>> contributions = new HashMap<>();

    // ΝΕΟ (εβδ. 4). Όχι final και χωρίς «= new ...»: τα παλιά αποθηκευμένα αρχεία
    // δεν έχουν αυτό το πεδίο, οπότε μετά τη φόρτωση είναι null. Το φτιάχνει η usedHints().
    private Set<String> usedHints;

    public GameSession(String teamCode, String missionId, long startedAt) {
        this.teamCode = teamCode;
        this.missionId = missionId;
        this.startedAt = startedAt;
    }

    /** Το κλειδί με το οποίο αποθηκεύεται: μία συνεδρία ανά ομάδα και αποστολή. */
    public static String key(String teamCode, String missionId) {
        return teamCode + "/" + missionId;
    }

    // ---- γρίφοι ----
    public synchronized boolean isSolved(String puzzleId) {
        return solvedPuzzles.contains(puzzleId);
    }

    public synchronized void markSolved(String puzzleId) {
        solvedPuzzles.add(puzzleId);
    }

    public synchronized int getSolvedCount() {
        return solvedPuzzles.size();
    }

    // ---- στοιχεία (κοινό ημερολόγιο) ----
    public synchronized boolean hasEvidence(String evidenceId) {
        for (FoundEvidence f : foundEvidence) {
            if (f.getEvidenceId().equals(evidenceId)) {
                return true;
            }
        }
        return false;
    }

    /**
     * Προσθέτει στοιχείο μόνο αν δεν υπάρχει ήδη.
     * Επιστρέφει true αν προστέθηκε τώρα (εβδ. 6), false αν το είχε ήδη βρει κάποιος.
     * Ο έλεγχος και η προσθήκη γίνονται «μαζί» (synchronized), οπότε δύο παίκτες
     * που βρίσκουν το ίδιο στοιχείο ταυτόχρονα δεν το γράφουν δύο φορές.
     */
    public synchronized boolean addEvidence(String evidenceId, String foundBy, long time) {
        if (hasEvidence(evidenceId)) {
            return false;
        }
        foundEvidence.add(new FoundEvidence(evidenceId, foundBy, time));
        return true;
    }

    public synchronized List<FoundEvidence> getFoundEvidence() {
        return new ArrayList<>(foundEvidence);
    }

    // ---- γρίφος σειράς ----
    public synchronized int getSequenceProgress(String puzzleId) {
        return sequenceProgress.getOrDefault(puzzleId, 0);
    }

    public synchronized void setSequenceProgress(String puzzleId, int steps) {
        sequenceProgress.put(puzzleId, steps);
    }

    // ---- γρίφος συνεργασίας ----
    /** Επιστρέφει τον πραγματικό χάρτη (όχι αντίγραφο), ώστε ο γρίφος να προσθέτει συνεισφορές. */
    public synchronized Map<Integer, String> getContributions(String puzzleId) {
        return contributions.computeIfAbsent(puzzleId, k -> new HashMap<>());
    }

    // ---- υποδείξεις (εβδ. 4) ----
    private synchronized Set<String> usedHints() {
        if (usedHints == null) {
            usedHints = new HashSet<>();
        }
        return usedHints;
    }

    /** Καταγράφει ότι η ομάδα είδε την υπόδειξη. true μόνο την πρώτη φορά (τότε μετράει ποινή). */
    public synchronized boolean useHint(String puzzleId) {
        return usedHints().add(puzzleId);
    }

    public synchronized boolean hasUsedHint(String puzzleId) {
        return usedHints().contains(puzzleId);
    }

    public synchronized int getHintsUsed() {
        return usedHints().size();
    }

    // ---- για την αποθήκευση στη βάση (εβδ. 5): αντίγραφα, ώστε να μην αλλάζουν απ' έξω ----
    public synchronized Set<String> getSolvedPuzzles() {
        return new HashSet<>(solvedPuzzles);
    }

    public synchronized Map<String, Integer> getAllSequenceProgress() {
        return new HashMap<>(sequenceProgress);
    }

    public synchronized Map<String, Map<Integer, String>> getAllContributions() {
        Map<String, Map<Integer, String>> copy = new HashMap<>();
        for (Map.Entry<String, Map<Integer, String>> e : contributions.entrySet()) {
            copy.put(e.getKey(), new HashMap<>(e.getValue()));
        }
        return copy;
    }

    public synchronized Set<String> getUsedHints() {
        return new HashSet<>(usedHints());
    }

    // ---- λάθη και χρόνος ----
    public synchronized void addWrongAnswer() {
        wrongAnswers++;
    }

    public synchronized int getWrongAnswers() {
        return wrongAnswers;
    }

    public synchronized boolean isCompleted() {
        return completedAt != 0;
    }

    public synchronized void markCompleted(long time) {
        if (completedAt == 0) {   // ο χρόνος ολοκλήρωσης δεν αλλάζει μετά
            completedAt = time;
        }
    }

    public String getTeamCode() {
        return teamCode;
    }

    public String getMissionId() {
        return missionId;
    }

    public long getStartedAt() {
        return startedAt;
    }

    public synchronized long getCompletedAt() {

        return completedAt;
    }
}
