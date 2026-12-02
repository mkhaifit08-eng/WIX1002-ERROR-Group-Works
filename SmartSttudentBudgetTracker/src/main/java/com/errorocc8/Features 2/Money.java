package budgetplanner2;

/** MYR currency formatting helper so all amounts display consistently. */
public final class Money {

    private Money() {
    }

    public static String format(double amount) {
        return String.format("RM %,.2f", amount);
    }
}
