package budgetplanner2;

import java.awt.BorderLayout;
import java.awt.FlowLayout;
import java.awt.GridLayout;
import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JSplitPane;
import javax.swing.JTabbedPane;
import javax.swing.JTextArea;
import javax.swing.JTextField;
import javax.swing.SwingUtilities;

/**
 * Mandatory GUI for the Budget Planner. All financial logic stays in
 * BudgetPlanner (Java is authoritative); this class only collects input and
 * displays results.
 */
public class BudgetPlannerGUI extends JFrame {

    private final BudgetPlanner planner;
    private final JTextArea outputArea = new JTextArea(20, 48);
    private final JComboBox<String> catBox = new JComboBox<>();

    public BudgetPlannerGUI(String dataFile) {
        super("Smart Student Budget Tracker — Budget Planner (MYR)");
        planner = new BudgetPlanner("2026-12", dataFile);
        setDefaultCloseOperation(EXIT_ON_CLOSE);
        setLayout(new BorderLayout());

        JTabbedPane tabs = new JTabbedPane();
        tabs.addTab("Budget", buildBudgetTab());
        tabs.addTab("Spending & Mapping", buildSpendingTab());
        tabs.addTab("Alerts & Ranking", buildAlertsTab());
        tabs.addTab("Revision History", buildHistoryTab());
        add(tabs, BorderLayout.CENTER);

        outputArea.setEditable(false);
        JScrollPane outScroll = new JScrollPane(outputArea);
        outScroll.setBorder(BorderFactory.createTitledBorder("Output"));
        add(outScroll, BorderLayout.EAST);

        refreshSummary();
        pack();
        setLocationRelativeTo(null);
    }

    private JPanel buildBudgetTab() {
        JPanel p = new JPanel(new GridLayout(0, 2, 6, 6));
        p.setBorder(BorderFactory.createEmptyBorder(8, 8, 8, 8));

        JTextField incomeField = new JTextField();
        JButton incomeBtn = new JButton("Set Monthly Income");
        incomeBtn.addActionListener(e -> run(() -> {
            planner.setMonthlyIncome(parseMoney(incomeField.getText()));
            return "Monthly income set to " + Money.format(planner.getMonthlyIncome());
        }));

        JTextField monthField = new JTextField(planner.getMonth());
        JButton monthBtn = new JButton("Set Planning Month");
        monthBtn.addActionListener(e -> run(() -> {
            planner.setMonth(monthField.getText());
            return "Planning month: " + planner.getMonth();
        }));

        JTextField nameField = new JTextField();
        JTextField limitField = new JTextField();
        JTextField prioField = new JTextField("0");
        JButton addBtn = new JButton("Add Category");
        addBtn.addActionListener(e -> run(() -> {
            int rank = Integer.parseInt(prioField.getText().trim());
            boolean priority = rank >= 1;
            planner.addCategory(nameField.getText(), parseMoney(limitField.getText()), priority, rank);
            return "Category added: " + nameField.getText().trim();
        }));

        JTextField renameField = new JTextField();
        JTextField newLimitField = new JTextField();
        JButton limitBtn = new JButton("Change Limit");
        limitBtn.addActionListener(e -> run(() -> {
            planner.setCategoryLimit(renameField.getText(), parseMoney(newLimitField.getText()));
            return "Limit updated for " + renameField.getText().trim();
        }));

        JButton removeBtn = new JButton("Remove Category");
        JTextField removeField = new JTextField();
        removeBtn.addActionListener(e -> run(() -> {
            planner.removeCategory(removeField.getText());
            return "Category removed: " + removeField.getText().trim();
        }));

        JButton allocateBtn = new JButton("Allocate Income by Priority");
        allocateBtn.addActionListener(e -> run(() -> {
            int funded = planner.allocateIncomeByPriority();
            return "Allocated income by priority; " + funded + " priority categories funded. Unallocated: "
                    + Money.format(planner.getUnallocatedIncome());
        }));

        p.add(new JLabel("Monthly income (RM):"));
        p.add(incomeField);
        p.add(incomeBtn);
        p.add(new JLabel("Planning month (e.g. 2026-12):"));
        p.add(monthField);
        p.add(monthBtn);
        p.add(new JLabel("Category name:"));
        p.add(nameField);
        p.add(new JLabel("Monthly limit (RM):"));
        p.add(limitField);
        p.add(new JLabel("Priority rank (0 = normal, 1 = highest):"));
        p.add(prioField);
        p.add(addBtn);
        p.add(new JLabel("Category to change:"));
        p.add(renameField);
        p.add(new JLabel("New limit (RM):"));
        p.add(newLimitField);
        p.add(limitBtn);
        p.add(new JLabel("Category to remove:"));
        p.add(removeField);
        p.add(removeBtn);
        p.add(allocateBtn);
        return p;
    }

    private JPanel buildSpendingTab() {
        JPanel p = new JPanel(new GridLayout(0, 2, 6, 6));
        p.setBorder(BorderFactory.createEmptyBorder(8, 8, 8, 8));

        JTextField amountField = new JTextField();
        JButton spendBtn = new JButton("Record Spending");
        spendBtn.addActionListener(e -> run(() -> {
            String name = (String) catBox.getSelectedItem();
            planner.recordSpending(name, parseMoney(amountField.getText()));
            return "Recorded " + Money.format(Double.parseDouble(amountField.getText())) + " on " + name;
        }));

        JTextField mapFromField = new JTextField();
        JTextField mapToField = new JTextField();
        JButton mapBtn = new JButton("Add Mapping");
        mapBtn.addActionListener(e -> run(() -> {
            planner.addMapping(mapFromField.getText(), mapToField.getText());
            return "Mapping added.";
        }));

        JButton unmapBtn = new JButton("Remove Mapping");
        unmapBtn.addActionListener(e -> run(() -> {
            planner.removeMapping(mapFromField.getText());
            return "Mapping removed.";
        }));

        JButton resolveBtn = new JButton("Resolve Category for Description");
        JTextField resolveField = new JTextField();
        resolveBtn.addActionListener(e -> run(() -> {
            String c = planner.resolveCategory(resolveField.getText());
            return "Resolved category: " + (c == null ? "(none — unmapped)" : c);
        }));

        JButton showBtn = new JButton("Show All Mappings");
        showBtn.addActionListener(e -> run(() -> {
            String[][] m = planner.getMappings();
            StringBuilder sb = new StringBuilder("Mappings (" + m.length + "):\n");
            for (String[] pair : m) {
                sb.append("  \"").append(pair[0]).append("\" -> ").append(pair[1]).append("\n");
            }
            return sb.toString();
        }));

        p.add(new JLabel("Category:"));
        p.add(catBox);
        p.add(new JLabel("Amount spent (RM):"));
        p.add(amountField);
        p.add(spendBtn);
        p.add(new JLabel("Mapping description keyword:"));
        p.add(mapFromField);
        p.add(new JLabel("Maps to category:"));
        p.add(mapToField);
        p.add(mapBtn);
        p.add(unmapBtn);
        p.add(new JLabel("Test description:"));
        p.add(resolveField);
        p.add(resolveBtn);
        p.add(showBtn);
        return p;
    }

    private JPanel buildAlertsTab() {
        JPanel p = new JPanel(new GridLayout(0, 1, 6, 6));
        p.setBorder(BorderFactory.createEmptyBorder(8, 8, 8, 8));
        JButton alertsBtn = new JButton("Show Alerts");
        alertsBtn.addActionListener(e -> run(() -> {
            String[] alerts = planner.getAlerts();
            if (alerts.length == 0) {
                return "No alerts. All categories are within budget.";
            }
            StringBuilder sb = new StringBuilder("Alerts (" + alerts.length + "):\n");
            for (String a : alerts) {
                sb.append("  ").append(a).append("\n");
            }
            return sb.toString();
        }));
        JButton rankingBtn = new JButton("Show Priority Ranking");
        rankingBtn.addActionListener(e -> run(() -> {
            StringBuilder sb = new StringBuilder("Priority ranking:\n");
            for (String line : planner.getPriorityRanking()) {
                sb.append("  ").append(line).append("\n");
            }
            return sb.toString();
        }));
        JButton summaryBtn = new JButton("Refresh Budget Summary");
        summaryBtn.addActionListener(e -> run(this::buildSummaryText));
        p.add(alertsBtn);
        p.add(rankingBtn);
        p.add(summaryBtn);
        return p;
    }

    private JPanel buildHistoryTab() {
        JPanel p = new JPanel(new BorderLayout());
        p.setBorder(BorderFactory.createEmptyBorder(8, 8, 8, 8));
        JButton histBtn = new JButton("Show Revision History");
        histBtn.addActionListener(e -> run(() -> {
            String[] hist = planner.getRevisionHistory();
            StringBuilder sb = new StringBuilder("Revision history (" + hist.length + " entries):\n");
            for (int i = 0; i < hist.length; i++) {
                sb.append("  ").append(i + 1).append(". ").append(hist[i]).append("\n");
            }
            return sb.toString();
        }));
        p.add(histBtn, BorderLayout.NORTH);
        return p;
    }

    private String buildSummaryText() {
        StringBuilder sb = new StringBuilder();
        sb.append("Month: ").append(planner.getMonth()).append("\n");
        sb.append("Income:      ").append(Money.format(planner.getMonthlyIncome())).append("\n");
        sb.append("Allocated:   ").append(Money.format(planner.getAllocatedTotal())).append("\n");
        sb.append("Unallocated: ").append(Money.format(planner.getUnallocatedIncome())).append("\n");
        sb.append("Categories (").append(planner.getCategoryCount()).append("):\n");
        BudgetCategory[] cats = planner.getCategories();
        for (BudgetCategory c : cats) {
            sb.append(String.format("  %-16s limit %-12s spent %-12s remaining %-12s %.1f%%%n",
                    c.getName(), Money.format(c.getMonthlyLimit()), Money.format(c.getSpent()),
                    Money.format(c.getRemaining()), c.getUtilisationPercent()));
        }
        return sb.toString();
    }

    private void refreshSummary() {
        outputArea.setText(buildSummaryText());
        outputArea.setCaretPosition(0);
        refreshCategoryBox();
    }

    private void refreshCategoryBox() {
        Object selected = catBox.getSelectedItem();
        catBox.removeAllItems();
        for (BudgetCategory c : planner.getCategories()) {
            catBox.addItem(c.getName());
        }
        if (selected != null) {
            catBox.setSelectedItem(selected);
        }
    }

    private double parseMoney(String text) {
        try {
            double v = Double.parseDouble(text.trim());
            if (v < 0) {
                throw new NumberFormatException();
            }
            return v;
        } catch (NumberFormatException ex) {
            throw new IllegalArgumentException("Please enter a valid non-negative amount (RM).");
        }
    }

    /** Runs planner work, catches business-rule errors, refreshes the GUI. */
    private void run(Work work) {
        try {
            String result = work.execute();
            outputArea.setText(result);
            refreshCategoryBox();
            outputArea.setCaretPosition(0);
        } catch (IllegalArgumentException | IllegalStateException ex) {
            JOptionPane.showMessageDialog(this, ex.getMessage(), "Input Error", JOptionPane.ERROR_MESSAGE);
        }
    }

    private interface Work {
        String execute();
    }

    public static void main(String[] args) {
        String dataFile = args.length > 0 ? args[0] : "budget_planner_data.txt";
        SwingUtilities.invokeLater(() -> new BudgetPlannerGUI(dataFile).setVisible(true));
    }
}
