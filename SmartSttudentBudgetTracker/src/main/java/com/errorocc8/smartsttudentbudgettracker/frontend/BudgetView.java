package com.errorocc8.smartsttudentbudgettracker.frontend;

import java.math.BigDecimal;
import java.time.YearMonth;

import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.TextField;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;

import com.errorocc8.smartsttudentbudgettracker.budgetplanner.model.BudgetCategory;
import com.errorocc8.smartsttudentbudgettracker.budgetplanner.model.BudgetPeriod;
import com.errorocc8.smartsttudentbudgettracker.budgetplanner.service.BudgetPlannerService;
import com.errorocc8.smartsttudentbudgettracker.model.Category;

/**
 * Budget Planner screen (F2): budget periods, parent/child categories,
 * category budgets, income allocation and the backend-computed utilisation
 * table. Completes the budget → assessment workflow: creating a period here
 * unlocks the Financial Assessment for that month.
 *
 * <p>All budget arithmetic (utilisation, BUR, parent derivation) is computed
 * by {@code BudgetPlannerService}; this view only presents results and
 * collects genuine user input.</p>
 */
public class BudgetView extends VBox {

    private final AppLauncher.Backend backend;
    private final BudgetTrackerApp app;
    private final BudgetPlannerService planner;

    private final ComboBox<String> periodBox = new ComboBox<>();
    private final VBox utilisationCards = new VBox(10);
    private final Label aggregateBurLabel = new Label("Aggregate Budget Utilisation: —");

    public BudgetView(AppLauncher.Backend backend, BudgetTrackerApp app) {
        this.backend = backend;
        this.app = app;
        this.planner = backend.budgetPlanner;
        setSpacing(14);
        setPadding(new Insets(16, 20, 16, 20));

        getChildren().addAll(
                sectionHeader("BUDGET PERIOD"),
                buildPeriodCard(),
                sectionHeader("UTILISATION"),
                aggregateBurLabel,
                buildUtilisationScroll(),
                sectionHeader("PLAN MANAGEMENT"),
                buildManagementCard());
        refresh();
    }

    private Label sectionHeader(String text) {
        Label header = new Label(text);
        header.getStyleClass().add("section-header");
        return header;
    }

    // ------------------------------------------------------------------
    // Period card
    // ------------------------------------------------------------------

    private VBox buildPeriodCard() {
        periodBox.setMaxWidth(Double.MAX_VALUE);
        HBox.setHgrow(periodBox, Priority.ALWAYS);

        Button newPeriod = new Button("New Period");
        newPeriod.getStyleClass().add("button");
        newPeriod.setOnAction(event -> createPeriod());

        Button closePeriod = new Button("Close");
        closePeriod.getStyleClass().add("button-secondary");
        closePeriod.setOnAction(event -> closePeriod());

        HBox periodRow = new HBox(8, newPeriod, closePeriod);

        VBox card = new VBox(12,
                Fx.field("Active period (YYYY-MM)", periodBox),
                periodRow);
        card.getStyleClass().add("card");
        return card;
    }

    // ------------------------------------------------------------------
    // Utilisation
    // ------------------------------------------------------------------

    private ScrollPane buildUtilisationScroll() {
        utilisationCards.setFillWidth(true);
        ScrollPane scroll = new ScrollPane(utilisationCards);
        scroll.setFitToWidth(true);
        scroll.setHbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
        scroll.setPrefHeight(320);
        return scroll;
    }

    // ------------------------------------------------------------------
    // Management actions card
    // ------------------------------------------------------------------

    private VBox buildManagementCard() {
        Button parentBtn = new Button("+ Parent Category");
        parentBtn.getStyleClass().add("button-secondary");
        parentBtn.setMaxWidth(Double.MAX_VALUE);
        parentBtn.setOnAction(event -> createCategory(true));

        Button childBtn = new Button("+ Child Category");
        childBtn.getStyleClass().add("button-secondary");
        childBtn.setMaxWidth(Double.MAX_VALUE);
        childBtn.setOnAction(event -> createCategory(false));

        Button budgetBtn = new Button("Set Category Budget");
        budgetBtn.getStyleClass().add("button-secondary");
        budgetBtn.setMaxWidth(Double.MAX_VALUE);
        budgetBtn.setOnAction(event -> setCategoryBudget());

        Button allocateBtn = new Button("Allocate Income");
        allocateBtn.getStyleClass().add("button-secondary");
        allocateBtn.setMaxWidth(Double.MAX_VALUE);
        allocateBtn.setOnAction(event -> allocateIncome());

        Button mapBtn = new Button("Map Transaction Category");
        mapBtn.getStyleClass().add("button-secondary");
        mapBtn.setMaxWidth(Double.MAX_VALUE);
        mapBtn.setOnAction(event -> addMapping());

        VBox buttons = new VBox(10, parentBtn, childBtn, budgetBtn, allocateBtn, mapBtn);

        VBox card = new VBox(12, buttons);
        card.getStyleClass().add("card");
        return card;
    }

    // ------------------------------------------------------------------
    // Data rendering
    // ------------------------------------------------------------------

    /** Rebuilds the period dropdown and the utilisation card list. */
    public void refresh() {
        refreshPeriods();
        renderUtilisation();
    }

    private void refreshPeriods() {
        String selected = periodBox.getValue();
        periodBox.getItems().clear();
        BudgetPeriod[] periods = snapshotPeriods();
        for (int i = periods.length - 1; i >= 0; i--) { // newest first
            periodBox.getItems().add(periods[i].getYearMonth());
        }
        if (selected != null && periodBox.getItems().contains(selected)) {
            periodBox.setValue(selected);
        } else if (!periodBox.getItems().isEmpty()) {
            periodBox.getSelectionModel().selectFirst();
        }
        periodBox.valueProperty().addListener((obs, old, val) -> renderUtilisation());
    }

    private BudgetPeriod[] snapshotPeriods() {
        int count = planner.getPeriods().getCount();
        return planner.getPeriods().snapshot(new BudgetPeriod[count]);
    }

    private BudgetPeriod selectedPeriod() {
        String selected = periodBox.getValue();
        return selected == null ? null : planner.getPeriods().findByYearMonth(selected);
    }

    /** One utilisation row per active category, computed by the backend. */
    private void renderUtilisation() {
        utilisationCards.getChildren().clear();
        BudgetPeriod period = selectedPeriod();
        if (period == null) {
            Label empty = new Label("No budget period selected. Create one above to "
                    + "start planning — it also unlocks the Financial Assessment "
                    + "for that month.");
            empty.getStyleClass().add("empty-state");
            empty.setWrapText(true);
            empty.setMaxWidth(Double.MAX_VALUE);
            utilisationCards.getChildren().add(empty);
            aggregateBurLabel.setText("Aggregate Budget Utilisation: —");
            return;
        }
        try {
            BudgetCategory[] categories = activeCategories();
            if (categories.length == 0) {
                Label empty = new Label("No active budget categories yet. Add a parent "
                        + "and child category below.");
                empty.getStyleClass().add("empty-state");
                empty.setWrapText(true);
                empty.setMaxWidth(Double.MAX_VALUE);
                utilisationCards.getChildren().add(empty);
            }
            for (BudgetCategory category : categories) {
                utilisationCards.getChildren().add(
                        utilisationCard(period.getId(), category));
            }
            BigDecimal bur = planner.computeAggregateBUR(period.getId());
            aggregateBurLabel.setText("Aggregate Budget Utilisation: "
                    + (bur == null ? "—" : bur.setScale(1, java.math.RoundingMode.HALF_UP) + "%"));
        } catch (Exception failure) {
            Fx.showError("Budget utilisation could not be calculated.", failure);
        }
    }

    /** One card per category: budget vs net expenses, utilisation % or state. */
    private VBox utilisationCard(String periodId, BudgetCategory category) {
        Label name = new Label(category.getName());
        name.getStyleClass().add("tx-description");

        Label typeTag = new Label(category.getType() == BudgetCategory.CategoryType.PARENT
                ? "PARENT" : "CHILD");
        typeTag.getStyleClass().add("badge");
        typeTag.getStyleClass().add("badge-slate");

        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);

        HBox titleRow = new HBox(8, name, typeTag, spacer);
        titleRow.setAlignment(Pos.CENTER_LEFT);

        BudgetPlannerService.UtilisationResult u =
                planner.computeUtilisation(periodId, category.getId());

        String state;
        if (u.zeroSpendingBudget) {
            state = "Zero-budget category";
        } else if (u.unbudgeted) {
            state = "Unbudgeted";
        } else {
            state = u.utilisationPercent == null ? "—"
                    : u.utilisationPercent.setScale(1, java.math.RoundingMode.HALF_UP) + "% used";
        }

        Label figures = new Label("Budget " + Fx.myr(u.monthlyBudget)
                + " · Net " + Fx.myr(u.netExpenses)
                + " · Refunds " + Fx.myr(u.refundsReceived)
                + "  ·  " + state);
        figures.getStyleClass().add("tx-meta");
        figures.setWrapText(true);

        VBox card = new VBox(6, titleRow, figures);
        card.getStyleClass().add("tx-card");
        return card;
    }

    private BudgetCategory[] activeCategories() {
        int count = planner.getCategories().getCount();
        BudgetCategory[] all = planner.getCategories().snapshot(new BudgetCategory[count]);
        int active = 0;
        for (BudgetCategory category : all) {
            if (category.isActive()) {
                active++;
            }
        }
        BudgetCategory[] out = new BudgetCategory[active];
        int index = 0;
        for (BudgetCategory category : all) {
            if (category.isActive()) {
                out[index++] = category;
            }
        }
        return out;
    }

    private String findCategoryIdByName(String name) {
        int count = planner.getCategories().getCount();
        BudgetCategory[] all = planner.getCategories().snapshot(new BudgetCategory[count]);
        for (BudgetCategory category : all) {
            if (category.getName().equals(name)) {
                return category.getId();
            }
        }
        throw new IllegalArgumentException("Category not found: " + name);
    }

    // ------------------------------------------------------------------
    // Actions (all validated by BudgetPlannerService)
    // ------------------------------------------------------------------

    /** Monthly renewal (spec §9): backend creates or rejects the period. */
    private void createPeriod() {
        TextField monthField = new TextField(YearMonth.now().toString());
        if (!Fx.form("New Budget Period")
                .addNote("A budget period covers one calendar month. Creating it "
                        + "also enables the Financial Assessment for that month.")
                .add(Fx.field("Period month (YYYY-MM)", monthField))
                .show()) {
            return;
        }
        try {
            planner.createPeriod(monthField.getText().trim());
            refresh();
        } catch (Exception failure) {
            Fx.showError("The budget period could not be created: "
                    + failure.getMessage(), failure);
        }
    }

    private void closePeriod() {
        BudgetPeriod period = selectedPeriod();
        if (period == null) {
            Fx.info("Select a budget period first.", "Close Period");
            return;
        }
        if (!Fx.confirm("Close budget period " + period.getYearMonth()
                + "? Closed periods become read-only.", "Confirm Close")) {
            return;
        }
        try {
            planner.closePeriod(period.getId());
            refresh();
        } catch (Exception failure) {
            Fx.showError("The period could not be closed: " + failure.getMessage(), failure);
        }
    }

    private void createCategory(boolean parent) {
        TextField name = new TextField();
        ComboBox<String> parentBox = new ComboBox<>();
        if (!parent) {
            for (BudgetCategory category : activeCategories()) {
                if (category.getType() == BudgetCategory.CategoryType.PARENT) {
                    parentBox.getItems().add(category.getName());
                }
            }
            if (parentBox.getItems().isEmpty()) {
                Fx.info("Create a parent category first.", "New Child Category");
                return;
            }
            parentBox.getSelectionModel().selectFirst();
        }
        TextField priority = new TextField("5");

        Fx.FormDialog dialog = Fx.form(parent ? "New Parent Category" : "New Child Category")
                .add(Fx.field("Name", name));
        if (!parent) {
            dialog.add(Fx.field("Parent", parentBox));
            dialog.add(Fx.field("Priority rank", priority));
        }
        if (!dialog.show()) {
            return;
        }
        try {
            if (parent) {
                planner.createParentCategory(name.getText().trim());
            } else {
                String parentId = findCategoryIdByName(String.valueOf(parentBox.getValue()));
                planner.createChildCategory(parentId, name.getText().trim(),
                        Integer.parseInt(priority.getText().trim()));
            }
            refresh();
        } catch (Exception failure) {
            Fx.showError("The category could not be created: " + failure.getMessage(), failure);
        }
    }

    private void setCategoryBudget() {
        BudgetPeriod period = selectedPeriod();
        if (period == null) {
            Fx.info("Select a budget period first.", "Set Budget");
            return;
        }
        BudgetCategory[] categories = activeCategories();
        if (categories.length == 0) {
            Fx.info("Create a category first.", "Set Budget");
            return;
        }
        ComboBox<String> categoryBox = new ComboBox<>();
        for (BudgetCategory category : categories) {
            categoryBox.getItems().add(category.getName());
        }
        categoryBox.getSelectionModel().selectFirst();
        TextField amount = new TextField("0.00");

        if (!Fx.form("Set Category Budget")
                .add(Fx.field("Category", categoryBox))
                .add(Fx.field("Monthly Budget (RM)", amount))
                .show()) {
            return;
        }
        try {
            String categoryId = findCategoryIdByName(String.valueOf(categoryBox.getValue()));
            planner.setCategoryBudget(period.getId(), categoryId,
                    Fx.parseAmount(amount.getText()));
            refresh();
        } catch (Exception failure) {
            Fx.showError("The budget could not be set: " + failure.getMessage(), failure);
        }
    }

    /** Income allocation is planning only (spec BR-01): no money moves. */
    private void allocateIncome() {
        BudgetPeriod period = selectedPeriod();
        if (period == null) {
            Fx.info("Select a budget period first.", "Allocate Income");
            return;
        }
        TextField amount = new TextField();
        amount.setPromptText("0.00");
        if (!Fx.form("Allocate Income — " + period.getYearMonth())
                .addNote("Planning only: records the allocation of eligible income "
                        + "for this period. No money is moved.")
                .add(Fx.field("Eligible income (RM)", amount))
                .show()) {
            return;
        }
        try {
            planner.allocateIncome(period.getId(), Fx.parseAmount(amount.getText()));
            refresh();
        } catch (Exception failure) {
            Fx.showError("The income could not be allocated: " + failure.getMessage(), failure);
        }
    }

    /** One transaction category maps to one active budget category (BR-18). */
    private void addMapping() {
        Category[] transactionCategories = backend.categoryStore.getExpenseCategories(true);
        if (transactionCategories.length == 0) {
            Fx.info("No expense categories exist in the Financial Tracker yet.", "Map Category");
            return;
        }
        ComboBox<String> sourceBox = new ComboBox<>();
        for (Category category : transactionCategories) {
            sourceBox.getItems().add(category.getId() + " — " + category.getName());
        }
        sourceBox.getSelectionModel().selectFirst();

        BudgetCategory[] budgetCategories = activeCategories();
        if (budgetCategories.length == 0) {
            Fx.info("Create a budget category first.", "Map Category");
            return;
        }
        ComboBox<String> targetBox = new ComboBox<>();
        for (BudgetCategory category : budgetCategories) {
            targetBox.getItems().add(category.getName());
        }
        targetBox.getSelectionModel().selectFirst();

        if (!Fx.form("Map Transaction Category → Budget Category")
                .addNote("Expenses in the transaction category will count towards "
                        + "the budget category's utilisation.")
                .add(Fx.field("Transaction category", sourceBox))
                .add(Fx.field("Budget category", targetBox))
                .show()) {
            return;
        }
        try {
            String transactionCategoryId =
                    String.valueOf(sourceBox.getValue()).split(" — ")[0];
            String budgetCategoryId =
                    findCategoryIdByName(String.valueOf(targetBox.getValue()));
            planner.addMapping(transactionCategoryId, budgetCategoryId);
            refresh();
        } catch (Exception failure) {
            Fx.showError("The mapping could not be created: " + failure.getMessage(), failure);
        }
    }
}
