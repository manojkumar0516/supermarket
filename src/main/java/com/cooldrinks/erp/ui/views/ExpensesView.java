package com.cooldrinks.erp.ui.views;

import com.cooldrinks.erp.model.Expense;
import com.cooldrinks.erp.repository.AccountsRepository;
import com.cooldrinks.erp.service.AuthenticationService;
import com.cooldrinks.erp.ui.IconFactory;
import com.cooldrinks.erp.ui.components.*;
import com.cooldrinks.erp.ui.design.DesignTokens;
import com.cooldrinks.erp.utils.AlertUtils;
import com.cooldrinks.erp.utils.FormatUtils;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.*;
import javafx.scene.layout.*;

import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Shop expenses: add an expense (rent, salary, electricity, ...), see this month's list,
 * today's / month's totals and a total per head.
 */
public class ExpensesView {
    private static final List<String> PAY_MODES = List.of("CASH", "UPI", "CARD", "BANK TRANSFER", "CHEQUE");

    private final AccountsRepository accounts = new AccountsRepository();
    private DataTable<Expense> dataTable;
    private MetricCard cardToday;
    private MetricCard cardMonth;
    private MetricCard cardTopHead;
    private SearchInput searchInput;
    private DatePicker dpMonth;

    public Node getView() {
        VBox root = new VBox(16);
        root.getStyleClass().add("page-container");

        PageHeader header = new PageHeader(
                "Shop Expenses",
                "Record operating expenses (rent, salary, transport, utilities) factored into Profit & Loss reports."
        );

        // KPI Row
        cardToday = new MetricCard("Today's Expenses", "₹0.00", "Recorded today", DesignTokens.PRIMARY);
        cardMonth = new MetricCard("Month Total", "₹0.00", "Selected month", DesignTokens.DANGER);
        cardTopHead = new MetricCard("Highest Head", "—", "Top category this month", DesignTokens.WARNING);
        HBox kpiRow = new HBox(14, cardToday, cardMonth, cardTopHead);
        for (Node n : kpiRow.getChildren()) HBox.setHgrow(n, Priority.ALWAYS);

        // Add Expense Form Section
        DatePicker dpDate = new DatePicker(LocalDate.now());
        dpDate.setMaxWidth(Double.MAX_VALUE);
        FormField fDate = new FormField("Date", true, dpDate);

        ComboBox<String> cmbHead = new ComboBox<>();
        cmbHead.setEditable(true);
        cmbHead.getItems().setAll(accounts.findExpenseCategoryNames());
        cmbHead.setPromptText("Select or type head");
        cmbHead.setMaxWidth(Double.MAX_VALUE);
        FormField fHead = new FormField("Expense Head", true, cmbHead);

        TextField txtDesc = new TextField();
        txtDesc.setPromptText("Details (e.g. Shop rent)");
        FormField fDesc = new FormField("Description", false, txtDesc);

        TextField txtAmount = new TextField();
        txtAmount.setPromptText("0.00");
        FormField fAmount = new FormField("Amount (₹)", true, txtAmount);

        ComboBox<String> cmbMode = new ComboBox<>();
        cmbMode.getItems().setAll(PAY_MODES);
        cmbMode.getSelectionModel().selectFirst();
        cmbMode.setMaxWidth(Double.MAX_VALUE);
        FormField fMode = new FormField("Paid Via", false, cmbMode);

        Button btnAdd = new Button("Add Expense");
        btnAdd.setGraphic(IconFactory.createIcon("plus", "#FFFFFF", 0.72));
        btnAdd.getStyleClass().add("btn-primary");
        btnAdd.setMaxWidth(Double.MAX_VALUE);

        GridPane formGrid = new GridPane();
        formGrid.setHgap(12);
        formGrid.setVgap(10);
        double[] widths = {16, 22, 26, 14, 14, 14};
        for (double w : widths) {
            ColumnConstraints cc = new ColumnConstraints();
            cc.setPercentWidth(w);
            cc.setHgrow(Priority.ALWAYS);
            formGrid.getColumnConstraints().add(cc);
        }
        VBox addWrap = new VBox(btnAdd);
        addWrap.setAlignment(Pos.BOTTOM_RIGHT);
        formGrid.add(fDate, 0, 0);
        formGrid.add(fHead, 1, 0);
        formGrid.add(fDesc, 2, 0);
        formGrid.add(fAmount, 3, 0);
        formGrid.add(fMode, 4, 0);
        formGrid.add(addWrap, 5, 0);

        VBox formCard = new VBox(10, formGrid);
        formCard.getStyleClass().add("form-section-box");

        btnAdd.setOnAction(e -> {
            fHead.clearError();
            fAmount.clearError();
            String head = cmbHead.getEditor().getText() == null ? "" : cmbHead.getEditor().getText().trim();
            if (head.isEmpty() && cmbHead.getValue() != null) head = cmbHead.getValue().trim();
            double amt = parseAmount(txtAmount.getText());
            if (head.isEmpty()) {
                fHead.setError("Enter expense head.");
                cmbHead.requestFocus();
                return;
            }
            if (amt <= 0) {
                fAmount.setError("Must be > 0.");
                txtAmount.requestFocus();
                return;
            }
            accounts.addExpenseCategory(head);
            Expense ex = new Expense();
            ex.setExpenseNo(AccountsRepository.newVoucherNo("EXP"));
            ex.setExpenseDate((dpDate.getValue() != null ? dpDate.getValue() : LocalDate.now()).toString());
            ex.setCategory(head);
            ex.setDescription(txtDesc.getText().trim());
            ex.setAmount(amt);
            ex.setPaymentMode(cmbMode.getValue());
            ex.setCreatedBy(currentUser());
            if (accounts.saveExpense(ex)) {
                txtDesc.clear();
                txtAmount.clear();
                if (!cmbHead.getItems().contains(head)) cmbHead.getItems().setAll(accounts.findExpenseCategoryNames());
                Notification.success("Saved " + head + " (" + FormatUtils.formatCurrency(amt) + ").");
                refresh();
                txtAmount.requestFocus();
            } else {
                AlertUtils.showError("Not Saved", "Could not save the expense.");
            }
        });
        txtAmount.setOnAction(e -> btnAdd.fire());

        // Table Card with Month Selector & Search
        TableToolbar toolbar = new TableToolbar();
        searchInput = new SearchInput("Search head, description, or voucher...", q -> applySearch());
        searchInput.setPrefWidth(280);

        dpMonth = new DatePicker(LocalDate.now());
        dpMonth.setPrefWidth(155);
        dpMonth.setTooltip(new Tooltip("Pick any date inside the month to inspect"));
        dpMonth.valueProperty().addListener((o, a, b) -> refresh());

        toolbar.addLeft(searchInput);
        toolbar.addRight(new Label("Month:"), dpMonth);

        dataTable = new DataTable<Expense>().setEntityName("expenses");
        dataTable.setPaginationEnabled(true);
        VBox.setVgrow(dataTable, Priority.ALWAYS);

        toolbar.addColumnsButton(dataTable);
        toolbar.addRefreshButton(this::refresh);

        TableColumn<Expense, String> colHead = DataTable.twoLineColumn(
                "Expense Head",
                260,
                "receipt",
                Expense::getCategory,
                x -> {
                    String dt = FormatUtils.formatDate(x.getExpenseDate());
                    String d = x.getDescription();
                    return (d != null && !d.isBlank()) ? d + " · " + dt : dt;
                },
                null
        );
        TableColumn<Expense, String> colMode = DataTable.badgeColumn(
                "Paid Via", 110, Expense::getPaymentMode, x -> StatusBadge.Tone.NEUTRAL);
        TableColumn<Expense, Number> colAmount = DataTable.currencyColumn("Amount", 120, Expense::getAmount);
        TableColumn<Expense, String> colBy = DataTable.textColumn("Entered By", 105,
                x -> x.getCreatedBy() != null ? x.getCreatedBy() : "admin");
        TableColumn<Expense, Void> colDel = DataTable.actionsMenuColumn(x -> {
            MenuItem miDel = new MenuItem("Delete Expense", IconFactory.createIcon("delete", DesignTokens.DANGER, 0.65));
            miDel.setStyle("-fx-text-fill: " + DesignTokens.DANGER + ";");
            miDel.setOnAction(e -> {
                if (AlertUtils.showConfirmation("Delete Expense",
                        "Delete " + x.getCategory() + " " + FormatUtils.formatCurrency(x.getAmount()) + "?")) {
                    accounts.deleteExpense(x.getId());
                    Notification.success("Expense deleted.");
                    refresh();
                }
            });
            return List.of(miDel);
        });

        dataTable.getTable().getColumns().addAll(List.of(colHead, colMode, colAmount, colBy, colDel));

        VBox tableCard = new VBox(12, toolbar, dataTable);
        tableCard.getStyleClass().add("table-card");
        VBox.setVgrow(tableCard, Priority.ALWAYS);

        root.getChildren().addAll(header, kpiRow, formCard, tableCard);
        refresh();
        return root;
    }

    private void refresh() {
        LocalDate any = dpMonth != null && dpMonth.getValue() != null ? dpMonth.getValue() : LocalDate.now();
        LocalDate from = any.withDayOfMonth(1);
        LocalDate to = any.withDayOfMonth(any.lengthOfMonth());
        List<Expense> list = accounts.findExpensesBetween(from.toString(), to.toString());
        dataTable.setItems(list);
        applySearch();

        String today = LocalDate.now().toString();
        double todayTotal = accounts.findExpensesBetween(today, today).stream().mapToDouble(Expense::getAmount).sum();
        double monthTotal = list.stream().mapToDouble(Expense::getAmount).sum();
        cardToday.setValue(FormatUtils.formatCurrency(todayTotal));
        cardMonth.setValue(FormatUtils.formatCurrency(monthTotal));

        Map<String, Double> byHead = new LinkedHashMap<>();
        for (Expense x : list) byHead.merge(x.getCategory(), x.getAmount(), Double::sum);
        var top = byHead.entrySet().stream().max(Map.Entry.comparingByValue());
        cardTopHead.setValue(top.map(Map.Entry::getKey).orElse("None"));
        cardTopHead.setSubtitle(top.map(e -> FormatUtils.formatCurrency(e.getValue())).orElse("No expenses"));
    }

    private void applySearch() {
        String q = searchInput != null ? searchInput.getText().toLowerCase() : "";
        dataTable.setPredicate(x -> q.isEmpty()
                || (x.getCategory() != null && x.getCategory().toLowerCase().contains(q))
                || (x.getDescription() != null && x.getDescription().toLowerCase().contains(q))
                || (x.getPaymentMode() != null && x.getPaymentMode().toLowerCase().contains(q)));
        if (dataTable.getFilteredCount() == 0) {
            dataTable.setEmpty("receipt", "No Expenses Found", "Add an expense above or pick another month.");
        }
    }

    private static double parseAmount(String s) {
        try {
            return Double.parseDouble(s == null ? "" : s.replace(",", "").replace("Rs.", "").replace("₹", "").trim());
        } catch (NumberFormatException e) {
            return -1;
        }
    }

    private static String currentUser() {
        var u = AuthenticationService.getCurrentUser();
        return u != null ? u.getUsername() : "admin";
    }
}
