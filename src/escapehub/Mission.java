
package escapehub;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Μια αποστολή, όπως διαβάστηκε από αρχείο κειμένου.
 * Περιέχει διαδρομές, στοιχεία (evidence), γρίφους,
 * (εβδ. 4) υποδείξεις και (εβδ. 5) δυσκολία.
 */
public class Mission {

    private final String id;
    private final String title;
    private final String description;
    private final int penaltySeconds;

    private final Map<String, MissionPath> paths = new LinkedHashMap<>();
    private final Map<String, Evidence> evidence = new LinkedHashMap<>();
    private final List<Puzzle> puzzles = new ArrayList<>();
    private final Map<String, String> hints = new HashMap<>();

    // εβδ. 5: Εύκολη / Μέτρια / Δύσκολη
    private String difficulty = "Μέτρια";

    /** Οι επιτρεπτές δυσκολίες (τις ελέγχει ο MissionValidator). */
    public static final List<String> DIFFICULTIES =
            List.of("Εύκολη", "Μέτρια", "Δύσκολη");

    public Mission(String id, String title, String description, int penaltySeconds) {
        this.id = id;
        this.title = title;
        this.description = description;
        this.penaltySeconds = penaltySeconds;
    }

    public void addPath(MissionPath path) {
        if (paths.containsKey(path.getId())) {
            throw new IllegalStateException("Διπλή διαδρομή: " + path.getId());
        }
        paths.put(path.getId(), path);
    }

    public void addEvidence(Evidence e) {
        if (evidence.containsKey(e.getId())) {
            throw new IllegalStateException("Διπλό στοιχείο: " + e.getId());
        }
        evidence.put(e.getId(), e);
    }

    public void addPuzzle(Puzzle p) {
        puzzles.add(p);
    }

    /** Μία υπόδειξη ανά γρίφο (εβδ. 4). */
    public void addHint(String puzzleId, String text) {
        if (hints.containsKey(puzzleId)) {
            throw new IllegalStateException("Διπλή υπόδειξη για τον γρίφο: " + puzzleId);
        }
        hints.put(puzzleId, text);
    }

    /** Το κείμενο της υπόδειξης ή null αν ο γρίφος δεν έχει. */
    public String getHint(String puzzleId) {
        return hints.get(puzzleId);
    }

    /** Για ποιους γρίφους υπάρχει υπόδειξη (το χρησιμοποιεί ο MissionValidator). */
    public List<String> getHintPuzzleIds() {
        return new ArrayList<>(hints.keySet());
    }

    public Puzzle getPuzzle(String puzzleId) {
        for (Puzzle p : puzzles) {
            if (p.getId().equals(puzzleId)) {
                return p;
            }
        }
        return null;
    }

    public Puzzle getFinalPuzzle() {
        for (Puzzle p : puzzles) {
            if (p.isFinalStep()) {
                return p;
            }
        }
        return null;
    }

    public MissionPath getPath(String pathId) {
        return paths.get(pathId);
    }

    public Evidence getEvidence(String evidenceId) {
        return evidence.get(evidenceId);
    }

    public String getId() {
        return id;
    }

    public String getTitle() {
        return title;
    }

    public String getDescription() {
        return description;
    }

    public int getPenaltySeconds() {
        return penaltySeconds;
    }

    public String getDifficulty() {
        return difficulty;
    }

    public void setDifficulty(String difficulty) {
        this.difficulty = difficulty;
    }

    public List<MissionPath> getPaths() {
        return new ArrayList<>(paths.values());
    }

    public List<Evidence> getAllEvidence() {
        return new ArrayList<>(evidence.values());
    }

    public List<Puzzle> getPuzzles() {
        return new ArrayList<>(puzzles);
    }

    @Override
    public String toString() {
        return title + " (" + difficulty + ", "
                + paths.size() + " διαδρομές, "
                + puzzles.size() + " γρίφοι)";
    }
}
