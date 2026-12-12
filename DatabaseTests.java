import java.sql.*;
import java.util.*;

// Checks the database connection and the six reports without opening the GUI
// Add --test to check adding, editing, deleting, and trading records
// Records created for these tests are removed when the tests finish
public class DatabaseTests {
    interface Attempt {

     void run() throws Exception;
    }

    // Print PASS when a check succeeds; stop if it fails
    static void require(boolean ok, String text) {
        if (!ok) throw new AssertionError(text);
        System.out.println("PASS: " + text);
    }

    // Invalid input should cause an error. Accepting it means the test failed
    static void reject(String text, Attempt a) throws Exception {
        boolean failed = false;
        try {
            a.run();
        } catch (SQLException | IllegalArgumentException e) {
            failed = true;
            System.out.println("  Expected rejection: " + CardDatabase.friendly(e));
        }
        require(failed, text);
    }

    public static void main(String[] args) throws Exception {
        // checks do not need a database connection
        if (args.length > 0 && args[0].equals("--inputs")) {
            reject("Blank required field", () -> CardDatabase.value("name", " "));
            reject("Invalid ID", () -> CardDatabase.value("card_id", "abc"));
            reject("Invalid date", () -> CardDatabase.value("acquisition_date", "2026-02-30"));
            reject("Invalid boolean", () -> CardDatabase.value("available_for_trade", "yes"));
            require(CardDatabase.ids("1, 2 3").equals(Arrays.asList(1, 2, 3)), "Copy list parsing");
            require(CardDatabase.value("name", " Player ").equals("Player"), "Trim input");
            require(CardDatabase.friendly(new SQLException("duplicate", "23505"))
                    .contains("already exists"), "Friendly unique error");
            return;
        }

        // Read the connection settings, then show the row count for each table
        String file = args.length > 0 ? args[0] : "db.properties";
        CardDatabase db = new CardDatabase(file);
        try (Connection c = db.connect()) {
            System.out.println(CardDatabase.query(c, "SELECT current_database(),version()").rows.get(0)[0]);
            for (String t : new String[] {
                    "Collector", "League", "Team", "Player", "CardSet", "Card",
                    "CardCopy", "Wishlist", "TradeOffer", "TradeContent"
            })
                System.out.println(t + ": " + CardDatabase.query(c, "SELECT COUNT(*) FROM " + t).rows.get(0)[0]);
        }

        // Run all six reports for collector 1
        for (int i = 0; i < 6; i++)
            System.out.println("Report " + (i + 1) + ": " + db.report(i, 1).rows.size() + " rows");

        if (args.length < 2 || !args[1].equals("--test")) {
            System.out.println("Connection and report checks passed. Use --test for CRUD/transaction tests.");
            return;
        }

        reject("Empty required field", () -> CardDatabase.value("name", " "));
        reject("Invalid ID", () -> CardDatabase.value("card_id", "abc"));
        reject("Invalid date", () -> CardDatabase.value("acquisition_date", "2026-02-30"));

        // Pick large IDs to keep the test records separate from the sample data
        // n and n + 1 identify the two collectors and their card copies
        int n = 1000000000 + new java.security.SecureRandom().nextInt(400000000);
        String tag = "phase2_test_" + n;
        boolean created = false;

        try {
            // Create the records used by the tests. Save them together
            try (Connection c = db.connect()) {
                c.setAutoCommit(false);
                CardDatabase.execute(c,
                        "INSERT INTO Collector VALUES (?,?,?,'collector'),(?,?,?,'collector')",
                        n, tag, tag + "@example.invalid", n + 1, tag + "b", tag + "b@example.invalid");
                CardDatabase.execute(c, "INSERT INTO League VALUES (?,?,'Test')", n, tag);
                CardDatabase.execute(c, "INSERT INTO Team VALUES (?,?,'Test')", n, tag);
                CardDatabase.execute(c, "INSERT INTO Player VALUES (?,?,'Test')", n, tag);
                CardDatabase.execute(c, "INSERT INTO CardSet VALUES (?,?,'Test',2026)", n, tag);
                CardDatabase.execute(c, "INSERT INTO Card VALUES (?,'1','Base',?,?,?,?)", n, n, n, n, n);
                CardDatabase.execute(c,
                        "INSERT INTO CardCopy VALUES (?,?,?,'Mint',CURRENT_DATE,true),(?,?,?,'Good',CURRENT_DATE,true)",
                        n, n, n, n + 1, n, n + 1);
                c.commit();
                created = true;
            }

            // Check editing, searching, duplicate IDs, and missing or used records
            CardDatabase.Entity collector = CardDatabase.ENTITIES[0];
            db.save(collector, new Object[] {n, tag + "updated", tag + "@example.invalid", "collector"}, true);
            require(db.browse(collector, tag + "updated").rows.size() == 1, "Update and search record");
            reject("Duplicate primary key", () -> db.save(collector,
                    new Object[] {n, tag, tag + "@example.invalid", "collector"}, false));
            reject("Referenced parent deletion", () -> db.delete(collector, new Object[] {n}));
            reject("Missing foreign key", () -> {
                try (Connection c = db.connect()) {
                    CardDatabase.execute(c, "INSERT INTO Wishlist VALUES (?,-1)", n);
                }
            });

            // Add and remove a wishlist entry, then check that it is gone
            db.save(CardDatabase.ENTITIES[3], new Object[] {n, n}, false);
            db.delete(CardDatabase.ENTITIES[3], new Object[] {n, n});
            require(db.browse(CardDatabase.ENTITIES[3], String.valueOf(n)).rows.isEmpty(),
                    "Insert and delete wishlist entry");

            // These offers must be rejected because they break the trade rules
            reject("Self trade", () -> db.createTrade(n, n, n, Arrays.asList(n), Arrays.asList(n + 1)));
            reject("Wrong contributing owner", () -> db.createTrade(n, n, n + 1, Arrays.asList(n + 1), Arrays.asList(n)));
            reject("Missing trade copy", () -> db.createTrade(n, n, n + 1, Arrays.asList(-1), Arrays.asList(n + 1)));
            reject("Empty trade side", () -> db.createTrade(n, n, n + 1, Collections.emptyList(), Arrays.asList(n + 1)));

            try (Connection c = db.connect()) {
                CardDatabase.execute(c, "UPDATE CardCopy SET available_for_trade=false WHERE copy_id=?", n);
            }
            reject("Unavailable copy", () -> db.createTrade(n, n, n + 1, Arrays.asList(n), Arrays.asList(n + 1)));
            try (Connection c = db.connect()) {
                CardDatabase.execute(c, "UPDATE CardCopy SET available_for_trade=true WHERE copy_id=?", n);
            }

            // Create a valid offer, then make its creation date tomorrow
            // Completing it today must fail because completion cannot come first
            db.createTrade(n, n, n + 1, Arrays.asList(n), Arrays.asList(n + 1));
            try (Connection c = db.connect()) {
                CardDatabase.execute(c,
                        "UPDATE TradeOffer SET creation_date=CURRENT_TIMESTAMP+INTERVAL '1 day' WHERE trade_id=?", n);
            }
            reject("Failed completion rolls back transaction", () -> db.changeTrade(n, "completed"));

            // A failed trade must leave both owners and the offer status unchanged
            try (Connection c = db.connect()) {
                require(((Number) CardDatabase.query(c, "SELECT owner_id FROM CardCopy WHERE copy_id=?", n)
                        .rows.get(0)[0]).intValue() == n, "First owner unchanged after failure");
                require(((Number) CardDatabase.query(c, "SELECT owner_id FROM CardCopy WHERE copy_id=?", n + 1)
                        .rows.get(0)[0]).intValue() == n + 1, "Second owner unchanged after failure");
                require(CardDatabase.query(c, "SELECT status FROM TradeOffer WHERE trade_id=?", n)
                        .rows.get(0)[0].equals("pending"), "Offer remains pending after failure");

                // Correct the date so the same offer can now be completed
                CardDatabase.execute(c,
                        "UPDATE TradeOffer SET creation_date=CURRENT_TIMESTAMP-INTERVAL '1 day' WHERE trade_id=?", n);
            }

            db.changeTrade(n, "completed");
            try (Connection c = db.connect()) {
                require(((Number) CardDatabase.query(c, "SELECT owner_id FROM CardCopy WHERE copy_id=?", n)
                        .rows.get(0)[0]).intValue() == n + 1, "Successful trade swaps ownership");
                require(CardDatabase.query(c, "SELECT status FROM TradeOffer WHERE trade_id=?", n)
                        .rows.get(0)[0].equals("completed"), "Successful trade records completion");
            }
            reject("Cannot complete twice", () -> db.changeTrade(n, "completed"));
            System.out.println("ALL JDBC TESTS PASSED");

        } finally {
            // Remove the test records even if a check fails
            // Delete records that refer to others first, then delete their parents
            if (created) try (Connection c = db.connect()) {
                c.setAutoCommit(false);
                CardDatabase.execute(c, "DELETE FROM TradeContent WHERE trade_id=?", n);
                CardDatabase.execute(c, "DELETE FROM TradeOffer WHERE trade_id=?", n);
                CardDatabase.execute(c, "DELETE FROM Wishlist WHERE collector_id IN (?,?)", n, n + 1);
                CardDatabase.execute(c, "DELETE FROM CardCopy WHERE copy_id IN (?,?)", n, n + 1);
                CardDatabase.execute(c, "DELETE FROM Card WHERE card_id=?", n);
                CardDatabase.execute(c, "DELETE FROM CardSet WHERE set_id=?", n);
                CardDatabase.execute(c, "DELETE FROM Player WHERE player_id=?", n);
                CardDatabase.execute(c, "DELETE FROM Team WHERE team_id=?", n);
                CardDatabase.execute(c, "DELETE FROM League WHERE league_id=?", n);
                CardDatabase.execute(c, "DELETE FROM Collector WHERE collector_id IN (?,?)", n, n + 1);
                c.commit();
                System.out.println("Test records removed.");
            }
        }
    }
}
