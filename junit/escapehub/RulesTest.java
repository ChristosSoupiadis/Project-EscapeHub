package escapehub;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * JUnit 5 tests για τους κανόνες (εβδ. 7–8, Α1). Τα τρέχει το PIT (mutation testing).
 * Οι ίδιοι κανόνες ελέγχονται και στο AllTests. Εδώ γράφουμε επιπλέον ελέγχους για τα «όρια»
 * (π.χ. ακριβώς ένα στοιχείο λείπει, ακριβώς το τελευταίο βήμα), γιατί εκεί «επιζούν» οι mutants.
 */
class RulesTest {

    private Mission mission;
    private GameSession session;
    private GameService game;

    @BeforeEach
    void setUp() {
        mission = new Mission("t", "Δοκιμή", "-", 60);
        mission.addPath(new MissionPath("p", "Διαδρομή", "-"));
        mission.addEvidence(new Evidence("k1", "Κλειδί 1", "-"));
        mission.addEvidence(new Evidence("k2", "Κλειδί 2", "-"));
        mission.addEvidence(new Evidence("done", "Τέλος", "-"));
        mission.addPuzzle(new TextPuzzle("a", "p", "Α", "-", List.of(), "k1", false, List.of("ένα")));
        mission.addPuzzle(new TextPuzzle("b", "p", "Β", "-", List.of(), "k2", false, List.of("δύο")));
        mission.addPuzzle(new TextPuzzle("fin", null, "Τελικός", "-", List.of("k1", "k2"), "done", true,
                List.of("τέλος")));
        session = new GameSession("TEAM01", "t", 0);
        game = new GameService(new AppData());
    }

    @Test
    void lockedUntilAllEvidence() {
        Puzzle fin = mission.getPuzzle("fin");
        assertEquals(PuzzleStatus.LOCKED, RuleEngine.status(fin, session));
        assertEquals(List.of("k1", "k2"), RuleEngine.missing(fin, session));
        session.addEvidence("k1", "ann", 1);
        assertEquals(PuzzleStatus.LOCKED, RuleEngine.status(fin, session), "λείπει ακόμα ένα στοιχείο");
        assertEquals(List.of("k2"), RuleEngine.missing(fin, session));
        session.addEvidence("k2", "bob", 2);
        assertEquals(PuzzleStatus.AVAILABLE, RuleEngine.status(fin, session));
        assertTrue(RuleEngine.missing(fin, session).isEmpty());
    }

    @Test
    void solvedWinsOverEverything() {
        session.markSolved("fin");
        assertEquals(PuzzleStatus.SOLVED, RuleEngine.status(mission.getPuzzle("fin"), session));
    }

    @Test
    void dependsOnOtherPuzzle() {
        Puzzle b = mission.getPuzzle("b");
        b.addDependency("a");
        assertEquals(PuzzleStatus.LOCKED, RuleEngine.status(b, session));
        assertEquals("Πρώτα λύστε: [Α]", RuleEngine.lockReason(b, session, mission));
        session.markSolved("a");
        assertEquals(PuzzleStatus.AVAILABLE, RuleEngine.status(b, session));
        assertEquals("", RuleEngine.lockReason(b, session, mission));
    }

    @Test
    void lockReasonWithBoth() {
        Puzzle fin = mission.getPuzzle("fin");
        fin.addDependency("a");
        assertEquals("Λείπουν στοιχεία: [Κλειδί 1, Κλειδί 2] · Πρώτα λύστε: [Α]", RuleEngine.lockReason(fin, session, mission));
    }

    @Test
    void answerFlow() {
        assertEquals(AnswerResult.Outcome.LOCKED, game.answer(session, mission, "fin", "ann", "τέλος").getOutcome());
        assertEquals(0, session.getWrongAnswers(), "το LOCKED δεν είναι λάθος");
        assertEquals(AnswerResult.Outcome.WRONG, game.answer(session, mission, "a", "ann", "δύο").getOutcome());
        assertEquals(1, session.getWrongAnswers());
        assertEquals(AnswerResult.Outcome.SOLVED, game.answer(session, mission, "a", "ann", " ΈΝΑ ").getOutcome());
        assertTrue(session.hasEvidence("k1"));
        assertEquals(AnswerResult.Outcome.ALREADY_SOLVED, game.answer(session, mission, "a", "bob", "ένα").getOutcome());
        assertFalse(session.isCompleted());
        game.answer(session, mission, "b", "bob", "δύο");
        assertEquals(AnswerResult.Outcome.SOLVED, game.answer(session, mission, "fin", "ann", "τέλος").getOutcome());
        assertTrue(session.isCompleted());
        assertEquals(3, session.getSolvedCount());
    }

    @Test
    void completionTimeDoesNotChange() {
        session.markCompleted(1000);
        session.markCompleted(5000);
        assertEquals(1000, session.getCompletedAt());
    }
}
