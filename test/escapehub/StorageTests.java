package escapehub;

import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.util.Properties;
/**
 * Έλεγχοι αποθήκευσης (εβδ. 5): ό,τι σώζεται πρέπει να ξαναφορτώνει ΙΔΙΟ.
 * - Χωρίς db.properties (π.χ. στο CI): ελέγχει την αποθήκευση σε αρχείο.
 * - Με db.properties που έχει test_url: ελέγχει τη MySQL στη βάση ΤΩΝ TESTS (όχι στην κανονική).
 */
public class StorageTests {
    private StorageTests() {}
    public static void run() {
        System.out.println("Αποθήκευση (DataStore, MySqlStore)");
        File config = new File("db.properties");
        if (!config.exists()) {
            fileRoundTrip();
        } else {
            mysqlRoundTrip(config);
        }
    }
    /** Δεδομένα με απ' όλα: χρήστες, ομάδα 2 μελών, συνεδρία με κάθε είδος προόδου. */
    private static AppData sample() {
        AppData data = new AppData();
        data.getUsers().put("ann", new User("ann", "a".repeat(64)));
        data.getUsers().put("bob", new User("bob", "b".repeat(64)));
        Team t = new Team("Οι Ρομαντικοί", "ABC234", "ann");
        t.addMember("bob");
        data.getTeams().put(t.getInviteCode(), t);
        GameSession s = new GameSession("ABC234", "villa-diodati", 1_000);
        s.markSolved("book-author");
        s.addEvidence("ev-author", "ann", 2_000);
        s.addEvidence("ev-born", "bob", 3_000);
        s.setSequenceProgress("letter-sequence", 2);
        s.getContributions("archive-final").put(1, "ann");
        s.useHint("book-author");
        s.addWrongAnswer();
        s.addWrongAnswer();
        s.markCompleted(9_000);
        data.getSessions().put(GameSession.key("ABC234", "villa-diodati"), s);
        return data;
    }
    /** Συγκρίνει τα αρχικά δεδομένα με όσα ξαναφορτώθηκαν. */
    private static void compare(String where, AppData a) {
        Check.equal(where + ": 2 χρήστες", 2, a.getUsers().size());
        Check.equal(where + ": hash κωδικού", "a".repeat(64), a.getUsers().get("ann").getPasswordHash());
        Team t = a.getTeams().get("ABC234");
        Check.isTrue(where + ": η ομάδα υπάρχει", t != null);
        if (t == null) {
            return;
        }
        Check.equal(where + ": ελληνικό όνομα ομάδας", "Οι Ρομαντικοί", t.getName());
        Check.equal(where + ": μέλη με τη σειρά", "[ann, bob]", t.getMembers().toString());
        Check.isTrue(where + ": δημιουργός", t.isOwner("ann"));
        GameSession s = a.getSessions().get(GameSession.key("ABC234", "villa-diodati"));
        Check.isTrue(where + ": η συνεδρία υπάρχει", s != null);
        if (s == null) {
            return;
        }
        Check.equal(where + ": έναρξη", 1_000L, s.getStartedAt());
        Check.equal(where + ": ολοκλήρωση", 9_000L, s.getCompletedAt());
        Check.equal(where + ": λάθη", 2, s.getWrongAnswers());
        Check.isTrue(where + ": λυμένος γρίφος", s.isSolved("book-author"));
        Check.equal(where + ": 2 στοιχεία", 2, s.getFoundEvidence().size());
        Check.equal(where + ": ποιος βρήκε το στοιχείο", "ann", s.getFoundEvidence().get(0).getFoundBy());
        Check.equal(where + ": βήματα σειράς", 2, s.getSequenceProgress("letter-sequence"));
        Check.equal(where + ": κομμάτι συνεργασίας", "ann", s.getContributions("archive-final").get(1));
        Check.isTrue(where + ": υπόδειξη", s.hasUsedHint("book-author"));
    }
    private static void fileRoundTrip() {
// προσωρινό αρχείο στον φάκελο temp του συστήματος, όχι μέσα στο repo
        File tmp = new File(System.getProperty("java.io.tmpdir"), "escapehub-test.dat");
        tmp.delete();
        DataStore store = new DataStore(tmp.getPath());
        store.save(sample());
        compare("αρχείο", new DataStore(tmp.getPath()).load());
        tmp.delete();
        System.out.println(" (η MySQL δεν ελέγχθηκε: δεν υπάρχει db.properties)");
    }
    private static void mysqlRoundTrip(File config) {
        Properties p = new Properties();
        try (Reader in = new InputStreamReader(new FileInputStream(config), StandardCharsets.UTF_8)) {
            p.load(in);
        } catch (IOException e) {
            Check.isTrue("διάβασμα db.properties: " + e.getMessage(), false);
            return;
        }
        String testUrl = p.getProperty("test_url", "").trim();
        if (testUrl.isEmpty() || testUrl.equals(p.getProperty("url", "").trim())) {
            System.out.println(" (η MySQL δεν ελέγχθηκε: λείπει test_url, ή είναι ίδιο με το url, στο
                    db.properties)");
            return;
        }
        MySqlStore db = new MySqlStore(testUrl, p.getProperty("user", "").trim(), p.getProperty("password",
                ""));
        try {
            db.save(sample());
            compare("MySQL", db.load());
            db.save(new AppData()); // καθάρισμα της βάσης των tests
            Check.isTrue("MySQL: άδεια μετά το καθάρισμα", db.isEmpty());
        } catch (Exception e) {
            Check.isTrue("MySQL: " + e.getMessage(), false);
        }
    }
}