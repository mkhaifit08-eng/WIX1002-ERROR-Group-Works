package budgetplanner2;

import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.FileReader;
import java.io.FileWriter;
import java.io.IOException;

/**
 * Budget Planner core service.
 *
 * Manages income allocation, monthly budgets, budget categories, category
 * mapping, utilisation, monitoring/alerts, priority ranking and revision
 * history. It does NOT execute actual financial transactions; it manages
 * planned allocations and spending budgets only.
 *
 * Storage constraint: plain Java arrays with separate integer counters are
 * used for object storage. The Java Collections Framework is NOT used.
 */
public class BudgetPlanner {

    public static final int MAX_CATEGORIES = 100;
    public static final int MAX_MAPPINGS = 100;
    public static final int MAX_REVISIONS = 200;

    // ---- Plain array storage with separate integer counters ----
    private BudgetCategory[] categories = new BudgetCategory[MAX_CATEGORIES];
    private int categoryCount = 0;

    private String[] mappingFrom = new String[MAX_MAPPINGS]; // expense keyword/description
    private String[] mappingTo = new String[MAX_MAPPINGS];   // budget category name
    private int mappingCount = 0;

    private String[] revisionHistory = new String[MAX_REVISIONS];
    private int revisionCount = 0;

    // ---- Monthly budget state ----
    private String month;        // e.g. "2026-12"
    private double monthlyIncome;
    private double allocatedTotal; // sum of all category limits (planned allocation)

    private String dataFilePath;

    public BudgetPlanner(String month, String dataFilePath) {
        this.month = month;
        this.dataFilePath = dataFilePath;
        this.monthlyIncome = 0.0;
        this.allocatedTotal = 0.0;
        if (dataFilePath != null) {
            loadFromFile();
        }
    }

    // ================= Income Allocation =================

    public void setMonthlyIncome(double income) {
        if (income < 0) {
            throw new IllegalArgumentException("Income cannot be negative.");
        }
        this.monthlyIncome = income;
        addRevision("Monthly income set to " + Money.format(income) + " for " + month);
        save();
    }

    public double getMonthlyIncome() {
        return monthlyIncome;
    }

    public double getUnallocatedIncome() {
        return monthlyIncome - allocatedTotal;
    }

    /**
     * Allocates income to categories in priority order. Higher-priority
     * categories receive their limit first; if income runs out, remaining
     * categories get 0. Returns the number of categories funded.
     */
    public int allocateIncomeByPriority() {
        double remaining = monthlyIncome;
        int funded = 0;
        int[] order = getPriorityOrder();
        for (int i = 0; i < categoryCount; i++) {
            BudgetCategory c = categories[order[i]];
            if (!(c instanceof PriorityBudgetCategory)) {
                continue;
            }
            double wanted = c.getMonthlyLimit();
            double given = Math.min(wanted, remaining);
            c.setMonthlyLimit(given);
            if (given > 0) {
                funded++;
            }
            remaining -= given;
        }
        recalcAllocatedTotal();
        addRevision("Income allocated by priority; " + funded
                + " priority categories funded, unallocated " + Money.format(getUnallocatedIncome()));
        save();
        return funded;
    }

    // ================= Monthly Budget Management =================

    public String getMonth() {
        return month;
    }

    public void setMonth(String month) {
        if (month == null || month.trim().isEmpty()) {
            throw new IllegalArgumentException("Month cannot be empty.");
        }
        this.month = month.trim();
        addRevision("Planning month changed to " + this.month);
        save();
    }

    public double getAllocatedTotal() {
        recalcAllocatedTotal();
        return allocatedTotal;
    }

    private void recalcAllocatedTotal() {
        double total = 0;
        for (int i = 0; i < categoryCount; i++) {
            total += categories[i].getMonthlyLimit();
        }
        this.allocatedTotal = total;
    }

    // ================= Budget Category Management =================

    public void addCategory(String name, double limit) {
        addCategory(name, limit, false, 0);
    }

    public void addCategory(String name, double limit, boolean priority, int priorityRank) {
        checkCapacity(categoryCount, MAX_CATEGORIES, "categories");
        validateName(name);
        if (limit < 0) {
            throw new IllegalArgumentException("Budget limit cannot be negative.");
        }
        if (findCategoryIndex(name) != -1) {
            throw new IllegalArgumentException("Category \"" + name + "\" already exists.");
        }
        if (priority) {
            categories[categoryCount++] = new PriorityBudgetCategory(name, limit, priorityRank);
        } else {
            categories[categoryCount++] = new BudgetCategory(name, limit);
        }
        recalcAllocatedTotal();
        addRevision("Added category \"" + name + "\" with limit " + Money.format(limit)
                + (priority ? " (priority " + priorityRank + ")" : ""));
        save();
    }

    public void removeCategory(String name) {
        int idx = findCategoryIndex(name);
        if (idx == -1) {
            throw new IllegalArgumentException("Category \"" + name + "\" not found.");
        }
        String removed = categories[idx].getName();
        // shift left to keep the array compact (no Collections used)
        for (int i = idx; i < categoryCount - 1; i++) {
            categories[i] = categories[i + 1];
        }
        categories[categoryCount - 1] = null;
        categoryCount--;
        // drop mappings that pointed to the removed category
        int w = 0;
        for (int r = 0; r < mappingCount; r++) {
            if (!mappingTo[r].equals(removed)) {
                mappingFrom[w] = mappingFrom[r];
                mappingTo[w] = mappingTo[r];
                w++;
            }
        }
        for (int i = w; i < mappingCount; i++) {
            mappingFrom[i] = null;
            mappingTo[i] = null;
        }
        mappingCount = w;
        recalcAllocatedTotal();
        addRevision("Removed category \"" + removed + "\"");
        save();
    }

    public void setCategoryLimit(String name, double newLimit) {
        BudgetCategory c = getCategory(name);
        if (newLimit < 0) {
            throw new IllegalArgumentException("Budget limit cannot be negative.");
        }
        double old = c.getMonthlyLimit();
        c.setMonthlyLimit(newLimit);
        recalcAllocatedTotal();
        addRevision("Limit for \"" + name + "\" changed from " + Money.format(old)
                + " to " + Money.format(newLimit));
        save();
    }

    /**
     * Records spending against a category (utilisation update only, not a
     * financial transaction).
     */
    public void recordSpending(String name, double amount) {
        getCategory(name).recordSpending(amount);
        addRevision("Recorded spending of " + Money.format(amount) + " on \"" + name + "\"");
        save();
    }

    public BudgetCategory getCategory(String name) {
        int idx = findCategoryIndex(name);
        if (idx == -1) {
            throw new IllegalArgumentException("Category \"" + name + "\" not found.");
        }
        return categories[idx];
    }

    public BudgetCategory[] getCategories() {
        BudgetCategory[] copy = new BudgetCategory[categoryCount];
        for (int i = 0; i < categoryCount; i++) {
            copy[i] = categories[i];
        }
        return copy;
    }

    public int getCategoryCount() {
        return categoryCount;
    }

    private int findCategoryIndex(String name) {
        for (int i = 0; i < categoryCount; i++) {
            if (categories[i].getName().equalsIgnoreCase(name.trim())) {
                return i;
            }
        }
        return -1;
    }

    private void validateName(String name) {
        if (name == null || name.trim().isEmpty()) {
            throw new IllegalArgumentException("Category name cannot be empty.");
        }
        if (name.contains(",")) {
            throw new IllegalArgumentException("Category name cannot contain commas (used in TXT storage).");
        }
    }

    private void checkCapacity(int count, int max, String what) {
        if (count >= max) {
            throw new IllegalStateException("Maximum number of " + what + " reached (" + max + ").");
        }
    }

    // ================= Category Mapping =================

    /**
     * Maps an expense description keyword to a budget category so recorded
     * spending can be auto-classified.
     */
    public void addMapping(String description, String categoryName) {
        checkCapacity(mappingCount, MAX_MAPPINGS, "mappings");
        if (description == null || description.trim().isEmpty()) {
            throw new IllegalArgumentException("Mapping description cannot be empty.");
        }
        if (findCategoryIndex(categoryName) == -1) {
            throw new IllegalArgumentException("Category \"" + categoryName + "\" does not exist.");
        }
        mappingFrom[mappingCount] = description.trim().toLowerCase();
        mappingTo[mappingCount] = findCategoryIndex(categoryName) != -1
                ? categories[findCategoryIndex(categoryName)].getName() : categoryName;
        mappingCount++;
        addRevision("Mapped \"" + description + "\" to category \"" + categoryName + "\"");
        save();
    }

    public void removeMapping(String description) {
        String key = description.trim().toLowerCase();
        int idx = -1;
        for (int i = 0; i < mappingCount; i++) {
            if (mappingFrom[i].equals(key)) {
                idx = i;
                break;
            }
        }
        if (idx == -1) {
            throw new IllegalArgumentException("No mapping found for \"" + description + "\".");
        }
        for (int i = idx; i < mappingCount - 1; i++) {
            mappingFrom[i] = mappingFrom[i + 1];
            mappingTo[i] = mappingTo[i + 1];
        }
        mappingFrom[mappingCount - 1] = null;
        mappingTo[mappingCount - 1] = null;
        mappingCount--;
        addRevision("Removed mapping \"" + description + "\"");
        save();
    }

    /** Resolves a budget category for a description, or null if unmapped. */
    public String resolveCategory(String description) {
        if (description == null) {
            return null;
        }
        String d = description.toLowerCase();
        for (int i = 0; i < mappingCount; i++) {
            if (d.contains(mappingFrom[i])) {
                return mappingTo[i];
            }
        }
        return null;
    }

    public String[][] getMappings() {
        String[][] copy = new String[mappingCount][2];
        for (int i = 0; i < mappingCount; i++) {
            copy[i][0] = mappingFrom[i];
            copy[i][1] = mappingTo[i];
        }
        return copy;
    }

    // ================= Budget Monitoring and Alerts =================

    public String[] getAlerts() {
        // first pass to count, then fill (plain arrays, no Collections)
        int alertCount = 0;
        for (int i = 0; i < categoryCount; i++) {
            if (categories[i].getAlertLevel() > 0) {
                alertCount++;
            }
        }
        String[] alerts = new String[alertCount];
        int w = 0;
        for (int i = 0; i < categoryCount; i++) {
            if (categories[i].getAlertLevel() > 0) {
                alerts[w++] = categories[i].getAlertMessage();
            }
        }
        return alerts;
    }

    // ================= Priority Ranking =================

    /**
     * Returns indices of categories sorted by priority (priority categories
     * first, rank ascending; non-priority categories after, by name order).
     * Simple insertion sort on a plain int array.
     */
    private int[] getPriorityOrder() {
        Integer[] keys = new Integer[categoryCount]; // keys: priority value (lower = first), non-priority = large
        int[] order = new int[categoryCount];
        for (int i = 0; i < categoryCount; i++) {
            order[i] = i;
            if (categories[i] instanceof PriorityBudgetCategory) {
                keys[i] = ((PriorityBudgetCategory) categories[i]).getPriority();
            } else {
                keys[i] = Integer.MAX_VALUE;
            }
        }
        for (int i = 1; i < categoryCount; i++) {
            int oi = order[i];
            Integer ki = keys[i];
            int j = i - 1;
            while (j >= 0 && keys[order[j]] > ki) {
                order[j + 1] = order[j];
                j--;
            }
            order[j + 1] = oi;
        }
        return order;
    }

    /** Human-readable priority ranking for display. */
    public String[] getPriorityRanking() {
        int[] order = getPriorityOrder();
        String[] lines = new String[categoryCount];
        for (int i = 0; i < categoryCount; i++) {
            BudgetCategory c = categories[order[i]];
            String rank = (c instanceof PriorityBudgetCategory)
                    ? "Priority " + ((PriorityBudgetCategory) c).getPriority()
                    : "Normal    ";
            lines[i] = (i + 1) + ". [" + rank + "] " + c.getName()
                    + " — limit " + Money.format(c.getMonthlyLimit());
        }
        return lines;
    }

    // ================= Revision History =================

    private void addRevision(String entry) {
        checkCapacity(revisionCount, MAX_REVISIONS, "revisions");
        String stamp = java.time.LocalDateTime.now()
                .format(java.time.format.DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss"));
        revisionHistory[revisionCount++] = stamp + " | " + entry;
    }

    public String[] getRevisionHistory() {
        String[] copy = new String[revisionCount];
        for (int i = 0; i < revisionCount; i++) {
            copy[i] = revisionHistory[i];
        }
        return copy;
    }

    public int getRevisionCount() {
        return revisionCount;
    }

    // ================= TXT Persistence =================

    private void save() {
        if (dataFilePath == null) {
            return;
        }
        try (BufferedWriter w = new BufferedWriter(new FileWriter(dataFilePath))) {
            w.write("MONTH," + month);
            w.newLine();
            w.write("INCOME," + monthlyIncome);
            w.newLine();
            for (int i = 0; i < categoryCount; i++) {
                w.write("CAT," + categories[i].toFileString());
                w.newLine();
            }
            for (int i = 0; i < mappingCount; i++) {
                w.write("MAP," + mappingFrom[i] + "," + mappingTo[i]);
                w.newLine();
            }
            for (int i = 0; i < revisionCount; i++) {
                w.write("REV," + revisionHistory[i]);
                w.newLine();
            }
        } catch (IOException e) {
            System.err.println("Warning: could not save data file: " + e.getMessage());
        }
    }

    private void loadFromFile() {
        java.io.File f = new java.io.File(dataFilePath);
        if (!f.exists()) {
            return;
        }
        try (BufferedReader r = new BufferedReader(new FileReader(f))) {
            String line;
            while ((line = r.readLine()) != null) {
                if (line.startsWith("MONTH,")) {
                    month = line.substring("MONTH,".length());
                } else if (line.startsWith("INCOME,")) {
                    monthlyIncome = Double.parseDouble(line.substring("INCOME,".length()));
                } else if (line.startsWith("CAT,")) {
                    loadCategory(line.substring(4));
                } else if (line.startsWith("MAP,")) {
                    String[] p = line.substring(4).split(",", 2);
                    if (p.length == 2 && mappingCount < MAX_MAPPINGS) {
                        mappingFrom[mappingCount] = p[0];
                        mappingTo[mappingCount] = p[1];
                        mappingCount++;
                    }
                } else if (line.startsWith("REV,")) {
                    if (revisionCount < MAX_REVISIONS) {
                        revisionHistory[revisionCount++] = line.substring(4);
                    }
                }
            }
            recalcAllocatedTotal();
        } catch (IOException | NumberFormatException e) {
            System.err.println("Warning: could not load data file: " + e.getMessage());
        }
    }

    private void loadCategory(String data) {
        if (categoryCount >= MAX_CATEGORIES) {
            return;
        }
        String[] p = data.split(",");
        if (p[0].equals("PRIORITY") && p.length >= 6) {
            categories[categoryCount++] = new PriorityBudgetCategory(
                    p[2], Double.parseDouble(p[3]), Integer.parseInt(p[1]));
            categories[categoryCount - 1].setSpent(Double.parseDouble(p[4]));
            categories[categoryCount - 1].setActive(Boolean.parseBoolean(p[5]));
        } else if (p[0].equals("BASE") && p.length >= 5) {
            categories[categoryCount++] = new BudgetCategory(p[1], Double.parseDouble(p[2]));
            categories[categoryCount - 1].setSpent(Double.parseDouble(p[3]));
            categories[categoryCount - 1].setActive(Boolean.parseBoolean(p[4]));
        }
    }
}
