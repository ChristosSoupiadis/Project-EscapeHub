
package escapehub;

import java.io.IOException;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;

public class HttpHelper implements Fetcher {

    private static final String USER_AGENT =
            "EscapeHub/1.0 (university project; contact: team@example.com)";

    private static final Duration DEFAULT_TIMEOUT = Duration.ofSeconds(5);
    private static final long DEFAULT_MIN_INTERVAL_MS = 1000;

    private final Duration timeout;
    private final long minIntervalMs;
    private final HttpClient client;
    private long lastRequest = 0;

    public HttpHelper() {
        this(DEFAULT_TIMEOUT, DEFAULT_MIN_INTERVAL_MS);
    }

    public HttpHelper(Duration timeout, long minIntervalMs) {
        this.timeout = timeout;
        this.minIntervalMs = minIntervalMs;
        this.client = HttpClient.newBuilder()
                .connectTimeout(timeout)
                .build();
    }

    @Override
    public String get(String url, String accept) {
        waitForTurn();

        HttpRequest request = HttpRequest.newBuilder(URI.create(url))
                .timeout(timeout)
                .header("User-Agent", USER_AGENT)
                .header("Accept", accept)
                .GET()
                .build();

        try {
            HttpResponse<String> response =
                    client.send(request, HttpResponse.BodyHandlers.ofString());

            int code = response.statusCode();

            if (code == 429) {
                throw new ExternalApiException(
                        "πάρα πολλά αιτήματα, δοκίμασε σε λίγο (429)");
            }

            if (code != 200) {
                throw new ExternalApiException(
                        "η υπηρεσία απάντησε με σφάλμα " + code);
            }

            return response.body();

        } catch (IOException e) {
            throw new ExternalApiException(
                    "δεν υπάρχει σύνδεση ή η υπηρεσία άργησε ("
                            + e.getClass().getSimpleName() + ")");

        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new ExternalApiException("το αίτημα διακόπηκε");
        }
    }

    public static String encode(String text) {
        return URLEncoder.encode(text, StandardCharsets.UTF_8);
    }

    private synchronized void waitForTurn() {
        long wait = lastRequest + minIntervalMs - System.currentTimeMillis();

        if (wait > 0) {
            try {
                Thread.sleep(wait);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        }

        lastRequest = System.currentTimeMillis();
    }
}
