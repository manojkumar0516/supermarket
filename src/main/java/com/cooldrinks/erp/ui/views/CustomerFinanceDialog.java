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
 * Per-customer financial hub showing Day-wise, Week-wise, and Month-wise purchase/payment breakdowns,
 * bills history, outstanding ledger, payment receipts, and quick payment collection / due adjustments.
 */
public class CustomerFinanceDialog {

    private final CustomerRepository customerRepository = new CustomerRepository();
    private final CustomerFinanceRepository financeRepo = new CustomerFinanceRepository();
    private final AccountsRepository accountsRepository = new AccountsRepository();

    private Customer customer;
    private final Runnable onChanged;

    private Label lblBilledVal;
    private Label lblPaidVal;
    private Label lblOutstandingVal;
    private Label lblPointsVal;

    private final ObservableList<PeriodBreakdownRow> breakdownRows = FXCollections.observableArrayList();
    private final ObservableList<Sale> salesRows = FXCollections.observableArrayList();
    private final ObservableList<LedgerEntry> ledgerRows = FXCollections.observableArrayList();
    private final ObservableList<Receipt> receiptRows = FXCollections.observableArrayList();
    private final ObservableList<LoyaltyService.Txn> pointsRows = FXCollections.observableArrayList();

    private PeriodType selectedPeriodType = PeriodType.DAY;
    private String selectedBillsFilter = "ALL";

    public CustomerFinanceDialog(Customer customer, Runnable onChanged) {
        this.customer = customer;
        this.onChanged = onChanged;
    }

    public void show(Window owner) {
        Stage stage = new Stage();
        stage.initModality(Modality.APPLICATION_MODAL);
        if (owner != null) stage.initOwner(owner);
        stage.setTitle("Customer Finance - " + customer.getName());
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

        Label lblName = new Label(customer.getName());
        lblName.setStyle("-fx-font-size: 18px; -fx-font-weight: 800; -fx-text-fill: #0F172A;");

        String mobileStr = (customer.getMobile() != null && !customer.getMobile().isBlank()) ? customer.getMobile() : "No Mobile";
        String typeStr = (customer.getCustomerType() != null && !customer.getCustomerType().isBlank()) ? customer.getCustomerType() : "RETAIL";
        Label lblMeta = new Label(customer.getCode() + "  •  " + mobileStr + "  •  " + typeStr);
        lblMeta.setStyle("-fx-font-size: 12px; -fx-text-fill: #64748B; -fx-font-weight: 600;");

        VBox titleBox = new VBox(2, lblName, lblMeta);

        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);

        Button btnReceivePay = new Button("+ Receive Payment");
        btnReceivePay.getStyleClass().add("btn-success");
        btnReceivePay.setOnAction(e -> showReceivePaymentDialog(stage, customer, () -> {
            reloadAll();
            if (onChanged != null) onChanged.run();
        }));

        Button btnAddDue = new Button("+ Add Old Due");
        btnAddDue.setStyle("-fx-background-color: #FEF3C7; -fx-text-fill: #92400E; -fx-border-color: #FCD34D; -fx-border-radius: 6px; -fx-background-radius: 6px; -fx-font-weight: 700; -fx-cursor: hand;");
        btnAddDue.setOnAction(e -> showAdjustmentDialog(stage));

        Button btnManagePts = new Button("⭐ Points");
        btnManagePts.setStyle("-fx-background-color: #FFFBEB; -fx-text-fill: #92400E; -fx-border-color: #FDE68A; -fx-border-radius: 6px; -fx-background-radius: 6px; -fx-font-weight: 700; -fx-cursor: hand;");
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
        btnExport.getStyleClass().add("btn-subtle");
        btnExport.setOnAction(e -> exportCustomerLedger(stage));

        headerCard.getChildren().addAll(titleBox, spacer, btnReceivePay, btnAddDue, btnManagePts, btnExport);

        // 2. KPI Summary Cards
        lblBilledVal = new Label("₹ 0.00");
        lblPaidVal = new Label("₹ 0.00");
        lblOutstandingVal = new Label("₹ 0.00");
        lblPointsVal = new Label("0");

        HBox kpiRow = new HBox(12,
                createKpiCard("TOTAL BILLED", lblBilledVal, "#EFF6FF", "#2563EB"),
                createKpiCard("TOTAL PAID / COLLECTED", lblPaidVal, "#ECFDF5", "#059669"),
                createKpiCard("OUTSTANDING DUE", lblOutstandingVal, "#FEF2F2", "#DC2626"),
                createKpiCard("LOYALTY POINTS", lblPointsVal, "#FFFBEB", "#B45309")
        );

        // 3. Tabs
        TabPane tabs = new TabPane();
        tabs.setTabClosingPolicy(TabPane.TabClosingPolicy.UNAVAILABLE);
        VBox.setVgrow(tabs, Priority.ALWAYS);

        Tab tabBreakdown = new Tab("Day / Week / Month", buildPeriodBreakdownTab());
        Tab tabBills = new Tab("Bills History", buildBillsHistoryTab());
        Tab tabLedger = new Tab("Outstanding Ledger", buildLedgerTab());
        Tab tabReceipts = new Tab("Payment Receipts", buildReceiptsTab());
        Tab tabPoints = new Tab("⭐ Loyalty Points", buildPointsTab());

        tabs.getTabs().addAll(tabBreakdown, tabBills, tabLedger, tabReceipts, tabPoints);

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
            scene.getStylesheets().add(getClass().getResource("/css/styles.css").toExternalForm());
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

    private VBox buildPeriodBreakdownTab() {
        VBox box = new VBox(10);
        box.setPadding(new Insets(12));
        box.setStyle("-fx-background-color: #FFFFFF;");

        ToggleGroup group = new ToggleGroup();
        ToggleButton btnDay = new ToggleButton("Day-wise");
        ToggleButton btnWeek = new ToggleButton("Week-wise");
        ToggleButton btnMonth = new ToggleButton("Month-wise");

        for (ToggleButton tb : List.of(btnDay, btnWeek, btnMonth)) {
            tb.setToggleGroup(group);
            tb.getStyleClass().add("btn-subtle");
            tb.setStyle("-fx-padding: 6px 14px; -fx-font-weight: 700; -fx-cursor: hand;");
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

        TableView<PeriodBreakdownRow> table = new TableView<>(breakdownRows);
        table.setPlaceholder(new Label("No purchases or payments recorded for this customer yet."));
        VBox.setVgrow(table, Priority.ALWAYS);

        TableColumn<PeriodBreakdownRow, String> colPeriod = new TableColumn<>("Period");
        colPeriod.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().getPeriodLabel()));
        colPeriod.setPrefWidth(210);
        colPeriod.setStyle("-fx-font-weight: 700;");

        TableColumn<PeriodBreakdownRow, Integer> colBills = new TableColumn<>("Bills");
        colBills.setCellValueFactory(c -> new SimpleIntegerProperty(c.getValue().getBillCount()).asObject());
        colBills.setPrefWidth(75);
        colBills.setStyle("-fx-alignment: CENTER;");

        TableColumn<PeriodBreakdownRow, String> colBilled = new TableColumn<>("Billed (Rs.)");
        colBilled.setCellValueFactory(c -> new SimpleStringProperty(FormatUtils.formatTwoDecimals(c.getValue().getTotalBilled())));
        colBilled.setPrefWidth(130);
        colBilled.setStyle("-fx-alignment: CENTER-RIGHT; -fx-font-weight: 700;");

        TableColumn<PeriodBreakdownRow, String> colBillPaid = new TableColumn<>("Bill Paid (Rs.)");
        colBillPaid.setCellValueFactory(c -> new SimpleStringProperty(FormatUtils.formatTwoDecimals(c.getValue().getPaidInBills())));
        colBillPaid.setPrefWidth(130);
        colBillPaid.setStyle("-fx-alignment: CENTER-RIGHT;");

        TableColumn<PeriodBreakdownRow, String> colRecPaid = new TableColumn<>("Due Collected (Rs.)");
        colRecPaid.setCellValueFactory(c -> new SimpleStringProperty(FormatUtils.formatTwoDecimals(c.getValue().getReceiptsCollected())));
        colRecPaid.setPrefWidth(145);
        colRecPaid.setStyle("-fx-alignment: CENTER-RIGHT; -fx-text-fill: #2563EB; -fx-font-weight: 700;");

        TableColumn<PeriodBreakdownRow, String> colTotalPaid = new TableColumn<>("Total Paid (Rs.)");
        colTotalPaid.setCellValueFactory(c -> new SimpleStringProperty(FormatUtils.formatTwoDecimals(c.getValue().getTotalPaid())));
        colTotalPaid.setPrefWidth(130);
        colTotalPaid.setStyle("-fx-alignment: CENTER-RIGHT; -fx-text-fill: #059669; -fx-font-weight: 700;");

        TableColumn<PeriodBreakdownRow, String> colNetDue = new TableColumn<>("Net Due Change (Rs.)");
        colNetDue.setCellValueFactory(c -> new SimpleStringProperty(FormatUtils.formatTwoDecimals(c.getValue().getNetDueChange())));
        colNetDue.setPrefWidth(145);
        colNetDue.setCellFactory(col -> new TableCell<>() {
            @Override
            protected void updateItem(String item, boolean empty) {
                super.updateItem(item, empty);
                if (empty || item == null) {
                    setText(null);
                    setStyle("");
                } else {
                    setText(item);
                    double net = getTableView().getItems().get(getIndex()).getNetDueChange();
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

        table.getColumns().addAll(java.util.List.of(colPeriod, colBills, colBilled, colBillPaid, colRecPaid, colTotalPaid, colNetDue));
        box.getChildren().addAll(filterBar, table);
        return box;
    }

    private void stylePeriodToggle(ToggleButton... buttons) {
        for (ToggleButton tb : buttons) {
            if (tb.isSelected()) {
                tb.setStyle("-fx-background-color: #2563EB; -fx-text-fill: #FFFFFF; -fx-padding: 6px 14px; -fx-font-weight: 700; -fx-background-radius: 6px;");
            } else {
                tb.setStyle("-fx-background-color: #F1F5F9; -fx-text-fill: #334155; -fx-padding: 6px 14px; -fx-font-weight: 600; -fx-background-radius: 6px;");
            }
        }
    }

    private VBox buildBillsHistoryTab() {
        VBox box = new VBox(10);
        box.setPadding(new Insets(12));
        box.setStyle("-fx-background-color: #FFFFFF;");

        ToggleGroup group = new ToggleGroup();
        ToggleButton btnAll = new ToggleButton("All");
        ToggleButton btnToday = new ToggleButton("Today");
        ToggleButton btnWeek = new ToggleButton("This Week");
        ToggleButton btnMonth = new ToggleButton("This Month");

        for (ToggleButton tb : List.of(btnAll, btnToday, btnWeek, btnMonth)) {
            tb.setToggleGroup(group);
        }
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

        TableView<Sale> table = new TableView<>(salesRows);
        table.setPlaceholder(new Label("No bills found for this customer in the selected period."));
        VBox.setVgrow(table, Priority.ALWAYS);

        TableColumn<Sale, String> colInv = new TableColumn<>("Bill #");
        colInv.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().getInvoiceNo()));
        colInv.setPrefWidth(160);
        colInv.setStyle("-fx-font-weight: 700; -fx-text-fill: #2563EB;");

        TableColumn<Sale, String> colDate = new TableColumn<>("Date");
        colDate.setCellValueFactory(c -> new SimpleStringProperty(FormatUtils.formatDate(c.getValue().getInvoiceDate())));
        colDate.setPrefWidth(120);

        TableColumn<Sale, String> colMode = new TableColumn<>("Mode");
        colMode.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().getPaymentType()));
        colMode.setPrefWidth(100);
        colMode.setStyle("-fx-alignment: CENTER;");

        TableColumn<Sale, String> colTotal = new TableColumn<>("Bill Total (Rs.)");
        colTotal.setCellValueFactory(c -> new SimpleStringProperty(FormatUtils.formatTwoDecimals(c.getValue().getGrandTotal())));
        colTotal.setPrefWidth(130);
        colTotal.setStyle("-fx-alignment: CENTER-RIGHT; -fx-font-weight: 700;");

        TableColumn<Sale, String> colPaid = new TableColumn<>("Paid (Rs.)");
        colPaid.setCellValueFactory(c -> new SimpleStringProperty(FormatUtils.formatTwoDecimals(c.getValue().getPaidAmount())));
        colPaid.setPrefWidth(120);
        colPaid.setStyle("-fx-alignment: CENTER-RIGHT; -fx-text-fill: #059669;");

        TableColumn<Sale, String> colDue = new TableColumn<>("Balance Due (Rs.)");
        colDue.setCellValueFactory(c -> new SimpleStringProperty(FormatUtils.formatTwoDecimals(c.getValue().getBalanceAmount())));
        colDue.setPrefWidth(135);
        colDue.setCellFactory(col -> new TableCell<>() {
            @Override
            protected void updateItem(String val, boolean empty) {
                super.updateItem(val, empty);
                if (empty || val == null || getIndex() < 0 || getIndex() >= getTableView().getItems().size()) {
                    setText(null);
                    setStyle("");
                } else {
                    Sale s = getTableView().getItems().get(getIndex());
                    setText(val);
                    setAlignment(Pos.CENTER_RIGHT);
                    setStyle(s.getBalanceAmount() > 0.01
                            ? "-fx-font-weight: 800; -fx-text-fill: #DC2626;"
                            : "-fx-font-weight: 600; -fx-text-fill: #64748B;");
                }
            }
        });

        TableColumn<Sale, String> colStatus = new TableColumn<>("Status");
        colStatus.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().getStatus()));
        colStatus.setPrefWidth(105);
        colStatus.setCellFactory(col -> new TableCell<>() {
            private final Label badge = new Label();
            {
                setAlignment(Pos.CENTER);
            }

            @Override
            protected void updateItem(String status, boolean empty) {
                super.updateItem(status, empty);
                if (empty || getIndex() < 0 || getIndex() >= getTableView().getItems().size()) {
                    setGraphic(null);
                } else {
                    Sale s = getTableView().getItems().get(getIndex());
                    boolean fullPaid = s.getBalanceAmount() <= 0.01 && !"PARTIAL".equalsIgnoreCase(status) && !"UNPAID".equalsIgnoreCase(status) && !"CREDIT".equalsIgnoreCase(status);
                    String labelText = (status != null && !status.isBlank()) ? status.toUpperCase() : (fullPaid ? "PAID" : "UNPAID");
                    badge.setText(labelText);
                    badge.setStyle(fullPaid
                            ? "-fx-background-color: #ECFDF5; -fx-text-fill: #059669; -fx-border-color: #A7F3D0; -fx-border-radius: 12px; -fx-background-radius: 12px; -fx-font-size: 11px; -fx-font-weight: 800; -fx-padding: 2px 10px;"
                            : "-fx-background-color: #FEF2F2; -fx-text-fill: #DC2626; -fx-border-color: #FECACA; -fx-border-radius: 12px; -fx-background-radius: 12px; -fx-font-size: 11px; -fx-font-weight: 800; -fx-padding: 2px 10px;");
                    setGraphic(badge);
                }
            }
        });

        TableColumn<Sale, Void> colAct = new TableColumn<>("Invoice");
        colAct.setPrefWidth(68);
        colAct.setMaxWidth(76);
        colAct.setStyle("-fx-alignment: CENTER;");
        colAct.setCellFactory(param -> new TableCell<>() {
            private final Button btnView = new Button();
            {
                btnView.setGraphic(com.cooldrinks.erp.ui.IconFactory.createIcon("eye", "#2563EB", 0.58));
                btnView.getStyleClass().add("btn-action-icon");
                btnView.setTooltip(new Tooltip("View Bill Invoice"));
                btnView.setOnAction(e -> {
                    if (getIndex() >= 0 && getIndex() < getTableView().getItems().size()) {
                        SalesListView.showBillViewer(getTableView().getItems().get(getIndex()));
                    }
                });
            }

            @Override
            protected void updateItem(Void item, boolean empty) {
                super.updateItem(item, empty);
                setGraphic(empty ? null : btnView);
            }
        });

        table.setRowFactory(tv -> {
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

        table.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_ALL_COLUMNS);
        table.getColumns().addAll(java.util.List.of(colInv, colDate, colMode, colTotal, colPaid, colDue, colStatus, colAct));
        box.getChildren().addAll(filterBar, table);
        return box;
    }

    private VBox buildLedgerTab() {
        VBox box = new VBox(10);
        box.setPadding(new Insets(12));
        box.setStyle("-fx-background-color: #FFFFFF;");

        TableView<LedgerEntry> table = new TableView<>(ledgerRows);
        table.setPlaceholder(new Label("No outstanding / credit ledger transactions for this customer."));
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

        TableColumn<LedgerEntry, String> colDebit = new TableColumn<>("Debit / Due (Rs.)");
        colDebit.setCellValueFactory(c -> new SimpleStringProperty(FormatUtils.formatTwoDecimals(c.getValue().getDebit())));
        colDebit.setPrefWidth(120);
        colDebit.setStyle("-fx-alignment: CENTER-RIGHT; -fx-text-fill: #DC2626;");

        TableColumn<LedgerEntry, String> colCredit = new TableColumn<>("Credit / Paid (Rs.)");
        colCredit.setCellValueFactory(c -> new SimpleStringProperty(FormatUtils.formatTwoDecimals(c.getValue().getCredit())));
        colCredit.setPrefWidth(120);
        colCredit.setStyle("-fx-alignment: CENTER-RIGHT; -fx-text-fill: #059669;");

        TableColumn<LedgerEntry, String> colBal = new TableColumn<>("Running Bal (Rs.)");
        colBal.setCellValueFactory(c -> new SimpleStringProperty(FormatUtils.formatTwoDecimals(c.getValue().getBalance())));
        colBal.setPrefWidth(125);
        colBal.setStyle("-fx-alignment: CENTER-RIGHT; -fx-font-weight: 800;");

        table.getColumns().addAll(java.util.List.of(colDate, colPart, colType, colVNo, colDebit, colCredit, colBal));
        box.getChildren().add(table);
        return box;
    }

    private VBox buildReceiptsTab() {
        VBox box = new VBox(10);
        box.setPadding(new Insets(12));
        box.setStyle("-fx-background-color: #FFFFFF;");

        TableView<Receipt> table = new TableView<>(receiptRows);
        table.setPlaceholder(new Label("No outstanding payment receipts recorded yet."));
        VBox.setVgrow(table, Priority.ALWAYS);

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
        colAmt.setStyle("-fx-alignment: CENTER-RIGHT; -fx-font-weight: 800; -fx-text-fill: #059669;");

        TableColumn<Receipt, String> colRef = new TableColumn<>("Reference #");
        colRef.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().getReferenceNo() != null ? c.getValue().getReferenceNo() : "-"));
        colRef.setPrefWidth(150);

        TableColumn<Receipt, String> colRem = new TableColumn<>("Remarks");
        colRem.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().getRemarks() != null ? c.getValue().getRemarks() : "-"));
        colRem.setPrefWidth(250);

        table.getColumns().addAll(java.util.List.of(colNo, colDate, colMode, colAmt, colRef, colRem));
        box.getChildren().add(table);
        return box;
    }

    private void reloadAll() {
        customerRepository.findById(customer.getId()).ifPresent(fresh -> this.customer = fresh);

        var statsMap = financeRepo.getDirectoryFinanceSummary(null, null);
        var stats = statsMap.get(customer.getId());
        double billed = stats != null ? stats.getTotalBilled() : 0.0;
        double paid = stats != null ? stats.getTotalPaid() : 0.0;

        lblBilledVal.setText(FormatUtils.formatCurrency(billed));
        lblPaidVal.setText(FormatUtils.formatCurrency(paid));
        lblOutstandingVal.setText(FormatUtils.formatCurrency(customer.getOutstanding()));
        lblPointsVal.setText("WALK-IN".equalsIgnoreCase(customer.getCode()) ? "-" : "⭐ " + customer.getLoyaltyPoints());

        reloadBreakdown();
        reloadSales();
        ledgerRows.setAll(accountsRepository.getCustomerLedger(customer.getId()));
        receiptRows.setAll(financeRepo.getCustomerReceipts(customer.getId()));
        pointsRows.setAll(LoyaltyService.history(customer.getId()));
    }

    private VBox buildPointsTab() {
        VBox box = new VBox(10);
        box.setPadding(new Insets(12));
        box.setStyle("-fx-background-color: #FFFFFF;");

        TableView<LoyaltyService.Txn> table = new TableView<>(pointsRows);
        table.setPlaceholder(new Label("No loyalty points earned or redeemed yet."));
        VBox.setVgrow(table, Priority.ALWAYS);

        TableColumn<LoyaltyService.Txn, String> cDate = new TableColumn<>("Date");
        cDate.setCellValueFactory(c -> new SimpleStringProperty(FormatUtils.formatDate(c.getValue().date())));
        cDate.setPrefWidth(100);

        TableColumn<LoyaltyService.Txn, String> cType = new TableColumn<>("Type");
        cType.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().type()));
        cType.setPrefWidth(85);

        TableColumn<LoyaltyService.Txn, String> cPts = new TableColumn<>("Points");
        cPts.setCellValueFactory(c -> new SimpleStringProperty((c.getValue().points() > 0 ? "+" : "") + c.getValue().points()));
        cPts.setPrefWidth(80);
        cPts.setStyle("-fx-alignment: CENTER; -fx-font-weight: 700;");

        TableColumn<LoyaltyService.Txn, String> cBal = new TableColumn<>("Total Balance");
        cBal.setCellValueFactory(c -> new SimpleStringProperty(String.valueOf(c.getValue().balanceAfter())));
        cBal.setPrefWidth(100);
        cBal.setStyle("-fx-alignment: CENTER; -fx-font-weight: 800; -fx-text-fill: #92400E;");

        TableColumn<LoyaltyService.Txn, String> cBill = new TableColumn<>("Bill No");
        cBill.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().invoiceNo() != null ? c.getValue().invoiceNo() : "-"));
        cBill.setPrefWidth(140);

        TableColumn<LoyaltyService.Txn, String> cDet = new TableColumn<>("Category Breakdown / Details");
        cDet.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().remarks() != null ? c.getValue().remarks() : ""));
        cDet.setPrefWidth(340);

        table.getColumns().addAll(java.util.List.of(cDate, cType, cPts, cBal, cBill, cDet));
        box.getChildren().add(table);

        if (AuthenticationService.isAdmin() && !"WALK-IN".equalsIgnoreCase(customer.getCode())) {
            TextField txtPts = new TextField();
            txtPts.setPromptText("Points (e.g. 5 or -5)");
            txtPts.setPrefWidth(145);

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
                } else {
                    AlertUtils.showError("Not Saved", "Could not update points (balance cannot go below zero).");
                }
            });

            HBox adjRow = new HBox(8, new Label("Adjust:"), txtPts, txtReason, btnApply);
            adjRow.setAlignment(Pos.CENTER_LEFT);
            box.getChildren().add(adjRow);
        }
        return box;
    }

    private void reloadBreakdown() {
        breakdownRows.setAll(financeRepo.getCustomerPeriodBreakdown(customer.getId(), selectedPeriodType));
    }

    private void reloadSales() {
        LocalDate today = LocalDate.now();
        LocalDate from = null;
        LocalDate to = today;
        switch (selectedBillsFilter) {
            case "DAY" -> from = today;
            case "WEEK" -> from = today.with(DayOfWeek.MONDAY);
            case "MONTH" -> from = today.withDayOfMonth(1);
            default -> { from = null; to = null; }
        }
        salesRows.setAll(financeRepo.getCustomerSales(customer.getId(), from, to));
    }

    private void showAdjustmentDialog(Window owner) {
        Stage dialog = new Stage();
        dialog.initModality(Modality.APPLICATION_MODAL);
        dialog.initOwner(owner);
        dialog.setTitle("Balance Adjustment - " + customer.getName());
        dialog.setResizable(false);

        VBox root = new VBox(12);
        root.setPadding(new Insets(18));
        root.setStyle("-fx-background-color: #FFFFFF;");

        Label title = new Label("ADD OLD DUE / ADJUST BALANCE");
        title.setStyle("-fx-font-size: 14px; -fx-font-weight: 800; -fx-text-fill: #0F172A;");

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
                boolean isDebit = comboType.getSelectionModel().getSelectedIndex() == 0;
                String note = txtNote.getText().trim();
                if (note.isEmpty()) note = isDebit ? "Old Balance / Credit Due" : "Balance Adjustment / Discount";
                String dateStr = (dpDate.getValue() != null ? dpDate.getValue() : LocalDate.now()).toString();

                if (financeRepo.addLedgerAdjustment(customer.getId(), dateStr, note, isDebit ? amt : 0.0, isDebit ? 0.0 : amt)) {
                    AlertUtils.showSuccess("Saved", "Customer balance updated!");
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
            scene.getStylesheets().add(getClass().getResource("/css/styles.css").toExternalForm());
        } catch (Exception ignored) {}
        dialog.setScene(scene);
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
     * Reusable Receive Payment modal (can be invoked from CustomerMasterView or CustomerFinanceDialog).
     */
    public static void showReceivePaymentDialog(Window owner, Customer customer, Runnable onSaved) {
        CustomerFinanceRepository finRepo = new CustomerFinanceRepository();
        AccountsRepository accRepo = new AccountsRepository();

        Stage dialog = new Stage();
        dialog.initModality(Modality.APPLICATION_MODAL);
        if (owner != null) dialog.initOwner(owner);
        dialog.setTitle("Receive Payment - " + customer.getName());
        dialog.setResizable(false);

        VBox root = new VBox(12);
        root.setPadding(new Insets(18));
        root.setStyle("-fx-background-color: #FFFFFF;");

        Label lblTitle = new Label("RECEIVE CUSTOMER PAYMENT");
        lblTitle.setStyle("-fx-font-size: 15px; -fx-font-weight: 800; -fx-text-fill: #0F172A;");

        Label lblDue = new Label("Current Outstanding Due: " + FormatUtils.formatCurrency(customer.getOutstanding()));
        lblDue.setStyle("-fx-font-size: 13px; -fx-font-weight: 800; -fx-text-fill: "
                + (customer.getOutstanding() > 0 ? "#DC2626;" : "#059669;")
                + " -fx-background-color: #F8FAFC; -fx-padding: 8px 10px; -fx-background-radius: 6px;");
        lblDue.setMaxWidth(Double.MAX_VALUE);

        TextField txtReceiptNo = new TextField(finRepo.generateNextReceiptNo());
        DatePicker dpDate = new DatePicker(LocalDate.now());
        dpDate.setMaxWidth(Double.MAX_VALUE);

        TextField txtAmount = new TextField(customer.getOutstanding() > 0 ? FormatUtils.formatTwoDecimals(customer.getOutstanding()) : "");
        txtAmount.setPromptText("Enter amount received (Rs.)");

        Button btnFullDue = new Button("Full Due");
        btnFullDue.getStyleClass().add("btn-subtle");
        btnFullDue.setOnAction(e -> txtAmount.setText(FormatUtils.formatTwoDecimals(Math.max(0, customer.getOutstanding()))));

        HBox amtBox = new HBox(6, txtAmount, btnFullDue);
        HBox.setHgrow(txtAmount, Priority.ALWAYS);

        ComboBox<String> comboMode = new ComboBox<>();
        comboMode.getItems().addAll("CASH", "UPI", "CARD", "BANK TRANSFER");
        comboMode.getSelectionModel().select(0);
        comboMode.setMaxWidth(Double.MAX_VALUE);

        TextField txtRef = new TextField();
        txtRef.setPromptText("UPI / Txn Ref (optional)");

        TextField txtRemarks = new TextField();
        txtRemarks.setPromptText("Remarks (optional)");

        GridPane grid = new GridPane();
        grid.setHgap(12);
        grid.setVgap(10);
        grid.add(new Label("Receipt #:"), 0, 0); grid.add(txtReceiptNo, 1, 0);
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
                    AlertUtils.showSuccess("Payment Saved", "Collected " + FormatUtils.formatCurrency(amt) + " from " + customer.getName() + "!");
                    dialog.close();
                    if (onSaved != null) onSaved.run();
                } else {
                    AlertUtils.showError("Save Error", "Unable to save payment receipt. Check Receipt # is unique.");
                }
            } catch (NumberFormatException ex) {
                AlertUtils.showError("Invalid Amount", "Please enter a valid numeric amount.");
            }
        });

        btnRow.getChildren().addAll(btnCancel, btnSave);
        root.getChildren().addAll(lblTitle, lblDue, grid, btnRow);

        Scene scene = new Scene(root, 460, 385);
        try {
            scene.getStylesheets().add(CustomerFinanceDialog.class.getResource("/css/styles.css").toExternalForm());
        } catch (Exception ignored) {}
        dialog.setScene(scene);
        Platform.runLater(txtAmount::requestFocus);
        dialog.showAndWait();
    }
}
