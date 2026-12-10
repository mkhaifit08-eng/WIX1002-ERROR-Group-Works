package com.errorocc8.smartsttudentbudgettracker.frontend;

import java.time.YearMonth;

import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.TextField;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;

import com.errorocc8.smartsttudentbudgettracker.advisor.application.AdvisoryFacade;
import com.errorocc8.smartsttudentbudgettracker.advisor.application.AdvisoryGuidanceRequest;
import com.errorocc8.smartsttudentbudgettracker.advisor.application.AdvisoryGuidanceResult;
import com.errorocc8.smartsttudentbudgettracker.advisor.application.AdvisoryRequest;
import com.errorocc8.smartsttudentbudgettracker.advisor.application.Feature3ApplicationLifecycle;
import com.errorocc8.smartsttudentbudgettracker.advisor.application.InsightEvaluationService;
import com.errorocc8.smartsttudentbudgettracker.advisor.domain.assessment.FinancialAssessmentResult;
import com.errorocc8.smartsttudentbudgettracker.advisor.domain.common.FhsStatus;

/**
 * Financial Advisor screen (F3): Financial Health Score assessment with
 * per-domain result cards, and the AI advisory chat. Assessment and chat
 * are two clearly separated sections so the screen scans top-to-bottom.
 */
public class AdvisorView extends VBox {

    private final AppLauncher.Backend backend;
    private final BudgetTrackerApp app;
    private final AdvisoryFacade facade;
    private final Feature3ApplicationLifecycle lifecycle;

    private String guidanceSessionId;
    private final VBox assessmentBlock = new VBox(12);
    private final VBox insightBlock = new VBox(8);
    private final Label fhsLabel = new Label("Financial Health Score: not yet assessed");
    private final VBox chatArea = new VBox(8);
    private final TextField questionField = new TextField();
    private final ComboBox<String> consentBox = new ComboBox<>();

    public AdvisorView(AppLauncher.Backend backend, BudgetTrackerApp app) {
        this.backend = backend;
        this.app = app;
        this.facade = backend.advisoryFacade;
        this.lifecycle = backend.f3Lifecycle;
        setSpacing(16);
        setPadding(new Insets(16, 20, 16, 20));

        consentBox.getItems().addAll(
                "Private: don't use my education level",
                "Use education level: Beginner",
                "Use education level: Intermediate",
                "Use education level: Advanced");
        consentBox.getSelectionModel().selectFirst();

        getChildren().addAll(
                sectionHeader("FINANCIAL HEALTH ASSESSMENT"),
                assessmentBlock,
                sectionHeader("INSIGHTS"),
                insightBlock,
                sectionHeader("AI ADVISOR"),
                buildChatCard());
        refresh();
    }

    private Label sectionHeader(String text) {
        Label header = new Label(text);
        header.getStyleClass().add("section-header");
        return header;
    }

    private VBox buildChatCard() {
        chatArea.setFillWidth(true);
        Label chatIntro = new Label(
                "Ask a financial question, e.g. \"How can I spend less on food?\"");
        chatIntro.getStyleClass().add("text-muted");
        chatIntro.setWrapText(true);
        chatArea.getChildren().add(chatIntro);

        questionField.setPromptText("Type your question…");
        HBox.setHgrow(questionField, Priority.ALWAYS);
        Button send = new Button("Ask");
        send.getStyleClass().add("button");
        send.setOnAction(event -> sendQuestion());

        HBox askRow = new HBox(8, questionField, send);
        askRow.setAlignment(Pos.CENTER_LEFT);

        HBox consentRow = new HBox(8, new Label("Education level (privacy):"), consentBox);
        consentRow.getStyleClass().add("text-muted");
        consentRow.setAlignment(Pos.CENTER_LEFT);

        VBox card = new VBox(12, chatArea, consentRow, askRow);
        card.getStyleClass().add("card");
        return card;
    }

    /** Rebuilds the assessment launcher and insight cards from the backend. */
    public void refresh() {
        renderAssessmentLauncher();
        renderInsights();
    }

    /** Assessment section: month picker + Run Assessment + last result. */
    private void renderAssessmentLauncher() {
        assessmentBlock.getChildren().clear();

        ComboBox<String> monthBox = new ComboBox<>();
        YearMonth now = YearMonth.now();
        for (int back = 0; back < 6; back++) {
            monthBox.getItems().add(now.minusMonths(back).toString());
        }
        monthBox.getSelectionModel().selectFirst();
        monthBox.setMaxWidth(Double.MAX_VALUE);

        Button assess = new Button("Run Assessment");
        assess.getStyleClass().add("button");
        assess.setMaxWidth(Double.MAX_VALUE);
        assess.setOnAction(event -> runAssessment(monthBox.getValue()));

        assessmentBlock.getChildren().addAll(
                Fx.field("Assessment month", monthBox),
                assess,
                fhsLabel);
    }

    /** Insight placeholder generated alongside the latest assessment. */
    private void renderInsights() {
        insightBlock.getChildren().clear();
        Label empty = new Label("Insights are generated when an assessment runs. "
                + "Run an assessment above to check your budget, savings and debt signals.");
        empty.getStyleClass().add("empty-state");
        empty.setWrapText(true);
        empty.setMaxWidth(Double.MAX_VALUE);
        insightBlock.getChildren().add(empty);
    }

    // ------------------------------------------------------------------
    // Assessment
    // ------------------------------------------------------------------

    /** Full assessment via the facade; rendered in memory only (C-4 gate). */
    private void runAssessment(String yearMonthText) {
        try {
            YearMonth month = YearMonth.parse(yearMonthText);
            // Caller-owned F2 period mapping (CR-03): resolve the budget
            // period for the month first. When none exists there is no
            // budget evidence for F2 period-scoped families — disclose that
            // honestly instead of sending a blank id to the facade.
            var budgetPeriod = backend.budgetPlanner.getPeriods()
                    .findByYearMonth(month.toString());
            if (budgetPeriod == null) {
                Fx.info("No budget period exists for " + month
                        + ".\n\nCreate one in the Budget tab first, then run "
                        + "the assessment again.",
                        "Assessment Unavailable");
                return;
            }
            AdvisoryRequest request = new AdvisoryRequest(
                    new com.errorocc8.smartsttudentbudgettracker.advisor.storage.persistence
                            .DataPeriod(month, month),
                    m -> budgetPeriod.getId());
            InsightEvaluationService insights = lifecycle.getInsightEvaluationService();
            var outcome = facade.requestFullAssessment(request, insights,
                    java.time.Instant.now(), null);
            if (!outcome.isScored()) {
                Fx.info("The assessment could not be completed at stage '"
                        + outcome.failedStage() + "':\n" + outcome.failureReason()
                        + "\n\nTip: record more income and expense data first.",
                        "Assessment Incomplete");
                return;
            }
            renderResult(outcome.result());
        } catch (Exception failure) {
            Fx.showError("The assessment could not be run: " + failure.getMessage(), failure);
        }
    }

    private void renderResult(FinancialAssessmentResult result) {
        FhsStatus status = result.getFhsStatus();
        fhsLabel.setText("Financial Health Score: "
                + (result.getFhsValue() == null ? "—"
                        : result.getFhsValue().setScale(1, java.math.RoundingMode.HALF_UP))
                + "  (" + status + ")");

        // One compact card per domain, replacing the old flat list.
        VBox domainCards = new VBox(8);
        for (int i = 0; i < result.getDomainCount(); i++) {
            var domain = result.getDomains()[i];
            Label line = new Label(domain.getDomain() + " — "
                    + (domain.getDomainScore() == null ? "—"
                            : domain.getDomainScore().setScale(1, java.math.RoundingMode.HALF_UP))
                    + "   " + domain.getStatus() + " · " + domain.getCoverageDisplay());
            line.getStyleClass().add("tx-meta");
            line.setWrapText(true);
            VBox card = new VBox(line);
            card.getStyleClass().add("tx-card");
            domainCards.getChildren().add(card);
        }
        assessmentBlock.getChildren().add(domainCards);

        // Replace the insight placeholder with the evaluation outcome summary.
        insightBlock.getChildren().clear();
        Label evaluated = new Label("Insight evaluation ran with the latest assessment. "
                + "Generated insights are stored by the backend and shown here in a "
                + "future update.");
        evaluated.getStyleClass().add("tx-meta");
        evaluated.setWrapText(true);
        insightBlock.getChildren().add(evaluated);
    }

    // ------------------------------------------------------------------
    // AI advisor
    // ------------------------------------------------------------------

    private void sendQuestion() {
        String query = questionField.getText();
        if (query == null || query.isBlank()) {
            return;
        }
        questionField.setDisable(true);
        try {
            if (guidanceSessionId == null) {
                guidanceSessionId = facade.startGuidanceSession();
                appendChat("[session started]", "tx-meta");
            }
            boolean consent = consentBox.getSelectionModel().getSelectedIndex() > 0;
            String level = consent
                    ? String.valueOf(consentBox.getValue()).replace("Use education level: ", "")
                    : null;
            AdvisoryGuidanceResult reply = facade.requestGuidance(new AdvisoryGuidanceRequest(
                    guidanceSessionId, query.trim(), consent, level, null));
            switch (reply.outcome()) {
                case ANSWERED -> appendChat(reply.message(), "tx-description");
                case REJECTED_OUT_OF_SCOPE -> appendChat(
                        "That question is outside the scope of this advisor. "
                                + reply.message(), "tx-meta");
                case FALLBACK_AI_UNAVAILABLE -> appendChat(
                        "[AI advisor unavailable — core features continue to work] "
                                + reply.message(), "tx-meta");
                default -> appendChat(
                        "[The advisory reply could not be displayed. Please try again later.] "
                                + reply.message(), "tx-meta");
            }
        } catch (Exception failure) {
            Fx.showError("The advisory question could not be sent: " + failure.getMessage(), failure);
        } finally {
            questionField.setDisable(false);
        }
    }

    private void appendChat(String text, String styleClass) {
        Label bubble = new Label(text);
        bubble.setWrapText(true);
        bubble.getStyleClass().add(styleClass);
        VBox card = new VBox(bubble);
        card.getStyleClass().add("tx-card");
        card.setMaxWidth(Double.MAX_VALUE);
        chatArea.getChildren().add(card);
    }
}
