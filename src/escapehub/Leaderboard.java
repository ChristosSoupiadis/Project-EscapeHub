package escapehub;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
/**
 * Πίνακας κατάταξης μιας αποστολής: μόνο οι ομάδες που την ολοκλήρωσαν,
 * από τη γρηγορότερη στην πιο αργή (ο χρόνος μετράει μαζί με τις ποινές).
 */
public class Leaderboard {
    private Leaderboard() {
    }
    public static List<LeaderboardEntry> forMission(AppData data, Mission mission) {
        List<LeaderboardEntry> entries = new ArrayList<>();
        for (GameSession session : data.getSessions().values()) {
            if (!session.getMissionId().equals(mission.getId()) || !session.isCompleted()) {
                continue; // άλλη αποστολή ή δεν έχει τελειώσει ακόμα
            }
            Team team = data.getTeams().get(session.getTeamCode());
            String name = team == null ? session.getTeamCode() : team.getName();
            ProgressReport report = ProgressReport.of(session, mission);
            entries.add(new LeaderboardEntry(name, report.getTotalSeconds(), session.getWrongAnswers()));
        }
        // ταξινόμηση: λιγότερος χρόνος πρώτα, σε ισοπαλία λιγότερα λάθη πρώτα
        entries.sort(Comparator.comparingLong(LeaderboardEntry::getTotalSeconds)
                .thenComparingInt(LeaderboardEntry::getWrongAnswers));
        return entries;
    }
}
