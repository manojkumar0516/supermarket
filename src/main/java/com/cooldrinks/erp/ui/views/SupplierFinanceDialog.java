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
import javafx.scene.Scene;
import javafx.scene.control.*;
import javafx.scene.layout.*;
import javafx.stage.FileChooser;
import javafx.stage.Modality;
import javafx.stage.Stage;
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

    private Label lblPurchasedVal;
    private Label lblPaidVal;
    private Label lblOutstandingVal;
    private Label lblBillsVal;

    private final ObservableList<PeriodBreakdownRow> breakdownRows = FXCollections.observableArrayList();
    private final ObservableList<Purchase> purchaseRows = FXCollections.observableArrayList();
    private final ObservableList<LedgerEntry> ledgerRows = FXCollections.observableArrayList();
    private final ObservableList<Payment> paymentRows = FXCollections.observableArrayList();

    private PeriodType selectedPeriodType = PeriodType.DAY;
    private String selectedBillsFilter = "ALL";

    public SupplierFinanceDialog(Supplier supplier, Runnable onChanged) {
        this.supplier = supplier;
        this.onChanged = onChanged;
    }

    public void show(Window owner) {
        Stage stage = new Stage();
        stage.initModality(Modality.APPLICATION_MODAL);
        if (owner != null) stage.initOwner(owner);
        stage.setTitle("Supplier Finance - " + supplier.getName());
        stage.setMinWidth(900);
        stage.setMinHeight(620);

        VBox root = new VBox(14);
        root.setPadding(new Insets(18));
        root.setStyle("-fx-background-color: #F8FAFC;");

        // 1. Header Card
        HBox headerCard = new HBox(12);
        headerCard.setAlignment(Pos.CENTER_LEFT);
        headerCard.setPadding(new Insets(14, 16, 14, 16));
        headerCard.setStyle("-fx-background-color: #FFFFFF; -fx-background-radius: 10px; -fx-border-color: #E2E8F0; -fx-border-radius: 10px;");

        Label lblName = new Label(supplier.getName());
        lblName.setStyle("-fx-font-size: 18px; -fx-font-weight: 800; -fx-text-fill: #0F172A;");

        String mobileStr = (supplier.getMobile() != null && !supplier.getMobile().isBlank()) ? supplier.getMobile() : "No Mobile";
        String gstStr = (supplier.getGstin() != null && !supplier.getGstin().isBlank()) ? "GST: " + supplier.getGstin() : "No GSTIN";
        Label lblMeta = new Label(supplier.getCode() + "  •  " + mobileStr + "  •  " + gstStr);
        lblMeta.setStyle("-fx-font-size: 12px; -fx-text-fill: #64748B; -fx-font-weight: 600;");

        VBox titleBox = new VBox(2, lblName, lblMeta);

        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);

        Button btnPaySupplier = new Button("+ Pay Supplier");
        btnPaySupplier.getStyleClass().add("btn-success");
        btnPaySupplier.setOnAction(e -> showMakePaymentDialog(stage, supplier, () -> {
            reloadAll();
            if (onChanged != null) onChanged.run();
        }));

        Button btnAddPayable = new Button("+ Add Old Payable");
        btnAddPayable.setStyle("-fx-background-color: #FEF3C7; -fx-text-fill: #92400E; -fx-border-color: #FCD34D; -fx-border-radius: 6px; -fx-background-radius: 6px; -fx-font-weight: 700; -fx-cursor: hand;");
        btnAddPayable.setOnAction(e -> showAdjustmentDialog(stage));

        Button btnExport = new Button("Export Ledger");
        btnExport.getStyleClass().add("btn-subtle");
        btnExport.setOnAction(e -> exportSupplierLedger(stage));

        headerCard.getChildren().addAll(titleBox, spacer, btnPaySupplier, btnAddPayable, btnExport);

        // 2. KPI Summary Cards
        lblPurchasedVal = new Label("₹ 0.00");
        lblPaidVal = new Label("₹ 0.00");
        lblOutstandingVal = new Label("₹ 0.00");
        lblBillsVal = new Label("0");

        HBox kpiRow = new HBox(12,
                createKpiCard("TOTAL PURCHASED", lblPurchasedVal, "#EFF6FF", "#2563EB"),
                createKpiCard("TOTAL PAID TO SUPPLIER", lblPaidVal, "#ECFDF5", "#059669"),
                createKpiCard("PAYABLE OUTSTANDING", lblOutstandingVal, "#FEF2F2", "#DC2626"),
                createKpiCard("PURCHASE BILLS", lblBillsVal, "#F5F3FF", "#6D28D9")
        );

        // 3. Tabs
        TabPane tabs = new TabPane();
        tabs.setTabClosingPolicy(TabPane.TabClosingPolicy.UNAVAILABLE);
        VBox.setVgrow(tabs, Priority.ALWAYS);

        Tab tabBreakdown = new Tab("Day / Week / Month", buildPeriodBreakdownTab());
        Tab tabBills = new Tab("Purchase Bills", buildPurchaseBillsTab());
        Tab tabLedger = new Tab("Supplier Ledger", buildLedgerTab());
        Tab tabPayments = new Tab("Payments Made", buildPaymentsTab());

        tabs.getTabs().addAll(tabBreakdown, tabBills, tabLedger, tabPayments);

        // Footer
        HBox footer = new HBox();
        footer.setAlignment(Pos.CENTER_RIGHT);
        Button btnClose = new Button("Close");
        btnClose.getStyleClass().add("btn-subtle");
        btnClose.setOnAction(e -> stage.close());
        footer.getChildren().add(btnClose);

        root.getChildren().addAll(headerCard, kpiRow, tabs, footer);

        reloadAll();

        Scene scene = new Scene(root, 980, 660);
        try {
            scene.getStylesheets().add(SupplierFinanceDialog.class.getResource("/css/styles.css").toExternalForm());
        } catch (Exception ignored) {}

        stage.setScene(scene);
        stage.showAndWait();
    }

    private VBox createKpiCard(String title, Label valueLabel, String bgHex, String accentHex) {
        VBox card = new VBox(4);
        card.setPadding(new Insets(12, 14, 12, 14));
        card.setStyle("-fx-background-color: " + bgHex + "; -fx-background-radius: 10px; -fx-border-color: " + accentHex + "33; -fx-border-radius: 10px;");
        HBox.setHgrow(card, Priority.ALWAYS);

        Label lblTitle = new Label(title);
        lblTitle.setStyle("-fx-font-size: 11px; -fx-font-weight: 800; -fx-text-fill: " + accentHex + ";");
        valueLabel.setStyle("-fx-font-size: 20px; -fx-font-weight: 900; -fx-text-fill: #0F172A;");
        card.getChildren().addAll(lblTitle, valueLabel);
        return card;
    }

    private void stylePeriodToggle(ToggleButton... buttons) {
        for (ToggleButton tb : buttons) {
            if (tb.isSelected()) {
                tb.setStyle("-fx-background-color: #2563EB; -fx-text-fill: #FFFFFF; -fx-padding: 6px 14px; -fx-font-weight: 700; -fx-background-radius: 6px; -fx-cursor: hand;");
            } else {
                tb.setStyle("-fx-background-color: #F1F5F9; -fx-text-fill: #334155; -fx-padding: 6px 14px; -fx-font-weight: 600; -fx-background-radius: 6px; -fx-cursor: hand;");
            }
        }
    }

    private VBox buildPeriodBreakdownTab() {
        VBox box = new VBox(10);
        box.setPadding(new Insets(12));
        box.setStyle("-fx-background-color: #FFFFFF;");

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

        TableView<PeriodBreakdownRow> table = new TableView<>(breakdownRows);
        table.setPlaceholder(new Label("No purchases or payments recorded for this supplier yet."));
        VBox.setVgrow(table, Priority.ALWAYS);

        TableColumn<PeriodBreakdownRow, String> colPeriod = new TableColumn<>("Period");
        colPeriod.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().getPeriodLabel()));
        colPeriod.setPrefWidth(210);
        colPeriod.setStyle("-fx-font-weight: 700;");

        TableColumn<PeriodBreakdownRow, Integer> colBills = new TableColumn<>("Bills");
        colBills.setCellValueFactory(c -> new SimpleIntegerProperty(c.getValue().getBillCount()).asObject());
        colBills.setPrefWidth(75);
        colBills.setStyle("-fx-alignment: CENTER;");

        TableColumn<PeriodBreakdownRow, String> colPur = new TableColumn<>("Purchased (Rs.)");
        colPur.setCellValueFactory(c -> new SimpleStringProperty(FormatUtils.formatTwoDecimals(c.getValue().getTotalPurchased())));
        colPur.setPrefWidth(135);
        colPur.setStyle("-fx-alignment: CENTER-RIGHT; -fx-font-weight: 700;");

        TableColumn<PeriodBreakdownRow, String> colBillPaid = new TableColumn<>("Bill Paid (Rs.)");
        colBillPaid.setCellValueFactory(c -> new SimpleStringProperty(FormatUtils.formatTwoDecimals(c.getValue().getPaidInBills())));
        colBillPaid.setPrefWidth(130);
        colBillPaid.setStyle("-fx-alignment: CENTER-RIGHT;");

        TableColumn<PeriodBreakdownRow, String> colPayMade = new TableColumn<>("Payments Made (Rs.)");
        colPayMade.setCellValueFactory(c -> new SimpleStringProperty(FormatUtils.formatTwoDecimals(c.getValue().getPaymentsMade())));
        colPayMade.setPrefWidth(145);
        colPayMade.setStyle("-fx-alignment: CENTER-RIGHT; -fx-text-fill: #2563EB; -fx-font-weight: 700;");

        TableColumn<PeriodBreakdownRow, String> colTotalPaid = new TableColumn<>("Total Paid (Rs.)");
        colTotalPaid.setCellValueFactory(c -> new SimpleStringProperty(FormatUtils.formatTwoDecimals(c.getValue().getTotalPaid())));
        colTotalPaid.setPrefWidth(130);
        colTotalPaid.setStyle("-fx-alignment: CENTER-RIGHT; -fx-text-fill: #059669; -fx-font-weight: 700;");

        TableColumn<PeriodBreakdownRow, String> colNetDue = new TableColumn<>("Net Payable Change (Rs.)");
        colNetDue.setCellValueFactory(c -> new SimpleStringProperty(FormatUtils.formatTwoDecimals(c.getValue().getNetPayableChange())));
        colNetDue.setPrefWidth(150);
        colNetDue.setCellFactory(col -> new TableCell<>() {
            @Override
            protected void updateItem(String item, boolean empty) {
                super.updateItem(item, empty);
                if (empty || item == null) {
                    setText(null);
                    setStyle("");
                } else {
                    setText(item);
                    double net = getTableView().getItems().get(getIndex()).getNetPayableChange();
                    if (net > 0.01) {
                        setStyle("-fx-alignment: CENTER-RIGHT; -fx-text-fill: #DC2626; -fx-font-weight: 800;");
                    } else if (net < -0.01) {
                        setStyle("-fx-alignment: CENTER-RIGHT; -fx-text-fill: #059669; -fx-font-weight: 800;");
                    } else {
                        setStyle("-fx-alignment: CENTER-RIGHT; -fx-text-fill: #64748B;");
                    }
                }
            }
        });

        table.getColumns().addAll(java.util.List.of(colPeriod, colBills, colPur, colBillPaid, colPayMade, colTotalPaid, colNetDue));
        box.getChildren().addAll(filterBar, table);
        return box;
    }

    private VBox buildPurchaseBillsTab() {
        VBox box = new VBox(10);
        box.setPadding(new Insets(12));
        box.setStyle("-fx-background-color: #FFFFFF;");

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

        TableView<Purchase> table = new TableView<>(purchaseRows);
        table.setPlaceholder(new Label("No purchase invoices found for this supplier."));
        VBox.setVgrow(table, Priority.ALWAYS);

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
        colPaid.setStyle("-fx-alignment: CENTER-RIGHT; -fx-text-fill: #059669;");

        TableColumn<Purchase, String> colDue = new TableColumn<>("Balance Due (Rs.)");
        colDue.setCellValueFactory(c -> new SimpleStringProperty(FormatUtils.formatTwoDecimals(c.getValue().getBalanceAmount())));
        colDue.setPrefWidth(135);
        colDue.setStyle("-fx-alignment: CENTER-RIGHT; -fx-font-weight: 700;");

        TableColumn<Purchase, String> colStatus = new TableColumn<>("Status");
        colStatus.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().getStatus()));
        colStatus.setPrefWidth(110);
        colStatus.setStyle("-fx-alignment: CENTER;");

        table.getColumns().addAll(java.util.List.of(colInv, colDate, colTotal, colPaid, colDue, colStatus));
        box.getChildren().addAll(filterBar, table);
        return box;
    }

    private VBox buildLedgerTab() {
        VBox box = new VBox(10);
        box.setPadding(new Insets(12));
        box.setStyle("-fx-background-color: #FFFFFF;");

        TableView<LedgerEntry> table = new TableView<>(ledgerRows);
        table.setPlaceholder(new Label("No ledger entries recorded for this supplier yet."));
        VBox.setVgrow(table, Priority.ALWAYS);

        TableColumn<LedgerEntry, String> colDate = new TableColumn<>("Date");
        colDate.setCellValueFactory(c -> new SimpleStringProperty(FormatUtils.formatDate(c.getValue().getDate())));
        colDate.setPrefWidth(110);

        TableColumn<LedgerEntry, String> colPart = new TableColumn<>("Particulars");
        colPart.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().getParticular()));
        colPart.setPrefWidth(260);

        TableColumn<LedgerEntry, String> colType = new TableColumn<>("Type");
        colType.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().getVoucherType()));
        colType.setPrefWidth(100);

        TableColumn<LedgerEntry, String> colVNo = new TableColumn<>("Ref #");
        colVNo.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().getVoucherNo()));
        colVNo.setPrefWidth(140);

        TableColumn<LedgerEntry, String> colCredit = new TableColumn<>("Purchase / Payable (Rs.)");
        colCredit.setCellValueFactory(c -> new SimpleStringProperty(FormatUtils.formatTwoDecimals(c.getValue().getCredit())));
        colCredit.setPrefWidth(145);
        colCredit.setStyle("-fx-alignment: CENTER-RIGHT; -fx-text-fill: #DC2626;");

        TableColumn<LedgerEntry, String> colDebit = new TableColumn<>("Paid / Debit (Rs.)");
        colDebit.setCellValueFactory(c -> new SimpleStringProperty(FormatUtils.formatTwoDecimals(c.getValue().getDebit())));
        colDebit.setPrefWidth(130);
        colDebit.setStyle("-fx-alignment: CENTER-RIGHT; -fx-text-fill: #059669;");

        TableColumn<LedgerEntry, String> colBal = new TableColumn<>("Running Bal (Rs.)");
        colBal.setCellValueFactory(c -> new SimpleStringProperty(FormatUtils.formatTwoDecimals(c.getValue().getBalance())));
        colBal.setPrefWidth(130);
        colBal.setStyle("-fx-alignment: CENTER-RIGHT; -fx-font-weight: 800;");

        table.getColumns().addAll(java.util.List.of(colDate, colPart, colType, colVNo, colCredit, colDebit, colBal));
        box.getChildren().add(table);
        return box;
    }

    private VBox buildPaymentsTab() {
        VBox box = new VBox(10);
        box.setPadding(new Insets(12));
        box.setStyle("-fx-background-color: #FFFFFF;");

        TableView<Payment> table = new TableView<>(paymentRows);
        table.setPlaceholder(new Label("No payments recorded for this supplier yet."));
        VBox.setVgrow(table, Priority.ALWAYS);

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
        colAmt.setStyle("-fx-alignment: CENTER-RIGHT; -fx-font-weight: 800; -fx-text-fill: #059669;");

        TableColumn<Payment, String> colRef = new TableColumn<>("Reference #");
        colRef.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().getReferenceNo() != null ? c.getValue().getReferenceNo() : "-"));
        colRef.setPrefWidth(150);

        TableColumn<Payment, String> colRem = new TableColumn<>("Remarks");
        colRem.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().getRemarks() != null ? c.getValue().getRemarks() : "-"));
        colRem.setPrefWidth(245);

        table.getColumns().addAll(java.util.List.of(colNo, colDate, colMode, colAmt, colRef, colRem));
        box.getChildren().add(table);
        return box;
    }

    private void reloadAll() {
        supplierRepository.findById(supplier.getId()).ifPresent(fresh -> this.supplier = fresh);

        var statsMap = financeRepo.getDirectoryFinanceSummary(null, null);
        var stats = statsMap.get(supplier.getId());
        double purchased = stats != null ? stats.getTotalPurchased() : 0.0;
        double paid = stats != null ? stats.getTotalPaid() : 0.0;
        int bills = stats != null ? stats.getBillCount() : 0;

        lblPurchasedVal.setText(FormatUtils.formatCurrency(purchased));
        lblPaidVal.setText(FormatUtils.formatCurrency(paid));
        lblOutstandingVal.setText(FormatUtils.formatCurrency(supplier.getOutstanding()));
        lblBillsVal.setText(String.valueOf(bills));

        reloadBreakdown();
        reloadPurchases();
        ledgerRows.setAll(accountsRepository.getSupplierLedger(supplier.getId()));
        paymentRows.setAll(financeRepo.getSupplierPayments(supplier.getId()));
    }

    private void reloadBreakdown() {
        breakdownRows.setAll(financeRepo.getSupplierPeriodBreakdown(supplier.getId(), selectedPeriodType));
    }

    private void reloadPurchases() {
        LocalDate today = LocalDate.now();
        LocalDate from = null;
        LocalDate to = today;
        switch (selectedBillsFilter) {
            case "DAY" -> from = today;
            case "WEEK" -> from = today.with(DayOfWeek.MONDAY);
            case "MONTH" -> from = today.withDayOfMonth(1);
            default -> { from = null; to = null; }
        }
        purchaseRows.setAll(financeRepo.getSupplierPurchases(supplier.getId(), from, to));
    }

    private void showAdjustmentDialog(Window owner) {
        Stage dialog = new Stage();
        dialog.initModality(Modality.APPLICATION_MODAL);
        dialog.initOwner(owner);
        dialog.setTitle("Balance Adjustment - " + supplier.getName());
        dialog.setResizable(false);

        VBox root = new VBox(12);
        root.setPadding(new Insets(18));
        root.setStyle("-fx-background-color: #FFFFFF;");

        Label title = new Label("ADD OLD PAYABLE / ADJUST BALANCE");
        title.setStyle("-fx-font-size: 14px; -fx-font-weight: 800; -fx-text-fill: #0F172A;");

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

        GridPane grid = new GridPane();
        grid.setHgap(10);
        grid.setVgap(10);
        grid.add(new Label("Type:"), 0, 0); grid.add(comboType, 1, 0);
        grid.add(new Label("Date:"), 0, 1); grid.add(dpDate, 1, 1);
        grid.add(new Label("Amount (Rs.) *:"), 0, 2); grid.add(txtAmount, 1, 2);
        grid.add(new Label("Note:"), 0, 3); grid.add(txtNote, 1, 3);

        HBox btnRow = new HBox(10);
        btnRow.setAlignment(Pos.CENTER_RIGHT);
        Button btnCancel = new Button("Cancel");
        btnCancel.getStyleClass().add("btn-subtle");
        btnCancel.setOnAction(e -> dialog.close());

        Button btnSave = new Button("Save Entry");
        btnSave.getStyleClass().add("btn-primary");
        btnSave.setOnAction(e -> {
            try {
                String cleanAmt = txtAmount.getText().trim().replaceAll("(?i)(rs\\.?|₹|,|\\s+)", "");
                double amt = Double.parseDouble(cleanAmt);
                if (amt <= 0) {
                    AlertUtils.showWarning("Invalid Amount", "Please enter an amount greater than 0.");
                    return;
                }
                boolean addPayable = comboType.getSelectionModel().getSelectedIndex() == 0;
                String note = txtNote.getText().trim();
                if (note.isEmpty()) note = addPayable ? "Old Payable Balance" : "Vendor Credit / Discount Adjustment";
                String dateStr = (dpDate.getValue() != null ? dpDate.getValue() : LocalDate.now()).toString();

                if (financeRepo.addLedgerAdjustment(supplier.getId(), dateStr, note, addPayable ? amt : 0.0, addPayable ? 0.0 : amt)) {
                    AlertUtils.showSuccess("Saved", "Supplier payable balance updated!");
                    dialog.close();
                    reloadAll();
                    if (onChanged != null) onChanged.run();
                } else {
                    AlertUtils.showError("Error", "Unable to save adjustment.");
                }
            } catch (NumberFormatException ex) {
                AlertUtils.showError("Invalid Amount", "Please enter a valid number for amount.");
            }
        });
        btnRow.getChildren().addAll(btnCancel, btnSave);

        root.getChildren().addAll(title, grid, btnRow);
        Scene scene = new Scene(root, 460, 290);
        try {
            scene.getStylesheets().add(SupplierFinanceDialog.class.getResource("/css/styles.css").toExternalForm());
        } catch (Exception ignored) {}
        dialog.setScene(scene);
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

        Stage dialog = new Stage();
        dialog.initModality(Modality.APPLICATION_MODAL);
        if (owner != null) dialog.initOwner(owner);
        dialog.setTitle("Pay Supplier - " + supplier.getName());
        dialog.setResizable(false);

        VBox root = new VBox(12);
        root.setPadding(new Insets(18));
        root.setStyle("-fx-background-color: #FFFFFF;");

        Label lblTitle = new Label("PAY SUPPLIER OUTSTANDING");
        lblTitle.setStyle("-fx-font-size: 15px; -fx-font-weight: 800; -fx-text-fill: #0F172A;");

        Label lblDue = new Label("Current Payable Due: " + FormatUtils.formatCurrency(supplier.getOutstanding()));
        lblDue.setStyle("-fx-font-size: 13px; -fx-font-weight: 800; -fx-text-fill: "
                + (supplier.getOutstanding() > 0 ? "#DC2626;" : "#059669;")
                + " -fx-background-color: #F8FAFC; -fx-padding: 8px 10px; -fx-background-radius: 6px;");
        lblDue.setMaxWidth(Double.MAX_VALUE);

        TextField txtPayNo = new TextField(finRepo.generateNextPaymentNo());
        DatePicker dpDate = new DatePicker(LocalDate.now());
        dpDate.setMaxWidth(Double.MAX_VALUE);

        TextField txtAmount = new TextField(supplier.getOutstanding() > 0 ? FormatUtils.formatTwoDecimals(supplier.getOutstanding()) : "");
        txtAmount.setPromptText("Enter amount paid (Rs.)");

        Button btnFullDue = new Button("Full Due");
        btnFullDue.getStyleClass().add("btn-subtle");
        btnFullDue.setOnAction(e -> txtAmount.setText(FormatUtils.formatTwoDecimals(Math.max(0, supplier.getOutstanding()))));

        HBox amtBox = new HBox(6, txtAmount, btnFullDue);
        HBox.setHgrow(txtAmount, Priority.ALWAYS);

        ComboBox<String> comboMode = new ComboBox<>();
        comboMode.getItems().addAll("CASH", "UPI", "BANK TRANSFER", "CHEQUE", "CARD");
        comboMode.getSelectionModel().select(0);
        comboMode.setMaxWidth(Double.MAX_VALUE);

        TextField txtRef = new TextField();
        txtRef.setPromptText("UPI / Cheque / Txn Ref (optional)");

        TextField txtRemarks = new TextField();
        txtRemarks.setPromptText("Remarks (optional)");

        GridPane grid = new GridPane();
        grid.setHgap(12);
        grid.setVgap(10);
        grid.add(new Label("Payment #:"), 0, 0); grid.add(txtPayNo, 1, 0);
        grid.add(new Label("Date:"), 0, 1); grid.add(dpDate, 1, 1);
        grid.add(new Label("Amount (Rs.) *:"), 0, 2); grid.add(amtBox, 1, 2);
        grid.add(new Label("Payment Mode:"), 0, 3); grid.add(comboMode, 1, 3);
        grid.add(new Label("Reference #:"), 0, 4); grid.add(txtRef, 1, 4);
        grid.add(new Label("Remarks:"), 0, 5); grid.add(txtRemarks, 1, 5);

        HBox btnRow = new HBox(10);
        btnRow.setAlignment(Pos.CENTER_RIGHT);

        Button btnCancel = new Button("Cancel");
        btnCancel.getStyleClass().add("btn-subtle");
        btnCancel.setOnAction(e -> dialog.close());

        Button btnSave = new Button("Save Payment");
        btnSave.getStyleClass().add("btn-success");
        btnSave.setOnAction(e -> {
            try {
                String cleanAmt = txtAmount.getText().trim().replaceAll("(?i)(rs\\.?|₹|,|\\s+)", "");
                double amt = Double.parseDouble(cleanAmt);
                if (amt <= 0) {
                    AlertUtils.showWarning("Invalid Amount", "Please enter an amount greater than 0.");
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
                    AlertUtils.showSuccess("Payment Saved", "Paid " + FormatUtils.formatCurrency(amt) + " to " + supplier.getName() + "!");
                    dialog.close();
                    if (onSaved != null) onSaved.run();
                } else {
                    AlertUtils.showError("Save Error", "Unable to save supplier payment. Check Payment # is unique.");
                }
            } catch (NumberFormatException ex) {
                AlertUtils.showError("Invalid Amount", "Please enter a valid numeric amount.");
            }
        });

        btnRow.getChildren().addAll(btnCancel, btnSave);
        root.getChildren().addAll(lblTitle, lblDue, grid, btnRow);

        Scene scene = new Scene(root, 460, 385);
        try {
            scene.getStylesheets().add(SupplierFinanceDialog.class.getResource("/css/styles.css").toExternalForm());
        } catch (Exception ignored) {}
        dialog.setScene(scene);
        Platform.runLater(txtAmount::requestFocus);
        dialog.showAndWait();
    }
}
