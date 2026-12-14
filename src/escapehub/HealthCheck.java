package escapehub;

import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URI;
import java.nio.charset.StandardCharsets;

/**
 * Έλεγχος υγείας για το Docker (εβδ. 6).
 *
 * <p>Το Docker ρωτά κάθε λίγα δευτερόλεπτα «είναι ζωντανή η εφαρμογή;» (εντολή HEALTHCHECK στο Dockerfile).
 * Η εικόνα JRE δεν έχει πάντα {@code curl} ή {@code wget}, οπότε ο έλεγχος γίνεται με αυτή τη μικρή κλάση
 * Java, που υπάρχει ήδη μέσα στο image. Την καλεί η ίδια η main με το όρισμα {@code --health}:
 * <pre>
 *   java -cp out escapehub.Main --health     → ελέγχει το http://localhost:8080/health
 * </pre>
 * (η θύρα έρχεται από το ESCAPEHUB_PORT, όπως και στον server). Η εφαρμογή συνεχίζει να έχει
 * <b>μία</b> main ({@link Main}), όπως ζητά η εκφώνηση.
 * Τελειώνει με κωδικό 0 (υγιής) ή 1 (κάτι δεν πάει καλά). Το Docker δείχνει την κατάσταση στο
 * {@code docker ps} ως «healthy» ή «unhealthy».
 */
public final class HealthCheck {

    /** Πόσο περιμένει απάντηση (ms). Αν ο server δεν απαντά σε 3 δευτερόλεπτα, θεωρείται «κολλημένος». */
    static final int TIMEOUT_MS = 3000;

    private HealthCheck() {
    }

    /**
     * Ελέγχει τον server στη θύρα των ρυθμίσεων και επιστρέφει τον κωδικό εξόδου για το Docker.
     * @return 0 αν ο server είναι υγιής, 1 αν όχι
     */
    static int run(ServerConfig config) {
        String url = "http://localhost:" + config.getPort() + "/health";
        String problem = check(url);
        if (problem == null) {
            System.out.println("OK " + url);
            return 0;
        }
        System.out.println("UNHEALTHY " + url + ": " + problem);
        return 1;
    }

    /**
     * Ελέγχει μια διεύθυνση /health.
     * @return null αν όλα είναι εντάξει, αλλιώς τι πήγε στραβά (για τα logs και τα tests)
     */
    static String check(String url) {
        HttpURLConnection conn = null;
        try {
            conn = (HttpURLConnection) URI.create(url).toURL().openConnection();
            conn.setConnectTimeout(TIMEOUT_MS);
            conn.setReadTimeout(TIMEOUT_MS);
            int code = conn.getResponseCode();
            if (code != 200) {
                return "κωδικός HTTP " + code;
            }
            String body;
            try (InputStream in = conn.getInputStream()) {
                body = new String(in.readAllBytes(), StandardCharsets.UTF_8);
            }
            if (!body.startsWith("OK")) {
                return "απρόσμενη απάντηση: " + body;
            }
            return null;
        } catch (IOException e) {
            return "δεν απαντά (" + e.getClass().getSimpleName() + ": " + e.getMessage() + ")";
        } finally {
            if (conn != null) {
                conn.disconnect();
            }
        }
    }
}
