import java.sql.*;
import java.nio.file.*;
import java.io.*;
import java.util.*;

// Handles database connections, searches, record changes, and trades
// Both the GUI and DatabaseTests use these methods
public class CardDatabase {
    final Properties config;

    // Read the database URL, username, and password from the settings file
    public CardDatabase(String path) throws IOException {
        config = new Properties();
        try (InputStream in = Files.newInputStream(Paths.get(path))) {
            config.load(in);
        }
    }

    public Connection connect() throws SQLException {
        Properties p = new Properties();
        p.setProperty("user", config.getProperty("user", ""));
        p.setProperty("password", config.getProperty("password", ""));
        p.setProperty("connectTimeout", "10");
        p.setProperty("socketTimeout", "60");
        return DriverManager.getConnection(config.getProperty("url"), p);
    }

    // Hold a query's column headings and rows so the GUI can display them
    public static class Data {
        String[] columns;
        List<Object[]> rows = new ArrayList<>();

        Data(String[] c) {
            columns = c;
        }
    }

    // Run a SELECT query and return its results
    // setObject supplies values for the ? placeholders without joining input into SQL
    public static Data query(Connection c, String sql, Object... args) throws SQLException {
        try (PreparedStatement ps = c.prepareStatement(sql)) {
            ps.setQueryTimeout(45);
            for (int i = 0; i < args.length; i++) ps.setObject(i + 1, args[i]);

            try (ResultSet rs = ps.executeQuery()) {
                ResultSetMetaData m = rs.getMetaData();
                String[] cols = new String[m.getColumnCount()];
                for (int i = 0; i < cols.length; i++) cols[i] = m.getColumnLabel(i + 1);
                Data d = new Data(cols);

                while (rs.next()) {
                    Object[] row = new Object[cols.length];
                    for (int i = 0; i < cols.length; i++) row[i] = rs.getObject(i + 1);
                    d.rows.add(row);
                }
                return d;
            }
        }
    }

    // Run an INSERT, UPDATE, or DELETE and return the number of affected rows
    public static int execute(Connection c, String sql, Object... args) throws SQLException {
        try (PreparedStatement ps = c.prepareStatement(sql)) {
            ps.setQueryTimeout(45);
            for (int i = 0; i < args.length; i++) ps.setObject(i + 1, args[i]);
            return ps.executeUpdate();
        }
    }

    // Describe a table available in Manage records
    // The first 'keys' columns identify a row. Wishlist uses two key columns
    public static class Entity {
        final String table;
        final String[] cols;
        final int keys;

        Entity(String t, int k, String fields) {
            table = t;
            keys = k;
            cols = fields.split(",");
        }

        public String toString() {
            return table;
        }
    }

    // Use only these fixed table and column names when building record queries
    public static final Entity[] ENTITIES = {
        new Entity("Collector", 1, "collector_id,username,email,role"),
        new Entity("Card", 1, "card_id,card_number,variant,set_id,player_id,team_id,league_id"),
        new Entity("CardCopy", 1, "copy_id,card_id,owner_id,condition,acquisition_date,available_for_trade"),
        new Entity("Wishlist", 2, "collector_id,card_id"),
        new Entity("CardSet", 1, "set_id,name,publisher,season"),
        new Entity("Player", 1, "player_id,name,nationality"),
        new Entity("Team", 1, "team_id,name,country"),
        new Entity("League", 1, "league_id,name,country")
    };

    static void allowed(Entity e) {
        if (!Arrays.asList(ENTITIES).contains(e)) {
            throw new IllegalArgumentException("Unknown record type.");
        }
    }

    // Search all columns of the chosen table. Empty text matches all records
    public Data browse(Entity e, String term) throws SQLException {
        allowed(e);
        List<String> filters = new ArrayList<>();
        List<Object> args = new ArrayList<>();
        for (String col : e.cols) {
            filters.add("CAST(" + col + " AS TEXT) ILIKE ?");
            args.add("%" + term + "%");
        }
        try (Connection c = connect()) {
            return query(c, "SELECT " + String.join(",", e.cols)
                    + " FROM " + e.table
                    + " WHERE " + String.join(" OR ", filters)
                    + " ORDER BY " + e.cols[0] + " LIMIT 500", args.toArray());
        }
    }

    // Check text from a form and convert numbers, dates, and true/false values
    public static Object value(String col, String text) {
        text = text.trim();
        if (text.isEmpty()) throw new IllegalArgumentException(col + " is required.");

        if (col.endsWith("_id") || col.equals("season")) {
            try {
                int n = Integer.parseInt(text);
                if (n <= 0) throw new NumberFormatException();
                return n;
            } catch (NumberFormatException ex) {
                throw new IllegalArgumentException(col + " must be a positive whole number.");
            }
        }
        if (col.equals("acquisition_date")) {
            try {
                return java.sql.Date.valueOf(java.time.LocalDate.parse(text));
            } catch (Exception ex) {
                throw new IllegalArgumentException("Use a valid date in YYYY-MM-DD format.");
            }
        }
        if (col.equals("available_for_trade")) {
            if (!text.equals("true") && !text.equals("false")) {
                throw new IllegalArgumentException("Availability must be true or false.");
            }
            return Boolean.valueOf(text);
        }
        return text;
    }

    // Add a new row, or update the editable columns of an existing row
    public void save(Entity e, Object[] values, boolean edit) throws SQLException {
        allowed(e);
        try (Connection c = connect()) {
            if (!edit) {
                execute(c, "INSERT INTO " + e.table
                        + " (" + String.join(",", e.cols) + ") VALUES ("
                        + String.join(",", Collections.nCopies(e.cols.length, "?")) + ")", values);
            } else {
                if (e.keys == e.cols.length) {
                    throw new IllegalArgumentException("Remove this wishlist entry and add its replacement.");
                }
                List<String> sets = new ArrayList<>(), where = new ArrayList<>();
                List<Object> args = new ArrayList<>();
                for (int i = e.keys; i < e.cols.length; i++) {
                    // Copy ownership changes through a trade, not the edit form
                    if (e.table.equals("CardCopy")
                            && (e.cols[i].equals("owner_id") || e.cols[i].equals("card_id"))) continue;
                    sets.add(e.cols[i] + "=?");
                    args.add(values[i]);
                }
                for (int i = 0; i < e.keys; i++) {
                    where.add(e.cols[i] + "=?");
                    args.add(values[i]);
                }
                if (execute(c, "UPDATE " + e.table + " SET " + String.join(",", sets)
                        + " WHERE " + String.join(" AND ", where), args.toArray()) != 1) {
                    throw new SQLException("The record no longer exists. Refresh the table.");
                }
            }
        }
    }

    // Delete the row identified by its key. Database rules may block deletion
    public void delete(Entity e, Object[] row) throws SQLException {
        allowed(e);
        List<String> where = new ArrayList<>();
        Object[] args = Arrays.copyOf(row, e.keys);
        for (int i = 0; i < e.keys; i++) where.add(e.cols[i] + "=?");
        try (Connection c = connect()) {
            if (execute(c, "DELETE FROM " + e.table
                    + " WHERE " + String.join(" AND ", where), args) != 1) {
                throw new SQLException("The record no longer exists. Refresh the table.");
            }
        }
    }

    static final String[] REPORT_NAMES = {
        "Collection details", "Set completion progress", "Available wishlist matches",
        "Fully collected sets", "Collector ranking", "Trade history"
    };

    // Read the chosen report from sql/report1.sql through sql/report6.sql
    // Supply the collector ID wherever that report needs it
    public Data report(int index, int collector) throws Exception {
        if (index < 0 || index >= 6) throw new IllegalArgumentException("Unknown report.");
        String sql = new String(Files.readAllBytes(Paths.get("sql/report" + (index + 1) + ".sql")),
                java.nio.charset.StandardCharsets.UTF_8);
        int count = sql.split(":collector_id", -1).length - 1;
        Object[] args = new Object[count];
        Arrays.fill(args, collector);
        try (Connection c = connect()) {
            return query(c, sql.replace(":collector_id", "?"), args);
        }
    }

    // Search the catalog using the five text fields in the first tab
    public Data catalog(String player, String team, String league, String set, String variant) throws SQLException {
        try (Connection c = connect()) {
            return query(c,
                    "SELECT c.card_id,p.name AS player,t.name AS team,l.name AS league," + "s.name AS card_set,c.card_number,c.variant FROM Card c "
                    + "JOIN Player p ON p.player_id=c.player_id "
                    + "JOIN Team t ON t.team_id=c.team_id "
                    + "JOIN League l ON l.league_id=c.league_id "
                    + "JOIN CardSet s ON s.set_id=c.set_id "
                    + "WHERE p.name ILIKE ? AND t.name ILIKE ? AND l.name ILIKE ? "
                    + "AND s.name ILIKE ? AND c.variant ILIKE ? ORDER BY c.card_id LIMIT 500",
                    "%" + player + "%", "%" + team + "%", "%" + league + "%",
                    "%" + set + "%", "%" + variant + "%");
        }
    }

    public Data availableCopies(int card) throws SQLException {
        try (Connection c = connect()) {
            return query(c, "SELECT copy_id,owner_id,condition FROM CardCopy " + "WHERE card_id=? AND available_for_trade", card);
        }
    }

    // List offers with both collectors' usernames
    public Data trades() throws SQLException {
        try (Connection c = connect()) {
            return query(c,
                    "SELECT o.trade_id,s.username AS sender,r.username AS recipient," + "o.status,o.creation_date,o.completion_date FROM TradeOffer o "
                            + "JOIN Collector s ON s.collector_id=o.sender_id "
                            + "JOIN Collector r ON r.collector_id=o.recipient_id ORDER BY o.trade_id DESC");
        }
    }

    // Show the copies included in one offer and who currently owns them
    public Data contents(int trade) throws SQLException {
        try (Connection c = connect()) {
            return query(c,
                    "SELECT tc.copy_id,tc.side,cc.owner_id AS current_owner,"
                            + "c.card_number,c.variant,p.name AS player FROM TradeContent tc "
                            + "JOIN CardCopy cc ON cc.copy_id=tc.copy_id "
                            + "JOIN Card c ON c.card_id=cc.card_id "
                            + "JOIN Player p ON p.player_id=c.player_id "
                            + "WHERE tc.trade_id=? ORDER BY tc.side,tc.copy_id", trade);
        }
    }

    // Convert a list such as "1, 2, 3" into checked copy IDs
    public static List<Integer> ids(String raw) {
        List<Integer> result = new ArrayList<>();
        for (String s : raw.trim().split("[,\\s]+")) result.add((Integer) value("copy_id", s));
        return result;
    }

    // Lock copies while processing a trade so another operation cannot change them
    // Always lock in ID order to reduce conflicts between simultaneous trades
    private static void lockCopies(Connection c, List<Integer> copies) throws SQLException {
        List<Integer> sorted = new ArrayList<>(copies);
        Collections.sort(sorted);
        for (int id : sorted) {
            if (query(c, "SELECT copy_id FROM CardCopy WHERE copy_id=? FOR UPDATE", id).rows.isEmpty()) {
                throw new IllegalArgumentException("Copy " + id + " does not exist.");
            }
        }
    }

    // A collector must own the copy and have marked it available for trade
    private static void verifyCopy(Connection c, int copy, int owner) throws SQLException {
        Data d = query(c, "SELECT owner_id,available_for_trade FROM CardCopy WHERE copy_id=?", copy);
        if (d.rows.isEmpty() || ((Number) d.rows.get(0)[0]).intValue() != owner) {
            throw new IllegalArgumentException("Copy " + copy + " is not owned by the collector contributing it.");
        }
        if (!Boolean.TRUE.equals(d.rows.get(0)[1])) {
            throw new IllegalArgumentException("Copy " + copy + " is not available for trade.");
        }
    }

    // Validate an offer, then save the offer and all of its contents together
    // This creates a pending offer; ownership changes only when it is completed
    public void createTrade(int id, int sender, int recipient, List<Integer> give, List<Integer> get) throws SQLException {
        if (id <= 0 || sender <= 0 || recipient <= 0) {
            throw new IllegalArgumentException("IDs must be positive.");
        }
        if (sender == recipient) throw new IllegalArgumentException("Sender and recipient must be different.");
        if (give.isEmpty() || get.isEmpty()) {
            throw new IllegalArgumentException("Choose at least one copy from each collector.");
        }
        List<Integer> all = new ArrayList<>(give);
        all.addAll(get);
        if (new HashSet<>(all).size() != all.size()) {
            throw new IllegalArgumentException("A copy can appear only once in an offer.");
        }

        try (Connection c = connect()) {
            c.setAutoCommit(false);
            try {
                lockCopies(c, all);
                for (int copy : give) verifyCopy(c, copy, sender);
                for (int copy : get) verifyCopy(c, copy, recipient);
                execute(c, "INSERT INTO TradeOffer(trade_id,sender_id,recipient_id) VALUES (?,?,?)", id, sender, recipient);
                for (int copy : give) execute(c, "INSERT INTO TradeContent VALUES (?,?,'sender')", id, copy);
                for (int copy : get) execute(c, "INSERT INTO TradeContent VALUES (?,?,'recipient')", id, copy);
                c.commit();
            } catch (SQLException | RuntimeException ex) {
                c.rollback();
                throw ex;
            }
        }
    }

    // Complete, reject, or cancel a pending offer
    // commit saves the whole operation; rollback undoes it if any step fails
    public void changeTrade(int id, String status) throws SQLException {
        if (!Arrays.asList("completed", "rejected", "cancelled").contains(status)) {
            throw new IllegalArgumentException("Invalid trade action.");
        }
        try (Connection c = connect()) {
            c.setAutoCommit(false);
            try {
                Data d = query(c, "SELECT sender_id,recipient_id,status,creation_date "
                        + "FROM TradeOffer WHERE trade_id=? FOR UPDATE", id);
                if (d.rows.isEmpty()) throw new IllegalArgumentException("Trade not found.");
                Object[] offer = d.rows.get(0);
                if (!offer[2].equals("pending")) {
                    throw new IllegalArgumentException("Only a pending offer can change status.");
                }

                if (status.equals("completed")) {
                    Data contents = query(c, "SELECT copy_id,side FROM TradeContent WHERE trade_id=? ORDER BY copy_id", id);
                    int a = 0, b = 0;
                    List<Integer> all = new ArrayList<>();

                    // Count the sender's copies (a) and the recipient's copies (b)
                    for (Object[] row : contents.rows) {
                        all.add(((Number) row[0]).intValue());
                        if (row[1].equals("sender")) a++;
                        else b++;
                    }
                    if (a == 0 || b == 0) {
                        throw new IllegalArgumentException("The offer needs at least one copy from each collector.");
                    }

                    // Recheck ownership and availability before changing any copy
                    // offer[0] is the sender ID; offer[1] is the recipient ID
                    lockCopies(c, all);
                    for (Object[] row : contents.rows) {
                        verifyCopy(c, ((Number) row[0]).intValue(),
                                ((Number) offer[row[1].equals("sender") ? 0 : 1]).intValue());
                    }

                    // Transfer each copy to the other collector and mark it unavailable
                    for (Object[] row : contents.rows) {
                        execute(c, "UPDATE CardCopy SET owner_id=?,available_for_trade=FALSE,"
                                + "acquisition_date=CURRENT_DATE WHERE copy_id=?",
                                offer[row[1].equals("sender") ? 1 : 0], row[0]);
                    }
                    execute(c, "UPDATE TradeOffer SET status='completed',completion_date=CURRENT_TIMESTAMP WHERE trade_id=?", id);
                } else {
                    execute(c, "UPDATE TradeOffer SET status=? WHERE trade_id=?", status, id);
                }
                c.commit();
            } catch (SQLException | RuntimeException ex) {
                c.rollback();
                throw ex;
            }
        }
    }

    // Turn common database error codes into messages the user can understand
    public static String friendly(Throwable e) {
        if (e instanceof SQLException) {
            String s = ((SQLException) e).getSQLState();
            if ("23505".equals(s)) {
                return "That ID or unique combination already exists. Use a different value.";
            }
            if ("23503".equals(s)) {
                return "A referenced record does not exist, or this record is still used elsewhere. Check the IDs; remove related records only when appropriate.";
            }
            if ("23514".equals(s)) {
                return "A database rule rejected this operation. Check the condition, role, trade status, and dates.";
            }
            if ("23502".equals(s)) return "A required field is missing.";
            if (s != null && s.startsWith("08")) {
                return "Could not communicate with PostgreSQL. Check the server, SSH tunnel, and db.properties.";
            }
            if (s != null && s.startsWith("28")) {
                return "Database login failed. Check the username and password in db.properties.";
            }
        }
        return e.getMessage() == null ? e.toString() : e.getMessage();
    }
}
