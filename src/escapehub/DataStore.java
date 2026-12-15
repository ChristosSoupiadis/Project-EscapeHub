package escapehub;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.ObjectInputStream;
import java.io.ObjectOutputStream;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.sql.SQLException;
import java.util.Properties;
/**
 * Αποθηκεύει και φορτώνει το AppData (R2: συνέχεια).
 * Εβδ. 5: αν υπάρχει αρχείο db.properties, τα δεδομένα πάνε σε βάση MySQL (MySqlStore).
 * Αλλιώς σε αρχείο με Java serialization, όπως πριν. Οι μέθοδοι load/save είναι ίδιες,
 * οπότε η Main, ο WebServer και τα services δεν χρειάστηκε να αλλάξουν καθόλου.
 */
public class DataStore {
    private static final String DB_CONFIG = "db.properties";
    private final File file;
    private MySqlStore mysql;   // null = αποθήκευση σε αρχείο
    public DataStore(String path) {
        this(path, true);
    }

    /**
     * Εβδ. 7–8: ο ίδιος constructor, με επιλογή αν επιτρέπεται βάση.
     * @param useDatabase false = πάντα αρχείο, ακόμα κι αν υπάρχει db.properties ή DB_URL
     */
    private DataStore(String path, boolean useDatabase) {
        this.file = new File(path);
        this.mysql = useDatabase ? readConfig() : null;
    }

    /**
     * Αποθήκευση ΜΟΝΟ σε αρχείο (εβδ. 7–8). Τη χρησιμοποιούν τα integration tests, ώστε να μην
     * αγγίξουν ποτέ την πραγματική βάση MySQL κάποιου μέλους που έχει db.properties.
     */
    public static DataStore fileOnly(String path) {
        return new DataStore(path, false);
    }

    /**
     * Πού αποθηκεύουμε:
     *  1. εβδ. 6 (Docker): αν υπάρχει η μεταβλητή περιβάλλοντος DB_URL → MySQL με DB_URL, DB_USER, DB_PASSWORD
     *  2. αλλιώς, αν υπάρχει db.properties → MySQL με τις ρυθμίσεις του
     *  3. αλλιώς null → αρχείο
     */
    private static MySqlStore readConfig() {
        String envUrl = System.getenv("DB_URL");
        if (envUrl != null && !envUrl.isBlank()) {
            return new MySqlStore(envUrl.trim(), System.getenv().getOrDefault("DB_USER", ""),
                    System.getenv().getOrDefault("DB_PASSWORD", ""));
        }
        File config = new File(DB_CONFIG);
        if (!config.exists()) {
            return null;
        }
        Properties p = new Properties();
        try (Reader in = new InputStreamReader(new FileInputStream(config), StandardCharsets.UTF_8)) {
            p.load(in);
        } catch (IOException e) {
            System.out.println("Προσοχή: δεν διαβάστηκε το " + DB_CONFIG + " (" + e.getMessage() + "). Αποθήκευση σε αρχείο.");
            return null;
        }
        String url = p.getProperty("url", "").trim();
        if (url.isEmpty()) {
            System.out.println("Προσοχή: το " + DB_CONFIG + " δεν έχει url. Αποθήκευση σε αρχείο.");
            return null;
        }
        return new MySqlStore(url, p.getProperty("user", "").trim(), p.getProperty("password", ""));
    }
    /** Πού αποθηκεύονται τα δεδομένα, για να το γράφει η Main στην εκκίνηση. */
    public String describe() {
        return mysql != null ? "βάση MySQL" : "αρχείο " + file.getPath();
    }
    public AppData load() {
        if (mysql != null) {
            try {
                if (mysql.isEmpty() && file.exists()) {
                    // Πρώτη φορά με MySQL: μεταφέρουμε ό,τι υπήρχε στο παλιό αρχείο
                    AppData old = loadFile();
                    mysql.save(old);
                    System.out.println("Τα δεδομένα μεταφέρθηκαν από το " + file.getPath() + " στη MySQL.");
                    return old;
                }
                return mysql.load();
            } catch (SQLException e) {
                System.out.println("Προσοχή: δεν έγινε σύνδεση με τη MySQL (" + e.getMessage() + ").");
                System.out.println("Συνεχίζουμε με αποθήκευση σε αρχείο.");
                mysql = null;
            }
        }
        return loadFile();
    }
    public void save(AppData data) {
        if (mysql != null) {
            try {
                mysql.save(data);
                return;
            } catch (SQLException e) {
                System.out.println("Προσοχή: δεν αποθηκεύτηκαν στη MySQL (" + e.getMessage() + "). Αποθήκευση σε αρχείο.");
            }
        }
        saveFile(data);
    }
    // ---------- αποθήκευση σε αρχείο (ίδιο με πριν) ----------
    private AppData loadFile() {
        if (!file.exists()) {
            return new AppData(); // πρώτη εκτέλεση
        }
        try (ObjectInputStream in = new ObjectInputStream(new FileInputStream(file))) {
            return (AppData) in.readObject();
        } catch (IOException | ClassNotFoundException e) {
            System.out.println("Προσοχή: δεν διαβάστηκαν τα αποθηκευμένα δεδομένα (" + e.getMessage() + "). Ξεκινάμε από την αρχή.");
            return new AppData();
        }
    }
    private void saveFile(AppData data) {
        File parent = file.getAbsoluteFile().getParentFile();
        if (parent != null && !parent.exists()) {
            parent.mkdirs();
        }
        try (ObjectOutputStream out = new ObjectOutputStream(new FileOutputStream(file))) {
            out.writeObject(data);
        } catch (IOException e) {
            System.out.println("Προσοχή: δεν αποθηκεύτηκαν τα δεδομένα: " + e.getMessage());
        }
    }
}
