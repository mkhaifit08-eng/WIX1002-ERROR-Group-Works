package budgetplanner2;

/**
 * Subclass of BudgetCategory that supports priority ranking.
 *
 * Justified level of inheritance: this class exists so that essential
 * categories (e.g. food, rent) can be ranked and protected during income
 * allocation while inheriting all standard budget behaviour unchanged.
 */
public class PriorityBudgetCategory extends BudgetCategory {

    private int priority; // 1 = highest priority

    public PriorityBudgetCategory(String name, double monthlyLimit, int priority) {
        super(name, monthlyLimit);
        setPriority(priority);
    }

    public int getPriority() {
        return priority;
    }

    public void setPriority(int priority) {
        if (priority < 1) {
            throw new IllegalArgumentException("Priority must be 1 or higher.");
        }
        this.priority = priority;
    }

    @Override
    public String getAlertMessage() {
        return "[Priority " + priority + "] " + super.getAlertMessage();
    }

    @Override
    public String toFileString() {
        return "PRIORITY," + priority + "," + name + "," + monthlyLimit + "," + spent + "," + active;
    }
}
