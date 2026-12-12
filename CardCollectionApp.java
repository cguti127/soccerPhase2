import javax.swing.*;
import javax.swing.table.*;
import java.awt.*;
import java.util.*;
import java.util.List;
import java.util.concurrent.Callable;

// Builds the window, buttons, forms, and result tables
// CardDatabase handles the database work requested by these buttons
public class CardCollectionApp {
    final CardDatabase db;
    final JFrame frame = new JFrame("Soccer Card Collection and Trade Tracker");
    final JLabel status = new JLabel("Ready");
    final JTable records = table(), trades = table(), reports = table();
    final JComboBox<CardDatabase.Entity> entity = new JComboBox<>(CardDatabase.ENTITIES);
    final JTextField search = new JTextField(22);

    CardCollectionApp(CardDatabase db) {
        this.db = db;
    }

    // Start the app using the connection settings in db.properties
    public static void main(String[] args) {
        if (GraphicsEnvironment.isHeadless()) {
            System.err.println("No graphical display. Run this GUI on your Windows laptop (run.bat), or use an X11-enabled SSH session. See README.md.");
            return;
        }

        SwingUtilities.invokeLater(() -> {
            try {
                UIManager.setLookAndFeel(UIManager.getSystemLookAndFeelClassName());
                CardCollectionApp app = new CardCollectionApp(
                        new CardDatabase(args.length > 0 ? args[0] : "db.properties"));
                app.start();
            } catch (Exception e) {
                JOptionPane.showMessageDialog(null,
                        "Cannot start: " + e.getMessage()
                                + "\nCopy db.properties.example to db.properties and fill in your connection settings.",
                        "Startup error", JOptionPane.ERROR_MESSAGE);
            }
        });
    }

    // Set up the main window and its four tabs
    void start() {
        frame.setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
        frame.setSize(1120, 720);
        frame.setMinimumSize(new Dimension(850, 550));

        JPanel root = new JPanel(new BorderLayout(12, 12));
        root.setBorder(BorderFactory.createEmptyBorder(16, 16, 12, 16));
        JLabel title = new JLabel("Soccer Card Collection & Trade Tracker");
        title.setFont(new Font("SansSerif", Font.BOLD, 23));
        root.add(title, BorderLayout.NORTH);

        JTabbedPane tabs = new JTabbedPane();
        tabs.addTab("Catalog search", catalogPanel());
        tabs.addTab("Manage records", recordPanel());
        tabs.addTab("Trade offers", tradePanel());
        tabs.addTab("Reports", reportPanel());
        root.add(tabs, BorderLayout.CENTER);
        root.add(status, BorderLayout.SOUTH);

        frame.setContentPane(root);
        frame.setLocationRelativeTo(null);
        frame.setVisible(true);
        loadRecords();
    }

    // Give each result table the same settings. Clicking a heading sorts its rows
    static JTable table() {
        JTable t = new JTable();
        t.setRowHeight(25);
        t.setAutoCreateRowSorter(true);
        t.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        t.setFillsViewportHeight(true);
        return t;
    }

    // Put query results into a table. Changes are made through the edit form
    static void show(JTable t, CardDatabase.Data d) {
        DefaultTableModel model = new DefaultTableModel(d.rows.toArray(new Object[0][]), d.columns) {
            public boolean isCellEditable(int r, int c) {
                return false;
            }

            public Class<?> getColumnClass(int col) {
                for (Object[] row : d.rows) {
                    if (row[col] != null) return row[col].getClass();
                }
                return Object.class;
            }
        };
        t.setModel(model);
    }

    static JPanel panel() {
     JPanel p = new JPanel(new BorderLayout(10, 10));
     p.setBorder(BorderFactory.createEmptyBorder(12, 12, 12, 12));
     return p;
    }

    // Connect a button's label to the action it should run when clicked
    static JButton button(String label, Runnable action) {
     JButton b = new JButton(label);
     b.addActionListener(e -> action.run());
     return b;
    }

    // Run database work separately so the window can still draw while waiting
    // Disable controls during the operation, then show its result or error
    void background(Callable<CardDatabase.Data> work, java.util.function.Consumer<CardDatabase.Data> done) {
     status.setText("Working...");
     frame.setEnabled(false);

    new SwingWorker<CardDatabase.Data, Void>() {
        protected CardDatabase.Data doInBackground() throws Exception {
            return work.call();
            }

            protected void done() {
                frame.setEnabled(true);
                frame.toFront();
                try {
                    CardDatabase.Data d = get();
                    status.setText("Ready");
                    done.accept(d);
                } catch (Exception ex) {
                    Throwable cause = ex.getCause() == null ? ex : ex.getCause();
                    status.setText("Operation failed; no success was recorded.");
                    error(cause);
                }
            }
        }.execute();
    }

    void error(Throwable ex) {
        JOptionPane.showMessageDialog(frame, CardDatabase.friendly(ex),
            "Cannot complete operation", JOptionPane.ERROR_MESSAGE);
    }

    // Catalog tab: search cards and show available copies of a selected card
    JPanel catalogPanel() {
        JPanel p = panel(), form = new JPanel(new GridLayout(2, 5, 8, 4)),
                bottom = new JPanel(new FlowLayout(FlowLayout.LEFT));
        JTable results = table();
        JTextField[] fields = new JTextField[5];

        for (String label : new String[] {"Player", "Team", "League", "Card set", "Variant"}) {
            form.add(new JLabel(label));
        }
        for (int i = 0; i < 5; i++) {
            fields[i] = new JTextField(12);
            form.add(fields[i]);
        }

        Runnable searchCatalog = () -> {
            String[] terms = new String[5];
            for (int i = 0; i < 5; i++) terms[i] = fields[i].getText().trim();
            background(() -> db.catalog(terms[0], terms[1], terms[2], terms[3], terms[4]), d -> {
                show(results, d);
                status.setText(d.rows.size() + " catalog cards displayed (maximum 500). Empty filters match all.");
            });
        };
        bottom.add(button("Search catalog", searchCatalog));
        bottom.add(button("Available copies of selected card", () -> {
            try {
                int card = ((Number) selected(results)[0]).intValue();
                background(() -> db.availableCopies(card), d -> {
                    JTable copies = table();
                    show(copies, d);
                    JScrollPane scroll = new JScrollPane(copies);
                    scroll.setPreferredSize(new Dimension(650, 250));
                    JOptionPane.showMessageDialog(frame, scroll,
                            "Available copies of card " + card, JOptionPane.PLAIN_MESSAGE);
                });
            } catch (Exception ex) {
                error(ex);
            }
        }));

        for (JTextField f : fields) f.addActionListener(e -> searchCatalog.run());
        p.add(form, BorderLayout.NORTH);
        p.add(new JScrollPane(results), BorderLayout.CENTER);
        p.add(bottom, BorderLayout.SOUTH);
        return p;
    }

    // Records tab: choose a table, search it, and add, edit, or delete a row
    JPanel recordPanel() {
        JPanel p = panel(), top = new JPanel(new FlowLayout(FlowLayout.LEFT)),
                bottom = new JPanel(new FlowLayout(FlowLayout.LEFT));
        top.add(new JLabel("Record type:"));
        top.add(entity);
        top.add(new JLabel("Search:"));
        top.add(search);
        top.add(button("Search / Refresh", this::loadRecords));

        entity.addActionListener(e -> {
            search.setText("");
            loadRecords();
        });
        search.addActionListener(e -> loadRecords());
        bottom.add(button("Add record", () -> editRecord(false)));
        bottom.add(button("Edit selected", () -> editRecord(true)));
        bottom.add(button("Delete selected", this::deleteRecord));
        bottom.add(new JLabel("Shows up to 500 matches. Use Reports for collection and wishlist joins."));

        p.add(top, BorderLayout.NORTH);
        p.add(new JScrollPane(records), BorderLayout.CENTER);
        p.add(bottom, BorderLayout.SOUTH);
        return p;
    }

    void loadRecords() {
     CardDatabase.Entity e = (CardDatabase.Entity) entity.getSelectedItem();
     String term = search.getText().trim();
     background(() -> db.browse(e, term), d -> {
        show(records, d);
        status.setText(d.rows.size() + " records displayed. IDs are entered explicitly, as in Phase 1.");
        });
    }

    // Get the selected record, accounting for any sorting done in the table
    Object[] selected(JTable t) {
     int row = t.getSelectedRow();
     if (row < 0) throw new IllegalArgumentException("Select a row first.");
     row = t.convertRowIndexToModel(row);
     TableModel m = t.getModel();
     Object[] data = new Object[m.getColumnCount()];
     
     for (int i = 0; i < data.length; i++) data[i] = m.getValueAt(row, i);
        return data;
    }

    // Build an add/edit form from the chosen table's columns
    void editRecord(boolean edit) {
        try {
            CardDatabase.Entity e = (CardDatabase.Entity) entity.getSelectedItem();
            Object[] old = edit ? selected(records) : null;
            if (edit && e.keys == e.cols.length) {
                throw new IllegalArgumentException("To change a wishlist entry, delete it and add the new card.");
            }

            JPanel form = new JPanel(new GridLayout(0, 2, 10, 8));
            JComponent[] inputs = new JComponent[e.cols.length];
            for (int i = 0; i < inputs.length; i++) {
                String col = e.cols[i];
                form.add(new JLabel(col.replace('_', ' ') + ":"));
                String initial = old == null ? "" : String.valueOf(old[i]);
                String[] choices = null;

                // Use dropdowns for fields that have a fixed set of choices
                if (col.equals("role")) choices = new String[] {"collector", "admin"};
                if (col.equals("condition")) choices = new String[] {"Mint", "Near Mint", "Excellent", "Good", "Poor"};
                if (col.equals("available_for_trade")) choices = new String[] {"false", "true"};

                if (choices != null) {
                    JComboBox<String> box = new JComboBox<>(choices);
                    if (old != null) box.setSelectedItem(initial);
                    inputs[i] = box;
                } else {
                    if (old == null && col.equals("variant")) initial = "Base";
                    if (old == null && col.equals("acquisition_date")) initial = java.time.LocalDate.now().toString();
                    inputs[i] = new JTextField(initial, 22);
                }

                // Keep record keys fixed. A copy changes owners through a trade
                if (edit && (i < e.keys || (e.table.equals("CardCopy")
                        && (col.equals("owner_id") || col.equals("card_id"))))) {
                    inputs[i].setEnabled(false);
                }
                form.add(inputs[i]);
            }

            while (JOptionPane.showConfirmDialog(frame, form, (edit ? "Edit " : "Add ") + e.table,
                    JOptionPane.OK_CANCEL_OPTION, JOptionPane.PLAIN_MESSAGE) == JOptionPane.OK_OPTION) {
                try {
                    String term = search.getText().trim();
                    Object[] values = new Object[inputs.length];
                    for (int i = 0; i < inputs.length; i++) {
                        values[i] = CardDatabase.value(e.cols[i], inputs[i] instanceof JTextField
                                ? ((JTextField) inputs[i]).getText()
                                : String.valueOf(((JComboBox<?>) inputs[i]).getSelectedItem()));
                    }
                    background(() -> {
                        db.save(e, values, edit);
                        return db.browse(e, term);
                    }, d -> {
                        show(records, d);
                        status.setText("Record saved successfully.");
                    });
                    break;
                } catch (IllegalArgumentException ex) {
                    error(ex);
                }
            }
        } catch (Exception ex) {
            error(ex);
        }
    }

    // Ask for confirmation, delete the chosen record, and refresh the table
    void deleteRecord() {
        try {
            CardDatabase.Entity e = (CardDatabase.Entity) entity.getSelectedItem();
            Object[] row = selected(records);
            String term = search.getText().trim();
            if (JOptionPane.showConfirmDialog(frame,
                    "Delete the selected " + e.table + " record? Related records may prevent deletion.",
                    "Confirm deletion", JOptionPane.YES_NO_OPTION) != JOptionPane.YES_OPTION) return;

            background(() -> {
                db.delete(e, row);
                return db.browse(e, term);
            }, d -> {
                show(records, d);
                status.setText("Record deleted successfully.");
            });
        } catch (Exception ex) {
            error(ex);
        }
    }

    // Trades tab: create offers, view their cards, or change their status
    JPanel tradePanel() {
        JPanel p = panel(), top = new JPanel(new FlowLayout(FlowLayout.LEFT)),
                bottom = new JPanel(new FlowLayout(FlowLayout.LEFT));
        top.add(button("Refresh offers", this::loadTrades));
        top.add(button("Create offer", this::createTrade));
        top.add(button("View selected contents", () -> {
            try {
                int id = ((Number) selected(trades)[0]).intValue();
                background(() -> db.contents(id), d -> {
                    JTable t = table();
                    show(t, d);
                    JScrollPane pane = new JScrollPane(t);
                    pane.setPreferredSize(new Dimension(800, 280));
                    JOptionPane.showMessageDialog(frame, pane,
                            "Contents of trade " + id, JOptionPane.PLAIN_MESSAGE);
                });
            } catch (Exception ex) {
                error(ex);
            }
        }));
        bottom.add(button("Complete selected", () -> changeTrade("completed")));
        bottom.add(button("Reject selected", () -> changeTrade("rejected")));
        bottom.add(button("Cancel selected", () -> changeTrade("cancelled")));
        bottom.add(new JLabel("Completion swaps owners atomically. Completed offers remain as history."));

        p.add(top, BorderLayout.NORTH);
        p.add(new JScrollPane(trades), BorderLayout.CENTER);
        p.add(bottom, BorderLayout.SOUTH);
        return p;
    }

    void loadTrades() {
        background(db::trades, d -> {
            show(trades, d);
            status.setText(d.rows.size() + " offers displayed.");
        });
    }

    // Read both collectors and the copies each one is offering
    void createTrade() {
        String[] labels = {
            "New trade ID", "Sender collector ID", "Recipient collector ID",
            "Sender copy IDs (comma separated)", "Recipient copy IDs (comma separated)"
        };
        JTextField[] fields = new JTextField[5];
        JPanel form = new JPanel(new GridLayout(0, 2, 10, 8));
        for (int i = 0; i < 5; i++) {
            form.add(new JLabel(labels[i]));
            fields[i] = new JTextField(22);
            form.add(fields[i]);
        }

        while (JOptionPane.showConfirmDialog(frame, form, "Create trade offer",
                JOptionPane.OK_CANCEL_OPTION, JOptionPane.PLAIN_MESSAGE) == JOptionPane.OK_OPTION) {
            try {
                int id = (Integer) CardDatabase.value("trade_id", fields[0].getText()),
                        s = (Integer) CardDatabase.value("sender_id", fields[1].getText()),
                        r = (Integer) CardDatabase.value("recipient_id", fields[2].getText());
                List<Integer> give = CardDatabase.ids(fields[3].getText()),
                        get = CardDatabase.ids(fields[4].getText());
                background(() -> {
                    db.createTrade(id, s, r, give, get);
                    return db.trades();
                }, d -> {
                    show(trades, d);
                    status.setText("Trade offer created successfully.");
                });
                break;
            } catch (Exception ex) {
                error(ex);
            }
        }
    }

    void changeTrade(String action) {
        try {
            int id = ((Number) selected(trades)[0]).intValue();
            if (JOptionPane.showConfirmDialog(frame, "Mark trade " + id + " as " + action + "?",
                    "Confirm trade action", JOptionPane.YES_NO_OPTION) != JOptionPane.YES_OPTION) return;

            background(() -> {
                db.changeTrade(id, action);
                return db.trades();
            }, d -> {
                show(trades, d);
                status.setText("Trade " + id + " is now " + action + ".");
            });
        } catch (Exception ex) {
            error(ex);
        }
    }

    // Reports tab: run one of the six SQL reports and display its results
    JPanel reportPanel() {
        JPanel p = panel(), top = new JPanel(new FlowLayout(FlowLayout.LEFT));
        JComboBox<String> pick = new JComboBox<>(CardDatabase.REPORT_NAMES);
        JTextField who = new JTextField("1", 6);
        top.add(new JLabel("Report:"));
        top.add(pick);
        top.add(new JLabel("Collector ID:"));
        top.add(who);

        // The ranking report covers everyone, so it does not need a collector ID
        pick.addActionListener(e -> who.setEnabled(pick.getSelectedIndex() != 4));
        top.add(button("Run report", () -> {
            try {
                int index = pick.getSelectedIndex(),
                        id = index == 4 ? 1 : (Integer) CardDatabase.value("collector_id", who.getText());
                background(() -> db.report(index, id), d -> {
                    show(reports, d);
                    status.setText(d.rows.size() + " report rows. Empty results mean no matching records.");
                });
            } catch (Exception ex) {
                error(ex);
            }
        }));

        p.add(top, BorderLayout.NORTH);
        p.add(new JScrollPane(reports), BorderLayout.CENTER);
        p.add(new JLabel("Set completion counts each catalog card/variant once, even when multiple copies are owned."),
                BorderLayout.SOUTH);
        return p;
    }
}
