package escapehub;

import java.util.ArrayList;
import java.util.ConcurrentModificationException;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Κρίσιμο σενάριο 5 της εκφώνησης (εβδ. 6, Γ1): ταυτόχρονη ενημέρωση του κοινού ημερολογίου από δύο παίκτες.
 *
 * <p>Δύο ή περισσότερα νήματα (threads) παίζουν τους παίκτες. Ξεκινούν ακριβώς μαζί (CountDownLatch)
 * και γράφουν στην ίδια συνεδρία. Στο τέλος ελέγχουμε ότι δεν χάθηκε και δεν διπλασιάστηκε τίποτα.
 *
 * <p>Τι ελέγχεται (ένα σενάριο ανά μέθοδο):
 * <ol>
 *   <li>{@link #evidenceLog()}: πολλά στοιχεία από δύο παίκτες, μερικά κοινά.</li>
 *   <li>{@link #sameAnswerSameMoment()}: η ίδια σωστή απάντηση από δύο μέλη την ίδια στιγμή.</li>
 *   <li>{@link #wrongAnswersCounted()}: τα λάθη (ποινή χρόνου) μετριούνται όλα, κανένα δεν χάνεται.</li>
 *   <li>{@link #hintPaidOnce()}: η ποινή της υπόδειξης πληρώνεται μία φορά ανά γρίφο.</li>
 *   <li>{@link #collaborativeTogether()}: γρίφος συνεργασίας, τα δύο κομμάτια ταυτόχρονα.</li>
 *   <li>{@link #readWhileWriting()}: η σελίδα διαβάζει το ημερολόγιο ενώ κάποιος γράφει.</li>
 *   <li>{@link #manyTeamsInParallel()}: πολλές ομάδες ταυτόχρονα, καμία δεν επηρεάζει την άλλη.</li>
 * </ol>
 *
 * <p>Αν σβήσουμε τα {@code synchronized} από το GameSession ή το {@code synchronized (session)} από τον
 * GameService, τα περισσότερα από αυτά τα tests αποτυγχάνουν (δοκιμάστηκε). Έτσι ξέρουμε ότι ελέγχουν
 * πραγματικά την ταυτόχρονη πρόσβαση και δεν περνούν «από τύχη».
 */
public class ConcurrencyTests {

    private static final int PER_PLAYER = 300; // στοιχεία που βρίσκει μόνος του ο κάθε παίκτης
    private static final int SHARED = 100;      // στοιχεία που βρίσκουν ΚΑΙ οι δύο την ίδια στιγμή
    private static final int ROUNDS = 50;       // πόσες φορές δοκιμάζουμε την ταυτόχρονη απάντηση
    private static final int WRONG_PER_PLAYER = 200; // λάθος απαντήσεις ανά παίκτη
    private static final int HINT_PUZZLES = 40;  // γρίφοι με υπόδειξη στο σενάριο των υποδείξεων
    private static final int TEAMS = 8;          // ομάδες που παίζουν παράλληλα

    private ConcurrencyTests() {
    }

    public static void run() {
        System.out.println();
        System.out.println("Ταυτόχρονη ενημέρωση (GameSession, GameService)");
        evidenceLog();
        sameAnswerSameMoment();
        wrongAnswersCounted();
        hintPaidOnce();
        collaborativeTogether();
        readWhileWriting();
        manyTeamsInParallel();
    }

    /** Δύο παίκτες γράφουν πολλά στοιχεία ταυτόχρονα: κανένα δεν χάνεται, κανένα δεν γράφεται δύο φορές. */
    private static void evidenceLog() {
        GameSession session = new GameSession("TEAM01", "test", 0);
        AtomicInteger addedByAnn = new AtomicInteger();
        AtomicInteger addedByBob = new AtomicInteger();
        List<Throwable> errors = new ArrayList<>();

        runTogether(errors,
                () -> {
                    for (int i = 0; i < PER_PLAYER; i++) {
                        session.addEvidence("ann-" + i, "ann", i);
                        if (i < SHARED && session.addEvidence("shared-" + i, "ann", i)) {
                            addedByAnn.incrementAndGet();
                        }
                    }
                },
                () -> {
                    for (int i = 0; i < PER_PLAYER; i++) {
                        session.addEvidence("bob-" + i, "bob", i);
                        if (i < SHARED && session.addEvidence("shared-" + i, "bob", i)) {
                            addedByBob.incrementAndGet();
                        }
                    }
                });

        List<FoundEvidence> log = session.getFoundEvidence();
        Set<String> ids = new HashSet<>();
        for (FoundEvidence f : log) {
            ids.add(f.getEvidenceId());
        }
        Check.isTrue("κανένα σφάλμα στα νήματα", errors.isEmpty());
        Check.equal("όλες οι εγγραφές υπάρχουν (2×" + PER_PLAYER + " + " + SHARED + ")",
                2 * PER_PLAYER + SHARED, log.size());
        Check.equal("καμία διπλή εγγραφή", log.size(), ids.size());
        Check.equal("κάθε κοινό στοιχείο γράφτηκε από ΕΝΑΝ μόνο παίκτη", SHARED, addedByAnn.get() + addedByBob.get());

        // Κάθε κοινό στοιχείο έχει ως «βρέθηκε από» αυτόν που πήρε true. Ποτέ κενό, ποτέ τρίτο όνομα.
        int badFinder = 0;
        for (FoundEvidence f : log) {
            String who = f.getFoundBy();
            if (!"ann".equals(who) && !"bob".equals(who)) {
                badFinder++;
            }
        }
        Check.equal("κάθε εγγραφή έχει σωστό «βρέθηκε από»", 0, badFinder);
    }

    /**
     * Δύο μέλη στέλνουν τη σωστή απάντηση στον ίδιο γρίφο την ίδια στιγμή.
     * Ακριβώς ένας παίρνει SOLVED, ο άλλος ALREADY_SOLVED, και το στοιχείο γράφεται μία φορά.
     */
    private static void sameAnswerSameMoment() {
        Mission m = smallMission();
        GameService game = new GameService(new AppData());

        int problems = 0;
        int alreadySolvedSeen = 0;
        List<Throwable> errors = new ArrayList<>();
        for (int round = 0; round < ROUNDS; round++) {
            GameSession session = new GameSession("TEAM01", "test", 0);
            AnswerResult[] results = new AnswerResult[2];
            runTogether(errors,
                    () -> results[0] = game.answer(session, m, "first", "ann", "2"),
                    () -> results[1] = game.answer(session, m, "first", "bob", "2"));
            int solved = 0;
            for (AnswerResult r : results) {
                if (r != null && r.getOutcome() == AnswerResult.Outcome.SOLVED) {
                    solved++;
                }
                if (r != null && r.getOutcome() == AnswerResult.Outcome.ALREADY_SOLVED) {
                    alreadySolvedSeen++;
                }
            }
            if (solved != 1 || session.getFoundEvidence().size() != 1 || session.getSolvedCount() != 1) {
                problems++;
            }
        }
        Check.isTrue("κανένα σφάλμα στα νήματα", errors.isEmpty());
        Check.equal("σε " + ROUNDS + " γύρους: πάντα ακριβώς ένα SOLVED και ένα στοιχείο", 0, problems);
        Check.equal("ο δεύτερος παίρνει πάντα ALREADY_SOLVED (όχι λάθος, όχι ποινή)", ROUNDS, alreadySolvedSeen);
    }

    /**
     * Δύο μέλη δίνουν πολλές λάθος απαντήσεις μαζί. Κάθε λάθος προσθέτει ποινή χρόνου,
     * οπότε αν χαθεί έστω και ένα (lost update στο {@code wrongAnswers++}) η κατάταξη είναι άδικη.
     */
    private static void wrongAnswersCounted() {
        Mission m = smallMission();
        GameService game = new GameService(new AppData());
        GameSession session = new GameSession("TEAM01", "test", 0);
        List<Throwable> errors = new ArrayList<>();

        runTogether(errors,
                () -> {
                    for (int i = 0; i < WRONG_PER_PLAYER; i++) {
                        game.answer(session, m, "first", "ann", "λάθος " + i);
                    }
                },
                () -> {
                    for (int i = 0; i < WRONG_PER_PLAYER; i++) {
                        game.answer(session, m, "first", "bob", "λάθος " + i);
                    }
                });

        Check.isTrue("κανένα σφάλμα στα νήματα", errors.isEmpty());
        Check.equal("όλα τα λάθη μετρήθηκαν (2×" + WRONG_PER_PLAYER + ")", 2 * WRONG_PER_PLAYER, session.getWrongAnswers());
        Check.isTrue("ο γρίφος δεν λύθηκε από λάθος απαντήσεις", !session.isSolved("first"));
    }

    /**
     * Δύο μέλη ζητούν την ίδια υπόδειξη την ίδια στιγμή, για πολλούς γρίφους.
     * Η ποινή πρέπει να μετρηθεί ΜΙΑ φορά για κάθε γρίφο, και ακριβώς ένα μέλος να δει «(+ποινή)».
     */
    private static void hintPaidOnce() {
        Mission m = new Mission("hints", "Υποδείξεις", "Αποστολή για tests", 60);
        m.addPath(new MissionPath("p", "Διαδρομή", "-"));
        for (int i = 0; i < HINT_PUZZLES; i++) {
            m.addPuzzle(new TextPuzzle("h" + i, "p", "Γρίφος " + i, "-", List.of(), null, false, List.of("x")));
            m.addHint("h" + i, "Σκέψου το " + i);
        }
        GameService game = new GameService(new AppData());
        GameSession session = new GameSession("TEAM01", "hints", 0);
        AtomicInteger paid = new AtomicInteger();
        List<Throwable> errors = new ArrayList<>();

        Runnable askAll = () -> {
            for (int i = 0; i < HINT_PUZZLES; i++) {
                String text = game.useHint(session, m, "h" + i);
                if (text.startsWith("Υπόδειξη (+")) { // μόνο την πρώτη φορά φαίνεται η ποινή
                    paid.incrementAndGet();
                }
            }
        };
        runTogether(errors, askAll, askAll);

        Check.isTrue("κανένα σφάλμα στα νήματα", errors.isEmpty());
        Check.equal("μία υπόδειξη ανά γρίφο στο ημερολόγιο", HINT_PUZZLES, session.getHintsUsed());
        Check.equal("η ποινή «πληρώθηκε» μία φορά ανά γρίφο", HINT_PUZZLES, paid.get());
    }

    /**
     * Γρίφος συνεργασίας: δύο διαφορετικά μέλη δίνουν τα δύο κομμάτια ακριβώς μαζί.
     * Ο γρίφος πρέπει να λυθεί, μία φορά, και ακριβώς ένα από τα δύο αιτήματα να πάρει SOLVED.
     */
    private static void collaborativeTogether() {
        int problems = 0;
        List<Throwable> errors = new ArrayList<>();
        GameService game = new GameService(new AppData());
        for (int round = 0; round < ROUNDS; round++) {
            Mission m = new Mission("collab", "Συνεργασία", "Αποστολή για tests", 60);
            m.addPath(new MissionPath("p", "Διαδρομή", "-"));
            m.addEvidence(new Evidence("seal", "Σφραγίδα", "Ο κωδικός άνοιξε τη σφραγίδα."));
            m.addPuzzle(new CollaborativePuzzle("lock", "p", "Διπλή κλειδαριά", "-", List.of(), "seal", true,
                    List.of("Shelley", "1816"), 2));
            GameSession session = new GameSession("TEAM01", "collab", 0);
            AnswerResult[] results = new AnswerResult[2];
            runTogether(errors,
                    () -> results[0] = game.answer(session, m, "lock", "ann", "1 Shelley"),
                    () -> results[1] = game.answer(session, m, "lock", "bob", "2 1816"));
            int solved = 0;
            for (AnswerResult r : results) {
                if (r != null && r.getOutcome() == AnswerResult.Outcome.SOLVED) {
                    solved++;
                }
            }
            boolean ok = solved == 1
                    && session.isSolved("lock")
                    && session.isCompleted()
                    && session.getFoundEvidence().size() == 1
                    && session.getWrongAnswers() == 0;
            if (!ok) {
                problems++;
            }
        }
        Check.isTrue("κανένα σφάλμα στα νήματα", errors.isEmpty());
        Check.equal("σε " + ROUNDS + " γύρους ο γρίφος συνεργασίας λύνεται ακριβώς μία φορά", 0, problems);
    }

    /**
     * Η σελίδα της αποστολής διαβάζει το ημερολόγιο (getFoundEvidence, getSolvedPuzzles) ενώ άλλος παίκτης
     * γράφει. Χωρίς synchronized, η ανάγνωση μιας λίστας που αλλάζει ρίχνει ConcurrentModificationException
     * (η σελίδα «σπάει» με σφάλμα 500). Με synchronized παίρνει πάντα ένα σταθερό αντίγραφο.
     */
    private static void readWhileWriting() {
        GameSession session = new GameSession("TEAM01", "test", 0);
        AtomicBoolean writing = new AtomicBoolean(true);
        AtomicInteger reads = new AtomicInteger();
        AtomicInteger shrinking = new AtomicInteger();
        List<Throwable> errors = new ArrayList<>();

        runTogether(errors,
                () -> {
                    for (int i = 0; i < 2000; i++) {
                        session.addEvidence("e" + i, "ann", i);
                        session.markSolved("p" + i);
                    }
                    writing.set(false);
                },
                () -> {
                    int last = 0;
                    while (writing.get()) {
                        int size = 0;
                        for (FoundEvidence f : session.getFoundEvidence()) { // διάσχιση όπως στη σελίδα
                            if (f.getEvidenceId() != null) {
                                size++;
                            }
                        }
                        session.getSolvedPuzzles().size();
                        if (size < last) {
                            shrinking.incrementAndGet(); // το ημερολόγιο δεν πρέπει ποτέ να «μικραίνει»
                        }
                        last = size;
                        reads.incrementAndGet();
                    }
                });

        boolean cme = false;
        for (Throwable t : errors) {
            if (t instanceof ConcurrentModificationException) {
                cme = true;
            }
        }
        Check.isTrue("καμία ConcurrentModificationException στην ανάγνωση", !cme);
        Check.isTrue("κανένα σφάλμα στα νήματα", errors.isEmpty());
        Check.isTrue("ο αναγνώστης διάβασε τουλάχιστον μία φορά", reads.get() > 0);
        Check.equal("το ημερολόγιο δεν «μίκρυνε» ποτέ", 0, shrinking.get());
        Check.equal("στο τέλος υπάρχουν όλα τα στοιχεία", 2000, session.getFoundEvidence().size());
    }

    /**
     * Πολλές ομάδες παίζουν ταυτόχρονα, η καθεμία στη δική της συνεδρία. Το {@code synchronized (session)}
     * κλειδώνει μόνο τη συνεδρία της ομάδας: καμία ομάδα δεν «βλέπει» τις απαντήσεις της άλλης.
     */
    private static void manyTeamsInParallel() {
        Mission m = smallMission();
        GameService game = new GameService(new AppData());
        List<GameSession> sessions = new ArrayList<>();
        List<Runnable> work = new ArrayList<>();
        for (int t = 0; t < TEAMS; t++) {
            GameSession s = new GameSession("TEAM" + t, "test", 0);
            sessions.add(s);
            final int team = t;
            work.add(() -> {
                for (int i = 0; i < team; i++) {         // η ομάδα t κάνει t λάθη
                    game.answer(s, m, "first", "p" + team, "λάθος");
                }
                game.answer(s, m, "first", "p" + team, "2");
            });
        }
        List<Throwable> errors = new ArrayList<>();
        runTogether(errors, work);

        int problems = 0;
        for (int t = 0; t < TEAMS; t++) {
            GameSession s = sessions.get(t);
            boolean ok = s.isSolved("first")
                    && s.getWrongAnswers() == t
                    && s.getFoundEvidence().size() == 1
                    && ("p" + t).equals(s.getFoundEvidence().get(0).getFoundBy());
            if (!ok) {
                problems++;
            }
        }
        Check.isTrue("κανένα σφάλμα στα νήματα", errors.isEmpty());
        Check.equal(TEAMS + " ομάδες παράλληλα: η καθεμία έχει μόνο τα δικά της λάθη και στοιχεία", 0, problems);
    }

    // ---------------- Βοηθητικά ----------------

    /** Μικρή αποστολή με έναν γρίφο κειμένου («1+1» → «2») που δίνει ένα στοιχείο. */
    private static Mission smallMission() {
        Mission m = new Mission("test", "Δοκιμή", "Αποστολή για tests", 60);
        m.addPath(new MissionPath("p", "Διαδρομή", "-"));
        m.addEvidence(new Evidence("key", "Κλειδί", "Βρήκατε το κλειδί."));
        m.addPuzzle(new TextPuzzle("first", "p", "Πρώτος", "1+1;", List.of(), "key", false, List.of("2")));
        return m;
    }

    /** Ξεκινά τις δύο εργασίες σε δύο νήματα ακριβώς την ίδια στιγμή και περιμένει να τελειώσουν. */
    private static void runTogether(List<Throwable> errors, Runnable first, Runnable second) {
        runTogether(errors, List.of(first, second));
    }

    /**
     * Ξεκινά όλες τις εργασίες, μία σε κάθε νήμα, ακριβώς την ίδια στιγμή και περιμένει να τελειώσουν.
     * Ό,τι εξαίρεση πεταχτεί μέσα σε νήμα μπαίνει στη λίστα {@code errors}, ώστε να φανεί στο test
     * (αλλιώς θα τυπωνόταν μόνο στην κονσόλα και το test θα «περνούσε»).
     */
    private static void runTogether(List<Throwable> errors, List<Runnable> work) {
        CountDownLatch start = new CountDownLatch(1);
        List<Thread> threads = new ArrayList<>();
        for (Runnable w : work) {
            Thread t = new Thread(() -> {
                try {
                    start.await();   // περιμένει το «ΤΩΡΑ»
                    w.run();
                } catch (Throwable e) {
                    synchronized (errors) {
                        errors.add(e);
                    }
                }
            });
            threads.add(t);
            t.start();
        }
        start.countDown();           // «ΤΩΡΑ»: ξεκινούν όλα μαζί
        for (Thread t : threads) {
            try {
                t.join();
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        }
    }
}
