package escapehub;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;
/**
 * Διαβάζει τα δεδομένα μιας φόρμας ή ενός URL, π.χ. "name=ann&password=123"
 * και τα κάνει χάρτη: name → ann, password → 123.
 */
public class FormData {
    private final Map<String, String> values = new HashMap<>();

    public FormData(String text) {
        if (text == null || text.isEmpty()) {
            return;
        }
        for (String pair : text.split("&")) {
            String[] kv = pair.split("=", 2);
            String key = decode(kv[0]);
            String value = kv.length > 1 ? decode(kv[1]) : "";
            values.put(key, value);
        }

    }
    /** Η τιμή ενός πεδίου ή "" αν δεν υπάρχει. */
    public String get(String name) {
        return values.getOrDefault(name, "");
    }
    private static String decode(String s) {
        return URLDecoder.decode(s, StandardCharsets.UTF_8); // "+" → κενό, "%CE%B1" → "α"
    }
}
