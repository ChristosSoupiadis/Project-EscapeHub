package escapehub;
/** Ένα αποτέλεσμα αναζήτησης στο Wikidata: κωδικός Q, όνομα και σύντομη περιγραφή. */
public class WikidataEntity {
    private final String id;
    private final String label;
    private final String description;
    public WikidataEntity(String id, String label, String description) {
        this.id = id;
        this.label = label;
        this.description = description;
    }
    public String getId() {
        return id;
    }
    public String getLabel() {
        return label;
    }
    public String getDescription() {
        return description;
    }
    @Override
    public String toString() {
        return label + " (" + id + ")" + (description == null ? "" : " - " + description);
    }
}

