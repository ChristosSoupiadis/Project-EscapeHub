package escapehub;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

/**
 * Έλεγχοι για την έκδοση που φαίνεται στην εφαρμογή και για τον έλεγχο πριν από release (εβδ. 6, Γ3).
 * Η εκφώνηση ζητά: έκδοση + commit μέσα στην εφαρμογή, Semantic Versioning, CHANGELOG για κάθε έκδοση.
 */
public class VersionTests {

    /** Ένα μικρό CHANGELOG για τα tests, με την ίδια μορφή με το πραγματικό. */
    private static final String CHANGELOG = """
            # Changelog

            ## [0.6.0] – Εβδομάδα 6
            ### Προστέθηκαν
            - Docker και docker compose

            ## [0.5.0] – Εβδομάδα 5
            - Αποθήκευση σε MySQL
            """;

    private VersionTests() {
    }

    public static void run() {
        System.out.println();
        System.out.println("Έκδοση εφαρμογής (Version)");
        readFile();
        semver();
        compare();
        releaseCheck();
        realChangelog();
        page();
    }

    /** Ανάγνωση του version.properties που γράφει το Docker build. */
    private static void readFile() {
        try {
            Path file = Files.createTempFile("version", ".properties");
            Files.writeString(file, "version=v0.6.0\ncommit=a1b2c3d\nbuilt=2026-12-11T10:00:00Z\n", StandardCharsets.UTF_8);
            Version v = Version.load(file);
            Check.equal("διαβάζει την έκδοση", "v0.6.0", v.getVersion());
            Check.equal("διαβάζει το commit", "a1b2c3d", v.getCommit());
            Check.equal("διαβάζει πότε χτίστηκε", "2026-12-11T10:00:00Z", v.getBuilt());
            Check.equal("κείμενο για τη σελίδα", "EscapeHub v0.6.0 (commit a1b2c3d)", v.text());
            Check.isTrue("είναι release", v.isRelease());
            Check.isTrue("η σελίδα /version δείχνει commit και ημερομηνία",
                    v.details().contains("commit: a1b2c3d") && v.details().contains("χτίστηκε: 2026-12-11"));

            Files.writeString(file, "version=test-a1b2c3d\ncommit=a1b2c3d\n", StandardCharsets.UTF_8);
            Version test = Version.load(file);
            Check.isTrue("δοκιμαστικό build (Run workflow) δεν είναι release", !test.isRelease());
            Check.isTrue("…και το γράφει στη σελίδα /version", test.details().contains("release: όχι"));

            Files.writeString(file, "version=\ncommit=\n", StandardCharsets.UTF_8);
            Check.equal("κενή έκδοση στο αρχείο → dev", "dev", Version.load(file).getVersion());
            Files.delete(file);

            Version local = Version.load(file); // το αρχείο πλέον δεν υπάρχει
            Check.equal("χωρίς αρχείο → dev", "dev", local.getVersion());
            Check.isTrue("χωρίς αρχείο → «τοπική εκτέλεση»", local.text().contains("τοπική"));
            Check.isTrue("χωρίς αρχείο → δεν είναι release", !local.isRelease());
            Check.isTrue("χωρίς αρχείο → «-» αντί για commit", local.details().contains("commit: -"));
        } catch (IOException e) {
            Check.isTrue("προσωρινό αρχείο (" + e.getMessage() + ")", false);
        }
    }

    /** Ποια tags δέχεται το SemVer (Semantic Versioning: MAJOR.MINOR.PATCH). */
    private static void semver() {
        for (String ok : List.of("v0.6.0", "v1.0.0", "v0.10.2", "v2.3.4-rc.1")) {
            Check.isTrue("SemVer: " + ok, Version.SEMVER.matcher(ok).matches());
        }
        for (String bad : List.of("0.6.0", "v0.6", "v0.6.0.1", "v01.6.0", "version-6", "dev", "")) {
            Check.isTrue("όχι SemVer: «" + bad + "»", !Version.SEMVER.matcher(bad).matches());
        }
        int[] n = Version.numbers("v0.6.3");
        Check.isTrue("αριθμοί της έκδοσης v0.6.3", n[0] == 0 && n[1] == 6 && n[2] == 3);
        int[] none = Version.numbers("dev");
        Check.isTrue("dev → 0.0.0", none[0] == 0 && none[1] == 0 && none[2] == 0);
    }

    /** Η σύγκριση είναι αριθμητική: το v0.10.0 είναι νεότερο από το v0.9.0 (αλφαβητικά θα ήταν ανάποδα). */
    private static void compare() {
        Check.isTrue("v0.7.0 > v0.6.0", Version.compare("v0.7.0", "v0.6.0") > 0);
        Check.isTrue("v0.10.0 > v0.9.0 (αριθμητικά, όχι αλφαβητικά)", Version.compare("v0.10.0", "v0.9.0") > 0);
        Check.isTrue("v1.0.0 > v0.99.99", Version.compare("v1.0.0", "v0.99.99") > 0);
        Check.isTrue("v0.6.1 > v0.6.0", Version.compare("v0.6.1", "v0.6.0") > 0);
        Check.equal("v0.6.0 = v0.6.0", 0, Version.compare("v0.6.0", "v0.6.0"));
        Check.isTrue("v0.5.0 < v0.6.0", Version.compare("v0.5.0", "v0.6.0") < 0);
    }

    /** Ο έλεγχος που τρέχει το release workflow πριν φτιάξει το image. */
    private static void releaseCheck() {
        Check.isTrue("σωστό tag + ενότητα στο CHANGELOG → εντάξει",
                Version.releaseProblems("v0.6.0", CHANGELOG).isEmpty());
        Check.isTrue("tag χωρίς «v» → λάθος",
                Version.releaseProblems("0.6.0", CHANGELOG).get(0).contains("SemVer"));
        Check.isTrue("χωρίς tag → λάθος", !Version.releaseProblems(null, CHANGELOG).isEmpty());
        Check.isTrue("έκδοση που λείπει από το CHANGELOG → λάθος",
                Version.releaseProblems("v0.7.0", CHANGELOG).get(0).contains("## [0.7.0]"));
        String empty = CHANGELOG.replace("- Docker και docker compose", "");
        Check.isTrue("άδεια ενότητα στο CHANGELOG → λάθος",
                Version.releaseProblems("v0.6.0", empty).get(0).contains("άδεια"));
        Check.isTrue("release παλιάς έκδοσης ενώ υπάρχει νεότερη → λάθος",
                Version.releaseProblems("v0.5.0", CHANGELOG).get(0).contains("νεότερη"));
    }

    /** Το πραγματικό CHANGELOG.md του repo πρέπει να έχει ενότητα για την τελευταία έκδοση. */
    private static void realChangelog() {
        Path file = Path.of("CHANGELOG.md");
        if (!Files.exists(file)) {
            return; // π.χ. όταν τα tests τρέχουν από άλλο φάκελο
        }
        try {
            String text = Files.readString(file, StandardCharsets.UTF_8);
            java.util.regex.Matcher m = java.util.regex.Pattern.compile("## \\[(\\d+\\.\\d+\\.\\d+)]").matcher(text);
            Check.isTrue("το CHANGELOG.md έχει τουλάχιστον μία έκδοση", m.find());
            String latest = "v" + m.group(1);
            Check.isTrue("το CHANGELOG.md περνά τον έλεγχο release για την " + latest,
                    Version.releaseProblems(latest, text).isEmpty());
        } catch (IOException e) {
            Check.isTrue("ανάγνωση CHANGELOG.md (" + e.getMessage() + ")", false);
        }
    }

    /** Η έκδοση φαίνεται σε κάθε σελίδα (footer). */
    private static void page() {
        String page = HtmlPage.page("Δοκιμή", null, null, "<p>σώμα</p>");
        Check.isTrue("κάθε σελίδα δείχνει την έκδοση", page.contains("<footer>" + Version.current().text()));
    }
}
