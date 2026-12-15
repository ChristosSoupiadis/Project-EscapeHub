package escapehub;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Ο «χάρτης» μιας αποστολής ως γράφος (εβδ. 7–8): ποιος γρίφος χρειάζεται ποιον.
 *
 * Ένας γρίφος Χ χρειάζεται τον γρίφο Υ όταν:
 *  1. ο Χ έχει γραμμή DEPENDS με τον Υ (άμεση εξάρτηση), ή
 *  2. ο Χ απαιτεί ένα στοιχείο που το δίνει ΜΟΝΟ ο Υ (έμμεση εξάρτηση μέσω στοιχείου).
 *
 * Με αυτόν τον γράφο ο MissionValidator βρίσκει, ΠΡΙΝ ξεκινήσει το παιχνίδι, λάθη που αλλιώς
 * θα τα ανακάλυπτε ο παίκτης στη μέση της αποστολής:
 *  - κύκλους (ο Α περιμένει τον Β και ο Β τον Α → κανένας δεν ανοίγει ποτέ),
 *  - στοιχεία που δεν τα δίνει κανένας γρίφος,
 *  - γρίφους που δεν ανοίγουν ποτέ, όποια σειρά κι αν ακολουθήσει η ομάδα.
 * Δίνει επίσης μια σειρά με την οποία λύνεται όλη η αποστολή (τη χρησιμοποιούν τα tests).
 */
public class MissionGraph {

    private final Mission mission;

    /** Για κάθε στοιχείο: ποιοι γρίφοι το δίνουν ως ανταμοιβή. */
    private final Map<String, List<String>> givers = new HashMap<>();

    /** Για κάθε γρίφο: ποιους γρίφους χρειάζεται (άμεσα ή μέσω στοιχείου). Με σειρά, για σταθερά μηνύματα. */
    private final Map<String, List<String>> needs = new LinkedHashMap<>();

    public MissionGraph(Mission mission) {
        this.mission = mission;
        for (Puzzle p : mission.getPuzzles()) {
            if (p.getRewardEvidence() != null) {
                givers.computeIfAbsent(p.getRewardEvidence(), k -> new ArrayList<>()).add(p.getId());
            }
        }
        for (Puzzle p : mission.getPuzzles()) {
            List<String> list = new ArrayList<>(p.getDependsOn());
            for (String evidence : p.getRequires()) {
                List<String> from = givers.getOrDefault(evidence, List.of());
                // Μόνο αν ΕΝΑΣ γρίφος δίνει το στοιχείο είναι σίγουρη εξάρτηση.
                // Αν το δίνουν δύο, η ομάδα μπορεί να διαλέξει, οπότε δεν είναι κύκλος να εξαρτάται από τον έναν.
                if (from.size() == 1 && !list.contains(from.get(0))) {
                    list.add(from.get(0));
                }
            }
            needs.put(p.getId(), list);
        }
    }

    /** Οι γρίφοι που χρειάζεται άμεσα ο γρίφος (ids). */
    public List<String> needsOf(String puzzleId) {
        return new ArrayList<>(needs.getOrDefault(puzzleId, List.of()));
    }

    /** Στοιχεία που ζητά κάποιος γρίφος αλλά δεν τα δίνει κανένας (άρα δεν θα τα πάρει ποτέ η ομάδα). */
    public List<String> evidenceNobodyGives() {
        List<String> result = new ArrayList<>();
        for (Puzzle p : mission.getPuzzles()) {
            for (String evidence : p.getRequires()) {
                if (!givers.containsKey(evidence) && !result.contains(evidence)) {
                    result.add(evidence);
                }
            }
        }
        return result;
    }

    /**
     * Ψάχνει κύκλο με αναζήτηση κατά βάθος (DFS) και «χρώματα»:
     * ΛΕΥΚΟ = δεν τον επισκεφθήκαμε, ΓΚΡΙ = είμαστε μέσα του τώρα, ΜΑΥΡΟ = τελείωσε χωρίς κύκλο.
     * Αν φτάσουμε σε ΓΚΡΙ γρίφο, γυρίσαμε πίσω σε κάτι που ακόμα εξετάζουμε, άρα κύκλος.
     *
     * @return ο κύκλος ως λίστα, π.χ. [a, b, c, a], ή κενή λίστα αν δεν υπάρχει
     */
    public List<String> findCycle() {
        Map<String, Integer> color = new HashMap<>(); // 0 λευκό, 1 γκρι, 2 μαύρο
        List<String> stack = new ArrayList<>();
        for (String start : needs.keySet()) {
            if (color.getOrDefault(start, 0) == 0) {
                List<String> cycle = visit(start, color, stack);
                if (!cycle.isEmpty()) {
                    return cycle;
                }
            }
        }
        return List.of();
    }

    private List<String> visit(String id, Map<String, Integer> color, List<String> stack) {
        color.put(id, 1);
        stack.add(id);
        for (String next : needs.getOrDefault(id, List.of())) {
            if (!needs.containsKey(next)) {
                continue; // άγνωστος γρίφος: τον αναφέρει ξεχωριστά ο validator
            }
            int c = color.getOrDefault(next, 0);
            if (c == 1) {
                // κύκλος: από το σημείο που εμφανίστηκε πρώτη φορά το next μέχρι εδώ, και ξανά το next
                List<String> cycle = new ArrayList<>(stack.subList(stack.indexOf(next), stack.size()));
                cycle.add(next); // [a, b, c, a] = ο a χρειάζεται τον b, ο b τον c, ο c πάλι τον a
                return cycle;
            }
            if (c == 0) {
                List<String> cycle = visit(next, color, stack);
                if (!cycle.isEmpty()) {
                    return cycle;
                }
            }
        }
        stack.remove(stack.size() - 1);
        color.put(id, 2);
        return List.of();
    }

    /**
     * «Παίζει» την αποστολή χωρίς απαντήσεις: σε κάθε γύρο λύνει όποιον γρίφο μπορεί να ανοίξει
     * (έχει όλα τα στοιχεία και όλους τους γρίφους DEPENDS). Σταματά όταν δεν ανοίγει τίποτα άλλο.
     *
     * @return οι γρίφοι με τη σειρά που λύθηκαν. Όσοι λείπουν από τη λίστα, δεν ανοίγουν ποτέ.
     */
    public List<String> solveOrder() {
        List<String> order = new ArrayList<>();
        Set<String> solved = new HashSet<>();
        Set<String> evidence = new HashSet<>();
        boolean progress = true;
        while (progress) {
            progress = false;
            for (Puzzle p : mission.getPuzzles()) {
                if (solved.contains(p.getId())) {
                    continue;
                }
                if (evidence.containsAll(p.getRequires()) && solved.containsAll(p.getDependsOn())) {
                    solved.add(p.getId());
                    order.add(p.getId());
                    if (p.getRewardEvidence() != null) {
                        evidence.add(p.getRewardEvidence());
                    }
                    progress = true;
                }
            }
        }
        return order;
    }

    /** Γρίφοι που δεν ανοίγουν ποτέ, όποια σειρά κι αν ακολουθήσει η ομάδα. */
    public List<String> unreachable() {
        List<String> order = solveOrder();
        List<String> result = new ArrayList<>();
        for (Puzzle p : mission.getPuzzles()) {
            if (!order.contains(p.getId())) {
                result.add(p.getId());
            }
        }
        return result;
    }
}