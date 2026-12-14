package escapehub;

import java.io.IOException;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Properties;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Ποια έκδοση τρέχει (εβδ. 6). Η εκφώνηση ζητά η έκδοση και το commit να φαίνονται μέσα στην εφαρμογή,
 * και οι εκδόσεις να ακολουθούν το Semantic Versioning (SemVer).
 *
 * <p>Τα στοιχεία διαβάζονται από το αρχείο version.properties, που το γράφει το Docker build
 * (με τα στοιχεία από το GitHub):
 * <pre>
 * version=v0.6.0
 * commit=a1b2c3d
 * built=2026-12-11T10:00:00Z
 * </pre>
 * Αν το αρχείο δεν υπάρχει (π.χ. όταν τρέχουμε από το IntelliJ), η έκδοση είναι «dev».
 *
 * <p>Περιέχει και τον έλεγχο πριν από ένα release ({@link #releaseProblems(String, String)}):
 * το tag πρέπει να είναι σωστό SemVer και το CHANGELOG.md να έχει ενότητα γι' αυτή την έκδοση.
 */
public final class Version {

    /** Η μορφή SemVer των tags μας: v + τρεις αριθμοί, π.χ. v0.6.0 ή v1.2.10 (προαιρετικά -rc.1 κ.λπ.). */
    static final Pattern SEMVER = Pattern.compile("^v(0|[1-9]\\d*)\\.(0|[1-9]\\d*)\\.(0|[1-9]\\d*)(-[0-9A-Za-z.-]+)?$");

    private static final Version CURRENT = load(Path.of("version.properties"));

    private final String version;
    private final String commit;
    private final String built;

    private Version(String version, String commit, String built) {
        this.version = version;
        this.commit = commit;
        this.built = built;
    }

    /** Η έκδοση που τρέχει τώρα. */
    public static Version current() {
        return CURRENT;
    }

    /** Διαβάζει ένα αρχείο έκδοσης. Ξεχωριστή μέθοδος, ώστε να δοκιμάζεται στα tests. */
    static Version load(Path file) {
        if (!Files.exists(file)) {
            return new Version("dev", "", "");
        }
        Properties p = new Properties();
        try (Reader in = new InputStreamReader(Files.newInputStream(file), StandardCharsets.UTF_8)) {
            p.load(in);
        } catch (IOException e) {
            return new Version("dev", "", "");
        }
        String v = p.getProperty("version", "").trim();
        return new Version(v.isEmpty() ? "dev" : v,
                p.getProperty("commit", "").trim(),
                p.getProperty("built", "").trim());
    }

    public String getVersion() {
        return version;
    }

    public String getCommit() {
        return commit;
    }

    /** Πότε φτιάχτηκε το image (κενό αν τρέχουμε τοπικά). */
    public String getBuilt() {
        return built;
    }

    /** true αν πρόκειται για κανονική έκδοση (tag SemVer), όχι «dev» ή δοκιμαστικό build. */
    public boolean isRelease() {
        return SEMVER.matcher(version).matches();
    }

    /**
     * Οι τρεις αριθμοί της έκδοσης (major, minor, patch), π.χ. v0.6.0 → [0, 6, 0].
     * Για εκδόσεις που δεν είναι SemVer (π.χ. «dev») επιστρέφει [0, 0, 0].
     */
    public int[] numbers() {
        return numbers(version);
    }

    static int[] numbers(String tag) {
        Matcher m = SEMVER.matcher(tag);
        if (!m.matches()) {
            return new int[] {0, 0, 0};
        }
        return new int[] {Integer.parseInt(m.group(1)), Integer.parseInt(m.group(2)), Integer.parseInt(m.group(3))};
    }

    /**
     * Συγκρίνει δύο tags SemVer αριθμητικά (όχι αλφαβητικά: το v0.10.0 είναι ΜΕΤΑ το v0.9.0).
     * @return αρνητικό αν a &lt; b, 0 αν ίσα, θετικό αν a &gt; b
     */
    static int compare(String a, String b) {
        int[] x = numbers(a);
        int[] y = numbers(b);
        for (int i = 0; i < 3; i++) {
            if (x[i] != y[i]) {
                return Integer.compare(x[i], y[i]);
            }
        }
        return 0;
    }

    /** π.χ. «EscapeHub v0.6.0 (commit a1b2c3d)» ή «EscapeHub dev (τοπική εκτέλεση)». Φαίνεται σε κάθε σελίδα. */
    public String text() {
        if (commit.isEmpty()) {
            return "EscapeHub " + version + " (τοπική εκτέλεση)";
        }
        return "EscapeHub " + version + " (commit " + commit + ")";
    }

    /** Όλα τα στοιχεία, μία γραμμή το καθένα, για τη σελίδα /version. */
    public String details() {
        StringBuilder sb = new StringBuilder(text()).append('\n');
        sb.append("έκδοση: ").append(version).append('\n');
        sb.append("commit: ").append(commit.isEmpty() ? "-" : commit).append('\n');
        sb.append("χτίστηκε: ").append(built.isEmpty() ? "-" : built).append('\n');
        sb.append("release: ").append(isRelease() ? "ναι" : "όχι (δοκιμαστική/τοπική)").append('\n');
        sb.append("java: ").append(System.getProperty("java.version")).append('\n');
        return sb.toString();
    }

    /**
     * Έλεγχος πριν από ένα release (εβδ. 6). Τον τρέχει το release workflow με
     * {@code java -cp out escapehub.Main --check-release v0.6.0}.
     *
     * @param tag       το tag του release, π.χ. «v0.6.0»
     * @param changelog το περιεχόμενο του CHANGELOG.md
     * @return τα προβλήματα που βρέθηκαν (κενή λίστα = όλα εντάξει)
     */
    static List<String> releaseProblems(String tag, String changelog) {
        List<String> problems = new ArrayList<>();
        if (tag == null || !SEMVER.matcher(tag).matches()) {
            problems.add("το tag «" + tag + "» δεν είναι SemVer (πρέπει να είναι π.χ. v0.6.0)");
            return problems; // χωρίς σωστό tag δεν έχει νόημα να ψάξουμε στο CHANGELOG
        }
        String plain = tag.substring(1); // v0.6.0 → 0.6.0 (έτσι γράφεται στο CHANGELOG)
        String heading = "## [" + plain + "]";
        if (!changelog.contains(heading)) {
            problems.add("το CHANGELOG.md δεν έχει ενότητα «" + heading + "»");
        } else {
            // η ενότητα πρέπει να έχει τουλάχιστον μία γραμμή «- ...» (κάτι που άλλαξε)
            String section = changelog.substring(changelog.indexOf(heading) + heading.length());
            int next = section.indexOf("\n## [");
            if (next >= 0) {
                section = section.substring(0, next);
            }
            if (!section.contains("\n- ")) {
                problems.add("η ενότητα «" + heading + "» του CHANGELOG.md είναι άδεια");
            }
            // η νέα έκδοση πρέπει να είναι η πρώτη (πιο πάνω) στο CHANGELOG
            Matcher first = Pattern.compile("## \\[(\\d+\\.\\d+\\.\\d+)]").matcher(changelog);
            if (first.find() && compare("v" + first.group(1), tag) > 0) {
                problems.add("στο CHANGELOG.md υπάρχει νεότερη έκδοση (" + first.group(1) + ") από το tag " + tag);
            }
        }
        return problems;
    }

    /**
     * Τρέχει τον έλεγχο release πάνω στο πραγματικό CHANGELOG.md και τυπώνει το αποτέλεσμα.
     * @return 0 αν όλα είναι εντάξει, 1 αν όχι (κωδικός εξόδου για το GitHub Actions)
     */
    static int checkRelease(String tag) {
        String changelog;
        try {
            changelog = Files.readString(Path.of("CHANGELOG.md"), StandardCharsets.UTF_8);
        } catch (IOException e) {
            System.out.println("Δεν διαβάζεται το CHANGELOG.md: " + e.getMessage());
            return 1;
        }
        List<String> problems = releaseProblems(tag, changelog);
        if (problems.isEmpty()) {
            System.out.println("Release " + tag + ": εντάξει (SemVer + CHANGELOG)");
            return 0;
        }
        for (String p : problems) {
            System.out.println("Release " + tag + ": " + p);
        }
        return 1;
    }
}
