package com.cooldrinks.erp.ui.views;

import com.cooldrinks.erp.model.LedgerEntry;
import com.cooldrinks.erp.model.Payment;
import com.cooldrinks.erp.model.Purchase;
import com.cooldrinks.erp.model.Supplier;
import com.cooldrinks.erp.repository.AccountsRepository;
import com.cooldrinks.erp.repository.SupplierFinanceRepository;
import com.cooldrinks.erp.repository.SupplierFinanceRepository.PeriodBreakdownRow;
import com.cooldrinks.erp.repository.SupplierFinanceRepository.PeriodType;
import com.cooldrinks.erp.repository.SupplierRepository;
import com.cooldrinks.erp.service.AuthenticationService;
import com.cooldrinks.erp.ui.IconFactory;
import com.cooldrinks.erp.ui.components.AppDialog;
import com.cooldrinks.erp.ui.components.DataTable;
import com.cooldrinks.erp.ui.components.FormField;
import com.cooldrinks.erp.ui.components.FormSection;
import com.cooldrinks.erp.ui.components.MetricCard;
import com.cooldrinks.erp.ui.components.Notification;
import com.cooldrinks.erp.ui.components.StatusBadge;
import com.cooldrinks.erp.utils.AlertUtils;
import com.cooldrinks.erp.utils.ExcelExporter;
import com.cooldrinks.erp.utils.FormatUtils;
import javafx.application.Platform;
import javafx.beans.property.SimpleIntegerProperty;
import javafx.beans.property.SimpleStringProperty;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.control.*;
import javafx.scene.layout.*;
import javafx.stage.FileChooser;
import javafx.stage.Window;

import java.io.File;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

/**
 * Per-supplier financial management hub: Day/Week/Month purchase & payment summaries,
 * purchase invoices, payable ledger, payments made, and Pay Supplier / Add Old Payable modals.
 */
public class SupplierFinanceDialog {

    private final SupplierRepository supplierRepository = new SupplierRepository();
    private final SupplierFinanceRepository financeRepo = new SupplierFinanceRepository();
    private final AccountsRepository accountsRepository = new AccountsRepository();

    private Supplier supplier;
    private final Runnable onChanged;

    private MetricCard cardPurchased;
    private MetricCard cardPaid;
    private MetricCard cardOutstanding;
    private MetricCard cardBills;

    private final ObservableList<PeriodBreakdownRow> breakdownRows = FXCollections.observableArrayList();
    private final ObservableList<Purchase> purchaseRows = FXCollections.observableArrayList();
    private final ObservableList<LedgerEntry> ledgerRows = FXCollections.observableArrayList();
    private final ObservableList<Payment> paymentRows = FXCollections.observableArrayList();

    private DataTable<PeriodBreakdownRow> breakdownTable;
    private DataTable<Purchase> purchaseTable;
    private DataTable<LedgerEntry> ledgerTable;
    private DataTable<Payment> paymentTable;

    private PeriodType selectedPeriodType = PeriodType.DAY;
    private String selectedBillsFilter = "ALL";

    public SupplierFinanceDialog(Supplier supplier, Runnable onChanged) {
        this.supplier = supplier;
        this.onChanged = onChanged;
    }

    public void show(Window owner) {
        String mobileStr = (supplier.getMobile() != null && !supplier.getMobile().isBlank()) ? supplier.getMobile() : "No Mobile";
        String gstStr = (supplier.getGstin() != null && !supplier.getGstin().isBlank()) ? "GST: " + supplier.getGstin() : "No GSTIN";

        AppDialog dialog = new AppDialog(
                owner,
                "Supplier Finance — " + supplier.getName(),
                supplier.getCode() + "  •  " + mobileStr + "  •  " + gstStr,
                AppDialog.Size.EXPANDED);

        VBox root = new VBox(14);
        root.setPadding(new Insets(16));

        // 1. Action Toolbar
        Button btnPaySupplier = new Button("Pay Supplier");
        btnPaySupplier.setGraphic(IconFactory.createSidebarIcon("plus", "#FFFFFF"));
        btnPaySupplier.getStyleClass().add("btn-success");
        btnPaySupplier.setOnAction(e -> showMakePaymentDialog(dialog.getStage(), supplier, () -> {
            reloadAll();
            if (onChanged != null) onChanged.run();
        }));

        Button btnAddPayable = new Button("+ Add Old Payable");
        btnAddPayable.getStyleClass().add("btn-subtle");
        btnAddPayable.setOnAction(e -> showAdjustmentDialog(dialog.getStage()));

        Button btnExport = new Button("Export Ledger");
        btnExport.setGraphic(IconFactory.createSidebarIcon("download", "#1E293B"));
        btnExport.getStyleClass().add("btn-subtle");
        btnExport.setOnAction(e -> exportSupplierLedger(dialog.getStage()));

        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);
        HBox actionRow = new HBox(10, spacer, btnExport, btnAddPayable, btnPaySupplier);
        actionRow.setAlignment(Pos.CENTER_RIGHT);

        // 2. KPI Summary Cards
        cardPurchased = new MetricCard("TOTAL PURCHASED", "₹ 0.00", "Lifetime purchase value", "#2563EB");
        cardPaid = new MetricCard("TOTAL PAID", "₹ 0.00", "Bills + vendor payments", "#16A34A");
        cardOutstanding = new MetricCard("PAYABLE OUTSTANDING", "₹ 0.00", "Balance owed to supplier", "#DC2626");
        cardBills = new MetricCard("PURCHASE BILLS", "0", "Recorded supplier invoices", "#475569");
        HBox.setHgrow(cardPurchased, Priority.ALWAYS);
        HBox.setHgrow(cardPaid, Priority.ALWAYS);
        HBox.setHgrow(cardOutstanding, Priority.ALWAYS);
        HBox.setHgrow(cardBills, Priority.ALWAYS);
        HBox kpiRow = new HBox(12, cardPurchased, cardPaid, cardOutstanding, cardBills);

        // 3. Tabs
        TabPane tabs = new TabPane();
        tabs.setTabClosingPolicy(TabPane.TabClosingPolicy.UNAVAILABLE);
        tabs.getStyleClass().add("surface-card");
        VBox.setVgrow(tabs, Priority.ALWAYS);

        Tab tabBreakdown = new Tab("Day / Week / Month", buildPeriodBreakdownTab());
        Tab tabBills = new Tab("Purchase Bills", buildPurchaseBillsTab());
        Tab tabLedger = new Tab("Supplier Ledger", buildLedgerTab());
        Tab tabPayments = new Tab("Payments Made", buildPaymentsTab());

        tabs.getTabs().addAll(tabBreakdown, tabBills, tabLedger, tabPayments);

        root.getChildren().addAll(actionRow, kpiRow, tabs);
        dialog.setContent(root);
        dialog.getFooter().addSecondaryOutline("Close", dialog::closeForce);

        reloadAll();
        dialog.showAndWait();
    }

    private void stylePeriodToggle(ToggleButton... buttons) {
        for (ToggleButton tb : buttons) {
            tb.getStyleClass().removeAll("btn-primary", "btn-subtle");
            tb.getStyleClass().add(tb.isSelected() ? "btn-primary" : "btn-subtle");
        }
    }

    private VBox buildPeriodBreakdownTab() {
        VBox box = new VBox(12);
        box.setPadding(new Insets(14));

        ToggleGroup group = new ToggleGroup();
        ToggleButton btnDay = new ToggleButton("Day-wise");
        ToggleButton btnWeek = new ToggleButton("Week-wise");
        ToggleButton btnMonth = new ToggleButton("Month-wise");

        for (ToggleButton tb : List.of(btnDay, btnWeek, btnMonth)) tb.setToggleGroup(group);
        btnDay.setSelected(true);
        stylePeriodToggle(btnDay, btnWeek, btnMonth);

        group.selectedToggleProperty().addListener((obs, oldT, newT) -> {
            if (newT == null) {
                if (oldT != null) oldT.setSelected(true);
                return;
            }
            if (newT == btnDay) selectedPeriodType = PeriodType.DAY;
            else if (newT == btnWeek) selectedPeriodType = PeriodType.WEEK;
            else selectedPeriodType = PeriodType.MONTH;
            stylePeriodToggle(btnDay, btnWeek, btnMonth);
            reloadBreakdown();
        });

        HBox filterBar = new HBox(8, new Label("View By:"), btnDay, btnWeek, btnMonth);
        filterBar.setAlignment(Pos.CENTER_LEFT);

        breakdownTable = new DataTable<PeriodBreakdownRow>().setEntityName("periods");
        breakdownTable.setEmpty("clock", "No activity yet", "No purchases or payments recorded for this supplier yet.");
        VBox.setVgrow(breakdownTable, Priority.ALWAYS);

        TableColumn<PeriodBreakdownRow, String> colPeriod = new TableColumn<>("Period");
        colPeriod.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().getPeriodLabel()));
        colPeriod.setPrefWidth(200);
        colPeriod.setStyle("-fx-font-weight: 700;");

        TableColumn<PeriodBreakdownRow, Integer> colBills = new TableColumn<>("Bills");
        colBills.setCellValueFactory(c -> new SimpleIntegerProperty(c.getValue().getBillCount()).asObject());
        colBills.setPrefWidth(75);
        colBills.setStyle("-fx-alignment: CENTER;");

        TableColumn<PeriodBreakdownRow, String> colPur = new TableColumn<>("Purchased (Rs.)");
        colPur.setCellValueFactory(c -> new SimpleStringProperty(FormatUtils.formatTwoDecimals(c.getValue().getTotalPurchased())));
        colPur.setPrefWidth(130);
        colPur.setStyle("-fx-alignment: CENTER-RIGHT; -fx-font-weight: 700;");

        TableColumn<PeriodBreakdownRow, String> colBillPaid = new TableColumn<>("Bill Paid (Rs.)");
        colBillPaid.setCellValueFactory(c -> new SimpleStringProperty(FormatUtils.formatTwoDecimals(c.getValue().getPaidInBills())));
        colBillPaid.setPrefWidth(125);
        colBillPaid.setStyle("-fx-alignment: CENTER-RIGHT;");

        TableColumn<PeriodBreakdownRow, String> colPayMade = new TableColumn<>("Payments Made (Rs.)");
        colPayMade.setCellValueFactory(c -> new SimpleStringProperty(FormatUtils.formatTwoDecimals(c.getValue().getPaymentsMade())));
        colPayMade.setPrefWidth(140);
        colPayMade.setStyle("-fx-alignment: CENTER-RIGHT; -fx-text-fill: #2563EB; -fx-font-weight: 700;");

        TableColumn<PeriodBreakdownRow, String> colTotalPaid = new TableColumn<>("Total Paid (Rs.)");
        colTotalPaid.setCellValueFactory(c -> new SimpleStringProperty(FormatUtils.formatTwoDecimals(c.getValue().getTotalPaid())));
        colTotalPaid.setPrefWidth(125);
        colTotalPaid.setStyle("-fx-alignment: CENTER-RIGHT; -fx-text-fill: #16A34A; -fx-font-weight: 700;");

        TableColumn<PeriodBreakdownRow, String> colNetDue = new TableColumn<>("Net Payable Change (Rs.)");
        colNetDue.setCellValueFactory(c -> new SimpleStringProperty(FormatUtils.formatTwoDecimals(c.getValue().getNetPayableChange())));
        colNetDue.setPrefWidth(150);
        colNetDue.setCellFactory(col -> new TableCell<>() {
            @Override
            protected void updateItem(String item, boolean empty) {
                super.updateItem(item, empty);
                if (empty || item == null || getTableRow() == null || getTableRow().getItem() == null) {
                    setText(null);
                    setStyle("");
                } else {
                    setText(item);
                    double net = getTableRow().getItem().getNetPayableChange();
                    if (net > 0.01) {
                        setStyle("-fx-alignment: CENTER-RIGHT; -fx-text-fill: #DC2626; -fx-font-weight: 700;");
                    } else if (net < -0.01) {
                        setStyle("-fx-alignment: CENTER-RIGHT; -fx-text-fill: #16A34A; -fx-font-weight: 700;");
                    } else {
                        setStyle("-fx-alignment: CENTER-RIGHT; -fx-text-fill: #64748B;");
                    }
                }
            }
        });

        breakdownTable.getTable().getColumns().addAll(List.of(colPeriod, colBills, colPur, colBillPaid, colPayMade, colTotalPaid, colNetDue));
        box.getChildren().addAll(filterBar, breakdownTable);
        return box;
    }

    private VBox buildPurchaseBillsTab() {
        VBox box = new VBox(12);
        box.setPadding(new Insets(14));

        ToggleGroup group = new ToggleGroup();
        ToggleButton btnAll = new ToggleButton("All");
        ToggleButton btnToday = new ToggleButton("Today");
        ToggleButton btnWeek = new ToggleButton("This Week");
        ToggleButton btnMonth = new ToggleButton("This Month");

        for (ToggleButton tb : List.of(btnAll, btnToday, btnWeek, btnMonth)) tb.setToggleGroup(group);
        btnAll.setSelected(true);
        stylePeriodToggle(btnAll, btnToday, btnWeek, btnMonth);

        group.selectedToggleProperty().addListener((obs, oldT, newT) -> {
            if (newT == null) {
                if (oldT != null) oldT.setSelected(true);
                return;
            }
            if (newT == btnToday) selectedBillsFilter = "DAY";
            else if (newT == btnWeek) selectedBillsFilter = "WEEK";
            else if (newT == btnMonth) selectedBillsFilter = "MONTH";
            else selectedBillsFilter = "ALL";
            stylePeriodToggle(btnAll, btnToday, btnWeek, btnMonth);
            reloadPurchases();
        });

        HBox filterBar = new HBox(8, new Label("Filter:"), btnAll, btnToday, btnWeek, btnMonth);
        filterBar.setAlignment(Pos.CENTER_LEFT);

        purchaseTable = new DataTable<Purchase>().setEntityName("purchase bills");
        purchaseTable.setEmpty("truck", "No purchase bills", "No purchase invoices found for this supplier.");
        VBox.setVgrow(purchaseTable, Priority.ALWAYS);

        TableColumn<Purchase, String> colInv = new TableColumn<>("Purchase Bill #");
        colInv.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().getInvoiceNo()));
        colInv.setPrefWidth(160);
        colInv.setStyle("-fx-font-weight: 700; -fx-text-fill: #2563EB;");

        TableColumn<Purchase, String> colDate = new TableColumn<>("Date");
        colDate.setCellValueFactory(c -> new SimpleStringProperty(FormatUtils.formatDate(c.getValue().getInvoiceDate())));
        colDate.setPrefWidth(120);

        TableColumn<Purchase, String> colTotal = new TableColumn<>("Bill Total (Rs.)");
        colTotal.setCellValueFactory(c -> new SimpleStringProperty(FormatUtils.formatTwoDecimals(c.getValue().getGrandTotal())));
        colTotal.setPrefWidth(135);
        colTotal.setStyle("-fx-alignment: CENTER-RIGHT; -fx-font-weight: 700;");

        TableColumn<Purchase, String> colPaid = new TableColumn<>("Paid (Rs.)");
        colPaid.setCellValueFactory(c -> new SimpleStringProperty(FormatUtils.formatTwoDecimals(c.getValue().getPaidAmount())));
        colPaid.setPrefWidth(125);
        colPaid.setStyle("-fx-alignment: CENTER-RIGHT; -fx-text-fill: #16A34A;");

        TableColumn<Purchase, String> colDue = new TableColumn<>("Balance Due (Rs.)");
        colDue.setCellValueFactory(c -> new SimpleStringProperty(FormatUtils.formatTwoDecimals(c.getValue().getBalanceAmount())));
        colDue.setPrefWidth(135);
        colDue.setStyle("-fx-alignment: CENTER-RIGHT; -fx-font-weight: 700;");

        TableColumn<Purchase, String> colStatus = DataTable.badgeColumn(
                "Status",
                115,
                p -> {
                    String st = p.getStatus();
                    boolean paid = p.getBalanceAmount() <= 0.01 && !"UNPAID".equalsIgnoreCase(st) && !"PARTIAL".equalsIgnoreCase(st);
                    return st != null && !st.isBlank() ? st.toUpperCase() : (paid ? "PAID" : "UNPAID");
                },
                p -> {
                    String st = p.getStatus();
                    boolean paid = p.getBalanceAmount() <= 0.01 && !"UNPAID".equalsIgnoreCase(st) && !"PARTIAL".equalsIgnoreCase(st);
                    return paid ? StatusBadge.Tone.SUCCESS : StatusBadge.Tone.WARNING;
                });

        purchaseTable.getTable().getColumns().addAll(List.of(colInv, colDate, colTotal, colPaid, colDue, colStatus));
        box.getChildren().addAll(filterBar, purchaseTable);
        return box;
    }

    private VBox buildLedgerTab() {
        VBox box = new VBox(10);
        box.setPadding(new Insets(14));

        ledgerTable = new DataTable<LedgerEntry>().setEntityName("ledger entries");
        ledgerTable.setEmpty("book", "No ledger entries", "No ledger entries recorded for this supplier yet.");
        VBox.setVgrow(ledgerTable, Priority.ALWAYS);

        TableColumn<LedgerEntry, String> colDate = new TableColumn<>("Date");
        colDate.setCellValueFactory(c -> new SimpleStringProperty(FormatUtils.formatDate(c.getValue().getDate())));
        colDate.setPrefWidth(110);

        TableColumn<LedgerEntry, String> colPart = new TableColumn<>("Particulars");
        colPart.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().getParticular()));
        colPart.setPrefWidth(250);

        TableColumn<LedgerEntry, String> colType = new TableColumn<>("Type");
        colType.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().getVoucherType()));
        colType.setPrefWidth(95);

        TableColumn<LedgerEntry, String> colVNo = new TableColumn<>("Ref #");
        colVNo.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().getVoucherNo()));
        colVNo.setPrefWidth(135);

        TableColumn<LedgerEntry, String> colCredit = new TableColumn<>("Purchase / Payable (Rs.)");
        colCredit.setCellValueFactory(c -> new SimpleStringProperty(FormatUtils.formatTwoDecimals(c.getValue().getCredit())));
        colCredit.setPrefWidth(145);
        colCredit.setStyle("-fx-alignment: CENTER-RIGHT; -fx-text-fill: #DC2626;");

        TableColumn<LedgerEntry, String> colDebit = new TableColumn<>("Paid / Debit (Rs.)");
        colDebit.setCellValueFactory(c -> new SimpleStringProperty(FormatUtils.formatTwoDecimals(c.getValue().getDebit())));
        colDebit.setPrefWidth(130);
        colDebit.setStyle("-fx-alignment: CENTER-RIGHT; -fx-text-fill: #16A34A;");

        TableColumn<LedgerEntry, String> colBal = new TableColumn<>("Running Bal (Rs.)");
        colBal.setCellValueFactory(c -> new SimpleStringProperty(FormatUtils.formatTwoDecimals(c.getValue().getBalance())));
        colBal.setPrefWidth(130);
        colBal.setStyle("-fx-alignment: CENTER-RIGHT; -fx-font-weight: 700;");

        ledgerTable.getTable().getColumns().addAll(List.of(colDate, colPart, colType, colVNo, colCredit, colDebit, colBal));
        box.getChildren().add(ledgerTable);
        return box;
    }

    private VBox buildPaymentsTab() {
        VBox box = new VBox(10);
        box.setPadding(new Insets(14));

        paymentTable = new DataTable<Payment>().setEntityName("payments");
        paymentTable.setEmpty("wallet", "No payments made", "No payments recorded for this supplier yet.");
        VBox.setVgrow(paymentTable, Priority.ALWAYS);

        TableColumn<Payment, String> colNo = new TableColumn<>("Payment #");
        colNo.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().getPaymentNo()));
        colNo.setPrefWidth(140);
        colNo.setStyle("-fx-font-weight: 700; -fx-text-fill: #2563EB;");

        TableColumn<Payment, String> colDate = new TableColumn<>("Date");
        colDate.setCellValueFactory(c -> new SimpleStringProperty(FormatUtils.formatDate(c.getValue().getPaymentDate())));
        colDate.setPrefWidth(120);

        TableColumn<Payment, String> colMode = new TableColumn<>("Mode");
        colMode.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().getPaymentMode()));
        colMode.setPrefWidth(120);
        colMode.setStyle("-fx-alignment: CENTER;");

        TableColumn<Payment, String> colAmt = new TableColumn<>("Amount Paid (Rs.)");
        colAmt.setCellValueFactory(c -> new SimpleStringProperty(FormatUtils.formatTwoDecimals(c.getValue().getAmount())));
        colAmt.setPrefWidth(135);
        colAmt.setStyle("-fx-alignment: CENTER-RIGHT; -fx-font-weight: 700; -fx-text-fill: #16A34A;");

        TableColumn<Payment, String> colRef = new TableColumn<>("Reference #");
        colRef.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().getReferenceNo() != null ? c.getValue().getReferenceNo() : "-"));
        colRef.setPrefWidth(150);

        TableColumn<Payment, String> colRem = new TableColumn<>("Remarks");
        colRem.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().getRemarks() != null ? c.getValue().getRemarks() : "-"));
        colRem.setPrefWidth(240);

        paymentTable.getTable().getColumns().addAll(List.of(colNo, colDate, colMode, colAmt, colRef, colRem));
        box.getChildren().add(paymentTable);
        return box;
    }

    private void reloadAll() {
        supplierRepository.findById(supplier.getId()).ifPresent(fresh -> this.supplier = fresh);

        var statsMap = financeRepo.getDirectoryFinanceSummary(null, null);
        var stats = statsMap.get(supplier.getId());
        double purchased = stats != null ? stats.getTotalPurchased() : 0.0;
        double paid = stats != null ? stats.getTotalPaid() : 0.0;
        int bills = stats != null ? stats.getBillCount() : 0;

        cardPurchased.setValue(FormatUtils.formatCurrency(purchased));
        cardPaid.setValue(FormatUtils.formatCurrency(paid));
        cardOutstanding.setValue(FormatUtils.formatCurrency(supplier.getOutstanding()));
        cardBills.setValue(String.valueOf(bills));

        reloadBreakdown();
        reloadPurchases();
        ledgerRows.setAll(accountsRepository.getSupplierLedger(supplier.getId()));
        if (ledgerTable != null) ledgerTable.setItems(ledgerRows);
        paymentRows.setAll(financeRepo.getSupplierPayments(supplier.getId()));
        if (paymentTable != null) paymentTable.setItems(paymentRows);
    }

    private void reloadBreakdown() {
        breakdownRows.setAll(financeRepo.getSupplierPeriodBreakdown(supplier.getId(), selectedPeriodType));
        if (breakdownTable != null) breakdownTable.setItems(breakdownRows);
    }

    private void reloadPurchases() {
        LocalDate today = LocalDate.now();
        LocalDate from = null;
        LocalDate to = today;
        switch (selectedBillsFilter) {
            case "DAY" -> from = today;
            case "WEEK" -> from = today.with(DayOfWeek.MONDAY);
            case "MONTH" -> from = today.withDayOfMonth(1);
            default -> {
                from = null;
                to = null;
            }
        }
        purchaseRows.setAll(financeRepo.getSupplierPurchases(supplier.getId(), from, to));
        if (purchaseTable != null) purchaseTable.setItems(purchaseRows);
    }

    private void showAdjustmentDialog(Window owner) {
        AppDialog dialog = new AppDialog(
                owner,
                "Balance Adjustment",
                "Adjust payable balance for " + supplier.getName(),
                AppDialog.Size.MEDIUM);

        ComboBox<String> comboType = new ComboBox<>();
        comboType.getItems().addAll("Add Old Payable (+ Payable Due)", "Vendor Discount / Return (- Payable Due)");
        comboType.getSelectionModel().select(0);
        comboType.setMaxWidth(Double.MAX_VALUE);

        DatePicker dpDate = new DatePicker(LocalDate.now());
        dpDate.setMaxWidth(Double.MAX_VALUE);

        TextField txtAmount = new TextField();
        txtAmount.setPromptText("Amount (Rs.)");

        TextField txtNote = new TextField();
        txtNote.setPromptText("Reason (e.g. Old bill due / purchase discount)");

        FormField amountField = new FormField("Amount (Rs.)", true, txtAmount);

        FormSection section = new FormSection("Payable Adjustment", "Record opening payable or supplier credit note", 2);
        section.add(new FormField("Adjustment Type", true, comboType), 0, 0, 2, 1);
        section.add(new FormField("Entry Date", true, dpDate), 0, 1);
        section.add(amountField, 1, 1);
        section.add(new FormField("Note / Remarks", false, txtNote), 0, 2, 2, 1);

        VBox content = new VBox(section);
        content.setPadding(new Insets(18));
        dialog.setContent(content);

        dialog.getFooter().addCancel("Cancel", dialog::closeForce);
        dialog.getFooter().addPrimary("Save Entry", () -> {
            amountField.clearError();
            try {
                String cleanAmt = txtAmount.getText().trim().replaceAll("(?i)(rs\\.?|₹|,|\\s+)", "");
                double amt = Double.parseDouble(cleanAmt);
                if (amt <= 0) {
                    amountField.setError("Enter an amount greater than 0");
                    return;
                }
                boolean addPayable = comboType.getSelectionModel().getSelectedIndex() == 0;
                String note = txtNote.getText().trim();
                if (note.isEmpty()) note = addPayable ? "Old Payable Balance" : "Vendor Credit / Discount Adjustment";
                String dateStr = (dpDate.getValue() != null ? dpDate.getValue() : LocalDate.now()).toString();

                if (financeRepo.addLedgerAdjustment(supplier.getId(), dateStr, note, addPayable ? amt : 0.0, addPayable ? 0.0 : amt)) {
                    dialog.closeForce();
                    reloadAll();
                    if (onChanged != null) onChanged.run();
                    Notification.success("Supplier payable balance updated.");
                } else {
                    AlertUtils.showError("Error", "Unable to save adjustment.");
                }
            } catch (NumberFormatException ex) {
                amountField.setError("Enter a valid numeric amount");
            }
        });

        Platform.runLater(txtAmount::requestFocus);
        dialog.showAndWait();
    }

    private void exportSupplierLedger(Window owner) {
        FileChooser chooser = new FileChooser();
        chooser.setTitle("Export Supplier Finance Statement");
        chooser.setInitialFileName("Supplier_Finance_" + supplier.getName().replaceAll("[^a-zA-Z0-9_-]", "_") + ".xlsx");
        chooser.getExtensionFilters().add(new FileChooser.ExtensionFilter("Excel Files (*.xlsx)", "*.xlsx"));
        File file = chooser.showSaveDialog(owner);
        if (file != null) {
            List<String> headers = List.of("Date", "Particulars", "Type", "Ref No", "Paid / Debit (Rs.)", "Purchase / Credit (Rs.)", "Balance (Rs.)");
            List<List<Object>> rows = new ArrayList<>();
            for (LedgerEntry l : ledgerRows) {
                rows.add(List.of(l.getDate(), l.getParticular(), l.getVoucherType(), l.getVoucherNo(), l.getDebit(), l.getCredit(), l.getBalance()));
            }
            ExcelExporter.exportToExcel("Supplier Finance Ledger", headers, rows, file);
            AlertUtils.showSuccess("Exported", "Supplier ledger exported to " + file.getName());
        }
    }

    /**
     * Reusable Pay Supplier modal (invoked from SupplierMasterView or SupplierFinanceDialog).
     */
    public static void showMakePaymentDialog(Window owner, Supplier supplier, Runnable onSaved) {
        SupplierFinanceRepository finRepo = new SupplierFinanceRepository();
        AccountsRepository accRepo = new AccountsRepository();

        AppDialog dialog = new AppDialog(
                owner,
                "Pay Supplier",
                "Settle outstanding balance with " + supplier.getName(),
                AppDialog.Size.MEDIUM);

        Label lblDue = new Label("Current Payable Due: " + FormatUtils.formatCurrency(supplier.getOutstanding()));
        lblDue.setStyle("-fx-font-size: 13px; -fx-font-weight: 700; -fx-text-fill: "
                + (supplier.getOutstanding() > 0 ? "#DC2626;" : "#16A34A;")
                + " -fx-background-color: " + (supplier.getOutstanding() > 0 ? "#FEF2F2;" : "#F0FDF4;")
                + " -fx-border-color: " + (supplier.getOutstanding() > 0 ? "#FECACA;" : "#BBF7D0;")
                + " -fx-border-radius: 8px; -fx-background-radius: 8px; -fx-padding: 10px 14px;");
        lblDue.setMaxWidth(Double.MAX_VALUE);

        TextField txtPayNo = new TextField(finRepo.generateNextPaymentNo());
        DatePicker dpDate = new DatePicker(LocalDate.now());
        dpDate.setMaxWidth(Double.MAX_VALUE);

        TextField txtAmount = new TextField(supplier.getOutstanding() > 0 ? FormatUtils.formatTwoDecimals(supplier.getOutstanding()) : "");
        txtAmount.setPromptText("Enter amount paid (Rs.)");

        Button btnFullDue = new Button("Full Due");
        btnFullDue.getStyleClass().add("btn-subtle");
        btnFullDue.setOnAction(e -> txtAmount.setText(FormatUtils.formatTwoDecimals(Math.max(0, supplier.getOutstanding()))));

        HBox amtBox = new HBox(8, txtAmount, btnFullDue);
        HBox.setHgrow(txtAmount, Priority.ALWAYS);

        ComboBox<String> comboMode = new ComboBox<>();
        comboMode.getItems().addAll("CASH", "UPI", "BANK TRANSFER", "CHEQUE", "CARD");
        comboMode.getSelectionModel().select(0);
        comboMode.setMaxWidth(Double.MAX_VALUE);

        TextField txtRef = new TextField();
        txtRef.setPromptText("UPI / Cheque / Txn Ref (optional)");

        TextField txtRemarks = new TextField();
        txtRemarks.setPromptText("Remarks (optional)");

        FormField amountField = new FormField("Amount Paid (Rs.)", true, amtBox);

        FormSection section = new FormSection("Payment Voucher Details", "Recorded directly into supplier payable ledger", 2);
        section.add(new FormField("Payment #", true, txtPayNo), 0, 0);
        section.add(new FormField("Payment Date", true, dpDate), 1, 0);
        section.add(amountField, 0, 1);
        section.add(new FormField("Payment Mode", true, comboMode), 1, 1);
        section.add(new FormField("Reference #", false, txtRef), 0, 2);
        section.add(new FormField("Remarks", false, txtRemarks), 1, 2);

        VBox content = new VBox(14, lblDue, section);
        content.setPadding(new Insets(18));
        dialog.setContent(content);

        dialog.getFooter().addCancel("Cancel", dialog::closeForce);
        dialog.getFooter().addPrimary("Save Payment", () -> {
            amountField.clearError();
            try {
                String cleanAmt = txtAmount.getText().trim().replaceAll("(?i)(rs\\.?|₹|,|\\s+)", "");
                double amt = Double.parseDouble(cleanAmt);
                if (amt <= 0) {
                    amountField.setError("Enter an amount greater than 0");
                    return;
                }
                Payment p = new Payment();
                p.setPaymentNo(txtPayNo.getText().trim().isEmpty() ? finRepo.generateNextPaymentNo() : txtPayNo.getText().trim());
                p.setPaymentDate((dpDate.getValue() != null ? dpDate.getValue() : LocalDate.now()).toString());
                p.setSupplierId(supplier.getId());
                p.setAmount(amt);
                p.setPaymentMode(comboMode.getValue());
                p.setReferenceNo(txtRef.getText().trim());
                p.setRemarks(txtRemarks.getText().trim());
                p.setCreatedBy(AuthenticationService.getCurrentUser() != null ? AuthenticationService.getCurrentUser().getUsername() : "admin");

                if (accRepo.saveSupplierPayment(p)) {
                    dialog.closeForce();
                    if (onSaved != null) onSaved.run();
                    Notification.success("Paid " + FormatUtils.formatCurrency(amt) + " to " + supplier.getName());
                } else {
                    AlertUtils.showError("Save Error", "Unable to save supplier payment. Check Payment # is unique.");
                }
            } catch (NumberFormatException ex) {
                amountField.setError("Enter a valid numeric amount");
            }
        });

        Platform.runLater(txtAmount::requestFocus);
        dialog.showAndWait();
    }
}
