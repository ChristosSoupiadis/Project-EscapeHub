package escapehub;

import java.util.ArrayList;
import java.util.List;

/**
 * Οι αναζητήσεις που βλέπει ο παίκτης. Η authorOfBook συνδέει τις δύο πηγές (R6):
 * το αποτέλεσμα του Open Library (συγγραφέας) γίνεται είσοδος στο Wikidata.
 */
public class SearchService {

    private final WikidataClient wikidata;
    private final OpenLibraryClient openLibrary;

    public SearchService(WikidataClient wikidata, OpenLibraryClient openLibrary) {
        this.wikidata = wikidata;
        this.openLibrary = openLibrary;
    }

    public List<String> person(String name) {
        List<String> lines = new ArrayList<>();
        List<WikidataEntity> found = wikidata.search(name);
        if (found.isEmpty()) {
            lines.add("Δεν βρέθηκε κανείς.");
            return lines;
        }
        for (WikidataEntity e : found) {
            lines.add(e.toString());
        }
        WikidataEntity first = found.get(0);
        lines.add("Στοιχεία για " + first.getLabel() + ":");
        lines.addAll(wikidata.facts(first.getId()));
        return lines;
    }

    public List<String> books(String title) {
        List<String> lines = new ArrayList<>();
        for (Book b : openLibrary.search(title)) {
            lines.add(b.toString());
        }
        if (lines.isEmpty()) {
            lines.add("Δεν βρέθηκε βιβλίο.");
        }
        return lines;
    }

    public List<String> authorOfBook(String title) {
        List<String> lines = new ArrayList<>();
        for (Book b : openLibrary.search(title)) {
            if (b.getAuthor() != null) {
                lines.add("Open Library: " + b);
                lines.add("Wikidata για τον/την " + b.getAuthor() + ":");
                lines.addAll(person(b.getAuthor()));
                return lines;
            }
        }
        lines.add("Δεν βρέθηκε βιβλίο με συγγραφέα.");
        return lines;
    }
}
