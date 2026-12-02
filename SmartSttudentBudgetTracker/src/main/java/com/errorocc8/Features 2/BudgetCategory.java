package budgetplanner2;

/**
 * Base class for a budget category in the Budget Planner.
 *
 * Inheritance justification: PriorityBudgetCategory extends this class so that
 * categories which participate in priority ranking can reuse all allocation,
 * utilisation and alert logic while adding only priority-specific behaviour.
 */
public class BudgetCategory {

    protected String name;
    protected double monthlyLimit;   // planned allocation for the month (MYR)
    protected double spent;          // recorded spending against this category (MYR)
    protected boolean active;

    public BudgetCategory(String name, double monthlyLimit) {
        this.name = name;
        this.monthlyLimit = monthlyLimit;
        this.spent = 0.0;
        this.active = true;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public double getMonthlyLimit() {
        return monthlyLimit;
    }

    public void setMonthlyLimit(double monthlyLimit) {
        this.monthlyLimit = monthlyLimit;
    }

    public double getSpent() {
        return spent;
    }

    /** Used only when reloading persisted data. */
    public void setSpent(double spent) {
        if (spent < 0) {
            throw new IllegalArgumentException("Spent amount cannot be negative.");
        }
        this.spent = spent;
    }

    public boolean isActive() {
        return active;
    }

    public void setActive(boolean active) {
        this.active = active;
    }

    /**
     * Records spending against this category. This does NOT execute any
     * financial transaction; it only updates utilisation figures used for
     * monitoring. Java remains the authoritative record.
     */
    public void recordSpending(double amount) {
        if (amount < 0) {
            throw new IllegalArgumentException("Spending amount cannot be negative.");
        }
        spent += amount;
    }

    public double getRemaining() {
        return monthlyLimit - spent;
    }

    /** Utilisation as a percentage of the monthly limit. */
    public double getUtilisationPercent() {
        if (monthlyLimit <= 0) {
            return 0.0;
        }
        return (spent / monthlyLimit) * 100.0;
    }

    /**
     * Alert level: 0 = OK, 1 = warning (>= 80% used), 2 = exceeded.
     */
    public int getAlertLevel() {
        if (monthlyLimit <= 0) {
            return 0;
        }
        if (spent > monthlyLimit) {
            return 2;
        }
        if (getUtilisationPercent() >= 80.0) {
            return 1;
        }
        return 0;
    }

    public String getAlertMessage() {
        switch (getAlertLevel()) {
            case 2:
                return "ALERT: Category \"" + name + "\" has EXCEEDED its budget ("
                        + Money.format(getSpent()) + " of " + Money.format(monthlyLimit) + ").";
            case 1:
                return "Warning: Category \"" + name + "\" is at "
                        + String.format("%.1f", getUtilisationPercent())
                        + "% of its budget.";
            default:
                return "OK: Category \"" + name + "\" utilisation is "
                        + String.format("%.1f", getUtilisationPercent()) + "%.";
        }
    }

    /** Text line used for TXT persistence. */
    public String toFileString() {
        // PRIORITY marker distinguishes subclasses when reloading.
        return "BASE," + name + "," + monthlyLimit + "," + spent + "," + active;
    }
}
