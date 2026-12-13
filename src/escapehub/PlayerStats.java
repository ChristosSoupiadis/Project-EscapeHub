package escapehub;
import java.util.ArrayList;
import java.util.List;
/**
 * Στατιστικά ενός παίκτη για τη σελίδα «Το προφίλ μου» (εβδ. 5).
 * Υπολογίζονται κάθε φορά από τα δεδομένα, δεν αποθηκεύονται ξεχωριστά.
 */
public class PlayerStats {
    private final String username;
    private final int teams;
    private final int missionsStarted;
    private final int missionsCompleted;
    private final int evidenceFound; // στοιχεία που βρήκε ο ίδιος (λύνοντας γρίφους)
    private final int hintsUsed; // υποδείξεις των ομάδων του
    public PlayerStats(String username, int teams, int missionsStarted, int missionsCompleted,
                       int evidenceFound, int hintsUsed) {
        this.username = username;
        this.teams = teams;
        this.missionsStarted = missionsStarted;
        this.missionsCompleted = missionsCompleted;
        this.evidenceFound = evidenceFound;
        this.hintsUsed = hintsUsed;
    }
    public static PlayerStats of(AppData data, String username) {
        int teams = 0;
        int started = 0;
        int completed = 0;
        int evidence = 0;
        int hints = 0;
        for (Team team : data.getTeams().values()) {
            if (team.isMember(username)) {
                teams++;
            }
        }
        for (GameSession s : data.getSessions().values()) {
            Team team = data.getTeams().get(s.getTeamCode());
            if (team == null || !team.isMember(username)) {
                continue; // συνεδρία άλλης ομάδας
            }
            started++;
            if (s.isCompleted()) {
                completed++;
            }
            hints += s.getHintsUsed();
            for (FoundEvidence f : s.getFoundEvidence()) {
                if (f.getFoundBy().equals(username)) {
                    evidence++;
                }
            }
        }
        return new PlayerStats(username, teams, started, completed, evidence, hints);
    }
    public String getUsername() {
        return username;
    }
    public int getTeams() {
        return teams;
    }
    public int getMissionsStarted() {
        return missionsStarted;
    }
    public int getMissionsCompleted() {
        return missionsCompleted;
    }
    public int getEvidenceFound() {
        return evidenceFound;
    }
    public int getHintsUsed() {
        return hintsUsed;
    }
    /** Οι γραμμές που δείχνουν κονσόλα και browser. */
    public List<String> lines() {
        List<String> lines = new ArrayList<>();
        lines.add("Ομάδες: " + teams);
        lines.add("Αποστολές που ξεκίνησες: " + missionsStarted);
        lines.add("Αποστολές που ολοκληρώθηκαν: " + missionsCompleted);
        lines.add("Στοιχεία που βρήκες εσύ: " + evidenceFound);
        lines.add("Υποδείξεις των ομάδων σου: " + hintsUsed);
        return lines;
    }
}
