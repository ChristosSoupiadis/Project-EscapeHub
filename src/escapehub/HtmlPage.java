package escapehub;
/** Βοηθητικές μέθοδοι για να φτιάχνουμε σελίδες HTML από τη Java. */
public class HtmlPage {
    private HtmlPage() {
    }
    /**
     * Μετατρέπει τους ειδικούς χαρακτήρες (&lt; &gt; &amp; ") ώστε κείμενο που έγραψε χρήστης
     * να μην μπορεί να «σπάσει» τη σελίδα ή να τρέξει κώδικα (προστασία από XSS).
     * ΚΑΘΕ κείμενο που προέρχεται από χρήστη ή αρχείο περνά από εδώ.
     */
    public static String esc(String text) {
        if (text == null) {
            return "";
        }
        return text.replace("&", "&amp;")
                .replace("<", "&lt;")
                .replace(">", "&gt;")
                .replace("\"", "&quot;")
                .replace("'", "&#39;");
    }
    /** Ολόκληρη σελίδα: κεφαλίδα, μενού, μήνυμα (αν υπάρχει) και περιεχόμενο. */
    public static String page(String title, String username, String message, String body) {
        StringBuilder sb = new StringBuilder();
        sb.append("<!DOCTYPE html><html lang=\"el\"><head><meta charset=\"UTF-8\">")
                .append("<meta name=\"viewport\" content=\"width=device-width, initial-scale=1\">")
                .append("<title>").append(esc(title)).append(" · EscapeHub</title>")

                .append("<style>").append(CSS).append("</style></head><body>")
                .append("<header><a class=\"logo\" href=\"/\">EscapeHub</a>");
        if (username != null) {
            sb.append("<span>Συνδεδεμένος: <b>").append(esc(username)).append("</b></span>")
                    .append("<form method=\"post\" action=\"/logout\"><button>Αποσύνδεση</button></form>");
        }
        sb.append("</header><main>");
        if (message != null && !message.isEmpty()) {
            sb.append("<div class=\"msg\">").append(esc(message)).append("</div>");
        }
        sb.append(body).append("</main>")
                // εβδ. 6: η έκδοση που τρέχει, σε κάθε σελίδα
                .append("<footer>").append(esc(Version.current().text())).append("</footer></body></html>");

        return sb.toString();
    }
    private static final String CSS = """
            body{font-family:system-ui,Segoe UI,Arial,sans-serif;margin:0;background:#f4f5f8;color:#222}
            header{display:flex;gap:16px;align-items:center;background:#1f2a44;color:#fff;padding:10px 20px}
            header .logo{color:#fff;font-weight:700;text-decoration:none;font-size:20px;margin-right:auto}
            header form{margin:0}
            main{max-width:1000px;margin:20px auto;padding:0 16px}
            .card{background:#fff;border-radius:8px;padding:14px 18px;margin-bottom:14px;box-shadow:0 1px 3px 
#0002}
            .grid{display:grid;grid-template-columns:2fr 1fr;gap:14px}
            .msg{background:#fff7d6;border:1px solid #e8d27a;padding:10px 14px;border-radius:6px;margin
bottom:14px}
            input,select{padding:6px 8px;border:1px solid #bbb;border-radius:4px;font-size:14px}
            button{padding:6px 12px;border:0;border
radius:4px;background:#2f6fde;color:#fff;cursor:pointer;font-size:14px}
            button.small{padding:4px 8px;margin:2px;background:#56709e}
            .LOCKED{border-left:6px solid #999;opacity:.75}
            .AVAILABLE{border-left:6px solid #2f6fde}
            .SOLVED{border-left:6px solid #2e9e5b}
            .tag{font-size:12px;color:#666}
            h1,h2,h3{margin:.3em 0}
                        footer{text-align:center;font-size:12px;color:#888;padding:16px}
            ul{padding-left:20px}
            @media(max-width:700px){.grid{grid-template-columns:1fr}}
            """;
}
