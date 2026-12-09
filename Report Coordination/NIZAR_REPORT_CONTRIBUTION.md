# NIZAR_REPORT_CONTRIBUTION.md

**Project:** Smart Student Budget Tracker (WIX1002 — Fundamentals of Programming, Universiti Malaya)
**Prepared for:** Nizar — Frontend Owner (GUI and frontend-to-backend integration)
**Purpose:** Draft contributions for the group report, to be merged by the Report Coordinator (Fawwaz) into `REPORT_DRAFT_COORDINATION.md`.
**Status:** DRAFT — pending Nizar's review and approval. No content herein is approved until he signs off.
**Scope:** Frontend (GUI) and frontend-to-backend integration only. Backend internals (F1/F3 business logic, AIHelper implementation) are owned by Amzar/Khairul and are described here only from the consumer/integration perspective.

**Sources read:** `docs/agent-instructions/AGENT_NIZAR_FRONTEND.md`, `docs/project/DEVELOPER_RESPONSIBILITY_MATRIX.md` (esp. §4.2), `docs/project/PROJECT_OVERVIEW.md`, `docs/specifications/WIX1002_PROJECT_GUIDELINES.md`, `docs/specifications/FEATURE_1_FINANCIAL_TRACKER.md` (§15 frontend/backend boundary), `docs/specifications/FEATURE_2_BUDGET_PLANNER.md`, `docs/specifications/FEATURE_3_FINANCIAL_ADVISOR.md`, `docs/integration/INTEGRATION_ARCHITECTURE.md`, `docs/technical-design/FEATURE 3 TECHNICAL DESIGN/WP08_02_FRONTEND_API_HANDOVER_NOTE.md`, and the implemented frontend source under `SmartSttudentBudgetTracker/src/main/java/com/errorocc8/smartsttudentbudgettracker/frontend/`. Other members' individual agent files were not read.

---

## Task 1 — Section 3.5 "Frontend and Connection to the Backend"

*(Ready to paste into Section 3.5 of the report draft.)*

### 3.5.1 Frontend tool used

The frontend is built with **JavaFX 25** (the `org.openjfx:javafx-controls` tool-kit), launched through the `org.openjfx:javafx-maven-plugin` so the whole application compiles and runs with a single command (`mvnw javafx:run`). JavaFX was chosen over Java Swing because it provides modern CSS-based styling, which the team used to deliver a dark fintech-style theme, and over web technologies (HTML/React) because it keeps the entire deliverable a single Java project that satisfies the WIX1002 "Java backend processes all user input" requirement without a separate server or build pipeline. Styling is fully externalised in `src/main/resources/com/errorocc8/smartsttudentbudgettracker/styles.css`; no native default JavaFX/Windows control styling is left in the user-facing UI. The application window is a fixed 400×844 pixel mobile-portrait frame with a bottom navigation bar, styled to resemble a mobile e-wallet application.

### 3.5.2 Main screens and navigation flow

The application shell is `BudgetTrackerApp` (JavaFX `Application`), which hosts a header, a swappable centre view, and a four-item bottom navigation bar. Navigation flow:

```text
First launch → Welcome / Onboarding card
    └─(Get Started, opening balance saved)→ Home
Home ⇄ Transactions ⇄ Savings & Debt ⇄ History (bottom navigation, any order)
```

| Screen (class) | Purpose |
|---|---|
| **Welcome / Onboarding** (`BudgetTrackerApp.showOnboarding`) | Collects the two mandatory opening values (Available Balance, Initial Actual Savings split across Emergency/Unallocated/Custom targets) on first run and persists them through `OpeningBalanceService.initialize`. Shown only when no opening-balance file exists. |
| **Home / Dashboard** (`HomeView`) | At-a-glance monthly position: gradient hero card showing Available Balance plus this month's money-in/money-out, four circular quick-action buttons (+ Transaction, Savings, Debt, Adjust), and a scrollable list of recent transactions. |
| **Transactions — Account Book** (`TransactionsView`) | The F1 record-keeping surface: month/type/description filters, 10-per-page pagination over the backend account-book statement, transaction cards with edit-in-place and confirmation-gated delete. |
| **Savings & Debt** (`SavingsDebtView`) | Savings-target progress cards (Emergency, Unallocated, each custom target, with achievement percentage and remaining amount from the backend), Financial Adjustment entry (confirmation-gated), debt account list with confirmed outstanding-amount updates. |
| **History / Financial Advisor** (`HistoryView`) | Monthly financial summary cards, category-mapping history (active vs historical), the F3 Financial Health Score assessment view, and the AI advisory chat with disclosed fallback states. |

### 3.5.3 How the GUI connects to the Java backend

The GUI is an in-process Java client: it constructs the backend at startup and calls service methods directly — there is no HTTP layer, database, or duplicated business logic. The connection is established in `AppLauncher`, which constructs and loads every backend service in dependency order (opening balance → categories → savings → adjustments → transactions → debt family → subscriptions → refunds/quick-add → financial summary → Budget Planner via `BudgetPlannerRepository` and an `F1ReadAdapter` bridge → Feature 3 via `Feature3ApplicationLifecycle.start(...)` → `AdvisoryFacade` and `GoalManagementService`), then hands a fully ready `Backend` object to the views.

Per feature, the GUI calls:

| Feature | Backend classes / key methods called by the GUI |
|---|---|
| **F1 — Financial Tracker** | `TransactionService.add/edit/delete/getAll/findById`; `CategoryService` + `CategoryStore` for category lists; `AccountBookService.getStatement/getPage/getAvailableMonths/currentAvailableBalance`; `FinancialSummaryService.calculate(YearMonth, Transaction[])` for the dashboard and monthly summaries; `RefundService.add/edit/delete`; `SavingsService.createTarget/getTargetBalance/getTargetAchievementPercent/getTargetRemaining/getEmergencyBalance/getUnallocatedBalance/getTotalActualSavings`; `FinancialAdjustmentService.adjustAvailable/adjustSavings/getAll`; `DebtAccountService.create/updateOutstanding/setStatus/getAll`; `DebtCommitmentService`; `DebtPaymentAllocationService`; `PayLaterInstallmentService`; `SubscriptionService.getAll/create/update/reminders`; `QuickAddParser.parse` → `QuickAddService.confirm` for natural-language entry. |
| **F2 — Budget Planner** | `BudgetPlannerService.createPeriod/createParentCategory/createChildCategory/setCategoryBudget/allocateIncome/addMapping/computeUtilisation/computeAggregateBUR/getPeriods/getCategories/getMappings`; `F1TransactionReadAdapter` (frontend-owned, implements F2's `F1ReadAdapter` port) supplies validated transaction facts without ever writing F2 files. |
| **F3 — Financial Advisor** | `Feature3ApplicationLifecycle.start(...)` / `getAdvisoryFacade()` / `shutdown()` (obtained exactly as specified in the backend's frontend handover note); `AdvisoryFacade.requestFullAssessment(AdvisoryRequest, InsightEvaluationService, ...)` for scoring; `AdvisoryFacade.startGuidanceSession / requestGuidance / endGuidanceSession` for the AI chat; `GoalManagementService.createGoal/recordProgress/transitionGoal/getAllGoals`; `InsightEvaluationService` for insight generation. |

**Input validation** is two-layered, exactly as the responsibility matrix requires. The GUI performs only usability-level checks (required-field prompts, amount parsing to `BigDecimal`, date format hints); every business rule — positive amounts, no future dates, sufficient balance, refund limits, savings overdraft protection, debt-lifecycle rules, allocation limits — is enforced by the backend services, which throw their own validation exceptions. The GUI never writes TXT persistence files; all file I/O is backend-owned.

**How results, errors and processing status are displayed.** Successful operations refresh all views from the backend before reporting success, so what the user sees is always the authoritative persisted state. Backend validation failures and exceptions are caught per-operation and displayed in the application's custom-styled modal dialog (undecorated stage, themed header strips: red for errors, amber for warnings, maroon for info/confirmations) with a human-readable message; stack traces and internal paths are logged to the console, never shown to the user. Destructive operations (transaction deletion, debt outstanding updates, adjustments) require an explicit confirmation modal before the call is made — the frontend passes `userConfirmed = true` to the backend only after the user accepts. Missing or insufficient data is disclosed as such (for example, running the Financial Assessment for a month with no budget period shows "No budget period exists for this month" rather than a fabricated score), and AI-unavailable states are shown as disclosed fallbacks, keeping core features usable (graceful-failure requirement).

### 3.5.4 The GUI does not implement financial calculations

Confirmed. The frontend contains **no** financial arithmetic, validation rules, or persistence of its own. Every monetary figure displayed — Total Income, Gross/Net Expenses, Net Cash Flow, Available Balance, Total Actual Savings, target achievement percentages, remaining amounts, budget utilisation, aggregate BUR, Financial Health Score and domain scores — is the return value of a backend service call, formatted for display (`RM x.xx`) and nothing more. The frontend's own `parseAmount` helper only converts user text into `BigDecimal` for submission; it performs no business validation. The one frontend-owned integration class, `F1TransactionReadAdapter`, performs pure data mapping between Feature 1's validated records and Feature 2's read-adapter contract — it calculates nothing. This satisfies the approved constraint that the frontend must use the Java backend for processing and must not independently implement financial business rules (DEVELOPER_RESPONSIBILITY_MATRIX §4.2 E; INTEGRATION_ARCHITECTURE §5.3).

---

## Task 2 — Section 4 screenshot checklist

Screenshots to capture for the report, in figure order. Capture from a fresh install (`data/` deleted) so onboarding appears; use synthetic data only. All screenshots show the 400×844 themed window.

| Figure | Caption (suggested) | What to capture | Report section it evidences |
|---|---|---|---|
| **Figure 1** | Application main screen (dashboard) | Home view after onboarding: header, hero balance card with RM amount, quick-action buttons, recent transactions list, bottom navigation. | §4 main screen; §5 GUI rows |
| **Figure 2** | First-time onboarding — opening balance setup | Welcome card with the stacked opening-balance fields before Get Started is pressed. | §4 main screen; onboarding requirement |
| **Figure 3** | F1 — recording a transaction | Add-transaction modal (themed) with type/date/description/amount/category filled, about to Apply. | §4 F1 screen |
| **Figure 4** | F1 — account book with filters and pagination | Transactions tab showing month + type filters, search field, transaction cards, page indicator. | §4 F1 screen |
| **Figure 5** | F1 — savings targets with progress bars | Savings & Debt tab: Emergency/Unallocated/custom-target cards with progress bars, achievement %, remaining amounts. | §4 F1 screen |
| **Figure 6** | F1 — debt management and adjustment log | Debt account card with outstanding amount and status; adjustment log entries below. | §4 F1 screen |
| **Figure 7** | F1 — natural language Quick-Add preview/confirmation | Quick-add flow (if surfaced in final build) or the confirmation modal with parsed preview. *(Mark NOT TAKEN if the standalone Quick-Add dialog is not in the shipped UI — see Honest-status note below.)* | §4 F1 screen |
| **Figure 8** | F2 — budget planning view | Budget period/category budget/mapping creation flow via the Budget Planner service (from the History mapping section or a planned Budget tab — see Honest-status note). | §4 F2 screen |
| **Figure 9** | F2 — budget utilisation | Utilisation figures computed by `BudgetPlannerService.computeUtilisation/computeAggregateBUR` displayed in the UI. | §4 F2 screen |
| **Figure 10** | F3 — financial assessment (FHS) | History tab: Run Assessment result showing Financial Health Score, domain scores, statuses and coverage. | §4 F3 screen |
| **Figure 11** | F3 — AI advisor chat with disclosed fallback | Chat panel with a question sent and the advisor's reply or the AI-unavailable fallback message. | §4 F3 screen; AI fallback requirement |
| **Figure 12** | Custom-exception error dialog | A themed red-header error modal, e.g. triggered by entering a negative amount, a future date, or an over-limit refund — backend validation message shown without stack trace. | §4 error dialog; §5 error-handling rows |
| **Figure 13** | Warning confirmation dialog | Amber-header warning modal (e.g. Financial Adjustment confirmation) showing OK/Cancel custom buttons. | §4; §5 confirmation rows |
| **Figure 14** | Generated TXT output files | Windows Explorer / terminal listing of `SmartSttudentBudgetTracker/data/` showing `transactions.txt`, `opening_balance.txt`, `savings.txt`, etc., right after a save. | §4 generated output; §5 persistence rows |
| **Figure 15** | Data reloading after restart | Same app state after close-and-relaunch: identical balance/transaction/goal data displayed (side-by-side with Figure 1 if possible). | §5 persistence/reload rows |
| **Figure 16** | Persistence / processing status disclosure | An example of missing/insufficient-data disclosure, e.g. "No budget period exists for this month" assessment message. | §5 status-display rows |

**Capture notes for Nizar:** number and caption exactly as above so figures match the report's order; crop consistently; use the same synthetic dataset for Figures 1, 14 and 15 so the restart proof is verifiable; redact nothing (no real personal data should exist — synthetic values only).

### Honest-status note for the Coordinator (not for paste as-is)

The following are implemented in the backend and reachable through code, but **do not yet have a dedicated screen in the shipped GUI**: a standalone Budget Planner tab (F2 periods/categories/utilisation have no dedicated navigation item; F2 data flows through the History mapping section and the assessment path), and a dedicated Quick-Add dialog button. For an accurate report, either (a) mark the corresponding figures as pending until those screens are added, or (b) if figures 7–9 are captured through the History/advisor surfaces that do display F2 data, caption them to describe exactly what is shown. Report incomplete work honestly per the agent instructions.

---

## Task 3 — Report rows only Nizar can answer

### Frontend tool name (Cover Page)

**JavaFX 25** (with an external JavaFX CSS theme). One-line variant for the cover page: *"JavaFX-based desktop GUI (dark fintech theme) connected directly to the Java backend."*

### Individual contribution row (Section 8) — tasks/classes Nizar completed

Suggested row text for the individual-contribution table:

> **Nizar — Frontend Owner:** Designed and implemented the complete JavaFX GUI and frontend-to-backend integration. Built the application shell (`BudgetTrackerApp`), onboarding flow, and four feature screens (`HomeView`, `TransactionsView`, `SavingsDebtView`, `HistoryView`) plus reusable components (`Fx` themed modal/form/dialog system, `TxCards`, shared styling in `styles.css`). Implemented the startup composition (`AppLauncher`) that constructs and loads every backend service and wires Features 1–3, and the `F1TransactionReadAdapter` bridge supplying validated F1 facts to the F2 Budget Planner. Integrated F1 (`TransactionService`, `AccountBookService`, `FinancialSummaryService`, `SavingsService`, `FinancialAdjustmentService`, debt services, `SubscriptionService`, `QuickAddParser/QuickAddService`), F2 (`BudgetPlannerService`, `BudgetPlannerRepository`, `F2ReadAdapter`), and F3 (`Feature3ApplicationLifecycle`, `AdvisoryFacade`, `GoalManagementService`, `InsightEvaluationService`) as the approved integration boundary requires. Authored the developer run guide (`docs/frontend/RUNNING_THE_APP.md`). Verified the GUI with an automated UI walkthrough (zero uncaught exceptions across all screens, dialogs and form submissions) and persistence restart checks. Backend business logic untouched.

Classes in the frontend package (all authored for this contribution): `AppLauncher`, `BudgetTrackerApp`, `HomeView`, `TransactionsView`, `SavingsDebtView`, `HistoryView`, `Fx`, `TxCards`, `F1TransactionReadAdapter`; plus `styles.css`.

### GUI-related challenges for Section 6 (challenges + solutions)

1. **Challenge:** Choosing a frontend technology that satisfies "GUI mandatory, Java backend authoritative" while remaining feasible for a single-repo WIX1002 submission.
 **Solution:** JavaFX 25 via the official `javafx-maven-plugin` — a pure-Java, CSS-themeable UI with no separate server; the whole project still compiles with one Maven command.

2. **Challenge:** Connecting to three independently owned backend modules without duplicating or bypassing any business rules, per the integration architecture.
 **Solution:** A single `AppLauncher` composition root that constructs every backend service in dependency order and hands views one ready `Backend` object; all screens call backend services directly and never touch persistence files. Feature 3 is obtained only through `Feature3ApplicationLifecycle` as its handover note mandates.

3. **Challenge:** Feature 2's backend requires an `F1ReadAdapter` for transaction facts, but no production implementation existed (it was a deferred cross-feature contract).
 **Solution:** Implemented `F1TransactionReadAdapter` inside the frontend integration scope — a read-only mapper from validated `Transaction` records to F2's `SpendRecord` contract (refunds mapped with original-expense references). It performs no calculation and mutates nothing.

4. **Challenge:** Replacing every native Windows-styled JavaFX `Alert` with a consistent branded dialog across all screens.
 **Solution:** Consolidated all popups into one reusable themed modal helper (`Fx.showModal` / `Fx.form`): undecorated transparent stage, rounded `#181A1C` card, colour-coded header strips (error/warning/info), custom buttons, drag support. Every screen routes through it, so zero default dialogs appear.

5. **Challenge:** The Feature 3 shared ID-counter system fails closed on fresh installations ("migration readiness is not established"), blocking all transaction creation.
 **Solution:** The frontend boot now records the `CONFIRMED_NEW` installation state once for fresh installs before counter registration (a startup-integration concern, not a backend logic change), and uses project-sanctioned local ID counters for F1 entities that sit outside the shared registry (C4-WP02 Ruling 6).

6. **Challenge:** Assessments crashed when the user had no Feature 2 budget period for the selected month (the facade rejects blank F2 period IDs by design).
 **Solution:** The GUI now resolves the period first and discloses "No budget period exists for this month" honestly instead of sending an invalid request — turning a crash into a clear, accurate status message.

7. **Challenge:** Verifying that every screen, dialog and form works without manual clicking of dozens of flows before the deadline.
 **Solution:** Built a temporary automated JavaFX walkthrough that programmatically drove onboarding, every tab, and every dialog/form submission with a global exception trap; it found and led to fixes for the issues above, ran clean twice, and was then deleted as planned. (Mention only if the team wants automated-testing as a reported strength.)

### Status of Section 5 checklist rows

| Checklist row | Status | Evidence / caveat |
|---|---|---|
| **GUI frontend connected to backend** | **DONE — verified** | All three features are live-wired (see Task 1 §3.5.3). Automated walkthrough executed real backend calls end-to-end twice with zero exceptions; compile is clean; app launches. |
| **All planned features working** | **PARTIALLY — report honestly** | Working and verified: onboarding, transactions CRUD + account book + summary, savings targets/adjustments, debt accounts/outstanding updates, subscriptions data, monthly summaries, mapping history, F3 assessment rendering, AI chat with fallback, persistence/reload, themed dialogs. **Not yet a dedicated screen:** F2 Budget Planner management (period/category/budget/allocation creation has no nav item — F2 data flows through the History section and assessment path), dedicated Quick-Add button, F1 refund-recording button, savings transfers between targets, debt commitments/allocation screens. The backend capabilities exist; the GUI surfaces for some are the remaining work. |

**Recommendation to Nizar:** before final submission either finish the F2 Budget Planner tab (the backend calls are already identified in Task 1) or ensure the report's feature list for the GUI matches the "partially" wording above. The report must not claim a feature works in the GUI when it is only reachable in the backend.

---

*End of NIZAR_REPORT_CONTRIBUTION.md — pending Nizar's review and approval before the Report Coordinator merges it.*
