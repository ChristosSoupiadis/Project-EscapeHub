package escapehub;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.List;
import java.util.Map;
/**
 * Αποθήκευση του AppData σε βάση MySQL με JDBC (εβδ. 5).
 * Κάνει ό,τι και η αποθήκευση σε αρχείο: load() διαβάζει όλα, save() γράφει όλα.
 * Ο υπόλοιπος κώδικας δεν το ξέρει: το καλεί μόνο η DataStore.
 */

public class MySqlStore {
    /** Οι πίνακες. Φτιάχνονται μόνοι τους την πρώτη φορά (CREATE TABLE IF NOT EXISTS). */
    private static final String[] TABLES = {
            "CREATE TABLE IF NOT EXISTS users (username VARCHAR(30) PRIMARY KEY, password_hash CHAR(64) NOT NULL)",
            "CREATE TABLE IF NOT EXISTS teams (invite_code VARCHAR(10) PRIMARY KEY, name VARCHAR(40) NOT NULL, owner VARCHAR(30) NOT NULL)",
            "CREATE TABLE IF NOT EXISTS team_members (invite_code VARCHAR(10) NOT NULL, username VARCHAR(30) NOT NULL,"
            + " position INT NOT NULL, PRIMARY KEY (invite_code, username))",
            "CREATE TABLE IF NOT EXISTS sessions (team_code VARCHAR(10) NOT NULL, mission_id VARCHAR(50) NOT NULL,"
            + " started_at BIGINT NOT NULL, completed_at BIGINT NOT NULL, wrong_answers INT NOT NULL,"
            + " PRIMARY KEY (team_code, mission_id))",
            "CREATE TABLE IF NOT EXISTS session_solved (team_code VARCHAR(10) NOT NULL, mission_id VARCHAR(50) NOT NULL,"
            + " puzzle_id VARCHAR(50) NOT NULL, PRIMARY KEY (team_code, mission_id, puzzle_id))",
            "CREATE TABLE IF NOT EXISTS session_evidence (team_code VARCHAR(10) NOT NULL, mission_id VARCHAR(50) NOT NULL,"
            + " evidence_id VARCHAR(50) NOT NULL, found_by VARCHAR(30) NOT NULL, found_at BIGINT NOT NULL,"
            + " PRIMARY KEY (team_code, mission_id, evidence_id))",
            "CREATE TABLE IF NOT EXISTS session_sequence (team_code VARCHAR(10) NOT NULL, mission_id VARCHAR(50) NOT NULL,"
            + " puzzle_id VARCHAR(50) NOT NULL, steps INT NOT NULL, PRIMARY KEY (team_code, mission_id, puzzle_id))",
            "CREATE TABLE IF NOT EXISTS session_contributions (team_code VARCHAR(10) NOT NULL, mission_id VARCHAR(50) NOT NULL,"
            + " puzzle_id VARCHAR(50) NOT NULL, part INT NOT NULL, username VARCHAR(30) NOT NULL,"
            + " PRIMARY KEY (team_code, mission_id, puzzle_id, part))",
            "CREATE TABLE IF NOT EXISTS session_hints (team_code VARCHAR(10) NOT NULL, mission_id VARCHAR(50) NOT NULL,"
            + " puzzle_id VARCHAR(50) NOT NULL, PRIMARY KEY (team_code, mission_id, puzzle_id))"
};
/** Με αυτή τη σειρά σβήνονται πριν γραφτούν ξανά (πρώτα τα «παιδιά», μετά οι γονείς). */
private static final String[] DELETE_ORDER = {
        "session_hints", "session_contributions", "session_sequence", "session_evidence", "session_solved",
        "sessions", "team_members", "teams", "users"
};
private final String url;
private final String user;
private final String password;
public MySqlStore(String url, String user, String password) {
    this.url = url;
    this.user = user;
    this.password = password;
}
private Connection connect() throws SQLException {
    Connection conn = DriverManager.getConnection(url, user, password);
    try (Statement st = conn.createStatement()) {
        for (String sql : TABLES) {
            st.executeUpdate(sql);
        }
    }
    return conn;
}
/** true αν η βάση δεν έχει ακόμα κανέναν χρήστη (για τη μεταφορά από το παλιό αρχείο). */
public boolean isEmpty() throws SQLException {
    try (Connection conn = connect();
         Statement st = conn.createStatement();
         ResultSet rs = st.executeQuery("SELECT COUNT(*) FROM users")) {
        rs.next();
        return rs.getInt(1) == 0;
    }
}
// ===================== ΦΟΡΤΩΣΗ =====================
public AppData load() throws SQLException {
    AppData data = new AppData();
    try (Connection conn = connect(); Statement st = conn.createStatement()) {
        try (ResultSet rs = st.executeQuery("SELECT username, password_hash FROM users")) {
            while (rs.next()) {
                User u = new User(rs.getString(1), rs.getString(2));
                data.getUsers().put(u.getUsername(), u);
            }
        }
        try (ResultSet rs = st.executeQuery("SELECT invite_code, name, owner FROM teams")) {
            while (rs.next()) {
                Team t = new Team(rs.getString(2), rs.getString(1), rs.getString(3)); // ο δημιουργόςμπαίνει μόνος του
                data.getTeams().put(t.getInviteCode(), t);
            }
        }
        try (ResultSet rs = st.executeQuery("SELECT invite_code, username FROM team_members ORDER BY invite_code, position")) {
                while (rs.next()) {
            Team t = data.getTeams().get(rs.getString(1));
            if (t != null && !t.isMember(rs.getString(2))) {
                t.addMember(rs.getString(2));
            }
        }
    }
    try (ResultSet rs = st.executeQuery("SELECT team_code, mission_id, started_at, completed_at, wrong_answers FROM sessions")) {
                while (rs.next()) {
        GameSession s = new GameSession(rs.getString(1), rs.getString(2), rs.getLong(3));
        if (rs.getLong(4) != 0) {
            s.markCompleted(rs.getLong(4));
        }
        for (int i = 0; i < rs.getInt(5); i++) {
            s.addWrongAnswer();
        }
        data.getSessions().put(GameSession.key(s.getTeamCode(), s.getMissionId()), s);
    }
}
            try (ResultSet rs = st.executeQuery("SELECT team_code, mission_id, puzzle_id FROM session_solved")) {
                while (rs.next()) {
GameSession s = session(data, rs);
                    if (s != null){
                        s.markSolved(rs.getString(3));
                    }
        }
        }
        try (ResultSet rs = st.executeQuery(
        "SELECT team_code, mission_id, evidence_id, found_by, found_at FROM session_evidence ORDER BY found_at")) {
                while (rs.next()) {
GameSession s = session(data, rs);
                    if (s != null) {
                        s.addEvidence(rs.getString(3), rs.getString(4), rs.getLong(5));
                    }
        }
        }
        try (ResultSet rs = st.executeQuery("SELECT team_code, mission_id, puzzle_id, steps FROM session_sequence")) {
                while (rs.next()) {
GameSession s = session(data, rs);
                    if (s != null) {
                        s.setSequenceProgress(rs.getString(3), rs.getInt(4));
                    }
        }
        }
        try (ResultSet rs = st.executeQuery("SELECT team_code, mission_id, puzzle_id, part, username FROM session_contributions")) {
                while (rs.next()) {
GameSession s = session(data, rs);
                    if (s != null) {
                        s.getContributions(rs.getString(3)).put(rs.getInt(4), rs.getString(5));
                    }
        }
        }
        try (ResultSet rs = st.executeQuery("SELECT team_code, mission_id, puzzle_id FROM session_hints"))
        {
        while (rs.next()) {
GameSession s = session(data, rs);
                    if (s != null) {
                        s.useHint(rs.getString(3));
                    }
        }
        }
        }
        return data;
    }
/** Η συνεδρία στην οποία ανήκει η γραμμή (στήλες 1 και 2: ομάδα, αποστολή). */
private static GameSession session(AppData data, ResultSet rs) throws SQLException {
    return data.getSessions().get(GameSession.key(rs.getString(1), rs.getString(2)));
}
// ===================== ΑΠΟΘΗΚΕΥΣΗ =====================
/**
 * Γράφει ΟΛΑ τα δεδομένα μέσα σε μία συναλλαγή (transaction): σβήνει τα παλιά και βάζει τα νέα.
 * Αν κάτι αποτύχει στη μέση, rollback: η βάση μένει όπως ήταν πριν.
 */
public void save(AppData data) throws SQLException {
    try (Connection conn = connect()) {
        conn.setAutoCommit(false);
        try {
            try (Statement st = conn.createStatement()) {
                for (String table : DELETE_ORDER) {
                    st.executeUpdate("DELETE FROM " + table); // σταθερά ονόματα, όχι κείμενο χρήστη
                }
            }
            saveUsersAndTeams(conn, data);
            saveSessions(conn, data);
            conn.commit();
        } catch (SQLException e) {
            conn.rollback();
            throw e;
        }
    }
}
private void saveUsersAndTeams(Connection conn, AppData data) throws SQLException {
    // PreparedStatement με ?: οι τιμές δεν μπαίνουν ποτέ μέσα στο κείμενο του SQL (προστασία από SQLinjection)
    try (PreparedStatement ps = conn.prepareStatement("INSERT INTO users (username, password_hash) VALUES(?, ?)")) {
    for (User u : data.getUsers().values()) {
        ps.setString(1, u.getUsername());
        ps.setString(2, u.getPasswordHash());
        ps.addBatch();
    }
    ps.executeBatch();
}
        try (PreparedStatement teams = conn.prepareStatement("INSERT INTO teams (invite_code, name, owner) VALUES (?, ?, ?)");
PreparedStatement members = conn.prepareStatement(
        "INSERT INTO team_members (invite_code, username, position) VALUES (?, ?, ?)")) {
        for (Team t : data.getTeams().values()) {
        teams.setString(1, t.getInviteCode());
        teams.setString(2, t.getName());
        teams.setString(3, t.getOwner());
        teams.addBatch();
List<String> list = t.getMembers();
                for (int i = 0; i < list.size(); i++) {
        members.setString(1, t.getInviteCode());
        members.setString(2, list.get(i));
        members.setInt(3, i);
                    members.addBatch();
                }
                        }
                        teams.executeBatch();
            members.executeBatch();
        }
                }
private void saveSessions(Connection conn, AppData data) throws SQLException {
    try (PreparedStatement ses = conn.prepareStatement(
            "INSERT INTO sessions (team_code, mission_id, started_at, completed_at, wrong_answers) VALUES ?, ?, ?, ?, ?)");
    PreparedStatement solved = conn.prepareStatement(
            "INSERT INTO session_solved (team_code, mission_id, puzzle_id) VALUES (?, ?, ?)");
    PreparedStatement evidence = conn.prepareStatement(
            "INSERT INTO session_evidence (team_code, mission_id, evidence_id, found_by, found_at) VALUES (?, ?, ?, ?, ?)");
    PreparedStatement sequence = conn.prepareStatement("INSERT INTO session_sequence (team_code, mission_id, puzzle_id, steps) VALUES (?, ?, ?, ?)");
    PreparedStatement contrib = conn.prepareStatement(
            "INSERT INTO session_contributions (team_code, mission_id, puzzle_id, part, username) VALUES (?, ?, ?, ?, ?)");
    PreparedStatement hints = conn.prepareStatement(
            "INSERT INTO session_hints (team_code, mission_id, puzzle_id) VALUES (?, ?, ?)")) {
        for (GameSession s : data.getSessions().values()) {
            String team = s.getTeamCode();
            String mission = s.getMissionId();
            ses.setString(1, team);
            ses.setString(2, mission);
            ses.setLong(3, s.getStartedAt());
            ses.setLong(4, s.getCompletedAt());
            ses.setInt(5, s.getWrongAnswers());
            ses.addBatch();
            for (String puzzleId : s.getSolvedPuzzles()) {
                solved.setString(1, team);
                solved.setString(2, mission);
                solved.setString(3, puzzleId);
                solved.addBatch();
            }
            for (FoundEvidence f : s.getFoundEvidence()) {
                evidence.setString(1, team);
                evidence.setString(2, mission);
                evidence.setString(3, f.getEvidenceId());
                evidence.setString(4, f.getFoundBy());
                evidence.setLong(5, f.getFoundAt());
                evidence.addBatch();
            }
            for (Map.Entry<String, Integer> e : s.getAllSequenceProgress().entrySet()) {
                sequence.setString(1, team);
                sequence.setString(2, mission);
                sequence.setString(3, e.getKey());
                sequence.setInt(4, e.getValue());
                sequence.addBatch();
            }
            for (Map.Entry<String, Map<Integer, String>> p : s.getAllContributions().entrySet()) {
                for (Map.Entry<Integer, String> c : p.getValue().entrySet()) {
                    contrib.setString(1, team);
                    contrib.setString(2, mission);
                    contrib.setString(3, p.getKey());
                    contrib.setInt(4, c.getKey());
                    contrib.setString(5, c.getValue());
                    contrib.addBatch();
                }
            }
            for (String puzzleId : s.getUsedHints()) {
                hints.setString(1, team);
                hints.setString(2, mission);
                hints.setString(3, puzzleId);
                hints.addBatch();
            }
        }
        ses.executeBatch();
        solved.executeBatch();
        evidence.executeBatch();
        sequence.executeBatch();
        contrib.executeBatch();
        hints.executeBatch();
    }
}
}
