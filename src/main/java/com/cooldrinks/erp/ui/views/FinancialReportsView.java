package com.cooldrinks.erp.ui.views;

import com.cooldrinks.erp.model.FinancialSummary;
import com.cooldrinks.erp.model.FinancialSummary.ExpenseRow;
import com.cooldrinks.erp.repository.ReportRepository;
import com.cooldrinks.erp.repository.ReportRepository.*;
import com.cooldrinks.erp.utils.AlertUtils;
import com.cooldrinks.erp.utils.ExcelExporter;
import com.cooldrinks.erp.utils.FormatUtils;
import javafx.beans.property.SimpleDoubleProperty;
import javafx.beans.property.SimpleIntegerProperty;
import javafx.beans.property.SimpleStringProperty;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.*;
import javafx.scene.layout.*;
import javafx.stage.FileChooser;

import java.io.File;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

public class FinancialReportsView {
    private final ReportRepository reportRepository = new ReportRepository();

    // 1. Daily Report Tab Elements
    private DatePicker dpDaily;
    private Label lblDailySales;
    private Label lblDailyInvoices;
    private Label lblDailyCollections;
    private Label lblDailyPurchases;
    private Label lblDailyExpenses;
    private Label lblDailyProfit;
    private TableView<DailyInvoiceRow> tableDailyInvoices;
    private TableView<DailySalesItemRow> tableDailyItems;

    // 2. Weekly Report Tab Elements
    private DatePicker dpWeeklyStart;
    private Label lblWeeklyTotalSales;
    private Label lblWeeklyTotalCol;
    private Label lblWeeklyTotalProfit;
    private TableView<WeeklyDayRow> tableWeekly;

    // 3. Monthly Wise Report Tab Elements
    private ComboBox<Integer> comboMonthlyYear;
    private Label lblMonthlyYearSales;
    private Label lblMonthlyYearExpenses;
    private Label lblMonthlyYearProfit;
    private TableView<MonthlyReportRow> tableMonthly;

    // 4. Financial Statements Elements
    private TableView<ExpenseRow> tablePlExpenses;
    private DatePicker dpFrom;
    private DatePicker dpTo;
    private Label lblPlRevenue;
    private Label lblPlCogs;
    private Label lblPlGrossProfit;
    private Label lblPlGrossMargin;
    private Label lblPlTotalExp;
    private Label lblPlNetProfit;
    private Label lblPlNetMargin;
    private Label lblBsCash;
    private Label lblBsBank;
    private Label lblBsRec;
    private Label lblBsStock;
    private Label lblBsTotalAssets;
    private Label lblBsPayable;
    private Label lblBsTotalLiabilities;
    private Label lblBsWorkingCapital;
    private ComboBox<String> cmbBsCashMode;
    private TextField txtBsCash;
    private TextField txtBsBank;
    private TextField txtBsRecOverride;
    private TextField txtBsStockOverride;
    private TextField txtBsOtherAssetsLabel;
    private TextField txtBsOtherAssetsAmt;
    private TextField txtBsPayOverride;
    private TextField txtBsOtherLiabLabel;
    private TextField txtBsOtherLiabAmt;

    public Node getView() {
        VBox root = new VBox(14);
        root.setPadding(new Insets(12));

        // Top Header Bar
        HBox headerBar = new HBox(15);
        headerBar.setAlignment(Pos.CENTER_LEFT);
        headerBar.setStyle("-fx-background-color: #FFFFFF; -fx-padding: 12px 18px; -fx-background-radius: 10px; -fx-border-color: #E2E8F0; -fx-border-radius: 10px;");

        Label lblTitle = new Label("BUSINESS REPORTS & FINANCIAL ANALYTICS");
        lblTitle.setGraphic(com.cooldrinks.erp.ui.IconFactory.createCardIcon("reports", "#2563EB"));
        lblTitle.setGraphicTextGap(8);
        lblTitle.setStyle("-fx-font-size: 17px; -fx-font-weight: 800; -fx-text-fill: #0F172A;");

        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);

        headerBar.getChildren().addAll(lblTitle, spacer);

        // TabPane for All Reports
        TabPane tabPane = new TabPane();
        tabPane.setTabClosingPolicy(TabPane.TabClosingPolicy.UNAVAILABLE);
        VBox.setVgrow(tabPane, Priority.ALWAYS);

        Tab tabDaily = new Tab("Daily Business Report", buildDailyReportView());
        Tab tabWeekly = new Tab("Weekly Performance Report", new StackPane(new Label("Loading Weekly Report...")));
        Tab tabMonthly = new Tab("Monthly Wise Report", new StackPane(new Label("Loading Monthly Report...")));
        Tab tabPl = new Tab("Profit & Loss (P&L)", new StackPane(new Label("Loading Profit & Loss...")));
        Tab tabBs = new Tab("Balance Sheet Position", new StackPane(new Label("Loading Balance Sheet...")));
        Tab tabGst = new Tab("GST Compliance & Master", new StackPane(new Label("Loading GST Manager...")));

        tabPane.getTabs().addAll(tabDaily, tabWeekly, tabMonthly, tabPl, tabBs, tabGst);
        final boolean[] builtFlags = {true, false, false, false, false, false};
        tabPane.getSelectionModel().selectedItemProperty().addListener((obs, oldTab, newTab) -> {
            if (newTab == tabWeekly && !builtFlags[1]) {
                builtFlags[1] = true;
                tabWeekly.setContent(buildWeeklyReportView());
            } else if (newTab == tabMonthly && !builtFlags[2]) {
                builtFlags[2] = true;
                tabMonthly.setContent(buildMonthlyReportView());
            } else if (newTab == tabPl && !builtFlags[3]) {
                builtFlags[3] = true;
                tabPl.setContent(buildPlStatementView());
                loadFinancialStatements();
            } else if (newTab == tabBs && !builtFlags[4]) {
                builtFlags[4] = true;
                tabBs.setContent(buildBalanceSheetView());
                loadFinancialStatements();
            } else if (newTab == tabGst && !builtFlags[5]) {
                builtFlags[5] = true;
                tabGst.setContent(new GSTComplianceView().getView());
            }
        });

        root.getChildren().addAll(headerBar, tabPane);

        return root;
    }

    // --- TAB 1: DAILY BUSINESS REPORT ---
    private Node buildDailyReportView() {
        VBox box = new VBox(12);
        box.setPadding(new Insets(12));

        HBox filterBar = new HBox(12);
        filterBar.setAlignment(Pos.CENTER_LEFT);
        filterBar.setStyle("-fx-background-color: #FFFFFF; -fx-padding: 10px; -fx-background-radius: 8px; -fx-border-color: #E2E8F0;");

        dpDaily = new DatePicker(LocalDate.now());

        Button btnToday = new Button("Today");
        btnToday.setOnAction(e -> { dpDaily.setValue(LocalDate.now()); loadDailyData(); });

        Button btnYesterday = new Button("Yesterday");
        btnYesterday.setOnAction(e -> { dpDaily.setValue(LocalDate.now().minusDays(1)); loadDailyData(); });

        Button btnLoadDaily = new Button("VIEW DAILY REPORT");
        btnLoadDaily.getStyleClass().add("btn-primary");
        btnLoadDaily.setOnAction(e -> loadDailyData());

        Button btnExportDaily = new Button("EXPORT DAILY REPORT");
        btnExportDaily.setGraphic(com.cooldrinks.erp.ui.IconFactory.createSidebarIcon("reports", "#FFFFFF"));
        btnExportDaily.setStyle("-fx-background-color: #059669; -fx-text-fill: white; -fx-font-weight: bold; -fx-cursor: hand;");
        btnExportDaily.setOnAction(e -> exportDailyReport());

        filterBar.getChildren().addAll(new Label("Select Date:"), dpDaily, btnLoadDaily, btnToday, btnYesterday, new Separator(javafx.geometry.Orientation.VERTICAL), btnExportDaily);

        // Daily KPI Bar
        HBox kpiBar = new HBox(12);
        kpiBar.setAlignment(Pos.CENTER);

        lblDailySales = new Label("₹ 0.00"); lblDailySales.setStyle("-fx-font-weight: bold; -fx-font-size: 14px; -fx-text-fill: #0F172A;");
        VBox c1 = createKpiCard("DAILY SALES", lblDailySales, "#E0F2FE", "#0284C7");

        lblDailyInvoices = new Label("0 Bills"); lblDailyInvoices.setStyle("-fx-font-weight: bold; -fx-font-size: 14px; -fx-text-fill: #2563EB;");
        VBox c2 = createKpiCard("INVOICES COUNT", lblDailyInvoices, "#EFF6FF", "#2563EB");

        lblDailyCollections = new Label("₹ 0.00"); lblDailyCollections.setStyle("-fx-font-weight: bold; -fx-font-size: 14px; -fx-text-fill: #16A34A;");
        VBox c3 = createKpiCard("CASH COLLECTIONS", lblDailyCollections, "#DCFCE7", "#16A34A");

        lblDailyPurchases = new Label("₹ 0.00"); lblDailyPurchases.setStyle("-fx-font-weight: bold; -fx-font-size: 14px; -fx-text-fill: #D97706;");
        VBox c4 = createKpiCard("PURCHASES ENTRY", lblDailyPurchases, "#FEF3C7", "#D97706");

        lblDailyExpenses = new Label("₹ 0.00"); lblDailyExpenses.setStyle("-fx-font-weight: bold; -fx-font-size: 14px; -fx-text-fill: #DC2626;");
        VBox c5 = createKpiCard("DAILY EXPENSES", lblDailyExpenses, "#FEE2E2", "#DC2626");

        lblDailyProfit = new Label("₹ 0.00"); lblDailyProfit.setStyle("-fx-font-weight: bold; -fx-font-size: 14px; -fx-text-fill: #7C3AED;");
        VBox c6 = createKpiCard("EST. DAILY PROFIT", lblDailyProfit, "#F3E8FF", "#7C3AED");

        HBox.setHgrow(c1, Priority.ALWAYS); HBox.setHgrow(c2, Priority.ALWAYS); HBox.setHgrow(c3, Priority.ALWAYS);
        HBox.setHgrow(c4, Priority.ALWAYS); HBox.setHgrow(c5, Priority.ALWAYS); HBox.setHgrow(c6, Priority.ALWAYS);
        kpiBar.getChildren().addAll(c1, c2, c3, c4, c5, c6);

        // Tables Split: Invoices vs Item Sales
        SplitPane splitPane = new SplitPane();
        VBox.setVgrow(splitPane, Priority.ALWAYS);

        // Left Table: Daily Invoices Register
        VBox boxInvoices = new VBox(8);
        boxInvoices.setPadding(new Insets(8));
        Label lblInvHead = new Label("Sales Invoices List for the Selected Day");
        lblInvHead.setStyle("-fx-font-weight: bold; -fx-text-fill: #1E293B;");

        tableDailyInvoices = new TableView<>();
        VBox.setVgrow(tableDailyInvoices, Priority.ALWAYS);

        TableColumn<DailyInvoiceRow, String> colInvNo = new TableColumn<>("Invoice No");
        colInvNo.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().getInvoiceNo()));

        TableColumn<DailyInvoiceRow, String> colCust = new TableColumn<>("Customer Name");
        colCust.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().getCustomerName()));
        colCust.setPrefWidth(140);

        TableColumn<DailyInvoiceRow, String> colNet = new TableColumn<>("Amount (₹)");
        colNet.setCellValueFactory(c -> new SimpleStringProperty(FormatUtils.formatCurrency(c.getValue().getNetAmount())));

        TableColumn<DailyInvoiceRow, String> colMode = new TableColumn<>("Payment");
        colMode.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().getPaymentType()));

        tableDailyInvoices.getColumns().addAll(List.of(colInvNo, colCust, colNet, colMode));
        boxInvoices.getChildren().addAll(lblInvHead, tableDailyInvoices);

        // Right Table: Product Sales Summary
        VBox boxItems = new VBox(8);
        boxItems.setPadding(new Insets(8));
        Label lblItemHead = new Label("Item-Wise Sales & Quantities Sold");
        lblItemHead.setStyle("-fx-font-weight: bold; -fx-text-fill: #1E293B;");

        tableDailyItems = new TableView<>();
        VBox.setVgrow(tableDailyItems, Priority.ALWAYS);

        TableColumn<DailySalesItemRow, String> colProd = new TableColumn<>("Product Name");
        colProd.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().getProductName()));
        colProd.setPrefWidth(160);

        TableColumn<DailySalesItemRow, String> colCat = new TableColumn<>("Category");
        colCat.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().getCategory()));

        TableColumn<DailySalesItemRow, String> colCases = new TableColumn<>("Sold Qty (Cases + Pcs)");
        colCases.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().getCaseQtyStr()));
        colCases.setStyle("-fx-font-weight: bold; -fx-text-fill: #16A34A;");
        colCases.setPrefWidth(160);

        TableColumn<DailySalesItemRow, String> colVal = new TableColumn<>("Sales Value (₹)");
        colVal.setCellValueFactory(c -> new SimpleStringProperty(FormatUtils.formatCurrency(c.getValue().getTotalValue())));

        tableDailyItems.getColumns().addAll(List.of(colProd, colCat, colCases, colVal));
        boxItems.getChildren().addAll(lblItemHead, tableDailyItems);

        splitPane.getItems().addAll(boxInvoices, boxItems);
        splitPane.setDividerPositions(0.48);

        box.getChildren().addAll(filterBar, kpiBar, splitPane);
        loadDailyData();
        return box;
    }

    private void loadDailyData() {
        String dStr = dpDaily.getValue() != null ? dpDaily.getValue().toString() : LocalDate.now().toString();
        DailyReportSummary r = reportRepository.getDailyReportSummary(dStr);

        lblDailySales.setText(FormatUtils.formatCurrency(r.getTotalSales()));
        lblDailyInvoices.setText(r.getInvoiceCount() + " Bills");
        lblDailyCollections.setText(FormatUtils.formatCurrency(r.getTotalCollections()));
        lblDailyPurchases.setText(FormatUtils.formatCurrency(r.getTotalPurchases()));
        lblDailyExpenses.setText(FormatUtils.formatCurrency(r.getTotalExpenses()));
        lblDailyProfit.setText(FormatUtils.formatCurrency(r.getNetProfit()));

        tableDailyInvoices.getItems().setAll(r.getInvoices());
        tableDailyItems.getItems().setAll(r.getItemSales());
    }

    private void exportDailyReport() {
        FileChooser chooser = new FileChooser();
        chooser.setTitle("Save Daily Business Report Excel");
        chooser.setInitialFileName("Daily_Report_" + dpDaily.getValue() + ".xlsx");
        chooser.getExtensionFilters().add(new FileChooser.ExtensionFilter("Excel Files", "*.xlsx"));
        File file = chooser.showSaveDialog(tableDailyInvoices.getScene().getWindow());

        if (file != null) {
            List<String> headers = List.of("Invoice No", "Customer Name", "Net Amount (₹)", "Paid Amount (₹)", "Due Amount (₹)", "Payment Mode", "Created At");
            List<List<Object>> rows = new ArrayList<>();
            for (DailyInvoiceRow inv : tableDailyInvoices.getItems()) {
                rows.add(List.of(inv.getInvoiceNo(), inv.getCustomerName(), inv.getNetAmount(), inv.getPaidAmount(), inv.getDueAmount(), inv.getPaymentType(), inv.getCreatedAt()));
            }
            boolean ok = ExcelExporter.exportToExcel("Daily Invoices", headers, rows, file);
            if (ok) {
                AlertUtils.showSuccess("Exported", "Daily Report exported successfully to " + file.getName());
            }
        }
    }

    // --- TAB 2: WEEKLY PERFORMANCE REPORT ---
    private Node buildWeeklyReportView() {
        VBox box = new VBox(12);
        box.setPadding(new Insets(12));

        HBox filterBar = new HBox(12);
        filterBar.setAlignment(Pos.CENTER_LEFT);
        filterBar.setStyle("-fx-background-color: #FFFFFF; -fx-padding: 10px; -fx-background-radius: 8px; -fx-border-color: #E2E8F0;");

        dpWeeklyStart = new DatePicker(LocalDate.now().minusDays(6));

        Button btnCurrentWeek = new Button("Last 7 Days");
        btnCurrentWeek.setOnAction(e -> { dpWeeklyStart.setValue(LocalDate.now().minusDays(6)); loadWeeklyData(); });

        Button btnLoadWeekly = new Button("VIEW WEEKLY REPORT");
        btnLoadWeekly.getStyleClass().add("btn-primary");
        btnLoadWeekly.setOnAction(e -> loadWeeklyData());

        Button btnExportWeekly = new Button("EXPORT WEEKLY REPORT");
        btnExportWeekly.setGraphic(com.cooldrinks.erp.ui.IconFactory.createSidebarIcon("reports", "#FFFFFF"));
        btnExportWeekly.setStyle("-fx-background-color: #059669; -fx-text-fill: white; -fx-font-weight: bold; -fx-cursor: hand;");
        btnExportWeekly.setOnAction(e -> exportWeeklyReport());

        filterBar.getChildren().addAll(new Label("Start Date:"), dpWeeklyStart, btnLoadWeekly, btnCurrentWeek, new Separator(javafx.geometry.Orientation.VERTICAL), btnExportWeekly);

        // Weekly KPI Summary
        HBox kpiBar = new HBox(15);
        lblWeeklyTotalSales = new Label("₹ 0.00"); lblWeeklyTotalSales.setStyle("-fx-font-weight: bold; -fx-font-size: 15px; -fx-text-fill: #2563EB;");
        VBox c1 = createKpiCard("7-DAY SALES TURNOVER", lblWeeklyTotalSales, "#E0F2FE", "#0284C7");

        lblWeeklyTotalCol = new Label("₹ 0.00"); lblWeeklyTotalCol.setStyle("-fx-font-weight: bold; -fx-font-size: 15px; -fx-text-fill: #16A34A;");
        VBox c2 = createKpiCard("7-DAY COLLECTIONS", lblWeeklyTotalCol, "#DCFCE7", "#16A34A");

        lblWeeklyTotalProfit = new Label("₹ 0.00"); lblWeeklyTotalProfit.setStyle("-fx-font-weight: bold; -fx-font-size: 15px; -fx-text-fill: #7C3AED;");
        VBox c3 = createKpiCard("7-DAY EST. PROFIT", lblWeeklyTotalProfit, "#F3E8FF", "#7C3AED");

        HBox.setHgrow(c1, Priority.ALWAYS); HBox.setHgrow(c2, Priority.ALWAYS); HBox.setHgrow(c3, Priority.ALWAYS);
        kpiBar.getChildren().addAll(c1, c2, c3);

        tableWeekly = new TableView<>();
        VBox.setVgrow(tableWeekly, Priority.ALWAYS);

        TableColumn<WeeklyDayRow, String> colDate = new TableColumn<>("Date");
        colDate.setCellValueFactory(c -> new SimpleStringProperty(FormatUtils.formatDate(c.getValue().getDate())));

        TableColumn<WeeklyDayRow, String> colDay = new TableColumn<>("Day of Week");
        colDay.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().getDayOfWeek()));
        colDay.setPrefWidth(120);

        TableColumn<WeeklyDayRow, Integer> colInv = new TableColumn<>("Bills");
        colInv.setCellValueFactory(c -> new SimpleIntegerProperty(c.getValue().getInvoiceCount()).asObject());

        TableColumn<WeeklyDayRow, String> colSales = new TableColumn<>("Sales Turnover (₹)");
        colSales.setCellValueFactory(c -> new SimpleStringProperty(FormatUtils.formatCurrency(c.getValue().getSalesTurnover())));
        colSales.setStyle("-fx-font-weight: bold; -fx-text-fill: #0F172A;");
        colSales.setPrefWidth(140);

        TableColumn<WeeklyDayRow, String> colPur = new TableColumn<>("Purchases (₹)");
        colPur.setCellValueFactory(c -> new SimpleStringProperty(FormatUtils.formatCurrency(c.getValue().getPurchases())));

        TableColumn<WeeklyDayRow, String> colExp = new TableColumn<>("Expenses (₹)");
        colExp.setCellValueFactory(c -> new SimpleStringProperty(FormatUtils.formatCurrency(c.getValue().getExpenses())));

        TableColumn<WeeklyDayRow, String> colCol = new TableColumn<>("Collections (₹)");
        colCol.setCellValueFactory(c -> new SimpleStringProperty(FormatUtils.formatCurrency(c.getValue().getCollections())));
        colCol.setStyle("-fx-font-weight: bold; -fx-text-fill: #16A34A;");

        TableColumn<WeeklyDayRow, String> colProf = new TableColumn<>("Est Net Profit (₹)");
        colProf.setCellValueFactory(c -> new SimpleStringProperty(FormatUtils.formatCurrency(c.getValue().getEstProfit())));
        colProf.setStyle("-fx-font-weight: bold; -fx-text-fill: #2563EB;");

        tableWeekly.getColumns().addAll(List.of(colDate, colDay, colInv, colSales, colPur, colExp, colCol, colProf));
        box.getChildren().addAll(filterBar, kpiBar, tableWeekly);
        loadWeeklyData();
        return box;
    }

    private void loadWeeklyData() {
        LocalDate start = dpWeeklyStart.getValue() != null ? dpWeeklyStart.getValue() : LocalDate.now().minusDays(6);
        LocalDate end = start.plusDays(6);

        List<WeeklyDayRow> rows = reportRepository.getWeeklyReportRows(start, end);
        tableWeekly.getItems().setAll(rows);

        double totalSales = rows.stream().mapToDouble(WeeklyDayRow::getSalesTurnover).sum();
        double totalCol = rows.stream().mapToDouble(WeeklyDayRow::getCollections).sum();
        double totalProf = rows.stream().mapToDouble(WeeklyDayRow::getEstProfit).sum();

        lblWeeklyTotalSales.setText(FormatUtils.formatCurrency(totalSales));
        lblWeeklyTotalCol.setText(FormatUtils.formatCurrency(totalCol));
        lblWeeklyTotalProfit.setText(FormatUtils.formatCurrency(totalProf));
    }

    private void exportWeeklyReport() {
        FileChooser chooser = new FileChooser();
        chooser.setTitle("Save Weekly Performance Excel Report");
        chooser.setInitialFileName("Weekly_Report_" + dpWeeklyStart.getValue() + ".xlsx");
        chooser.getExtensionFilters().add(new FileChooser.ExtensionFilter("Excel Files", "*.xlsx"));
        File file = chooser.showSaveDialog(tableWeekly.getScene().getWindow());

        if (file != null) {
            List<String> headers = List.of("Date", "Day of Week", "Invoices Count", "Sales Turnover (₹)", "Purchases (₹)", "Expenses (₹)", "Collections (₹)", "Est Net Profit (₹)");
            List<List<Object>> rows = new ArrayList<>();
            for (WeeklyDayRow r : tableWeekly.getItems()) {
                rows.add(List.of(r.getDate(), r.getDayOfWeek(), r.getInvoiceCount(), r.getSalesTurnover(), r.getPurchases(), r.getExpenses(), r.getCollections(), r.getEstProfit()));
            }
            boolean ok = ExcelExporter.exportToExcel("Weekly Report", headers, rows, file);
            if (ok) {
                AlertUtils.showSuccess("Exported", "Weekly Report exported successfully to " + file.getName());
            }
        }
    }

    // --- TAB 3: MONTHLY WISE REPORT ---
    private Node buildMonthlyReportView() {
        VBox box = new VBox(12);
        box.setPadding(new Insets(12));

        HBox filterBar = new HBox(12);
        filterBar.setAlignment(Pos.CENTER_LEFT);
        filterBar.setStyle("-fx-background-color: #FFFFFF; -fx-padding: 10px; -fx-background-radius: 8px; -fx-border-color: #E2E8F0;");

        comboMonthlyYear = new ComboBox<>();
        int curYear = LocalDate.now().getYear();
        comboMonthlyYear.getItems().addAll(curYear - 1, curYear, curYear + 1);
        comboMonthlyYear.setValue(curYear);

        Button btnLoadMonthly = new Button("VIEW MONTHLY WISE REPORT");
        btnLoadMonthly.getStyleClass().add("btn-primary");
        btnLoadMonthly.setOnAction(e -> loadMonthlyData());

        Button btnExportMonthly = new Button("EXPORT MONTHLY REPORT");
        btnExportMonthly.setGraphic(com.cooldrinks.erp.ui.IconFactory.createSidebarIcon("reports", "#FFFFFF"));
        btnExportMonthly.setStyle("-fx-background-color: #059669; -fx-text-fill: white; -fx-font-weight: bold; -fx-cursor: hand;");
        btnExportMonthly.setOnAction(e -> exportMonthlyReport());

        filterBar.getChildren().addAll(new Label("Financial Year Starting:"), comboMonthlyYear, btnLoadMonthly, new Separator(javafx.geometry.Orientation.VERTICAL), btnExportMonthly);

        // Monthly KPI Summary
        HBox kpiBar = new HBox(15);
        lblMonthlyYearSales = new Label("₹ 0.00"); lblMonthlyYearSales.setStyle("-fx-font-weight: bold; -fx-font-size: 15px; -fx-text-fill: #0F172A;");
        VBox c1 = createKpiCard("ANNUAL SALES REVENUE", lblMonthlyYearSales, "#E0F2FE", "#0284C7");

        lblMonthlyYearExpenses = new Label("₹ 0.00"); lblMonthlyYearExpenses.setStyle("-fx-font-weight: bold; -fx-font-size: 15px; -fx-text-fill: #DC2626;");
        VBox c2 = createKpiCard("ANNUAL EXPENSES", lblMonthlyYearExpenses, "#FEE2E2", "#DC2626");

        lblMonthlyYearProfit = new Label("₹ 0.00"); lblMonthlyYearProfit.setStyle("-fx-font-weight: bold; -fx-font-size: 15px; -fx-text-fill: #2563EB;");
        VBox c3 = createKpiCard("ANNUAL NET PROFIT", lblMonthlyYearProfit, "#FEF3C7", "#D97706");

        HBox.setHgrow(c1, Priority.ALWAYS); HBox.setHgrow(c2, Priority.ALWAYS); HBox.setHgrow(c3, Priority.ALWAYS);
        kpiBar.getChildren().addAll(c1, c2, c3);

        tableMonthly = new TableView<>();
        VBox.setVgrow(tableMonthly, Priority.ALWAYS);

        TableColumn<MonthlyReportRow, String> colMonth = new TableColumn<>("Month Name");
        colMonth.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().getMonthName()));
        colMonth.setPrefWidth(140);

        TableColumn<MonthlyReportRow, Integer> colInv = new TableColumn<>("Invoices Count");
        colInv.setCellValueFactory(c -> new SimpleIntegerProperty(c.getValue().getInvoiceCount()).asObject());

        TableColumn<MonthlyReportRow, String> colSales = new TableColumn<>("Sales Turnover (₹)");
        colSales.setCellValueFactory(c -> new SimpleStringProperty(FormatUtils.formatCurrency(c.getValue().getSalesTurnover())));
        colSales.setStyle("-fx-font-weight: bold; -fx-text-fill: #0F172A;");
        colSales.setPrefWidth(150);

        TableColumn<MonthlyReportRow, String> colCogs = new TableColumn<>("COGS (Purchase Cost)");
        colCogs.setCellValueFactory(c -> new SimpleStringProperty(FormatUtils.formatCurrency(c.getValue().getCogs())));

        TableColumn<MonthlyReportRow, String> colGross = new TableColumn<>("Gross Profit (₹)");
        colGross.setCellValueFactory(c -> new SimpleStringProperty(FormatUtils.formatCurrency(c.getValue().getGrossProfit())));
        colGross.setStyle("-fx-font-weight: bold; -fx-text-fill: #16A34A;");

        TableColumn<MonthlyReportRow, String> colExp = new TableColumn<>("Expenses (₹)");
        colExp.setCellValueFactory(c -> new SimpleStringProperty(FormatUtils.formatCurrency(c.getValue().getExpenses())));
        colExp.setStyle("-fx-text-fill: #DC2626;");

        TableColumn<MonthlyReportRow, String> colNet = new TableColumn<>("Net Profit (₹)");
        colNet.setCellValueFactory(c -> new SimpleStringProperty(FormatUtils.formatCurrency(c.getValue().getNetProfit())));
        colNet.setStyle("-fx-font-weight: bold; -fx-text-fill: #2563EB;");
        colNet.setPrefWidth(140);

        TableColumn<MonthlyReportRow, String> colCol = new TableColumn<>("Collections (₹)");
        colCol.setCellValueFactory(c -> new SimpleStringProperty(FormatUtils.formatCurrency(c.getValue().getCollections())));

        tableMonthly.getColumns().addAll(List.of(colMonth, colInv, colSales, colCogs, colGross, colExp, colNet, colCol));
        box.getChildren().addAll(filterBar, kpiBar, tableMonthly);
        loadMonthlyData();
        return box;
    }

    private void loadMonthlyData() {
        int yr = comboMonthlyYear.getValue() != null ? comboMonthlyYear.getValue() : LocalDate.now().getYear();
        List<MonthlyReportRow> rows = reportRepository.getMonthlyReportRows(yr);
        tableMonthly.getItems().setAll(rows);

        double totalSales = rows.stream().mapToDouble(MonthlyReportRow::getSalesTurnover).sum();
        double totalExp = rows.stream().mapToDouble(MonthlyReportRow::getExpenses).sum();
        double totalProfit = rows.stream().mapToDouble(MonthlyReportRow::getNetProfit).sum();

        lblMonthlyYearSales.setText(FormatUtils.formatCurrency(totalSales));
        lblMonthlyYearExpenses.setText(FormatUtils.formatCurrency(totalExp));
        lblMonthlyYearProfit.setText(FormatUtils.formatCurrency(totalProfit));
    }

    private void exportMonthlyReport() {
        FileChooser chooser = new FileChooser();
        chooser.setTitle("Save Monthly Wise Performance Excel Report");
        chooser.setInitialFileName("Monthly_Report_" + comboMonthlyYear.getValue() + ".xlsx");
        chooser.getExtensionFilters().add(new FileChooser.ExtensionFilter("Excel Files", "*.xlsx"));
        File file = chooser.showSaveDialog(tableMonthly.getScene().getWindow());

        if (file != null) {
            List<String> headers = List.of("Month Name", "Invoices Count", "Sales Turnover (₹)", "COGS (₹)", "Gross Profit (₹)", "Expenses (₹)", "Net Profit (₹)", "Collections (₹)");
            List<List<Object>> rows = new ArrayList<>();
            for (MonthlyReportRow r : tableMonthly.getItems()) {
                rows.add(List.of(r.getMonthName(), r.getInvoiceCount(), r.getSalesTurnover(), r.getCogs(), r.getGrossProfit(), r.getExpenses(), r.getNetProfit(), r.getCollections()));
            }
            boolean ok = ExcelExporter.exportToExcel("Monthly Report", headers, rows, file);
            if (ok) {
                AlertUtils.showSuccess("Exported", "Monthly Report exported successfully to " + file.getName());
            }
        }
    }

    // --- TAB 4: PROFIT & LOSS STATEMENT ---
    private Node buildPlStatementView() {
        VBox box = new VBox(14);
        box.setPadding(new Insets(15));
        box.setStyle("-fx-background-color: #FFFFFF; -fx-background-radius: 8px; -fx-border-color: #E2E8F0;");

        HBox filterBar = new HBox(10);
        filterBar.setAlignment(Pos.CENTER_LEFT);
        filterBar.setStyle("-fx-background-color: #F8FAFC; -fx-padding: 10px 12px; -fx-background-radius: 8px; -fx-border-color: #E2E8F0; -fx-border-radius: 8px;");

        dpFrom = new DatePicker(LocalDate.now().withDayOfMonth(1));
        dpTo = new DatePicker(LocalDate.now());

        Button btnThisMonth = new Button("This Month");
        btnThisMonth.getStyleClass().add("btn-subtle");
        btnThisMonth.setOnAction(e -> {
            dpFrom.setValue(LocalDate.now().withDayOfMonth(1));
            dpTo.setValue(LocalDate.now());
            loadFinancialStatements();
        });

        Button btnLastMonth = new Button("Last Month");
        btnLastMonth.getStyleClass().add("btn-subtle");
        btnLastMonth.setOnAction(e -> {
            LocalDate last = LocalDate.now().minusMonths(1);
            dpFrom.setValue(last.withDayOfMonth(1));
            dpTo.setValue(last.withDayOfMonth(last.lengthOfMonth()));
            loadFinancialStatements();
        });

        Button btnThisYear = new Button("This Year");
        btnThisYear.getStyleClass().add("btn-subtle");
        btnThisYear.setOnAction(e -> {
            dpFrom.setValue(LocalDate.now().withDayOfYear(1));
            dpTo.setValue(LocalDate.now());
            loadFinancialStatements();
        });

        Button btnAllTime = new Button("All Time");
        btnAllTime.getStyleClass().add("btn-subtle");
        btnAllTime.setOnAction(e -> {
            dpFrom.setValue(LocalDate.of(2020, 1, 1));
            dpTo.setValue(LocalDate.now());
            loadFinancialStatements();
        });

        Button btnLoadPl = new Button("Refresh P&L");
        btnLoadPl.getStyleClass().add("btn-primary");
        btnLoadPl.setOnAction(e -> loadFinancialStatements());

        filterBar.getChildren().addAll(
                new Label("From:"), dpFrom, new Label("To:"), dpTo,
                btnThisMonth, btnLastMonth, btnThisYear, btnAllTime, btnLoadPl);

        Label lblHead = new Label("TRADING AND PROFIT & LOSS STATEMENT");
        lblHead.setStyle("-fx-font-size: 15px; -fx-font-weight: bold; -fx-text-fill: #0F172A;");

        GridPane grid = new GridPane();
        grid.setHgap(24); grid.setVgap(12);

        grid.add(new Label("Gross Revenue / Sales Income:"), 0, 0);
        lblPlRevenue = new Label("₹ 0.00"); lblPlRevenue.setStyle("-fx-font-size: 15px; -fx-font-weight: bold;"); grid.add(lblPlRevenue, 1, 0);

        grid.add(new Label("Less: Cost of Goods Sold (COGS):"), 0, 1);
        lblPlCogs = new Label("- ₹ 0.00"); lblPlCogs.setStyle("-fx-font-size: 15px; -fx-text-fill: #DC2626;"); grid.add(lblPlCogs, 1, 1);

        grid.add(new Separator(), 0, 2, 2, 1);

        grid.add(new Label("GROSS PROFIT:"), 0, 3);
        lblPlGrossProfit = new Label("₹ 0.00"); lblPlGrossProfit.setStyle("-fx-font-size: 16px; -fx-font-weight: bold; -fx-text-fill: #16A34A;");
        lblPlGrossMargin = new Label("(Gross Margin: 0.0%)"); lblPlGrossMargin.setStyle("-fx-font-size: 12px; -fx-text-fill: #64748B;");
        HBox grossBox = new HBox(10, lblPlGrossProfit, lblPlGrossMargin); grossBox.setAlignment(Pos.CENTER_LEFT);
        grid.add(grossBox, 1, 3);

        grid.add(new Label("Less: Total Operating Expenses:"), 0, 4);
        lblPlTotalExp = new Label("- ₹ 0.00"); lblPlTotalExp.setStyle("-fx-font-size: 15px; -fx-text-fill: #DC2626;"); grid.add(lblPlTotalExp, 1, 4);

        grid.add(new Separator(), 0, 5, 2, 1);

        grid.add(new Label("NET OPERATING PROFIT:"), 0, 6);
        lblPlNetProfit = new Label("₹ 0.00"); lblPlNetProfit.setStyle("-fx-font-size: 22px; -fx-font-weight: bold; -fx-text-fill: #2563EB;");
        lblPlNetMargin = new Label("(Net Margin: 0.0%)"); lblPlNetMargin.setStyle("-fx-font-size: 13px; -fx-font-weight: bold; -fx-text-fill: #2563EB;");
        HBox netBox = new HBox(12, lblPlNetProfit, lblPlNetMargin); netBox.setAlignment(Pos.CENTER_LEFT);
        grid.add(netBox, 1, 6);

        Label lblExpBreak = new Label("OPERATING EXPENSES BREAKDOWN");
        lblExpBreak.setStyle("-fx-font-size: 13px; -fx-font-weight: 800; -fx-text-fill: #334155;");

        tablePlExpenses = new TableView<>();
        tablePlExpenses.setPrefHeight(200);
        tablePlExpenses.setPlaceholder(new Label("No operating expenses recorded in the selected period."));
        tablePlExpenses.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_ALL_COLUMNS);

        TableColumn<ExpenseRow, String> colExpCat = new TableColumn<>("Expense Category");
        colExpCat.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().getCategory()));
        TableColumn<ExpenseRow, String> colExpAmt = new TableColumn<>("Amount (₹)");
        colExpAmt.setCellValueFactory(c -> new SimpleStringProperty(FormatUtils.formatCurrency(c.getValue().getAmount())));
        colExpAmt.setStyle("-fx-alignment: CENTER-RIGHT; -fx-font-weight: 700;");
        TableColumn<ExpenseRow, String> colExpPct = new TableColumn<>("Share (%)");
        colExpPct.setCellValueFactory(c -> new SimpleStringProperty(String.format("%.1f%%", c.getValue().getPercentage())));
        colExpPct.setStyle("-fx-alignment: CENTER-RIGHT;");
        tablePlExpenses.getColumns().addAll(List.of(colExpCat, colExpAmt, colExpPct));

        box.getChildren().addAll(filterBar, lblHead, new Separator(), grid, new Separator(), lblExpBreak, tablePlExpenses);
        ScrollPane sp = new ScrollPane(box);
        sp.setFitToWidth(true);
        sp.getStyleClass().add("hidden-scroll");
        return sp;
    }

    // --- TAB 5: BALANCE SHEET POSITION (EDITABLE) ---
    private Node buildBalanceSheetView() {
        VBox wrapper = new VBox(12);
        wrapper.setPadding(new Insets(15));

        HBox topRow = new HBox(10);
        topRow.setAlignment(Pos.CENTER_LEFT);
        Label lblNote = new Label("Edit Cash in Hand, Bank Balance, Other Assets/Liabilities, or override live Receivables/Stock/Payables below. Click Save to store permanently.");
        lblNote.setWrapText(true);
        lblNote.setStyle("-fx-font-size: 12px; -fx-text-fill: #64748B;");
        Region sp = new Region();
        HBox.setHgrow(sp, Priority.ALWAYS);

        Button btnSaveBs = new Button("Save Balance Sheet");
        btnSaveBs.getStyleClass().add("btn-success");
        btnSaveBs.setOnAction(e -> saveBalanceSheetChanges());

        Button btnResetAuto = new Button("Reset Auto Overrides");
        btnResetAuto.getStyleClass().add("btn-subtle");
        btnResetAuto.setOnAction(e -> {
            if (txtBsRecOverride != null) txtBsRecOverride.clear();
            if (txtBsStockOverride != null) txtBsStockOverride.clear();
            if (txtBsPayOverride != null) txtBsPayOverride.clear();
            saveBalanceSheetChanges();
        });

        Button btnRefreshBs = new Button("Refresh");
        btnRefreshBs.getStyleClass().add("btn-primary");
        btnRefreshBs.setOnAction(e -> loadFinancialStatements());
        topRow.getChildren().addAll(lblNote, sp, btnResetAuto, btnSaveBs, btnRefreshBs);

        HBox mainBox = new HBox(20);

        VBox assetsBox = new VBox(12);
        assetsBox.setPadding(new Insets(15));
        assetsBox.setStyle("-fx-background-color: #FFFFFF; -fx-background-radius: 8px; -fx-border-color: #CBD5E1;");
        HBox.setHgrow(assetsBox, Priority.ALWAYS);

        Label lblAssetsHead = new Label("CURRENT & LIQUID ASSETS (EDITABLE)");
        lblAssetsHead.setStyle("-fx-font-size: 14px; -fx-font-weight: bold; -fx-text-fill: #16A34A;");

        cmbBsCashMode = new ComboBox<>();
        cmbBsCashMode.getItems().addAll("Opening Cash + Today's Cashflow", "Exact Cash Amount Only");
        cmbBsCashMode.setPrefWidth(220);

        txtBsCash = new TextField("0.00"); txtBsCash.setPrefWidth(130);
        txtBsBank = new TextField("0.00"); txtBsBank.setPrefWidth(130);
        txtBsRecOverride = new TextField(); txtBsRecOverride.setPromptText("Auto (Live)"); txtBsRecOverride.setPrefWidth(130);
        txtBsStockOverride = new TextField(); txtBsStockOverride.setPromptText("Auto (Live)"); txtBsStockOverride.setPrefWidth(130);
        txtBsOtherAssetsLabel = new TextField("Shop Equipment, Furniture & Deposits"); txtBsOtherAssetsLabel.setPrefWidth(220);
        txtBsOtherAssetsAmt = new TextField("0.00"); txtBsOtherAssetsAmt.setPrefWidth(130);

        GridPane gridA = new GridPane(); gridA.setHgap(12); gridA.setVgap(10);
        gridA.add(new Label("Cash Mode:"), 0, 0); gridA.add(cmbBsCashMode, 1, 0, 2, 1);
        gridA.add(new Label("1. Cash in Hand (Base/Exact):"), 0, 1); gridA.add(txtBsCash, 1, 1); lblBsCash = new Label("₹ 0.00"); lblBsCash.setStyle("-fx-font-weight: bold;"); gridA.add(lblBsCash, 2, 1);
        gridA.add(new Label("2. Bank Account Balance:"), 0, 2); gridA.add(txtBsBank, 1, 2); lblBsBank = new Label("₹ 0.00"); lblBsBank.setStyle("-fx-font-weight: bold;"); gridA.add(lblBsBank, 2, 2);
        gridA.add(new Label("3. Customer Receivables:"), 0, 3); gridA.add(txtBsRecOverride, 1, 3); lblBsRec = new Label("₹ 0.00"); lblBsRec.setStyle("-fx-font-weight: bold; -fx-text-fill: #2563EB;"); gridA.add(lblBsRec, 2, 3);
        gridA.add(new Label("4. Stock Valuation:"), 0, 4); gridA.add(txtBsStockOverride, 1, 4); lblBsStock = new Label("₹ 0.00"); lblBsStock.setStyle("-fx-font-weight: bold; -fx-text-fill: #059669;"); gridA.add(lblBsStock, 2, 4);
        gridA.add(new Label("5. Other Assets:"), 0, 5); gridA.add(txtBsOtherAssetsLabel, 1, 5); gridA.add(txtBsOtherAssetsAmt, 2, 5);
        gridA.add(new Separator(), 0, 6, 3, 1);
        gridA.add(new Label("TOTAL ASSETS:"), 0, 7); lblBsTotalAssets = new Label("₹ 0.00"); lblBsTotalAssets.setStyle("-fx-font-size: 16px; -fx-font-weight: bold; -fx-text-fill: #16A34A;"); gridA.add(lblBsTotalAssets, 2, 7);

        assetsBox.getChildren().addAll(lblAssetsHead, new Separator(), gridA);

        VBox liabBox = new VBox(12);
        liabBox.setPadding(new Insets(15));
        liabBox.setStyle("-fx-background-color: #FFFFFF; -fx-background-radius: 8px; -fx-border-color: #CBD5E1;");
        HBox.setHgrow(liabBox, Priority.ALWAYS);

        Label lblLiabHead = new Label("LIABILITIES & WORKING CAPITAL (EDITABLE)");
        lblLiabHead.setStyle("-fx-font-size: 14px; -fx-font-weight: bold; -fx-text-fill: #DC2626;");

        txtBsPayOverride = new TextField(); txtBsPayOverride.setPromptText("Auto (Live)"); txtBsPayOverride.setPrefWidth(130);
        txtBsOtherLiabLabel = new TextField("Loans & Other Payables"); txtBsOtherLiabLabel.setPrefWidth(220);
        txtBsOtherLiabAmt = new TextField("0.00"); txtBsOtherLiabAmt.setPrefWidth(130);

        GridPane gridL = new GridPane(); gridL.setHgap(12); gridL.setVgap(10);
        gridL.add(new Label("1. Supplier Dues Payable:"), 0, 0); gridL.add(txtBsPayOverride, 1, 0); lblBsPayable = new Label("₹ 0.00"); lblBsPayable.setStyle("-fx-font-weight: bold; -fx-text-fill: #DC2626;"); gridL.add(lblBsPayable, 2, 0);
        gridL.add(new Label("2. Other Liabilities:"), 0, 1); gridL.add(txtBsOtherLiabLabel, 1, 1); gridL.add(txtBsOtherLiabAmt, 2, 1);
        gridL.add(new Separator(), 0, 2, 3, 1);
        gridL.add(new Label("TOTAL LIABILITIES:"), 0, 3); lblBsTotalLiabilities = new Label("₹ 0.00"); lblBsTotalLiabilities.setStyle("-fx-font-size: 16px; -fx-font-weight: bold; -fx-text-fill: #DC2626;"); gridL.add(lblBsTotalLiabilities, 2, 3);
        gridL.add(new Separator(), 0, 4, 3, 1);
        gridL.add(new Label("NET WORKING CAPITAL:"), 0, 5); lblBsWorkingCapital = new Label("₹ 0.00"); lblBsWorkingCapital.setStyle("-fx-font-size: 20px; -fx-font-weight: bold; -fx-text-fill: #2563EB;"); gridL.add(lblBsWorkingCapital, 2, 5);

        liabBox.getChildren().addAll(lblLiabHead, new Separator(), gridL);

        mainBox.getChildren().addAll(assetsBox, liabBox);
        wrapper.getChildren().addAll(topRow, mainBox);
        return wrapper;
    }

    private void saveBalanceSheetChanges() {
        BalanceSheetConfig cfg = new BalanceSheetConfig();
        cfg.setCashMode(cmbBsCashMode != null && cmbBsCashMode.getSelectionModel().getSelectedIndex() == 1
                ? "EXACT" : "AUTO_PLUS_TODAY");
        cfg.setCashInHand(parseOptionalNumber(txtBsCash.getText(), 0.0));
        cfg.setBankBalance(parseOptionalNumber(txtBsBank.getText(), 0.0));
        cfg.setOtherAssetsLabel(txtBsOtherAssetsLabel.getText() == null ? "Other Assets" : txtBsOtherAssetsLabel.getText().trim());
        cfg.setOtherAssetsAmount(parseOptionalNumber(txtBsOtherAssetsAmt.getText(), 0.0));
        cfg.setOtherLiabilitiesLabel(txtBsOtherLiabLabel.getText() == null ? "Other Liabilities" : txtBsOtherLiabLabel.getText().trim());
        cfg.setOtherLiabilitiesAmount(parseOptionalNumber(txtBsOtherLiabAmt.getText(), 0.0));
        cfg.setReceivablesOverride(parseOverrideNumber(txtBsRecOverride.getText()));
        cfg.setStockOverride(parseOverrideNumber(txtBsStockOverride.getText()));
        cfg.setPayablesOverride(parseOverrideNumber(txtBsPayOverride.getText()));

        if (reportRepository.saveBalanceSheetConfig(cfg)) {
            loadFinancialStatements();
            AlertUtils.showSuccess("Saved", "Balance Sheet values saved permanently.");
        } else {
            AlertUtils.showError("Save Failed", "Could not save Balance Sheet settings.");
        }
    }

    private static double parseOptionalNumber(String text, double fallback) {
        if (text == null || text.isBlank()) return fallback;
        try { return Math.max(0.0, Double.parseDouble(text.trim().replace(",", ""))); } catch (Exception e) { return fallback; }
    }

    private static double parseOverrideNumber(String text) {
        if (text == null || text.isBlank()) return -1.0;
        try { return Math.max(0.0, Double.parseDouble(text.trim().replace(",", ""))); } catch (Exception e) { return -1.0; }
    }

    private void loadFinancialStatements() {
        LocalDate from = (dpFrom != null && dpFrom.getValue() != null) ? dpFrom.getValue() : LocalDate.now().withDayOfMonth(1);
        LocalDate to = (dpTo != null && dpTo.getValue() != null) ? dpTo.getValue() : LocalDate.now();
        if (from.isAfter(to)) {
            LocalDate tmp = from;
            from = to;
            to = tmp;
        }

        FinancialSummary fs = reportRepository.getFinancialSummary(from.toString(), to.toString());

        if (lblPlRevenue != null) lblPlRevenue.setText(FormatUtils.formatCurrency(fs.getGrossSales()));
        if (lblPlCogs != null) lblPlCogs.setText("- " + FormatUtils.formatCurrency(fs.getCogs()));
        if (lblPlGrossProfit != null) {
            lblPlGrossProfit.setText(FormatUtils.formatCurrency(fs.getGrossProfit()));
            lblPlGrossProfit.setStyle(fs.getGrossProfit() >= 0
                    ? "-fx-font-size: 16px; -fx-font-weight: bold; -fx-text-fill: #16A34A;"
                    : "-fx-font-size: 16px; -fx-font-weight: bold; -fx-text-fill: #DC2626;");
        }
        if (lblPlGrossMargin != null) lblPlGrossMargin.setText(String.format("(Gross Margin: %.1f%%)", fs.getGrossProfitMargin()));
        if (lblPlTotalExp != null) lblPlTotalExp.setText("- " + FormatUtils.formatCurrency(fs.getTotalExpenses()));
        if (lblPlNetProfit != null) {
            lblPlNetProfit.setText(FormatUtils.formatCurrency(fs.getNetProfit()));
            lblPlNetProfit.setStyle(fs.getNetProfit() >= 0
                    ? "-fx-font-size: 22px; -fx-font-weight: bold; -fx-text-fill: #16A34A;"
                    : "-fx-font-size: 22px; -fx-font-weight: bold; -fx-text-fill: #DC2626;");
        }
        if (lblPlNetMargin != null) {
            lblPlNetMargin.setText(String.format("(Net Margin: %.1f%%)", fs.getNetProfitMargin()));
            lblPlNetMargin.setStyle(fs.getNetProfit() >= 0
                    ? "-fx-font-size: 13px; -fx-font-weight: bold; -fx-text-fill: #16A34A;"
                    : "-fx-font-size: 13px; -fx-font-weight: bold; -fx-text-fill: #DC2626;");
        }
        if (tablePlExpenses != null) {
            tablePlExpenses.getItems().setAll(fs.getExpenseRows());
        }

        double totalAssets = fs.getCashInHand() + fs.getBankBalance() + fs.getCustomerReceivables() + fs.getStockValuation() + fs.getOtherAssetsAmount();
        double totalLiab = fs.getSupplierPayables() + fs.getOtherLiabilitiesAmount();
        double workingCapital = totalAssets - totalLiab;

        BalanceSheetConfig cfg = reportRepository.getBalanceSheetConfig();
        if (cmbBsCashMode != null) cmbBsCashMode.getSelectionModel().select("EXACT".equalsIgnoreCase(cfg.getCashMode()) ? 1 : 0);
        if (txtBsCash != null) txtBsCash.setText(String.format("%.2f", cfg.getCashInHand()));
        if (txtBsBank != null) txtBsBank.setText(String.format("%.2f", cfg.getBankBalance()));
        if (txtBsOtherAssetsLabel != null) txtBsOtherAssetsLabel.setText(cfg.getOtherAssetsLabel());
        if (txtBsOtherAssetsAmt != null) txtBsOtherAssetsAmt.setText(String.format("%.2f", cfg.getOtherAssetsAmount()));
        if (txtBsOtherLiabLabel != null) txtBsOtherLiabLabel.setText(cfg.getOtherLiabilitiesLabel());
        if (txtBsOtherLiabAmt != null) txtBsOtherLiabAmt.setText(String.format("%.2f", cfg.getOtherLiabilitiesAmount()));
        if (txtBsRecOverride != null) txtBsRecOverride.setText(cfg.getReceivablesOverride() >= 0 ? String.format("%.2f", cfg.getReceivablesOverride()) : "");
        if (txtBsStockOverride != null) txtBsStockOverride.setText(cfg.getStockOverride() >= 0 ? String.format("%.2f", cfg.getStockOverride()) : "");
        if (txtBsPayOverride != null) txtBsPayOverride.setText(cfg.getPayablesOverride() >= 0 ? String.format("%.2f", cfg.getPayablesOverride()) : "");

        if (lblBsCash != null) lblBsCash.setText(FormatUtils.formatCurrency(fs.getCashInHand()));
        if (lblBsBank != null) lblBsBank.setText(FormatUtils.formatCurrency(fs.getBankBalance()));
        if (lblBsRec != null) lblBsRec.setText(FormatUtils.formatCurrency(fs.getCustomerReceivables()));
        if (lblBsStock != null) lblBsStock.setText(FormatUtils.formatCurrency(fs.getStockValuation()));
        if (lblBsTotalAssets != null) lblBsTotalAssets.setText(FormatUtils.formatCurrency(totalAssets));
        if (lblBsPayable != null) lblBsPayable.setText(FormatUtils.formatCurrency(fs.getSupplierPayables()));
        if (lblBsTotalLiabilities != null) lblBsTotalLiabilities.setText(FormatUtils.formatCurrency(totalLiab));
        if (lblBsWorkingCapital != null) {
            lblBsWorkingCapital.setText(FormatUtils.formatCurrency(workingCapital));
            lblBsWorkingCapital.setStyle(workingCapital >= 0
                    ? "-fx-font-size: 20px; -fx-font-weight: bold; -fx-text-fill: #2563EB;"
                    : "-fx-font-size: 20px; -fx-font-weight: bold; -fx-text-fill: #DC2626;");
        }
    }

    private VBox createKpiCard(String title, Label valueLabel, String bgColor, String borderColor) {
        VBox box = new VBox(4);
        box.setPadding(new Insets(10, 14, 10, 14));
        box.setStyle(String.format("-fx-background-color: %s; -fx-border-color: %s; -fx-border-radius: 8px; -fx-background-radius: 8px;", bgColor, borderColor));
        Label lblT = new Label(title);
        lblT.setStyle(String.format("-fx-font-size: 10px; -fx-font-weight: bold; -fx-text-fill: %s;", borderColor));
        box.getChildren().addAll(lblT, valueLabel);
        return box;
    }
}
