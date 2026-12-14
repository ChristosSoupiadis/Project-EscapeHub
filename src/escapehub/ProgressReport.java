package escapehub;

/**
 * Υπολογίζει την πρόοδο: γρίφοι, ποσοστό, χρόνος και ποινές.
 * Ποινή = (λάθη × ποινή της αποστολής) + (υποδείξεις × HINT_PENALTY_SECONDS).
 */
public class ProgressReport {

    /** Πόσα δευτερόλεπτα «κοστίζει» κάθε υπόδειξη (εβδ. 4). */
    public static final int HINT_PENALTY_SECONDS = 120;

    private final int solved;
    private final int total;
    private final long elapsedSeconds;
    private final long penaltySeconds;
    private final int wrongAnswers;
    private final int hintsUsed;
    private final boolean completed;

    public ProgressReport(int solved, int total, long elapsedSeconds, long penaltySeconds,
                          int wrongAnswers, int hintsUsed, boolean completed) {
        this.solved = solved;
        this.total = total;
        this.elapsedSeconds = elapsedSeconds;
        this.penaltySeconds = penaltySeconds;
        this.wrongAnswers = wrongAnswers;
        this.hintsUsed = hintsUsed;
        this.completed = completed;
    }

    public static ProgressReport of(GameSession session, Mission mission) {
        return calculate(session, mission, System.currentTimeMillis());
    }

    /** Ξεχωριστή μέθοδος με το «τώρα» ως παράμετρο, ώστε να ελέγχεται εύκολα. */
    public static ProgressReport calculate(GameSession session, Mission mission, long now) {
        long end = session.isCompleted() ? session.getCompletedAt() : now;
        long elapsed = Math.max(0, (end - session.getStartedAt()) / 1000);
        long penalty = (long) session.getWrongAnswers() * mission.getPenaltySeconds()
                + (long) session.getHintsUsed() * HINT_PENALTY_SECONDS;
        return new ProgressReport(session.getSolvedCount(), mission.getPuzzles().size(), elapsed, penalty,
                session.getWrongAnswers(), session.getHintsUsed(), session.isCompleted());
    }

    public int getPercent() {
        return total == 0 ? 0 : solved * 100 / total;
    }

    public long getTotalSeconds() {
        return elapsedSeconds + penaltySeconds;
    }

    public long getPenaltySeconds() {
        return penaltySeconds;
    }

    public int getHintsUsed() {
        return hintsUsed;
    }

    /** Δευτερόλεπτα ως λεπτά:δευτερόλεπτα (public για να τη χρησιμοποιούν και οι σελίδες). */
    public static String time(long seconds) {
        return String.format("%d:%02d", seconds / 60, seconds % 60);
    }

    @Override
    public String toString() {
        return "Πρόοδος: " + solved + "/" + total + " γρίφοι (" + getPercent() + "%)"
                + "\nΛάθη: " + wrongAnswers + " · Υποδείξεις: " + hintsUsed
                + "\nΧρόνος: " + time(elapsedSeconds)
                + " + ποινή " + time(penaltySeconds)
                + " = " + time(getTotalSeconds())
                + (completed ? "\nΗ αποστολή ολοκληρώθηκε!" : "");
    }
}
