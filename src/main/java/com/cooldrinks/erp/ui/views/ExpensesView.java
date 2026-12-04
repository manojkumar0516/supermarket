package com.cooldrinks.erp.ui.views;

import com.cooldrinks.erp.model.Expense;
import com.cooldrinks.erp.repository.AccountsRepository;
import com.cooldrinks.erp.utils.AlertUtils;
import com.cooldrinks.erp.utils.FormatUtils;
import javafx.geometry.Insets;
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
 * today's / month's totals and a total per head. Expenses are taken off profit in Reports.
 */
public class ExpensesView {
    private final AccountsRepository accounts = new AccountsRepository();
    private final TableView<Expense> table = new TableView<>();
    private final Label lblToday = new Label();
    private final Label lblMonth = new Label();
    private final Label lblByHead = new Label();
    private DatePicker dpMonth;

    public Node getView() {
        VBox root = new VBox(12);
        root.setPadding(new Insets(10));

        // ---- Add expense form ----
        DatePicker dpDate = new DatePicker(LocalDate.now());
        dpDate.setPrefWidth(165);
        ComboBox<String> cmbHead = new ComboBox<>();
        cmbHead.setEditable(true);
        cmbHead.getItems().setAll(accounts.findExpenseCategoryNames());
        cmbHead.setPromptText("Expense head");
        cmbHead.setPrefWidth(200);
        cmbHead.setTooltip(new Tooltip("Pick a head or type a new one (e.g. Water Can)"));
        TextField txtDesc = new TextField();
        txtDesc.setPromptText("Details (e.g. December rent)");
        HBox.setHgrow(txtDesc, Priority.ALWAYS);
        TextField txtAmount = new TextField();
        txtAmount.setPromptText("Amount (Rs.)");
        txtAmount.setPrefWidth(120);
        ComboBox<String> cmbMode = new ComboBox<>();
        cmbMode.getItems().setAll(PAY_MODES);
        cmbMode.getSelectionModel().selectFirst();
        Button btnAdd = new Button("+ ADD EXPENSE");
        btnAdd.getStyleClass().add("btn-primary");

        HBox form = new HBox(10, dpDate, cmbHead, txtDesc, txtAmount, cmbMode, btnAdd);
        form.setAlignment(Pos.CENTER_LEFT);
        form.getStyleClass().add("panel-card");

        btnAdd.setOnAction(e -> {
            String head = cmbHead.getEditor().getText() == null ? "" : cmbHead.getEditor().getText().trim();
            if (head.isEmpty() && cmbHead.getValue() != null) head = cmbHead.getValue().trim();
            double amt = parseAmount(txtAmount.getText());
            if (head.isEmpty()) {
                AlertUtils.showWarning("Expense Head", "Choose or type what the expense is for (e.g. Shop Rent).");
                cmbHead.requestFocus();
                return;
            }
            if (amt <= 0) {
                AlertUtils.showWarning("Amount", "Enter the amount (more than 0).");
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
                refresh();
                txtAmount.requestFocus();
            } else {
                AlertUtils.showError("Not Saved", "Could not save the expense.");
            }
        });
        txtAmount.setOnAction(e -> btnAdd.fire());

        // ---- Totals ----
        dpMonth = new DatePicker(LocalDate.now());
        dpMonth.setPrefWidth(165);
        dpMonth.setTooltip(new Tooltip("Pick any day of the month to see"));
        dpMonth.valueProperty().addListener((o, a, b) -> refresh());
        lblToday.getStyleClass().add("expense-total");
        lblMonth.getStyleClass().add("expense-total");
        lblByHead.getStyleClass().add("points-hint");
        lblByHead.setWrapText(true);
        HBox totals = new HBox(18, new Label("Month:"), dpMonth, lblToday, lblMonth);
        totals.setAlignment(Pos.CENTER_LEFT);

        // ---- List ----
        table.setPlaceholder(new Label("No expenses this month. Add one above."));
        table.getColumns().addAll(List.of(
                col("Date", 100, (Expense x) -> FormatUtils.formatDate(x.getExpenseDate())),
                col("Head", 170, Expense::getCategory),
                col("Details", 260, Expense::getDescription),
                money("Amount", (Expense x) -> x.getAmount()),
                col("Paid by", 110, Expense::getPaymentMode),
                col("Entered by", 100, Expense::getCreatedBy)));
        TableColumn<Expense, Void> colDel = new TableColumn<>("");
        colDel.setPrefWidth(80);
        colDel.setCellFactory(p -> new TableCell<>() {
            private final Button btn = new Button("Delete");
            {
                btn.getStyleClass().add("btn-link-danger");
                btn.setOnAction(e -> {
                    Expense x = getTableView().getItems().get(getIndex());
                    if (AlertUtils.showConfirmation("Delete Expense", "Delete " + x.getCategory() + " " + FormatUtils.formatCurrency(x.getAmount()) + "?")) {
                        accounts.deleteExpense(x.getId());
                        refresh();
                    }
                });
            }
            @Override
            protected void updateItem(Void v, boolean empty) {
                super.updateItem(v, empty);
                setGraphic(empty ? null : btn);
            }
        });
        table.getColumns().add(colDel);
        table.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_ALL_COLUMNS);
        VBox.setVgrow(table, Priority.ALWAYS);

        Label note = new Label("Expenses are taken off the profit in Reports (Profit & Loss, monthly report).");
        note.getStyleClass().add("points-hint");

        root.getChildren().addAll(form, totals, lblByHead, table, note);
        refresh();
        return root;
    }

    private void refresh() {
        LocalDate any = dpMonth != null && dpMonth.getValue() != null ? dpMonth.getValue() : LocalDate.now();
        LocalDate from = any.withDayOfMonth(1);
        LocalDate to = any.withDayOfMonth(any.lengthOfMonth());
        List<Expense> list = accounts.findExpensesBetween(from.toString(), to.toString());
        table.getItems().setAll(list);

        String today = LocalDate.now().toString();
        double todayTotal = accounts.findExpensesBetween(today, today).stream().mapToDouble(Expense::getAmount).sum();
        double monthTotal = list.stream().mapToDouble(Expense::getAmount).sum();
        lblToday.setText("Today: " + FormatUtils.formatCurrency(todayTotal));
        lblMonth.setText(from.getMonth().toString().charAt(0) + from.getMonth().toString().substring(1).toLowerCase()
                + " " + from.getYear() + " total: " + FormatUtils.formatCurrency(monthTotal));

        Map<String, Double> byHead = new LinkedHashMap<>();
        for (Expense x : list) byHead.merge(x.getCategory(), x.getAmount(), Double::sum);
        StringBuilder b = new StringBuilder();
        byHead.entrySet().stream().sorted((a, c) -> Double.compare(c.getValue(), a.getValue())).forEach(en -> {
            if (b.length() > 0) b.append("   |   ");
            b.append(en.getKey()).append(": ").append(FormatUtils.formatCurrency(en.getValue()));
        });
        lblByHead.setText(b.length() == 0 ? "" : "By head: " + b);
    }
    // ---- small helpers ----
    private static final List<String> PAY_MODES = List.of("CASH", "UPI", "CARD", "BANK TRANSFER", "CHEQUE");

    private static <T> TableColumn<T, String> col(String title, double width, java.util.function.Function<T, String> value) {
        TableColumn<T, String> c = new TableColumn<>(title);
        c.setCellValueFactory(cell -> new javafx.beans.property.SimpleStringProperty(nz(value.apply(cell.getValue()))));
        c.setPrefWidth(width);
        c.setStyle("-fx-alignment: CENTER-LEFT;");
        return c;
    }

    private static <T> TableColumn<T, String> money(String title, java.util.function.Function<T, Double> value) {
        TableColumn<T, String> c = new TableColumn<>(title);
        c.setCellValueFactory(cell -> {
            Double v = value.apply(cell.getValue());
            return new javafx.beans.property.SimpleStringProperty(v == null || Math.abs(v) < 0.005 ? "-" : FormatUtils.formatTwoDecimals(v));
        });
        c.setPrefWidth(110);
        c.setStyle("-fx-alignment: CENTER-RIGHT;");
        return c;
    }

    private static double parseAmount(String s) {
        try {
            return Double.parseDouble(s == null ? "" : s.replace(",", "").replace("Rs.", "").replace("₹", "").trim());
        } catch (NumberFormatException e) {
            return -1;
        }
    }

    private static String currentUser() {
        var u = com.cooldrinks.erp.service.AuthenticationService.getCurrentUser();
        return u != null ? u.getUsername() : "admin";
    }

    private static String nz(String s) { return s == null ? "" : s; }
}