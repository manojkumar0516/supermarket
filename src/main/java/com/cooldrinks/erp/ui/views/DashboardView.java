package com.cooldrinks.erp.ui.views;

import com.cooldrinks.erp.model.DashboardMetrics;
import com.cooldrinks.erp.model.Product;
import com.cooldrinks.erp.model.Sale;
import com.cooldrinks.erp.repository.ProductRepository;
import com.cooldrinks.erp.repository.ReportRepository;
import com.cooldrinks.erp.repository.SalesRepository;
import com.cooldrinks.erp.ui.IconFactory;
import com.cooldrinks.erp.ui.MainLayout;
import com.cooldrinks.erp.ui.components.*;
import com.cooldrinks.erp.ui.design.DesignTokens;
import com.cooldrinks.erp.utils.FormatUtils;
import javafx.application.Platform;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.*;
import javafx.scene.input.KeyCode;
import javafx.scene.layout.*;

import java.time.LocalDate;
import java.util.List;

public class DashboardView {
    private final MainLayout mainLayout;
    private final ReportRepository reportRepository = new ReportRepository();
    private final SalesRepository salesRepository = new SalesRepository();
    private final ProductRepository productRepository = new ProductRepository();

    public DashboardView(MainLayout mainLayout) {
        this.mainLayout = mainLayout;
    }

    public Node getView() {
        DashboardMetrics metrics = reportRepository.getDashboardMetrics();
        int totalProducts = productRepository.findAll().size();
        List<Product> lowStockItems = productRepository.getLowStockItems();
        int lowStockCount = lowStockItems.size();
        List<Sale> recentSales = salesRepository.findRecentSales(10);

        VBox root = new VBox(16);
        root.getStyleClass().add("page-container");

        Button btnRefresh = new Button("Refresh");
        btnRefresh.setGraphic(IconFactory.createIcon("refresh", DesignTokens.TEXT_SECONDARY, 0.68));
        btnRefresh.getStyleClass().add("btn-subtle");
        btnRefresh.setOnAction(e -> mainLayout.loadDashboardView());

        Button btnNewBill = new Button("New Bill (F5)");
        btnNewBill.setGraphic(IconFactory.createIcon("billing", "#FFFFFF", 0.72));
        btnNewBill.getStyleClass().add("btn-primary");
        btnNewBill.setOnAction(e -> mainLayout.loadSalesBillingView());

        PageHeader header = new PageHeader(
                "Dashboard",
                "Daily store performance, recent invoices, low stock alerts, and 7-day sales trend.",
                btnRefresh, btnNewBill
        );

        // 1. Enterprise Blue KPI Row
        MetricCard cardSales = new MetricCard("Today's Sales", FormatUtils.formatCurrency(metrics.getTodaySales()),
                "Open Billing Counter", DesignTokens.PRIMARY);
        cardSales.makeClickable(mainLayout::loadSalesBillingView);

        MetricCard cardBills = new MetricCard("Recent Invoices", recentSales.size() + " Bills",
                "View Sales History", DesignTokens.SUCCESS);
        cardBills.makeClickable(mainLayout::loadSalesListView);

        MetricCard cardProducts = new MetricCard("Total Products", totalProducts + " SKUs",
                "Manage Catalog", DesignTokens.INFO);
        cardProducts.makeClickable(mainLayout::loadProductsView);

        MetricCard cardAlerts = new MetricCard("Low Stock Alerts", lowStockCount + " Items",
                lowStockCount > 0 ? "Needs Reorder" : "All Stock Healthy",
                lowStockCount > 0 ? DesignTokens.DANGER : DesignTokens.SUCCESS);
        cardAlerts.makeClickable(mainLayout::loadStockOverviewView);

        HBox kpiRow = new HBox(14, cardSales, cardBills, cardProducts, cardAlerts);
        for (Node n : kpiRow.getChildren()) HBox.setHgrow(n, Priority.ALWAYS);

        // 2. Quick Shortcuts Row
        Button btnAddProduct = new Button("Products Catalog");
        btnAddProduct.setGraphic(IconFactory.createIcon("products", DesignTokens.PRIMARY, 0.68));
        btnAddProduct.getStyleClass().add("btn-subtle");
        btnAddProduct.setOnAction(e -> mainLayout.loadProductsView());

        Button btnCustomers = new Button("Customers");
        btnCustomers.setGraphic(IconFactory.createIcon("customers", DesignTokens.PRIMARY, 0.68));
        btnCustomers.getStyleClass().add("btn-subtle");
        btnCustomers.setOnAction(e -> mainLayout.loadCustomersView());

        Button btnReports = new Button("Financial Reports");
        btnReports.setGraphic(IconFactory.createIcon("reports", DesignTokens.PRIMARY, 0.68));
        btnReports.getStyleClass().add("btn-subtle");
        btnReports.setOnAction(e -> mainLayout.loadReportsView());

        Button btnHistory = new Button("Sales History");
        btnHistory.setGraphic(IconFactory.createIcon("history", DesignTokens.PRIMARY, 0.68));
        btnHistory.getStyleClass().add("btn-subtle");
        btnHistory.setOnAction(e -> mainLayout.loadSalesListView());

        ActionToolbar quickBar = new ActionToolbar().addLeft(btnAddProduct, btnCustomers, btnHistory, btnReports);

        // 3. Main Split: Recent Invoices Table Card (Left) + Low Stock & 7-Day Trend (Right)
        HBox contentRow = new HBox(14);
        VBox.setVgrow(contentRow, Priority.ALWAYS);

        // Left: Recent Sales Card
        Label lblRecentTitle = new Label("Recent Sales Invoices");
        lblRecentTitle.getStyleClass().add("text-section-title");
        Region sp1 = new Region();
        HBox.setHgrow(sp1, Priority.ALWAYS);
        Button btnViewAllSales = new Button("View All →");
        btnViewAllSales.getStyleClass().add("btn-subtle");
        btnViewAllSales.setOnAction(e -> mainLayout.loadSalesListView());
        HBox recentHeader = new HBox(10, lblRecentTitle, sp1, btnViewAllSales);
        recentHeader.setAlignment(Pos.CENTER_LEFT);

        TableView<Sale> tableRecent = new TableView<>();
        tableRecent.getStyleClass().add("enterprise-table");
        tableRecent.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_ALL_COLUMNS);
        tableRecent.setPlaceholder(new EmptyState("receipt", "No Recent Sales", "Completed bills will appear here."));
        VBox.setVgrow(tableRecent, Priority.ALWAYS);

        TableColumn<Sale, String> cInv = DataTable.twoLineColumn(
                "Invoice", 185, "receipt",
                Sale::getInvoiceNo,
                s -> s.getCustomerName() != null ? s.getCustomerName() : "Walk-in Customer", null
        );
        TableColumn<Sale, String> cType = DataTable.badgeColumn(
                "Mode", 95,
                s -> s.getPaymentType() != null ? s.getPaymentType().toUpperCase() : "CASH",
                s -> {
                    String m = s.getPaymentType() != null ? s.getPaymentType().toUpperCase() : "CASH";
                    return "CASH".equals(m) ? StatusBadge.Tone.SUCCESS
                            : ("CARD".equals(m) || "UPI".equals(m) ? StatusBadge.Tone.INFO : StatusBadge.Tone.WARNING);
                }
        );
        TableColumn<Sale, Number> cTotal = DataTable.currencyColumn("Amount", 105, Sale::getGrandTotal);

        tableRecent.getColumns().addAll(List.of(cInv, cType, cTotal));
        tableRecent.getItems().setAll(recentSales);
        tableRecent.setRowFactory(tv -> {
            TableRow<Sale> row = new TableRow<>();
            row.setStyle("-fx-cursor: hand;");
            row.setOnMouseClicked(ev -> {
                if (!row.isEmpty() && row.getItem() != null) SalesListView.showBillViewer(row.getItem());
            });
            return row;
        });

        VBox leftCol = new VBox(10, recentHeader, tableRecent);
        leftCol.getStyleClass().add("table-card");
        HBox.setHgrow(leftCol, Priority.ALWAYS);

        // Right Column: Low Stock Card + 7-Day Sales Chart
        VBox rightCol = new VBox(14);
        rightCol.setPrefWidth(430);
        rightCol.setMinWidth(370);

        Label lblLowTitle = new Label("Low Stock Alerts");
        lblLowTitle.getStyleClass().add("text-section-title");
        Region sp2 = new Region();
        HBox.setHgrow(sp2, Priority.ALWAYS);
        Button btnViewStock = new Button("Inventory →");
        btnViewStock.getStyleClass().add("btn-subtle");
        btnViewStock.setOnAction(e -> mainLayout.loadStockOverviewView());
        HBox lowHeader = new HBox(8, lblLowTitle, sp2, btnViewStock);
        lowHeader.setAlignment(Pos.CENTER_LEFT);

        TableView<Product> tableLow = new TableView<>();
        tableLow.getStyleClass().add("enterprise-table");
        tableLow.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_ALL_COLUMNS);
        tableLow.setPlaceholder(new EmptyState("check", "All Stock Healthy", "No items are below minimum threshold."));
        tableLow.setPrefHeight(175);

        TableColumn<Product, String> clProd = DataTable.twoLineColumn(
                "Product", 210, "cube", Product::getName, Product::getCode, Product::getImagePath);
        TableColumn<Product, String> clQty = DataTable.badgeColumn(
                "Stock Left", 96,
                p -> p.getCurrentStock() + " pcs",
                p -> p.getCurrentStock() <= 0 ? StatusBadge.Tone.DANGER : StatusBadge.Tone.WARNING);
        tableLow.getColumns().addAll(List.of(clProd, clQty));
        tableLow.getItems().setAll(lowStockItems);

        VBox lowStockCard = new VBox(10, lowHeader, tableLow);
        lowStockCard.getStyleClass().add("table-card");

        // Weekly Sales Bar Chart Card
        LocalDate weekEnd = LocalDate.now();
        LocalDate weekStart = weekEnd.minusDays(6);
        List<ReportRepository.WeeklyDayRow> weekRows = reportRepository.getWeeklyReportRows(weekStart, weekEnd);

        double weekTotalSales = weekRows.stream().mapToDouble(ReportRepository.WeeklyDayRow::getSalesTurnover).sum();
        int weekTotalBills = weekRows.stream().mapToInt(ReportRepository.WeeklyDayRow::getInvoiceCount).sum();
        double maxDaySales = weekRows.stream().mapToDouble(ReportRepository.WeeklyDayRow::getSalesTurnover).max().orElse(0.0);
        double scaleMax = maxDaySales > 0 ? maxDaySales : 1.0;

        VBox chartTitleBox = new VBox(2);
        Label lblChart = new Label("Weekly Sales Overview");
        lblChart.getStyleClass().add("text-section-title");
        Label lblChartSub = new Label("Last 7 Days · " + weekTotalBills + " invoices");
        lblChartSub.getStyleClass().add("text-caption");
        chartTitleBox.getChildren().addAll(lblChart, lblChartSub);

        Region chartHeadSpacer = new Region();
        HBox.setHgrow(chartHeadSpacer, Priority.ALWAYS);
        StatusBadge weekTotalBadge = StatusBadge.of(FormatUtils.formatCurrency(weekTotalSales), StatusBadge.Tone.INFO);
        HBox chartHeader = new HBox(8, chartTitleBox, chartHeadSpacer, weekTotalBadge);
        chartHeader.setAlignment(Pos.CENTER_LEFT);

        StackPane graphicCanvas = new StackPane();
        graphicCanvas.setMinHeight(140);
        graphicCanvas.setPrefHeight(160);
        VBox.setVgrow(graphicCanvas, Priority.ALWAYS);

        VBox gridLines = new VBox();
        gridLines.setAlignment(Pos.BOTTOM_CENTER);
        gridLines.setPadding(new Insets(18, 4, 22, 4));
        for (int g = 0; g < 3; g++) {
            Region line = new Region();
            line.setPrefHeight(1);
            line.setMaxWidth(Double.MAX_VALUE);
            line.setStyle("-fx-border-color: #F1F5F9 transparent transparent transparent; -fx-border-style: dashed;");
            Region sp = new Region();
            VBox.setVgrow(sp, Priority.ALWAYS);
            gridLines.getChildren().addAll(line, sp);
        }

        HBox barsRow = new HBox(8);
        barsRow.setAlignment(Pos.BOTTOM_CENTER);
        barsRow.setPadding(new Insets(4, 4, 0, 4));

        final double maxBarPx = 100.0;
        String todayStr = weekEnd.toString();

        for (ReportRepository.WeeklyDayRow row : weekRows) {
            boolean isToday = todayStr.equals(row.getDate());
            double val = row.getSalesTurnover();
            double barH = val > 0 ? Math.max(8.0, (val / scaleMax) * maxBarPx) : 4.0;

            VBox col = new VBox(4);
            col.setAlignment(Pos.BOTTOM_CENTER);
            HBox.setHgrow(col, Priority.ALWAYS);
            col.setMaxWidth(Double.MAX_VALUE);

            String shortVal = val >= 1000
                    ? String.format("₹%.1fk", val / 1000.0)
                    : (val > 0 ? String.format("₹%.0f", val) : "₹0");
            Label lblVal = new Label(shortVal);
            lblVal.setStyle(isToday
                    ? "-fx-font-size: 10px; -fx-font-weight: 800; -fx-text-fill: " + DesignTokens.PRIMARY + ";"
                    : "-fx-font-size: 9.5px; -fx-font-weight: 600; -fx-text-fill: " + (val > 0 ? DesignTokens.TEXT_SECONDARY : DesignTokens.TEXT_MUTED) + ";");

            Region bar = new Region();
            bar.setPrefHeight(barH);
            bar.setMinHeight(barH);
            bar.setMaxHeight(barH);
            bar.setPrefWidth(24);
            bar.setMaxWidth(30);

            String defaultBarStyle = isToday
                    ? "-fx-background-color: " + DesignTokens.PRIMARY + "; -fx-background-radius: 6px 6px 2px 2px; -fx-cursor: hand;"
                    : (val > 0
                        ? "-fx-background-color: #93C5FD; -fx-background-radius: 6px 6px 2px 2px; -fx-cursor: hand;"
                        : "-fx-background-color: #E2E8F0; -fx-background-radius: 4px; -fx-cursor: hand;");
            String hoverBarStyle = "-fx-background-color: " + DesignTokens.PRIMARY_HOVER + "; -fx-background-radius: 6px 6px 2px 2px; -fx-cursor: hand;";
            bar.setStyle(defaultBarStyle);

            col.setOnMouseEntered(ev -> bar.setStyle(hoverBarStyle));
            col.setOnMouseExited(ev -> bar.setStyle(defaultBarStyle));

            String shortDay = isToday ? "Today" : row.getDayOfWeek().substring(0, 1) + row.getDayOfWeek().substring(1, 3).toLowerCase();
            Label lblDay = new Label(shortDay);
            lblDay.setStyle(isToday
                    ? "-fx-font-size: 10.5px; -fx-font-weight: 800; -fx-text-fill: " + DesignTokens.PRIMARY + ";"
                    : "-fx-font-size: 10.5px; -fx-font-weight: 600; -fx-text-fill: " + DesignTokens.TEXT_MUTED + ";");

            Tooltip tip = new Tooltip(String.format("%s (%s)\nSales: %s\nBills: %d\nCollections: %s",
                    row.getDate(),
                    row.getDayOfWeek().substring(0, 1) + row.getDayOfWeek().substring(1).toLowerCase(),
                    FormatUtils.formatCurrency(val),
                    row.getInvoiceCount(),
                    FormatUtils.formatCurrency(row.getCollections())));
            Tooltip.install(col, tip);

            col.getChildren().addAll(lblVal, bar, lblDay);
            barsRow.getChildren().add(col);
        }

        graphicCanvas.getChildren().addAll(gridLines, barsRow);

        VBox chartCard = new VBox(12, chartHeader, graphicCanvas);
        chartCard.getStyleClass().add("table-card");
        VBox.setVgrow(chartCard, Priority.ALWAYS);

        rightCol.getChildren().addAll(lowStockCard, chartCard);
        contentRow.getChildren().addAll(leftCol, rightCol);

        root.getChildren().addAll(header, kpiRow, quickBar, contentRow);

        ScreenShortcuts.whileShowing(root, e -> {
            if (e.getCode() == KeyCode.F5) {
                e.consume();
                Platform.runLater(mainLayout::loadSalesBillingView);
            }
        });
        return root;
    }
}
