package escapehub;
/**
 * Πολύ μικρό «εργαλείο ελέγχου», χωρίς βιβλιοθήκες (όπως ένα μίνι JUnit).
 6
 * Κάθε έλεγχος γράφει ✓ ή ✗ και μετράμε πόσοι απέτυχαν.
 */
public class Check {
    private static int passed = 0;
    private static int failed = 0;
    private Check() {
    }
    public static void isTrue(String name, boolean condition) {
        if (condition) {
            passed++;
            System.out.println(" ✓ " + name);
        } else {
            failed++;
            System.out.println(" ✗ " + name);
        }
    }
    public static void equal(String name, Object expected, Object actual) {
        boolean same = expected == null ? actual == null : expected.equals(actual);
        if (!same) {
            System.out.println(" περίμενα: " + expected + " βρήκα: " + actual);
        }
        isTrue(name, same);
    }
    /** Ελέγχει ότι ο κώδικας πετάει εξαίρεση (π.χ. λάθος είσοδος). */
    public static void throwsError(String name, Runnable code) {
        try {
            code.run();
            isTrue(name + " (δεν πέταξε εξαίρεση)", false);
        } catch (RuntimeException e) {
            isTrue(name, true);
        }
    }
    public static int failed() {
        return failed;
    }
    public static String summary() {
        return "Πέρασαν " + passed + ", απέτυχαν " + failed + ".";
    }
}
