package com.cooldrinks.erp.ui.views;

import com.cooldrinks.erp.model.Customer;
import com.cooldrinks.erp.model.LedgerEntry;
import com.cooldrinks.erp.model.Receipt;
import com.cooldrinks.erp.model.Sale;
import com.cooldrinks.erp.repository.AccountsRepository;
import com.cooldrinks.erp.repository.CustomerFinanceRepository;
import com.cooldrinks.erp.repository.CustomerFinanceRepository.PeriodBreakdownRow;
import com.cooldrinks.erp.repository.CustomerFinanceRepository.PeriodType;
import com.cooldrinks.erp.repository.CustomerRepository;
import com.cooldrinks.erp.service.AuthenticationService;
import com.cooldrinks.erp.service.LoyaltyService;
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
 * Per-customer financial hub showing Day-wise, Week-wise, and Month-wise purchase/payment breakdowns,
 * bills history, outstanding ledger, payment receipts, and quick payment collection / due adjustments.
 */
public class CustomerFinanceDialog {

    private final CustomerRepository customerRepository = new CustomerRepository();
    private final CustomerFinanceRepository financeRepo = new CustomerFinanceRepository();
    private final AccountsRepository accountsRepository = new AccountsRepository();

    private Customer customer;
    private final Runnable onChanged;

    private MetricCard cardBilled;
    private MetricCard cardPaid;
    private MetricCard cardOutstanding;
    private MetricCard cardPoints;

    private final ObservableList<PeriodBreakdownRow> breakdownRows = FXCollections.observableArrayList();
    private final ObservableList<Sale> salesRows = FXCollections.observableArrayList();
    private final ObservableList<LedgerEntry> ledgerRows = FXCollections.observableArrayList();
    private final ObservableList<Receipt> receiptRows = FXCollections.observableArrayList();
    private final ObservableList<LoyaltyService.Txn> pointsRows = FXCollections.observableArrayList();

    private DataTable<PeriodBreakdownRow> breakdownTable;
    private DataTable<Sale> salesTable;
    private DataTable<LedgerEntry> ledgerTable;
    private DataTable<Receipt> receiptTable;
    private DataTable<LoyaltyService.Txn> pointsTable;

    private PeriodType selectedPeriodType = PeriodType.DAY;
    private String selectedBillsFilter = "ALL";

    public CustomerFinanceDialog(Customer customer, Runnable onChanged) {
        this.customer = customer;
        this.onChanged = onChanged;
    }

    public void show(Window owner) {
        String mobileStr = (customer.getMobile() != null && !customer.getMobile().isBlank()) ? customer.getMobile() : "No Mobile";
        String typeStr = (customer.getCustomerType() != null && !customer.getCustomerType().isBlank()) ? customer.getCustomerType() : "RETAIL";

        AppDialog dialog = new AppDialog(
                owner,
                "Customer Finance — " + customer.getName(),
                customer.getCode() + "  •  " + mobileStr + "  •  " + typeStr,
                AppDialog.Size.EXPANDED);

        VBox root = new VBox(14);
        root.setPadding(new Insets(16));

        // 1. Action Toolbar
        Button btnReceivePay = new Button("Receive Payment");
        btnReceivePay.setGraphic(IconFactory.createSidebarIcon("plus", "#FFFFFF"));
        btnReceivePay.getStyleClass().add("btn-success");
        btnReceivePay.setOnAction(e -> showReceivePaymentDialog(dialog.getStage(), customer, () -> {
            reloadAll();
            if (onChanged != null) onChanged.run();
        }));

        Button btnAddDue = new Button("+ Add Old Due");
        btnAddDue.getStyleClass().add("btn-subtle");
        btnAddDue.setOnAction(e -> showAdjustmentDialog(dialog.getStage()));

        Button btnManagePts = new Button("Manage Points");
        btnManagePts.getStyleClass().add("btn-subtle");
        btnManagePts.setOnAction(e -> {
            if ("WALK-IN".equalsIgnoreCase(customer.getCode())) {
                AlertUtils.showWarning("No Points", "Walk-in customers do not collect points.");
                return;
            }
            CustomerPointsDialog.show(customer, () -> {
                reloadAll();
                if (onChanged != null) onChanged.run();
            });
        });

        Button btnExport = new Button("Export Ledger");
        btnExport.setGraphic(IconFactory.createSidebarIcon("download", "#1E293B"));
        btnExport.getStyleClass().add("btn-subtle");
        btnExport.setOnAction(e -> exportCustomerLedger(dialog.getStage()));

        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);
        HBox actionRow = new HBox(10, spacer, btnExport, btnManagePts, btnAddDue, btnReceivePay);
        actionRow.setAlignment(Pos.CENTER_RIGHT);

        // 2. KPI Summary Cards
        cardBilled = new MetricCard("TOTAL BILLED", "₹ 0.00", "Lifetime billed value", "#2563EB");
        cardPaid = new MetricCard("TOTAL COLLECTED", "₹ 0.00", "Bills + receipts collected", "#16A34A");
        cardOutstanding = new MetricCard("OUTSTANDING DUE", "₹ 0.00", "Current receivable balance", "#DC2626");
        cardPoints = new MetricCard("LOYALTY POINTS", "0", "Available redeemable balance", "#D97706");
        HBox.setHgrow(cardBilled, Priority.ALWAYS);
        HBox.setHgrow(cardPaid, Priority.ALWAYS);
        HBox.setHgrow(cardOutstanding, Priority.ALWAYS);
        HBox.setHgrow(cardPoints, Priority.ALWAYS);
        HBox kpiRow = new HBox(12, cardBilled, cardPaid, cardOutstanding, cardPoints);

        // 3. Tabs
        TabPane tabs = new TabPane();
        tabs.setTabClosingPolicy(TabPane.TabClosingPolicy.UNAVAILABLE);
        tabs.getStyleClass().add("surface-card");
        VBox.setVgrow(tabs, Priority.ALWAYS);

        Tab tabBreakdown = new Tab("Day / Week / Month", buildPeriodBreakdownTab());
        Tab tabBills = new Tab("Bills History", buildBillsHistoryTab());
        Tab tabLedger = new Tab("Outstanding Ledger", buildLedgerTab());
        Tab tabReceipts = new Tab("Payment Receipts", buildReceiptsTab());
        Tab tabPoints = new Tab("Loyalty Points", buildPointsTab());

        tabs.getTabs().addAll(tabBreakdown, tabBills, tabLedger, tabReceipts, tabPoints);

        root.getChildren().addAll(actionRow, kpiRow, tabs);
        dialog.setContent(root);
        dialog.getFooter().addSecondaryOutline("Close", dialog::closeForce);

        reloadAll();
        dialog.showAndWait();
    }

    private VBox buildPeriodBreakdownTab() {
        VBox box = new VBox(12);
        box.setPadding(new Insets(14));

        ToggleGroup group = new ToggleGroup();
        ToggleButton btnDay = new ToggleButton("Day-wise");
        ToggleButton btnWeek = new ToggleButton("Week-wise");
        ToggleButton btnMonth = new ToggleButton("Month-wise");

        for (ToggleButton tb : List.of(btnDay, btnWeek, btnMonth)) {
            tb.setToggleGroup(group);
        }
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
        breakdownTable.setEmpty("clock", "No activity yet", "No purchases or payments recorded for this customer yet.");
        VBox.setVgrow(breakdownTable, Priority.ALWAYS);

        TableColumn<PeriodBreakdownRow, String> colPeriod = new TableColumn<>("Period");
        colPeriod.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().getPeriodLabel()));
        colPeriod.setPrefWidth(200);
        colPeriod.setStyle("-fx-font-weight: 700;");

        TableColumn<PeriodBreakdownRow, Integer> colBills = new TableColumn<>("Bills");
        colBills.setCellValueFactory(c -> new SimpleIntegerProperty(c.getValue().getBillCount()).asObject());
        colBills.setPrefWidth(75);
        colBills.setStyle("-fx-alignment: CENTER;");

        TableColumn<PeriodBreakdownRow, String> colBilled = new TableColumn<>("Billed (Rs.)");
        colBilled.setCellValueFactory(c -> new SimpleStringProperty(FormatUtils.formatTwoDecimals(c.getValue().getTotalBilled())));
        colBilled.setPrefWidth(125);
        colBilled.setStyle("-fx-alignment: CENTER-RIGHT; -fx-font-weight: 700;");

        TableColumn<PeriodBreakdownRow, String> colBillPaid = new TableColumn<>("Bill Paid (Rs.)");
        colBillPaid.setCellValueFactory(c -> new SimpleStringProperty(FormatUtils.formatTwoDecimals(c.getValue().getPaidInBills())));
        colBillPaid.setPrefWidth(125);
        colBillPaid.setStyle("-fx-alignment: CENTER-RIGHT;");

        TableColumn<PeriodBreakdownRow, String> colRecPaid = new TableColumn<>("Due Collected (Rs.)");
        colRecPaid.setCellValueFactory(c -> new SimpleStringProperty(FormatUtils.formatTwoDecimals(c.getValue().getReceiptsCollected())));
        colRecPaid.setPrefWidth(140);
        colRecPaid.setStyle("-fx-alignment: CENTER-RIGHT; -fx-text-fill: #2563EB; -fx-font-weight: 700;");

        TableColumn<PeriodBreakdownRow, String> colTotalPaid = new TableColumn<>("Total Paid (Rs.)");
        colTotalPaid.setCellValueFactory(c -> new SimpleStringProperty(FormatUtils.formatTwoDecimals(c.getValue().getTotalPaid())));
        colTotalPaid.setPrefWidth(125);
        colTotalPaid.setStyle("-fx-alignment: CENTER-RIGHT; -fx-text-fill: #16A34A; -fx-font-weight: 700;");

        TableColumn<PeriodBreakdownRow, String> colNetDue = new TableColumn<>("Net Due Change (Rs.)");
        colNetDue.setCellValueFactory(c -> new SimpleStringProperty(FormatUtils.formatTwoDecimals(c.getValue().getNetDueChange())));
        colNetDue.setPrefWidth(145);
        colNetDue.setCellFactory(col -> new TableCell<>() {
            @Override
            protected void updateItem(String item, boolean empty) {
                super.updateItem(item, empty);
                if (empty || item == null || getTableRow() == null || getTableRow().getItem() == null) {
                    setText(null);
                    setStyle("");
                } else {
                    setText(item);
                    double net = getTableRow().getItem().getNetDueChange();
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

        breakdownTable.getTable().getColumns().addAll(List.of(colPeriod, colBills, colBilled, colBillPaid, colRecPaid, colTotalPaid, colNetDue));
        box.getChildren().addAll(filterBar, breakdownTable);
        return box;
    }

    private void stylePeriodToggle(ToggleButton... buttons) {
        for (ToggleButton tb : buttons) {
            tb.getStyleClass().removeAll("btn-primary", "btn-subtle");
            tb.getStyleClass().add(tb.isSelected() ? "btn-primary" : "btn-subtle");
        }
    }

    private VBox buildBillsHistoryTab() {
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
            reloadSales();
        });

        HBox filterBar = new HBox(8, new Label("Filter:"), btnAll, btnToday, btnWeek, btnMonth);
        filterBar.setAlignment(Pos.CENTER_LEFT);

        salesTable = new DataTable<Sale>().setEntityName("bills");
        salesTable.setEmpty("receipt", "No bills found", "No bills found for this customer in the selected period.");
        VBox.setVgrow(salesTable, Priority.ALWAYS);

        TableColumn<Sale, String> colInv = new TableColumn<>("Bill #");
        colInv.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().getInvoiceNo()));
        colInv.setPrefWidth(155);
        colInv.setStyle("-fx-font-weight: 700; -fx-text-fill: #2563EB;");

        TableColumn<Sale, String> colDate = new TableColumn<>("Date");
        colDate.setCellValueFactory(c -> new SimpleStringProperty(FormatUtils.formatDate(c.getValue().getInvoiceDate())));
        colDate.setPrefWidth(115);

        TableColumn<Sale, String> colMode = new TableColumn<>("Mode");
        colMode.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().getPaymentType()));
        colMode.setPrefWidth(95);
        colMode.setStyle("-fx-alignment: CENTER;");

        TableColumn<Sale, String> colTotal = new TableColumn<>("Bill Total (Rs.)");
        colTotal.setCellValueFactory(c -> new SimpleStringProperty(FormatUtils.formatTwoDecimals(c.getValue().getGrandTotal())));
        colTotal.setPrefWidth(125);
        colTotal.setStyle("-fx-alignment: CENTER-RIGHT; -fx-font-weight: 700;");

        TableColumn<Sale, String> colPaid = new TableColumn<>("Paid (Rs.)");
        colPaid.setCellValueFactory(c -> new SimpleStringProperty(FormatUtils.formatTwoDecimals(c.getValue().getPaidAmount())));
        colPaid.setPrefWidth(115);
        colPaid.setStyle("-fx-alignment: CENTER-RIGHT; -fx-text-fill: #16A34A;");

        TableColumn<Sale, String> colDue = new TableColumn<>("Balance Due (Rs.)");
        colDue.setCellValueFactory(c -> new SimpleStringProperty(FormatUtils.formatTwoDecimals(c.getValue().getBalanceAmount())));
        colDue.setPrefWidth(130);
        colDue.setCellFactory(col -> new TableCell<>() {
            @Override
            protected void updateItem(String val, boolean empty) {
                super.updateItem(val, empty);
                if (empty || val == null || getTableRow() == null || getTableRow().getItem() == null) {
                    setText(null);
                    setStyle("");
                } else {
                    Sale s = getTableRow().getItem();
                    setText(val);
                    setStyle(s.getBalanceAmount() > 0.01
                            ? "-fx-alignment: CENTER-RIGHT; -fx-font-weight: 700; -fx-text-fill: #DC2626;"
                            : "-fx-alignment: CENTER-RIGHT; -fx-font-weight: 600; -fx-text-fill: #64748B;");
                }
            }
        });

        TableColumn<Sale, String> colStatus = DataTable.badgeColumn(
                "Status",
                110,
                s -> {
                    String status = s.getStatus();
                    boolean fullPaid = s.getBalanceAmount() <= 0.01
                            && !"PARTIAL".equalsIgnoreCase(status)
                            && !"UNPAID".equalsIgnoreCase(status)
                            && !"CREDIT".equalsIgnoreCase(status);
                    return (status != null && !status.isBlank()) ? status.toUpperCase() : (fullPaid ? "PAID" : "UNPAID");
                },
                s -> {
                    String status = s.getStatus();
                    boolean fullPaid = s.getBalanceAmount() <= 0.01
                            && !"PARTIAL".equalsIgnoreCase(status)
                            && !"UNPAID".equalsIgnoreCase(status)
                            && !"CREDIT".equalsIgnoreCase(status);
                    return fullPaid ? StatusBadge.Tone.SUCCESS : StatusBadge.Tone.DANGER;
                });

        TableColumn<Sale, Void> colAct = DataTable.actionsMenuColumn(sale -> {
            MenuItem view = new MenuItem("View Bill Invoice");
            view.setOnAction(e -> SalesListView.showBillViewer(sale));
            return List.of(view);
        });

        salesTable.getTable().setRowFactory(tv -> {
            TableRow<Sale> row = new TableRow<>();
            row.setStyle("-fx-cursor: hand;");
            row.setOnMouseClicked(ev -> {
                if (!row.isEmpty() && ev.getClickCount() == 1 && ev.getTarget() instanceof javafx.scene.Node n) {
                    javafx.scene.Node cur = n;
                    while (cur != null && cur != row) {
                        if (cur instanceof Button) return;
                        cur = cur.getParent();
                    }
                    SalesListView.showBillViewer(row.getItem());
                }
            });
            return row;
        });

        salesTable.getTable().getColumns().addAll(List.of(colInv, colDate, colMode, colTotal, colPaid, colDue, colStatus, colAct));
        box.getChildren().addAll(filterBar, salesTable);
        return box;
    }

    private VBox buildLedgerTab() {
        VBox box = new VBox(10);
        box.setPadding(new Insets(14));

        ledgerTable = new DataTable<LedgerEntry>().setEntityName("ledger entries");
        ledgerTable.setEmpty("book", "No ledger entries", "No outstanding / credit ledger transactions for this customer.");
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

        TableColumn<LedgerEntry, String> colDebit = new TableColumn<>("Debit / Due (Rs.)");
        colDebit.setCellValueFactory(c -> new SimpleStringProperty(FormatUtils.formatTwoDecimals(c.getValue().getDebit())));
        colDebit.setPrefWidth(120);
        colDebit.setStyle("-fx-alignment: CENTER-RIGHT; -fx-text-fill: #DC2626;");

        TableColumn<LedgerEntry, String> colCredit = new TableColumn<>("Credit / Paid (Rs.)");
        colCredit.setCellValueFactory(c -> new SimpleStringProperty(FormatUtils.formatTwoDecimals(c.getValue().getCredit())));
        colCredit.setPrefWidth(120);
        colCredit.setStyle("-fx-alignment: CENTER-RIGHT; -fx-text-fill: #16A34A;");

        TableColumn<LedgerEntry, String> colBal = new TableColumn<>("Running Bal (Rs.)");
        colBal.setCellValueFactory(c -> new SimpleStringProperty(FormatUtils.formatTwoDecimals(c.getValue().getBalance())));
        colBal.setPrefWidth(125);
        colBal.setStyle("-fx-alignment: CENTER-RIGHT; -fx-font-weight: 700;");

        ledgerTable.getTable().getColumns().addAll(List.of(colDate, colPart, colType, colVNo, colDebit, colCredit, colBal));
        box.getChildren().add(ledgerTable);
        return box;
    }

    private VBox buildReceiptsTab() {
        VBox box = new VBox(10);
        box.setPadding(new Insets(14));

        receiptTable = new DataTable<Receipt>().setEntityName("receipts");
        receiptTable.setEmpty("wallet", "No receipts recorded", "No outstanding payment receipts recorded yet.");
        VBox.setVgrow(receiptTable, Priority.ALWAYS);

        TableColumn<Receipt, String> colNo = new TableColumn<>("Receipt #");
        colNo.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().getReceiptNo()));
        colNo.setPrefWidth(140);
        colNo.setStyle("-fx-font-weight: 700; -fx-text-fill: #2563EB;");

        TableColumn<Receipt, String> colDate = new TableColumn<>("Date");
        colDate.setCellValueFactory(c -> new SimpleStringProperty(FormatUtils.formatDate(c.getValue().getReceiptDate())));
        colDate.setPrefWidth(120);

        TableColumn<Receipt, String> colMode = new TableColumn<>("Mode");
        colMode.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().getPaymentMode()));
        colMode.setPrefWidth(110);
        colMode.setStyle("-fx-alignment: CENTER;");

        TableColumn<Receipt, String> colAmt = new TableColumn<>("Amount (Rs.)");
        colAmt.setCellValueFactory(c -> new SimpleStringProperty(FormatUtils.formatTwoDecimals(c.getValue().getAmount())));
        colAmt.setPrefWidth(130);
        colAmt.setStyle("-fx-alignment: CENTER-RIGHT; -fx-font-weight: 700; -fx-text-fill: #16A34A;");

        TableColumn<Receipt, String> colRef = new TableColumn<>("Reference #");
        colRef.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().getReferenceNo() != null ? c.getValue().getReferenceNo() : "-"));
        colRef.setPrefWidth(145);

        TableColumn<Receipt, String> colRem = new TableColumn<>("Remarks");
        colRem.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().getRemarks() != null ? c.getValue().getRemarks() : "-"));
        colRem.setPrefWidth(240);

        receiptTable.getTable().getColumns().addAll(List.of(colNo, colDate, colMode, colAmt, colRef, colRem));
        box.getChildren().add(receiptTable);
        return box;
    }

    private void reloadAll() {
        customerRepository.findById(customer.getId()).ifPresent(fresh -> this.customer = fresh);

        var statsMap = financeRepo.getDirectoryFinanceSummary(null, null);
        var stats = statsMap.get(customer.getId());
        double billed = stats != null ? stats.getTotalBilled() : 0.0;
        double paid = stats != null ? stats.getTotalPaid() : 0.0;

        cardBilled.setValue(FormatUtils.formatCurrency(billed));
        cardPaid.setValue(FormatUtils.formatCurrency(paid));
        cardOutstanding.setValue(FormatUtils.formatCurrency(customer.getOutstanding()));
        cardPoints.setValue("WALK-IN".equalsIgnoreCase(customer.getCode()) ? "-" : String.valueOf(customer.getLoyaltyPoints()));

        reloadBreakdown();
        reloadSales();
        ledgerRows.setAll(accountsRepository.getCustomerLedger(customer.getId()));
        if (ledgerTable != null) ledgerTable.setItems(ledgerRows);
        receiptRows.setAll(financeRepo.getCustomerReceipts(customer.getId()));
        if (receiptTable != null) receiptTable.setItems(receiptRows);
        pointsRows.setAll(LoyaltyService.history(customer.getId()));
        if (pointsTable != null) pointsTable.setItems(pointsRows);
    }

    private VBox buildPointsTab() {
        VBox box = new VBox(12);
        box.setPadding(new Insets(14));

        pointsTable = new DataTable<LoyaltyService.Txn>().setEntityName("transactions");
        pointsTable.setEmpty("award", "No points history", "No loyalty points earned or redeemed yet.");
        VBox.setVgrow(pointsTable, Priority.ALWAYS);

        TableColumn<LoyaltyService.Txn, String> cDate = new TableColumn<>("Date");
        cDate.setCellValueFactory(c -> new SimpleStringProperty(FormatUtils.formatDate(c.getValue().date())));
        cDate.setPrefWidth(100);

        TableColumn<LoyaltyService.Txn, String> cType = new TableColumn<>("Type");
        cType.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().type()));
        cType.setPrefWidth(95);

        TableColumn<LoyaltyService.Txn, String> cPts = new TableColumn<>("Points");
        cPts.setCellValueFactory(c -> new SimpleStringProperty((c.getValue().points() > 0 ? "+" : "") + c.getValue().points()));
        cPts.setPrefWidth(80);
        cPts.setStyle("-fx-alignment: CENTER; -fx-font-weight: 700;");

        TableColumn<LoyaltyService.Txn, String> cBal = new TableColumn<>("Total Balance");
        cBal.setCellValueFactory(c -> new SimpleStringProperty(String.valueOf(c.getValue().balanceAfter())));
        cBal.setPrefWidth(105);
        cBal.setStyle("-fx-alignment: CENTER; -fx-font-weight: 700; -fx-text-fill: #B45309;");

        TableColumn<LoyaltyService.Txn, String> cBill = new TableColumn<>("Bill No");
        cBill.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().invoiceNo() != null ? c.getValue().invoiceNo() : "-"));
        cBill.setPrefWidth(135);

        TableColumn<LoyaltyService.Txn, String> cDet = new TableColumn<>("Category Breakdown / Details");
        cDet.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().remarks() != null ? c.getValue().remarks() : ""));
        cDet.setPrefWidth(320);

        pointsTable.getTable().getColumns().addAll(List.of(cDate, cType, cPts, cBal, cBill, cDet));
        box.getChildren().add(pointsTable);

        if (AuthenticationService.isAdmin() && !"WALK-IN".equalsIgnoreCase(customer.getCode())) {
            TextField txtPts = new TextField();
            txtPts.setPromptText("Points (e.g. 5 or -5)");
            txtPts.setPrefWidth(150);

            TextField txtReason = new TextField();
            txtReason.setPromptText("Reason (e.g. Bonus, correction)");
            HBox.setHgrow(txtReason, Priority.ALWAYS);

            Button btnApply = new Button("Add / Adjust Points");
            btnApply.getStyleClass().add("btn-primary");
            btnApply.setOnAction(e -> {
                int pts;
                try {
                    pts = Integer.parseInt(txtPts.getText().trim());
                } catch (Exception ex) {
                    AlertUtils.showWarning("Invalid Points", "Enter a whole number, e.g. 10 to add or -5 to remove.");
                    return;
                }
                String reason = txtReason.getText().trim().isEmpty() ? "Manual adjustment" : txtReason.getText().trim();
                String user = AuthenticationService.getCurrentUser() != null ? AuthenticationService.getCurrentUser().getUsername() : "admin";
                if (LoyaltyService.adjust(customer.getId(), pts, reason, user)) {
                    txtPts.clear();
                    txtReason.clear();
                    reloadAll();
                    if (onChanged != null) onChanged.run();
                    Notification.success("Loyalty points balance updated.");
                } else {
                    AlertUtils.showError("Not Saved", "Could not update points (balance cannot go below zero).");
                }
            });

            HBox adjRow = new HBox(10, new Label("Adjust Points:"), txtPts, txtReason, btnApply);
            adjRow.setAlignment(Pos.CENTER_LEFT);
            box.getChildren().add(adjRow);
        }
        return box;
    }

    private void reloadBreakdown() {
        breakdownRows.setAll(financeRepo.getCustomerPeriodBreakdown(customer.getId(), selectedPeriodType));
        if (breakdownTable != null) breakdownTable.setItems(breakdownRows);
    }

    private void reloadSales() {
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
        salesRows.setAll(financeRepo.getCustomerSales(customer.getId(), from, to));
        if (salesTable != null) salesTable.setItems(salesRows);
    }

    private void showAdjustmentDialog(Window owner) {
        AppDialog dialog = new AppDialog(
                owner,
                "Balance Adjustment",
                "Adjust outstanding credit balance for " + customer.getName(),
                AppDialog.Size.MEDIUM);

        ComboBox<String> comboType = new ComboBox<>();
        comboType.getItems().addAll("Add Old Due (+ Outstanding)", "Credit / Discount Adjustment (- Outstanding)");
        comboType.getSelectionModel().select(0);
        comboType.setMaxWidth(Double.MAX_VALUE);

        DatePicker dpDate = new DatePicker(LocalDate.now());
        dpDate.setMaxWidth(Double.MAX_VALUE);

        TextField txtAmount = new TextField();
        txtAmount.setPromptText("Amount (Rs.)");

        TextField txtNote = new TextField();
        txtNote.setPromptText("Reason (e.g. Old notebook balance)");

        FormField amountField = new FormField("Amount (Rs.)", true, txtAmount);

        FormSection section = new FormSection("Adjustment Details", "Record opening due or discount write-off", 2);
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
                boolean isDebit = comboType.getSelectionModel().getSelectedIndex() == 0;
                String note = txtNote.getText().trim();
                if (note.isEmpty()) note = isDebit ? "Old Balance / Credit Due" : "Balance Adjustment / Discount";
                String dateStr = (dpDate.getValue() != null ? dpDate.getValue() : LocalDate.now()).toString();

                if (financeRepo.addLedgerAdjustment(customer.getId(), dateStr, note, isDebit ? amt : 0.0, isDebit ? 0.0 : amt)) {
                    dialog.closeForce();
                    reloadAll();
                    if (onChanged != null) onChanged.run();
                    Notification.success("Customer balance updated.");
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

    private void exportCustomerLedger(Window owner) {
        FileChooser chooser = new FileChooser();
        chooser.setTitle("Export Customer Finance Statement");
        chooser.setInitialFileName("Customer_Finance_" + customer.getName().replaceAll("[^a-zA-Z0-9_-]", "_") + ".xlsx");
        chooser.getExtensionFilters().add(new FileChooser.ExtensionFilter("Excel Files (*.xlsx)", "*.xlsx"));
        File file = chooser.showSaveDialog(owner);
        if (file != null) {
            List<String> headers = List.of("Date", "Particulars", "Type", "Ref No", "Debit (Rs.)", "Credit (Rs.)", "Balance (Rs.)");
            List<List<Object>> rows = new ArrayList<>();
            for (LedgerEntry l : ledgerRows) {
                rows.add(List.of(l.getDate(), l.getParticular(), l.getVoucherType(), l.getVoucherNo(), l.getDebit(), l.getCredit(), l.getBalance()));
            }
            ExcelExporter.exportToExcel("Customer Finance Ledger", headers, rows, file);
            AlertUtils.showSuccess("Exported", "Customer ledger exported to " + file.getName());
        }
    }

    /**
     * Reusable Receive Payment modal (invoked from CustomerMasterView or CustomerFinanceDialog).
     */
    public static void showReceivePaymentDialog(Window owner, Customer customer, Runnable onSaved) {
        CustomerFinanceRepository finRepo = new CustomerFinanceRepository();
        AccountsRepository accRepo = new AccountsRepository();

        AppDialog dialog = new AppDialog(
                owner,
                "Receive Customer Payment",
                "Collect outstanding dues from " + customer.getName(),
                AppDialog.Size.MEDIUM);

        Label lblDue = new Label("Current Outstanding Due: " + FormatUtils.formatCurrency(customer.getOutstanding()));
        lblDue.setStyle("-fx-font-size: 13px; -fx-font-weight: 700; -fx-text-fill: "
                + (customer.getOutstanding() > 0 ? "#DC2626;" : "#16A34A;")
                + " -fx-background-color: " + (customer.getOutstanding() > 0 ? "#FEF2F2;" : "#F0FDF4;")
                + " -fx-border-color: " + (customer.getOutstanding() > 0 ? "#FECACA;" : "#BBF7D0;")
                + " -fx-border-radius: 8px; -fx-background-radius: 8px; -fx-padding: 10px 14px;");
        lblDue.setMaxWidth(Double.MAX_VALUE);

        TextField txtReceiptNo = new TextField(finRepo.generateNextReceiptNo());
        DatePicker dpDate = new DatePicker(LocalDate.now());
        dpDate.setMaxWidth(Double.MAX_VALUE);

        TextField txtAmount = new TextField(customer.getOutstanding() > 0 ? FormatUtils.formatTwoDecimals(customer.getOutstanding()) : "");
        txtAmount.setPromptText("Enter amount received (Rs.)");

        Button btnFullDue = new Button("Full Due");
        btnFullDue.getStyleClass().add("btn-subtle");
        btnFullDue.setOnAction(e -> txtAmount.setText(FormatUtils.formatTwoDecimals(Math.max(0, customer.getOutstanding()))));

        HBox amtBox = new HBox(8, txtAmount, btnFullDue);
        HBox.setHgrow(txtAmount, Priority.ALWAYS);

        ComboBox<String> comboMode = new ComboBox<>();
        comboMode.getItems().addAll("CASH", "UPI", "CARD", "BANK TRANSFER");
        comboMode.getSelectionModel().select(0);
        comboMode.setMaxWidth(Double.MAX_VALUE);

        TextField txtRef = new TextField();
        txtRef.setPromptText("UPI / Txn Ref (optional)");

        TextField txtRemarks = new TextField();
        txtRemarks.setPromptText("Remarks (optional)");

        FormField amountField = new FormField("Amount Received (Rs.)", true, amtBox);

        FormSection section = new FormSection("Payment Receipt Details", "Recorded directly into customer ledger", 2);
        section.add(new FormField("Receipt #", true, txtReceiptNo), 0, 0);
        section.add(new FormField("Receipt Date", true, dpDate), 1, 0);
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
                Receipt r = new Receipt();
                r.setReceiptNo(txtReceiptNo.getText().trim().isEmpty() ? finRepo.generateNextReceiptNo() : txtReceiptNo.getText().trim());
                r.setReceiptDate((dpDate.getValue() != null ? dpDate.getValue() : LocalDate.now()).toString());
                r.setCustomerId(customer.getId());
                r.setAmount(amt);
                r.setPaymentMode(comboMode.getValue());
                r.setReferenceNo(txtRef.getText().trim());
                r.setRemarks(txtRemarks.getText().trim());
                r.setCreatedBy(AuthenticationService.getCurrentUser() != null ? AuthenticationService.getCurrentUser().getUsername() : "admin");

                if (accRepo.saveReceipt(r)) {
                    dialog.closeForce();
                    if (onSaved != null) onSaved.run();
                    Notification.success("Collected " + FormatUtils.formatCurrency(amt) + " from " + customer.getName());
                } else {
                    AlertUtils.showError("Save Error", "Unable to save payment receipt. Check Receipt # is unique.");
                }
            } catch (NumberFormatException ex) {
                amountField.setError("Enter a valid numeric amount");
            }
        });

        Platform.runLater(txtAmount::requestFocus);
        dialog.showAndWait();
    }
}
