package escapehub;
/** Μία γραμμή της κατάταξης: ποια ομάδα, σε πόσο χρόνο και με πόσα λάθη. */
public class LeaderboardEntry {
    private final String teamName;
    private final long totalSeconds;   // χρόνος + ποινές
    private final int wrongAnswers;
    public LeaderboardEntry(String teamName, long totalSeconds, int wrongAnswers) {
        this.teamName = teamName;
        this.totalSeconds = totalSeconds;
        this.wrongAnswers = wrongAnswers;
    }
    public String getTeamName() {
        return teamName;
    }
    public long getTotalSeconds() {
        return totalSeconds;
    }
    public int getWrongAnswers() {
        return wrongAnswers;
    }
    /** Ο χρόνος ως λεπτά:δευτερόλεπτα, π.χ. 754 → "12:34". */
    public String getTimeText() {
        return String.format("%d:%02d", totalSeconds / 60, totalSeconds % 60);
    }
    @Override
    public String toString() {
        return teamName + " – " + getTimeText() + " (λάθη: " + wrongAnswers + ")";
    }
}
