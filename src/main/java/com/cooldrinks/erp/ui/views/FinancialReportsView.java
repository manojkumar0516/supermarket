package com.cooldrinks.erp.ui.views;

import com.cooldrinks.erp.model.FinancialSummary;
import com.cooldrinks.erp.model.FinancialSummary.ExpenseRow;
import com.cooldrinks.erp.repository.ReportRepository;
import com.cooldrinks.erp.repository.ReportRepository.*;
import com.cooldrinks.erp.ui.IconFactory;
import com.cooldrinks.erp.ui.components.*;
import com.cooldrinks.erp.ui.design.DesignTokens;
import com.cooldrinks.erp.utils.AlertUtils;
import com.cooldrinks.erp.utils.ExcelExporter;
import com.cooldrinks.erp.utils.FormatUtils;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.*;
import javafx.scene.layout.*;
import javafx.stage.FileChooser;
import javafx.stage.Window;

import java.io.File;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

public class FinancialReportsView {
    private final ReportRepository reportRepository = new ReportRepository();

    // Daily
    private DatePicker dpDaily;
    private MetricCard cDailySales, cDailyInvoices, cDailyCol, cDailyPur, cDailyExp, cDailyProfit;
    private DataTable<DailyInvoiceRow> dtDailyInvoices;
    private DataTable<DailySalesItemRow> dtDailyItems;

    // Weekly
    private DatePicker dpWeeklyStart;
    private MetricCard cWeekSales, cWeekCol, cWeekProfit;
    private DataTable<WeeklyDayRow> dtWeekly;

    // Monthly
    private ComboBox<Integer> comboMonthlyYear;
    private MetricCard cMonthSales, cMonthExp, cMonthProfit;
    private DataTable<MonthlyReportRow> dtMonthly;

    // Financial Statements
    private DataTable<ExpenseRow> dtPlExpenses;
    private DatePicker dpFrom;
    private DatePicker dpTo;
    private Label lblPlRevenue, lblPlCogs, lblPlGrossProfit, lblPlGrossMargin, lblPlTotalExp, lblPlNetProfit, lblPlNetMargin;
    private Label lblBsCash, lblBsBank, lblBsRec, lblBsStock, lblBsTotalAssets, lblBsPayable, lblBsTotalLiabilities, lblBsWorkingCapital;
    private ComboBox<String> cmbBsCashMode;
    private TextField txtBsCash, txtBsBank, txtBsRecOverride, txtBsStockOverride, txtBsOtherAssetsLabel, txtBsOtherAssetsAmt;
    private TextField txtBsPayOverride, txtBsOtherLiabLabel, txtBsOtherLiabAmt;

    public Node getView() {
        VBox root = new VBox(16);
        root.getStyleClass().add("page-container");

        PageHeader header = new PageHeader(
                "Business Reports & Analytics",
                "Daily invoices, 7-day turnover, monthly statements, Profit & Loss, Balance Sheet, and GST compliance."
        );

        TabPane tabPane = new TabPane();
        tabPane.setTabClosingPolicy(TabPane.TabClosingPolicy.UNAVAILABLE);
        VBox.setVgrow(tabPane, Priority.ALWAYS);

        Tab tabDaily = new Tab("Daily Business Report", buildDailyReportView());
        Tab tabWeekly = new Tab("Weekly Performance", new StackPane(new LoadingState("Loading weekly report...")));
        Tab tabMonthly = new Tab("Monthly Wise Report", new StackPane(new LoadingState("Loading monthly report...")));
        Tab tabPl = new Tab("Profit & Loss (P&L)", new StackPane(new LoadingState("Loading P&L...")));
        Tab tabBs = new Tab("Balance Sheet", new StackPane(new LoadingState("Loading Balance Sheet...")));
        Tab tabGst = new Tab("GST Compliance", new StackPane(new LoadingState("Loading GST Manager...")));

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

        root.getChildren().addAll(header, tabPane);
        return root;
    }

    // --- TAB 1: DAILY ---
    private Node buildDailyReportView() {
        VBox box = new VBox(14);
        box.setPadding(new Insets(12, 0, 0, 0));

        dpDaily = new DatePicker(LocalDate.now());
        Button btnToday = new Button("Today");
        btnToday.getStyleClass().add("btn-subtle");
        btnToday.setOnAction(e -> { dpDaily.setValue(LocalDate.now()); loadDailyData(); });

        Button btnYesterday = new Button("Yesterday");
        btnYesterday.getStyleClass().add("btn-subtle");
        btnYesterday.setOnAction(e -> { dpDaily.setValue(LocalDate.now().minusDays(1)); loadDailyData(); });

        Button btnLoadDaily = new Button("View Report");
        btnLoadDaily.getStyleClass().add("btn-primary");
        btnLoadDaily.setOnAction(e -> loadDailyData());

        Button btnExportDaily = new Button("Export Excel");
        btnExportDaily.setGraphic(IconFactory.createIcon("download", DesignTokens.PRIMARY, 0.68));
        btnExportDaily.getStyleClass().add("btn-primary-outline");
        btnExportDaily.setOnAction(e -> exportDailyReport());

        ActionToolbar filterBar = new ActionToolbar()
                .addLeft(new Label("Date:"), dpDaily, btnLoadDaily, btnToday, btnYesterday)
                .addRight(btnExportDaily);

        cDailySales = new MetricCard("Daily Sales", "₹0.00", "Gross billed", DesignTokens.PRIMARY);
        cDailyInvoices = new MetricCard("Invoices", "0 Bills", "Total generated", DesignTokens.INFO);
        cDailyCol = new MetricCard("Collections", "₹0.00", "Cash & digital", DesignTokens.SUCCESS);
        cDailyPur = new MetricCard("Purchases", "₹0.00", "Stock inward", DesignTokens.WARNING);
        cDailyExp = new MetricCard("Expenses", "₹0.00", "Operating cost", DesignTokens.DANGER);
        cDailyProfit = new MetricCard("Est. Profit", "₹0.00", "Net estimate", DesignTokens.PRIMARY);

        HBox kpiBar = new HBox(10, cDailySales, cDailyInvoices, cDailyCol, cDailyPur, cDailyExp, cDailyProfit);
        for (Node n : kpiBar.getChildren()) HBox.setHgrow(n, Priority.ALWAYS);

        dtDailyInvoices = new DataTable<DailyInvoiceRow>().setEntityName("invoices");
        dtDailyInvoices.setPaginationEnabled(true);
        VBox.setVgrow(dtDailyInvoices, Priority.ALWAYS);
        dtDailyInvoices.getTable().getColumns().addAll(List.of(
                DataTable.twoLineColumn("Invoice & Customer", 190, "receipt",
                        DailyInvoiceRow::getInvoiceNo, DailyInvoiceRow::getCustomerName, null),
                DataTable.badgeColumn("Mode", 85, DailyInvoiceRow::getPaymentType, r -> StatusBadge.Tone.INFO),
                DataTable.currencyColumn("Amount", 105, DailyInvoiceRow::getNetAmount)
        ));
        VBox cardInvoices = new VBox(8, new Label("Daily Sales Invoices"), dtDailyInvoices);
        cardInvoices.getStyleClass().add("table-card");
        ((Label) cardInvoices.getChildren().get(0)).getStyleClass().add("text-section-title");

        dtDailyItems = new DataTable<DailySalesItemRow>().setEntityName("items");
        dtDailyItems.setPaginationEnabled(true);
        VBox.setVgrow(dtDailyItems, Priority.ALWAYS);
        dtDailyItems.getTable().getColumns().addAll(List.of(
                DataTable.twoLineColumn("Product", 190, "cube",
                        DailySalesItemRow::getProductName, DailySalesItemRow::getCategory, null),
                DataTable.textColumn("Qty Sold", 130, DailySalesItemRow::getCaseQtyStr),
                DataTable.currencyColumn("Sales Value", 105, DailySalesItemRow::getTotalValue)
        ));
        VBox cardItems = new VBox(8, new Label("Item-Wise Sales Sold"), dtDailyItems);
        cardItems.getStyleClass().add("table-card");
        ((Label) cardItems.getChildren().get(0)).getStyleClass().add("text-section-title");

        HBox tablesSplit = new HBox(14, cardInvoices, cardItems);
        HBox.setHgrow(cardInvoices, Priority.ALWAYS);
        HBox.setHgrow(cardItems, Priority.ALWAYS);
        VBox.setVgrow(tablesSplit, Priority.ALWAYS);

        box.getChildren().addAll(filterBar, kpiBar, tablesSplit);
        loadDailyData();
        return box;
    }

    private void loadDailyData() {
        String dStr = dpDaily.getValue() != null ? dpDaily.getValue().toString() : LocalDate.now().toString();
        DailyReportSummary r = reportRepository.getDailyReportSummary(dStr);

        cDailySales.setValue(FormatUtils.formatCurrency(r.getTotalSales()));
        cDailyInvoices.setValue(r.getInvoiceCount() + " Bills");
        cDailyCol.setValue(FormatUtils.formatCurrency(r.getTotalCollections()));
        cDailyPur.setValue(FormatUtils.formatCurrency(r.getTotalPurchases()));
        cDailyExp.setValue(FormatUtils.formatCurrency(r.getTotalExpenses()));
        cDailyProfit.setValue(FormatUtils.formatCurrency(r.getNetProfit()));

        dtDailyInvoices.setItems(r.getInvoices());
        if (r.getInvoices().isEmpty()) dtDailyInvoices.setEmpty("receipt", "No Invoices", "No bills created on this date.");
        dtDailyItems.setItems(r.getItemSales());
        if (r.getItemSales().isEmpty()) dtDailyItems.setEmpty("cube", "No Items Sold", "No product sales on this date.");
    }

    private void exportDailyReport() {
        FileChooser chooser = new FileChooser();
        chooser.setTitle("Save Daily Business Report Excel");
        chooser.setInitialFileName("Daily_Report_" + dpDaily.getValue() + ".xlsx");
        chooser.getExtensionFilters().add(new FileChooser.ExtensionFilter("Excel Files", "*.xlsx"));
        Window owner = dtDailyInvoices.getScene() != null ? dtDailyInvoices.getScene().getWindow() : null;
        File file = chooser.showSaveDialog(owner);
        if (file != null) {
            List<String> headers = List.of("Invoice No", "Customer Name", "Net Amount (₹)", "Paid Amount (₹)", "Due Amount (₹)", "Payment Mode", "Created At");
            List<List<Object>> rows = new ArrayList<>();
            for (DailyInvoiceRow inv : dtDailyInvoices.getTable().getItems()) {
                rows.add(List.of(inv.getInvoiceNo(), inv.getCustomerName(), inv.getNetAmount(), inv.getPaidAmount(), inv.getDueAmount(), inv.getPaymentType(), inv.getCreatedAt()));
            }
            if (ExcelExporter.exportToExcel("Daily Invoices", headers, rows, file)) {
                Notification.success("Exported " + file.getName());
            }
        }
    }

    // --- TAB 2: WEEKLY ---
    private Node buildWeeklyReportView() {
        VBox box = new VBox(14);
        box.setPadding(new Insets(12, 0, 0, 0));

        dpWeeklyStart = new DatePicker(LocalDate.now().minusDays(6));
        Button btnCurrentWeek = new Button("Last 7 Days");
        btnCurrentWeek.getStyleClass().add("btn-subtle");
        btnCurrentWeek.setOnAction(e -> { dpWeeklyStart.setValue(LocalDate.now().minusDays(6)); loadWeeklyData(); });

        Button btnLoadWeekly = new Button("View Weekly Report");
        btnLoadWeekly.getStyleClass().add("btn-primary");
        btnLoadWeekly.setOnAction(e -> loadWeeklyData());

        Button btnExportWeekly = new Button("Export Excel");
        btnExportWeekly.setGraphic(IconFactory.createIcon("download", DesignTokens.PRIMARY, 0.68));
        btnExportWeekly.getStyleClass().add("btn-primary-outline");
        btnExportWeekly.setOnAction(e -> exportWeeklyReport());

        ActionToolbar filterBar = new ActionToolbar()
                .addLeft(new Label("Start Date:"), dpWeeklyStart, btnLoadWeekly, btnCurrentWeek)
                .addRight(btnExportWeekly);

        cWeekSales = new MetricCard("7-Day Sales Turnover", "₹0.00", "Total weekly sales", DesignTokens.PRIMARY);
        cWeekCol = new MetricCard("7-Day Collections", "₹0.00", "Cash & digital received", DesignTokens.SUCCESS);
        cWeekProfit = new MetricCard("7-Day Est. Profit", "₹0.00", "Estimated net", DesignTokens.INFO);
        HBox kpiBar = new HBox(14, cWeekSales, cWeekCol, cWeekProfit);
        for (Node n : kpiBar.getChildren()) HBox.setHgrow(n, Priority.ALWAYS);

        dtWeekly = new DataTable<WeeklyDayRow>().setEntityName("days");
        dtWeekly.setPaginationEnabled(false);
        VBox.setVgrow(dtWeekly, Priority.ALWAYS);
        dtWeekly.getTable().getColumns().addAll(List.of(
                DataTable.twoLineColumn("Day", 170, "calendar",
                        WeeklyDayRow::getDayOfWeek, r -> FormatUtils.formatDate(r.getDate()), null),
                DataTable.intColumn("Bills", 75, WeeklyDayRow::getInvoiceCount),
                DataTable.currencyColumn("Sales Turnover", 130, WeeklyDayRow::getSalesTurnover),
                DataTable.currencyColumn("Purchases", 115, WeeklyDayRow::getPurchases),
                DataTable.currencyColumn("Expenses", 115, WeeklyDayRow::getExpenses),
                DataTable.currencyColumn("Collections", 120, WeeklyDayRow::getCollections),
                DataTable.currencyColumn("Est. Net Profit", 130, WeeklyDayRow::getEstProfit)
        ));

        VBox tableCard = new VBox(dtWeekly);
        tableCard.getStyleClass().add("table-card");
        VBox.setVgrow(tableCard, Priority.ALWAYS);

        box.getChildren().addAll(filterBar, kpiBar, tableCard);
        loadWeeklyData();
        return box;
    }

    private void loadWeeklyData() {
        LocalDate start = dpWeeklyStart.getValue() != null ? dpWeeklyStart.getValue() : LocalDate.now().minusDays(6);
        List<WeeklyDayRow> rows = reportRepository.getWeeklyReportRows(start, start.plusDays(6));
        dtWeekly.setItems(rows);

        cWeekSales.setValue(FormatUtils.formatCurrency(rows.stream().mapToDouble(WeeklyDayRow::getSalesTurnover).sum()));
        cWeekCol.setValue(FormatUtils.formatCurrency(rows.stream().mapToDouble(WeeklyDayRow::getCollections).sum()));
        cWeekProfit.setValue(FormatUtils.formatCurrency(rows.stream().mapToDouble(WeeklyDayRow::getEstProfit).sum()));
    }

    private void exportWeeklyReport() {
        FileChooser chooser = new FileChooser();
        chooser.setTitle("Save Weekly Performance Excel Report");
        chooser.setInitialFileName("Weekly_Report_" + dpWeeklyStart.getValue() + ".xlsx");
        chooser.getExtensionFilters().add(new FileChooser.ExtensionFilter("Excel Files", "*.xlsx"));
        Window owner = dtWeekly.getScene() != null ? dtWeekly.getScene().getWindow() : null;
        File file = chooser.showSaveDialog(owner);
        if (file != null) {
            List<String> headers = List.of("Date", "Day of Week", "Invoices Count", "Sales Turnover (₹)", "Purchases (₹)", "Expenses (₹)", "Collections (₹)", "Est Net Profit (₹)");
            List<List<Object>> rows = new ArrayList<>();
            for (WeeklyDayRow r : dtWeekly.getTable().getItems()) {
                rows.add(List.of(r.getDate(), r.getDayOfWeek(), r.getInvoiceCount(), r.getSalesTurnover(), r.getPurchases(), r.getExpenses(), r.getCollections(), r.getEstProfit()));
            }
            if (ExcelExporter.exportToExcel("Weekly Report", headers, rows, file)) {
                Notification.success("Exported " + file.getName());
            }
        }
    }

    // --- TAB 3: MONTHLY ---
    private Node buildMonthlyReportView() {
        VBox box = new VBox(14);
        box.setPadding(new Insets(12, 0, 0, 0));

        comboMonthlyYear = new ComboBox<>();
        int curYear = LocalDate.now().getYear();
        comboMonthlyYear.getItems().addAll(curYear - 1, curYear, curYear + 1);
        comboMonthlyYear.setValue(curYear);

        Button btnLoadMonthly = new Button("View Monthly Report");
        btnLoadMonthly.getStyleClass().add("btn-primary");
        btnLoadMonthly.setOnAction(e -> loadMonthlyData());

        Button btnExportMonthly = new Button("Export Excel");
        btnExportMonthly.setGraphic(IconFactory.createIcon("download", DesignTokens.PRIMARY, 0.68));
        btnExportMonthly.getStyleClass().add("btn-primary-outline");
        btnExportMonthly.setOnAction(e -> exportMonthlyReport());

        ActionToolbar filterBar = new ActionToolbar()
                .addLeft(new Label("Financial Year:"), comboMonthlyYear, btnLoadMonthly)
                .addRight(btnExportMonthly);

        cMonthSales = new MetricCard("Annual Sales Revenue", "₹0.00", "Selected financial year", DesignTokens.PRIMARY);
        cMonthExp = new MetricCard("Annual Expenses", "₹0.00", "Operating expenses", DesignTokens.DANGER);
        cMonthProfit = new MetricCard("Annual Net Profit", "₹0.00", "After COGS & expenses", DesignTokens.SUCCESS);
        HBox kpiBar = new HBox(14, cMonthSales, cMonthExp, cMonthProfit);
        for (Node n : kpiBar.getChildren()) HBox.setHgrow(n, Priority.ALWAYS);

        dtMonthly = new DataTable<MonthlyReportRow>().setEntityName("months");
        dtMonthly.setPaginationEnabled(false);
        VBox.setVgrow(dtMonthly, Priority.ALWAYS);
        dtMonthly.getTable().getColumns().addAll(List.of(
                DataTable.twoLineColumn("Month", 150, "calendar",
                        MonthlyReportRow::getMonthName, r -> r.getInvoiceCount() + " invoices", null),
                DataTable.currencyColumn("Sales Turnover", 130, MonthlyReportRow::getSalesTurnover),
                DataTable.currencyColumn("COGS", 110, MonthlyReportRow::getCogs),
                DataTable.currencyColumn("Gross Profit", 120, MonthlyReportRow::getGrossProfit),
                DataTable.currencyColumn("Expenses", 110, MonthlyReportRow::getExpenses),
                DataTable.currencyColumn("Net Profit", 125, MonthlyReportRow::getNetProfit),
                DataTable.currencyColumn("Collections", 120, MonthlyReportRow::getCollections)
        ));

        VBox tableCard = new VBox(dtMonthly);
        tableCard.getStyleClass().add("table-card");
        VBox.setVgrow(tableCard, Priority.ALWAYS);

        box.getChildren().addAll(filterBar, kpiBar, tableCard);
        loadMonthlyData();
        return box;
    }

    private void loadMonthlyData() {
        int yr = comboMonthlyYear.getValue() != null ? comboMonthlyYear.getValue() : LocalDate.now().getYear();
        List<MonthlyReportRow> rows = reportRepository.getMonthlyReportRows(yr);
        dtMonthly.setItems(rows);

        cMonthSales.setValue(FormatUtils.formatCurrency(rows.stream().mapToDouble(MonthlyReportRow::getSalesTurnover).sum()));
        cMonthExp.setValue(FormatUtils.formatCurrency(rows.stream().mapToDouble(MonthlyReportRow::getExpenses).sum()));
        cMonthProfit.setValue(FormatUtils.formatCurrency(rows.stream().mapToDouble(MonthlyReportRow::getNetProfit).sum()));
    }

    private void exportMonthlyReport() {
        FileChooser chooser = new FileChooser();
        chooser.setTitle("Save Monthly Wise Performance Excel Report");
        chooser.setInitialFileName("Monthly_Report_" + comboMonthlyYear.getValue() + ".xlsx");
        chooser.getExtensionFilters().add(new FileChooser.ExtensionFilter("Excel Files", "*.xlsx"));
        Window owner = dtMonthly.getScene() != null ? dtMonthly.getScene().getWindow() : null;
        File file = chooser.showSaveDialog(owner);
        if (file != null) {
            List<String> headers = List.of("Month Name", "Invoices Count", "Sales Turnover (₹)", "COGS (₹)", "Gross Profit (₹)", "Expenses (₹)", "Net Profit (₹)", "Collections (₹)");
            List<List<Object>> rows = new ArrayList<>();
            for (MonthlyReportRow r : dtMonthly.getTable().getItems()) {
                rows.add(List.of(r.getMonthName(), r.getInvoiceCount(), r.getSalesTurnover(), r.getCogs(), r.getGrossProfit(), r.getExpenses(), r.getNetProfit(), r.getCollections()));
            }
            if (ExcelExporter.exportToExcel("Monthly Report", headers, rows, file)) {
                Notification.success("Exported " + file.getName());
            }
        }
    }

    // --- TAB 4: P&L ---
    private Node buildPlStatementView() {
        dpFrom = new DatePicker(LocalDate.now().withDayOfMonth(1));
        dpTo = new DatePicker(LocalDate.now());

        Button btnThisMonth = new Button("This Month");
        btnThisMonth.getStyleClass().add("btn-subtle");
        btnThisMonth.setOnAction(e -> { dpFrom.setValue(LocalDate.now().withDayOfMonth(1)); dpTo.setValue(LocalDate.now()); loadFinancialStatements(); });

        Button btnLastMonth = new Button("Last Month");
        btnLastMonth.getStyleClass().add("btn-subtle");
        btnLastMonth.setOnAction(e -> { LocalDate l = LocalDate.now().minusMonths(1); dpFrom.setValue(l.withDayOfMonth(1)); dpTo.setValue(l.withDayOfMonth(l.lengthOfMonth())); loadFinancialStatements(); });

        Button btnThisYear = new Button("This Year");
        btnThisYear.getStyleClass().add("btn-subtle");
        btnThisYear.setOnAction(e -> { dpFrom.setValue(LocalDate.now().withDayOfYear(1)); dpTo.setValue(LocalDate.now()); loadFinancialStatements(); });

        Button btnAllTime = new Button("All Time");
        btnAllTime.getStyleClass().add("btn-subtle");
        btnAllTime.setOnAction(e -> { dpFrom.setValue(LocalDate.of(2020, 1, 1)); dpTo.setValue(LocalDate.now()); loadFinancialStatements(); });

        Button btnLoadPl = new Button("Refresh P&L");
        btnLoadPl.getStyleClass().add("btn-primary");
        btnLoadPl.setOnAction(e -> loadFinancialStatements());

        ActionToolbar filterBar = new ActionToolbar()
                .addLeft(new Label("From:"), dpFrom, new Label("To:"), dpTo, btnThisMonth, btnLastMonth, btnThisYear, btnAllTime)
                .addRight(btnLoadPl);

        lblPlRevenue = new Label("₹0.00");
        lblPlRevenue.setStyle("-fx-font-size: 16px; -fx-font-weight: 700;");
        lblPlCogs = new Label("- ₹0.00");
        lblPlCogs.setStyle("-fx-font-size: 16px; -fx-text-fill: " + DesignTokens.DANGER + ";");
        lblPlGrossProfit = new Label("₹0.00");
        lblPlGrossProfit.setStyle("-fx-font-size: 17px; -fx-font-weight: 800; -fx-text-fill: " + DesignTokens.SUCCESS + ";");
        lblPlGrossMargin = new Label("(Gross Margin: 0.0%)");
        lblPlGrossMargin.getStyleClass().add("text-caption");
        lblPlTotalExp = new Label("- ₹0.00");
        lblPlTotalExp.setStyle("-fx-font-size: 16px; -fx-text-fill: " + DesignTokens.DANGER + ";");
        lblPlNetProfit = new Label("₹0.00");
        lblPlNetProfit.setStyle("-fx-font-size: 24px; -fx-font-weight: 900; -fx-text-fill: " + DesignTokens.PRIMARY + ";");
        lblPlNetMargin = new Label("(Net Margin: 0.0%)");
        lblPlNetMargin.setStyle("-fx-font-size: 13px; -fx-font-weight: 700; -fx-text-fill: " + DesignTokens.PRIMARY + ";");

        FormSection plCard = new FormSection("Trading & Profit & Loss Statement", "Accrual & margin summary for selected period.", 2);
        plCard.add(new Label("Gross Revenue / Sales Income:"), 0, 0).add(lblPlRevenue, 1, 0)
              .add(new Label("Less: Cost of Goods Sold (COGS):"), 0, 1).add(lblPlCogs, 1, 1)
              .add(new Label("Gross Profit:"), 0, 2).add(new HBox(10, lblPlGrossProfit, lblPlGrossMargin), 1, 2)
              .add(new Label("Less: Total Operating Expenses:"), 0, 3).add(lblPlTotalExp, 1, 3)
              .add(new Label("Net Operating Profit:"), 0, 4).add(new HBox(12, lblPlNetProfit, lblPlNetMargin), 1, 4);

        dtPlExpenses = new DataTable<ExpenseRow>().setEntityName("expense categories");
        dtPlExpenses.setPaginationEnabled(false);
        dtPlExpenses.setPrefHeight(220);
        dtPlExpenses.getTable().getColumns().addAll(List.of(
                DataTable.textColumn("Expense Category", 220, ExpenseRow::getCategory),
                DataTable.currencyColumn("Amount", 120, ExpenseRow::getAmount),
                DataTable.textColumn("Share (%)", 100, c -> String.format("%.1f%%", c.getPercentage()))
        ));

        VBox expCard = new VBox(10, new Label("Operating Expenses Breakdown"), dtPlExpenses);
        ((Label) expCard.getChildren().get(0)).getStyleClass().add("text-section-title");
        expCard.getStyleClass().add("table-card");

        VBox box = new VBox(14, filterBar, plCard, expCard);
        box.setPadding(new Insets(12, 0, 0, 0));
        ScrollPane sp = new ScrollPane(box);
        sp.setFitToWidth(true);
        sp.setStyle("-fx-background-color: transparent; -fx-background: transparent;");
        return sp;
    }

    // --- TAB 5: BALANCE SHEET ---
    private Node buildBalanceSheetView() {
        Button btnResetAuto = new Button("Reset Auto Overrides");
        btnResetAuto.getStyleClass().add("btn-subtle");
        btnResetAuto.setOnAction(e -> {
            if (txtBsRecOverride != null) txtBsRecOverride.clear();
            if (txtBsStockOverride != null) txtBsStockOverride.clear();
            if (txtBsPayOverride != null) txtBsPayOverride.clear();
            saveBalanceSheetChanges();
        });

        Button btnSaveBs = new Button("Save Balance Sheet");
        btnSaveBs.setGraphic(IconFactory.createIcon("check", "#FFFFFF", 0.70));
        btnSaveBs.getStyleClass().add("btn-primary");
        btnSaveBs.setOnAction(e -> saveBalanceSheetChanges());

        Button btnRefreshBs = new Button("Refresh");
        btnRefreshBs.getStyleClass().add("btn-subtle");
        btnRefreshBs.setOnAction(e -> loadFinancialStatements());

        ActionToolbar topRow = new ActionToolbar()
                .addLeft(new Label("Edit Cash in Hand, Bank Balance, or override live Receivables / Stock / Payables."))
                .addRight(btnResetAuto, btnRefreshBs, btnSaveBs);

        cmbBsCashMode = new ComboBox<>();
        cmbBsCashMode.getItems().addAll("Opening Cash + Today's Cashflow", "Exact Cash Amount Only");
        cmbBsCashMode.setMaxWidth(Double.MAX_VALUE);

        txtBsCash = new TextField("0.00");
        txtBsBank = new TextField("0.00");
        txtBsRecOverride = new TextField(); txtBsRecOverride.setPromptText("Auto (Live)");
        txtBsStockOverride = new TextField(); txtBsStockOverride.setPromptText("Auto (Live)");
        txtBsOtherAssetsLabel = new TextField("Shop Equipment, Furniture & Deposits");
        txtBsOtherAssetsAmt = new TextField("0.00");

        lblBsCash = new Label("₹0.00"); lblBsCash.setStyle("-fx-font-weight: 700;");
        lblBsBank = new Label("₹0.00"); lblBsBank.setStyle("-fx-font-weight: 700;");
        lblBsRec = new Label("₹0.00"); lblBsRec.setStyle("-fx-font-weight: 700; -fx-text-fill: " + DesignTokens.PRIMARY + ";");
        lblBsStock = new Label("₹0.00"); lblBsStock.setStyle("-fx-font-weight: 700; -fx-text-fill: " + DesignTokens.SUCCESS + ";");
        lblBsTotalAssets = new Label("₹0.00"); lblBsTotalAssets.setStyle("-fx-font-size: 16px; -fx-font-weight: 800; -fx-text-fill: " + DesignTokens.SUCCESS + ";");

        FormSection assetsBox = new FormSection("Current & Liquid Assets (Editable)", null, 3);
        assetsBox.add(new Label("Cash Mode"), 0, 0).add(cmbBsCashMode, 1, 0, 2, 1)
                 .add(new Label("1. Cash in Hand"), 0, 1).add(txtBsCash, 1, 1).add(lblBsCash, 2, 1)
                 .add(new Label("2. Bank Balance"), 0, 2).add(txtBsBank, 1, 2).add(lblBsBank, 2, 2)
                 .add(new Label("3. Receivables"), 0, 3).add(txtBsRecOverride, 1, 3).add(lblBsRec, 2, 3)
                 .add(new Label("4. Stock Value"), 0, 4).add(txtBsStockOverride, 1, 4).add(lblBsStock, 2, 4)
                 .add(new Label("5. Other Assets"), 0, 5).add(txtBsOtherAssetsLabel, 1, 5).add(txtBsOtherAssetsAmt, 2, 5)
                 .add(new Label("TOTAL ASSETS"), 0, 6).add(lblBsTotalAssets, 2, 6);
        HBox.setHgrow(assetsBox, Priority.ALWAYS);

        txtBsPayOverride = new TextField(); txtBsPayOverride.setPromptText("Auto (Live)");
        txtBsOtherLiabLabel = new TextField("Loans & Other Payables");
        txtBsOtherLiabAmt = new TextField("0.00");

        lblBsPayable = new Label("₹0.00"); lblBsPayable.setStyle("-fx-font-weight: 700; -fx-text-fill: " + DesignTokens.DANGER + ";");
        lblBsTotalLiabilities = new Label("₹0.00"); lblBsTotalLiabilities.setStyle("-fx-font-size: 16px; -fx-font-weight: 800; -fx-text-fill: " + DesignTokens.DANGER + ";");
        lblBsWorkingCapital = new Label("₹0.00"); lblBsWorkingCapital.setStyle("-fx-font-size: 20px; -fx-font-weight: 900; -fx-text-fill: " + DesignTokens.PRIMARY + ";");

        FormSection liabBox = new FormSection("Liabilities & Working Capital", null, 3);
        liabBox.add(new Label("1. Supplier Payables"), 0, 0).add(txtBsPayOverride, 1, 0).add(lblBsPayable, 2, 0)
               .add(new Label("2. Other Liabilities"), 0, 1).add(txtBsOtherLiabLabel, 1, 1).add(txtBsOtherLiabAmt, 2, 1)
               .add(new Label("TOTAL LIABILITIES"), 0, 2).add(lblBsTotalLiabilities, 2, 2)
               .add(new Label("NET WORKING CAPITAL"), 0, 3).add(lblBsWorkingCapital, 2, 3);
        HBox.setHgrow(liabBox, Priority.ALWAYS);

        HBox mainBox = new HBox(16, assetsBox, liabBox);
        VBox wrapper = new VBox(14, topRow, mainBox);
        wrapper.setPadding(new Insets(12, 0, 0, 0));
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
            Notification.success("Balance Sheet values saved.");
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
        if (from.isAfter(to)) { LocalDate tmp = from; from = to; to = tmp; }

        FinancialSummary fs = reportRepository.getFinancialSummary(from.toString(), to.toString());

        if (lblPlRevenue != null) lblPlRevenue.setText(FormatUtils.formatCurrency(fs.getGrossSales()));
        if (lblPlCogs != null) lblPlCogs.setText("- " + FormatUtils.formatCurrency(fs.getCogs()));
        if (lblPlGrossProfit != null) {
            lblPlGrossProfit.setText(FormatUtils.formatCurrency(fs.getGrossProfit()));
            lblPlGrossProfit.setStyle(fs.getGrossProfit() >= 0
                    ? "-fx-font-size: 17px; -fx-font-weight: 800; -fx-text-fill: " + DesignTokens.SUCCESS + ";"
                    : "-fx-font-size: 17px; -fx-font-weight: 800; -fx-text-fill: " + DesignTokens.DANGER + ";");
        }
        if (lblPlGrossMargin != null) lblPlGrossMargin.setText(String.format("(Gross Margin: %.1f%%)", fs.getGrossProfitMargin()));
        if (lblPlTotalExp != null) lblPlTotalExp.setText("- " + FormatUtils.formatCurrency(fs.getTotalExpenses()));
        if (lblPlNetProfit != null) {
            lblPlNetProfit.setText(FormatUtils.formatCurrency(fs.getNetProfit()));
            lblPlNetProfit.setStyle(fs.getNetProfit() >= 0
                    ? "-fx-font-size: 24px; -fx-font-weight: 900; -fx-text-fill: " + DesignTokens.SUCCESS + ";"
                    : "-fx-font-size: 24px; -fx-font-weight: 900; -fx-text-fill: " + DesignTokens.DANGER + ";");
        }
        if (lblPlNetMargin != null) {
            lblPlNetMargin.setText(String.format("(Net Margin: %.1f%%)", fs.getNetProfitMargin()));
        }
        if (dtPlExpenses != null) {
            dtPlExpenses.setItems(fs.getExpenseRows());
            if (fs.getExpenseRows().isEmpty()) dtPlExpenses.setEmpty("receipt", "No Expenses", "No operating expenses recorded in this period.");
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
                    ? "-fx-font-size: 20px; -fx-font-weight: 900; -fx-text-fill: " + DesignTokens.PRIMARY + ";"
                    : "-fx-font-size: 20px; -fx-font-weight: 900; -fx-text-fill: " + DesignTokens.DANGER + ";");
        }
    }
}
