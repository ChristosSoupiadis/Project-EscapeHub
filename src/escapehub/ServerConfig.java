package escapehub;

import java.util.List;
import java.util.Map;

/**
 * Οι ρυθμίσεις του server από τις μεταβλητές περιβάλλοντος (εβδ. 6, Docker).
 *
 * <p>Μέσα στο Docker δεν υπάρχει κανείς να απαντήσει στο μενού ή να αλλάξει αρχεία, οπότε η εφαρμογή
 * ρυθμίζεται με μεταβλητές περιβάλλοντος (τις ορίζουν το Dockerfile και το docker-compose.yml):
 * <table>
 *   <caption>Μεταβλητές</caption>
 *   <tr><th>Μεταβλητή</th><th>Τιμές</th><th>Αν λείπει</th></tr>
 *   <tr><td>ESCAPEHUB_MODE</td><td>{@code web} ή {@code menu}</td><td>{@code menu}</td></tr>
 *   <tr><td>ESCAPEHUB_HOST</td><td>π.χ. {@code 0.0.0.0} (Docker)</td><td>{@code localhost}</td></tr>
 *   <tr><td>ESCAPEHUB_PORT</td><td>1–65535</td><td>{@code 8080}</td></tr>
 * </table>
 *
 * <p>Πριν, κάθε κλάση διάβαζε μόνη της το {@code System.getenv}. Τώρα όλα γίνονται εδώ, σε ένα σημείο,
 * με έλεγχο τιμών και καθαρά μηνύματα. Το {@link #from(Map, List)} παίρνει τις μεταβλητές ως Map,
 * ώστε να δοκιμάζεται στα tests χωρίς να αλλάξουμε το πραγματικό περιβάλλον.
 */
public final class ServerConfig {

    /** Η θύρα αν δεν οριστεί άλλη. */
    public static final int DEFAULT_PORT = 8080;
    /** Η διεύθυνση αν δεν οριστεί άλλη: μόνο ο δικός μας υπολογιστής. */
    public static final String DEFAULT_HOST = "localhost";

    private final boolean webOnly;
    private final String host;
    private final int port;
    private final List<String> warnings;

    private ServerConfig(boolean webOnly, String host, int port, List<String> warnings) {
        this.webOnly = webOnly;
        this.host = host;
        this.port = port;
        this.warnings = List.copyOf(warnings);
    }

    /** Οι ρυθμίσεις από το πραγματικό περιβάλλον και τα ορίσματα της main. */
    public static ServerConfig fromEnvironment(String[] args) {
        return from(System.getenv(), List.of(args));
    }

    /**
     * Οι ρυθμίσεις από ένα «περιβάλλον» (Map) και τα ορίσματα της γραμμής εντολών.
     * Λάθος τιμές ΔΕΝ σταματούν το πρόγραμμα: χρησιμοποιείται η προεπιλογή και γράφεται προειδοποίηση,
     * ώστε ένα τυπογραφικό λάθος στο docker-compose.yml να φαίνεται στα logs αλλά να μη ρίχνει την εφαρμογή.
     */
    public static ServerConfig from(Map<String, String> env, List<String> args) {
        List<String> warnings = new java.util.ArrayList<>();

        // 1. Τρόπος λειτουργίας: «--web» στη γραμμή εντολών ή ESCAPEHUB_MODE=web
        boolean webOnly = args.contains("--web");
        String mode = clean(env.get("ESCAPEHUB_MODE"));
        if (mode != null) {
            if (mode.equalsIgnoreCase("web")) {
                webOnly = true;
            } else if (!mode.equalsIgnoreCase("menu")) {
                warnings.add("ESCAPEHUB_MODE=" + mode + ": άγνωστη τιμή (web ή menu), χρησιμοποιείται το μενού");
            }
        }

        // 2. Διεύθυνση: στο Docker 0.0.0.0, αλλιώς localhost
        String host = clean(env.get("ESCAPEHUB_HOST"));
        if (host == null) {
            host = DEFAULT_HOST;
        } else if (host.contains(" ") || host.contains("/")) {
            warnings.add("ESCAPEHUB_HOST=" + host + ": μη έγκυρη διεύθυνση, χρησιμοποιείται " + DEFAULT_HOST);
            host = DEFAULT_HOST;
        }

        // 3. Θύρα: αριθμός 1–65535
        int port = DEFAULT_PORT;
        String portText = clean(env.get("ESCAPEHUB_PORT"));
        if (portText != null) {
            try {
                int value = Integer.parseInt(portText);
                if (value < 1 || value > 65535) {
                    warnings.add("ESCAPEHUB_PORT=" + portText + ": εκτός ορίων 1–65535, χρησιμοποιείται " + DEFAULT_PORT);
                } else {
                    port = value;
                }
            } catch (NumberFormatException e) {
                warnings.add("ESCAPEHUB_PORT=" + portText + ": δεν είναι αριθμός, χρησιμοποιείται " + DEFAULT_PORT);
            }
        }
        return new ServerConfig(webOnly, host, port, warnings);
    }

    /** Κενό ή μόνο κενά → null, αλλιώς το κείμενο χωρίς κενά στις άκρες. */
    private static String clean(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        return value.trim();
    }

    /** true: ξεκινά κατευθείαν ο web server, χωρίς μενού (Docker). */
    public boolean isWebOnly() {
        return webOnly;
    }

    public String getHost() {
        return host;
    }

    public int getPort() {
        return port;
    }

    /** Προειδοποιήσεις για λάθος τιμές (κενή λίστα αν όλα είναι σωστά). */
    public List<String> getWarnings() {
        return warnings;
    }

    /** Η διεύθυνση για τον browser. Το 0.0.0.0 δεν ανοίγει σε browser, οπότε δείχνουμε localhost. */
    public String browserUrl() {
        String shown = "0.0.0.0".equals(host) ? "localhost" : host;
        return "http://" + shown + ":" + port;
    }

    /** Μία γραμμή για την κονσόλα / τα logs του container. */
    public String describe() {
        return (webOnly ? "web" : "μενού") + ", ακούει στο " + host + ":" + port;
    }
}
