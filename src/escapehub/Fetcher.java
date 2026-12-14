
package escapehub;

/**
 * Κάτι που φέρνει το κείμενο μιας διεύθυνσης URL.
 */
public interface Fetcher {

    /**
     * Επιστρέφει το σώμα της απάντησης.
     * Σε κάθε πρόβλημα πετάει ExternalApiException.
     */
    String get(String url, String accept);
}
