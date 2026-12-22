package escapehub;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * Tests που προστέθηκαν από τα αποτελέσματα του PIT (εβδ. 7–8, Α2).
 * Το πρώτο run έδειξε 12 mutants που δεν τους έπιανε κανένα test (βλ. docs/mutation-report.md).
 */
class PitMutantsTest {

    private final TextPuzzle text = new TextPuzzle("x", "p", "Χ", "-", List.of(), null, true, List.of("1", "2"));
    private final SequencePuzzle sequence = new SequencePuzzle("s", "p", "Σ", "-", List.of(), null, false, List.of("Γ", "Α"));
    private final CollaborativePuzzle together = new CollaborativePuzzle("c", null, "Κ", "-", List.of(), null, true,
            List.of("Shelley", "1816"), 2);

    @Test
    void collaborativeSaysHowManyAreLeft() {
        GameSession session = new GameSession("TEAM01", "t", 0);
        assertEquals("Σωστό! Λείπουν ακόμα 1 κομμάτια από άλλα μέλη.", together.check(session, "ann", "1 Shelley").getMessage());
    }

    @Test
    void typeNames() {
        assertEquals("απάντηση με κείμενο", text.typeName());
        assertEquals("σωστή σειρά", sequence.typeName());
        assertEquals("συνεργασία: χρειάζονται 2 διαφορετικά μέλη", together.typeName());
    }

    @Test
    void puzzleData() {
        assertEquals(List.of("1", "2"), text.getAcceptedAnswers());
        assertEquals(List.of("Γ", "Α"), sequence.getSteps());
        assertEquals(List.of("Shelley", "1816"), together.getParts());
        assertEquals(2, together.getRequiredContributors());
    }

    @Test
    void reportText() {
        Mission mission = new Mission("t", "Δοκιμή", "-", 60);
        mission.addPuzzle(text);
        GameSession session = new GameSession("TEAM01", "t", 0);
        session.useHint("x");
        session.markSolved("x");
        assertFalse(ProgressReport.calculate(session, mission, 65_000).toString().contains("ολοκληρώθηκε"));

        session.markCompleted(65_000);
        ProgressReport report = ProgressReport.of(session, mission);
        assertEquals(1, report.getHintsUsed());
        assertEquals("Πρόοδος: 1/1 γρίφοι (100%)\nΛάθη: 0 · Υποδείξεις: 1\nΧρόνος: 1:05 + ποινή 2:00 = 3:05"
                + "\nΗ αποστολή ολοκληρώθηκε!", report.toString());
    }
}
