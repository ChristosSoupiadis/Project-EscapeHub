package escapehub;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import org.junit.jupiter.api.Test;

/** JUnit 5 tests για τους τύπους γρίφων και την κανονικοποίηση απαντήσεων (εβδ. 7–8, Α1). */
class PuzzleTypesTest {

    private final GameSession session = new GameSession("TEAM01", "t", 0);

    @Test
    void normalizer() {
        assertEquals("γενευη", AnswerNormalizer.normalize(" ΓΕΝΕΎΗ "));
        assertEquals("mary shelley", AnswerNormalizer.normalize("Mary \t Shelley"));
        assertEquals("", AnswerNormalizer.normalize(null));
        assertTrue(AnswerNormalizer.matches("ΡΟΥΜΑΝΙΑ", "Ρουμανία"));
        assertFalse(AnswerNormalizer.matches("", ""), "κενή σωστή απάντηση δεν ταιριάζει ποτέ");
        assertFalse(AnswerNormalizer.matches("Byron", "Shelley"));
    }

    @Test
    void textPuzzleAcceptsEveryForm() {
        TextPuzzle p = new TextPuzzle("x", "p", "Χ", "-", List.of(), null, false, List.of("Mary Shelley", "Shelley"));
        assertEquals(AnswerResult.Outcome.SOLVED, p.check(session, "ann", "shelley").getOutcome());
        assertEquals(AnswerResult.Outcome.SOLVED, p.check(session, "ann", "MARY SHELLEY").getOutcome());
        assertEquals(AnswerResult.Outcome.WRONG, p.check(session, "ann", "Mary").getOutcome());
    }

    @Test
    void sequenceStepByStep() {
        SequencePuzzle p = new SequencePuzzle("s", "p", "Σ", "-", List.of(), null, false, List.of("Γ", "Α", "Β"));
        assertEquals(AnswerResult.Outcome.PARTIAL, p.check(session, "ann", "Γ").getOutcome());
        assertEquals(1, session.getSequenceProgress("s"));
        assertEquals(AnswerResult.Outcome.PARTIAL, p.check(session, "ann", "Α").getOutcome());
        assertEquals(2, session.getSequenceProgress("s"));
        assertEquals(AnswerResult.Outcome.SOLVED, p.check(session, "ann", "Β").getOutcome(), "το τελευταίο βήμα λύνει");
        assertEquals(3, session.getSequenceProgress("s"));
    }

    @Test
    void sequenceWrongStepResets() {
        SequencePuzzle p = new SequencePuzzle("s", "p", "Σ", "-", List.of(), null, false, List.of("Γ", "Α", "Β"));
        p.check(session, "ann", "Γ");
        assertEquals(AnswerResult.Outcome.WRONG, p.check(session, "ann", "Β").getOutcome());
        assertEquals(0, session.getSequenceProgress("s"));
        assertEquals(List.of("Α", "Β", "Γ"), p.options(), "επιλογές αλφαβητικά");
        assertNotEquals(p.getSteps(), p.options());
    }

    @Test
    void collaborativeNeedsDifferentMembers() {
        CollaborativePuzzle p = new CollaborativePuzzle("c", null, "Κ", "-", List.of(), null, true,
                List.of("Shelley", "1816"), 2);
        assertEquals(AnswerResult.Outcome.PARTIAL, p.check(session, "ann", "Shelley").getOutcome(), "χωρίς αριθμό κομματιού");
        assertEquals(AnswerResult.Outcome.PARTIAL, p.check(session, "ann", "3 x").getOutcome(), "κομμάτι εκτός ορίων");
        assertEquals(AnswerResult.Outcome.PARTIAL, p.check(session, "ann", "0 x").getOutcome(), "κομμάτι 0");
        assertEquals(AnswerResult.Outcome.WRONG, p.check(session, "ann", "1 Byron").getOutcome());
        assertEquals(AnswerResult.Outcome.PARTIAL, p.check(session, "ann", "1 shelley").getOutcome());
        assertEquals(AnswerResult.Outcome.PARTIAL, p.check(session, "ann", "2 1816").getOutcome(), "ίδιο μέλος δεύτερη φορά");
        assertEquals(AnswerResult.Outcome.PARTIAL, p.check(session, "bob", "1 shelley").getOutcome(), "κομμάτι ήδη δοσμένο");
        assertEquals(AnswerResult.Outcome.SOLVED, p.check(session, "bob", "2 1816").getOutcome());
    }

    @Test
    void progressAndPenalty() {
        Mission m = new Mission("t", "Δοκιμή", "-", 60);
        m.addPuzzle(new TextPuzzle("a", "p", "Α", "-", List.of(), null, false, List.of("1")));
        m.addPuzzle(new TextPuzzle("b", "p", "Β", "-", List.of(), null, false, List.of("1")));
        m.addPuzzle(new TextPuzzle("c", "p", "Γ", "-", List.of(), null, true, List.of("1")));
        GameSession s = new GameSession("T", "t", 10_000);
        s.markSolved("a");
        s.addWrongAnswer();
        s.addWrongAnswer();
        s.useHint("b");
        ProgressReport r = ProgressReport.calculate(s, m, 100_000);
        assertEquals(33, r.getPercent(), "1/3 = 33% (ακέραια διαίρεση)");
        assertEquals(2 * 60 + ProgressReport.HINT_PENALTY_SECONDS, r.getPenaltySeconds());
        assertEquals(90 + 240, r.getTotalSeconds());
        assertEquals("1:05", ProgressReport.time(65));
        assertEquals("0:09", ProgressReport.time(9));
        assertEquals(0, ProgressReport.calculate(new GameSession("T", "t", 5000), m, 1000).getTotalSeconds(),
                "αρνητικός χρόνος γίνεται 0");
    }
}
