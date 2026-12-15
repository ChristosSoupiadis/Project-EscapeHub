
package escapehub;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.stream.Stream;

/**
 * Διαβάζει αποστολές από αρχεία κειμένου.
 * Μορφή: μία εγγραφή ανά γραμμή, πεδία χωρισμένα με '|'.
 * Οι γραμμές με '#' είναι σχόλια.
 *  Εβδ. 7–8: προαιρετική γραμμή DEPENDS|id_γρίφου|id1, id2 (ο γρίφος ανοίγει αφού λυθούν οι id1, id2).
 */
public class MissionLoader {

    private MissionLoader() {
    }

    /** Φορτώνει όλα τα .txt του φακέλου. */
    public static List<Mission> loadFolder(String folder) {
        Path dir = Paths.get(folder);

        if (!Files.isDirectory(dir)) {
            throw new IllegalStateException(
                    "Δεν βρέθηκε ο φάκελος " + dir.toAbsolutePath());
        }

        List<Mission> result = new ArrayList<>();

        try (Stream<Path> files = Files.list(dir)) {
            List<Path> sorted = files
                    .filter(p -> p.toString().endsWith(".txt"))
                    .sorted()
                    .toList();

            for (Path file : sorted) {
                result.add(loadFile(file));
            }
        } catch (IOException e) {
            throw new IllegalStateException(
                    "Δεν διαβάζεται ο φάκελος: " + e.getMessage());
        }

        return result;
    }

    public static Mission loadFile(Path file) {
        List<String> lines;

        try {
            lines = Files.readAllLines(file, StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new IllegalStateException(
                    "Δεν διαβάζεται το " + file + ": " + e.getMessage());
        }

        Mission mission = null;
        int lineNumber = 0;

        for (String line : lines) {
            lineNumber++;
            line = line.trim();

            if (line.isEmpty() || line.startsWith("#")) {
                continue;
            }

            String[] f = line.split("\\|", -1);

            try {
                switch (f[0]) {
                    case "MISSION" -> {
                        // εβδ. 5: 6ο πεδίο προαιρετικό
                        if (f.length != 5 && f.length != 6) {
                            throw new IllegalStateException(
                                    "περίμενα 5 ή 6 πεδία, βρήκα " + f.length);
                        }

                        mission = new Mission(
                                f[1],
                                f[2],
                                f[3],
                                Integer.parseInt(f[4].trim())
                        );

                        if (f.length == 6 && !f[5].isBlank()) {
                            mission.setDifficulty(f[5].trim());
                        }
                    }

                    case "PATH" -> {
                        need(f, 4);
                        requireMission(mission).addPath(
                                new MissionPath(f[1], f[2], f[3]));
                    }

                    case "EVIDENCE" -> {
                        need(f, 4);
                        requireMission(mission).addEvidence(
                                new Evidence(f[1], f[2], f[3]));
                    }

                    case "PUZZLE" -> {
                        need(f, 11);
                        requireMission(mission).addPuzzle(createPuzzle(f));
                    }

                    case "HINT" -> {
                        need(f, 3);
                        requireMission(mission).addHint(
                                f[1].trim(), f[2]);
                    }

                    case "DEPENDS" -> {
                        // εβδ. 7–8: αλληλεξαρτώμενοι γρίφοι
                        need(f, 3);
                        addDependencies(requireMission(mission), f[1].trim(), f[2]);
                    }

                    default -> throw new IllegalStateException("άγνωστη εγγραφή '" + f[0] + "'");
                }
            } catch (RuntimeException e) {
                throw new IllegalStateException(
                        file.getFileName() + " γραμμή " + lineNumber + ": " + e.getMessage());
            }
        }

        if (mission == null) {
            throw new IllegalStateException(
                    file.getFileName() + ": λείπει η γραμμή MISSION");
        }

        MissionValidator.validate(mission);
        return mission;
    }

    /** Φτιάχνει το σωστό είδος γρίφου ανάλογα με τον τύπο. */
    private static Puzzle createPuzzle(String[] f) {
        String type = f[1];
        String id = f[2];
        String pathId = empty(f[3]) ? null : f[3];
        String title = f[4];
        String question = f[5];

        List<String> requires = empty(f[6])
                ? new ArrayList<>()
                : Arrays.asList(f[6].trim().split("\\s*,\\s*"));

        String reward = empty(f[7]) ? null : f[7];

        boolean isFinal = f[8].trim().equalsIgnoreCase("yes");

        List<String> answers = empty(f[9])
                ? new ArrayList<>()
                : Arrays.asList(f[9].trim().split("\\s*,\\s*"));

        String extra = f[10].trim();

        return switch (type) {
            case "TEXT" -> new TextPuzzle(
                    id, pathId, title, question,
                    requires, reward, isFinal, answers);

            case "EXTERNAL_DATA" -> new ExternalDataPuzzle(
                    id, pathId, title, question,
                    requires, reward, isFinal, answers, extra);

            case "SEQUENCE" -> new SequencePuzzle(
                    id, pathId, title, question,
                    requires, reward, isFinal, answers);

            case "COLLABORATIVE" -> new CollaborativePuzzle(
                    id, pathId, title, question,
                    requires, reward, isFinal, answers,
                    Integer.parseInt(extra));

            default -> throw new IllegalStateException("άγνωστος τύπος γρίφου " + type);
        };
    }

    private static boolean empty(String s) {
        return s.isBlank() || s.trim().equals("-");
    }

    private static void need(String[] fields, int count) {
        if (fields.length != count) {
            throw new IllegalStateException("περίμενα " + count + " πεδία, βρήκα " + fields.length);
        }
    }

    /**
     * Διαβάζει μια γραμμή DEPENDS (εβδ. 7–8), π.χ. {@code DEPENDS|archive-final|letter-sequence, book-author}.
     * Ο γρίφος πρέπει να έχει ήδη οριστεί με γραμμή PUZZLE πιο πάνω στο αρχείο. Γι' αυτό οι γραμμές
     * DEPENDS μπαίνουν μετά τους γρίφους, όπως και τα HINT. Αν οι γρίφοι της λίστας υπάρχουν,
     * αν δεν εξαρτάται από τον εαυτό του και αν δεν υπάρχει κύκλος, το ελέγχει μετά ο MissionValidator,
     * ώστε να εμφανιστούν όλα τα λάθη μαζί.
     */
    private static void addDependencies(Mission mission, String puzzleId, String list) {
        Puzzle puzzle = mission.getPuzzle(puzzleId);
        if (puzzle == null) {
            throw new IllegalStateException("DEPENDS για γρίφο που δεν έχει οριστεί (ακόμα): " + puzzleId
                    + ". Οι γραμμές DEPENDS μπαίνουν μετά τις γραμμές PUZZLE.");
        }
        if (empty(list)) {
            throw new IllegalStateException("DEPENDS χωρίς γρίφους για το " + puzzleId);
        }
        for (String other : list.trim().split("\\s*,\\s*")) {
            puzzle.addDependency(other);
        }
    }

    private static Mission requireMission(Mission m) {
        if (m == null) {
            throw new IllegalStateException("η γραμμή MISSION πρέπει να είναι πρώτη");
        }
        return m;
    }
}
