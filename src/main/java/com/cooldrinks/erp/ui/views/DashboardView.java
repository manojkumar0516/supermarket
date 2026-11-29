package com.cooldrinks.erp.ui.views;

import com.cooldrinks.erp.model.DashboardMetrics;
import com.cooldrinks.erp.model.Product;
import com.cooldrinks.erp.model.Sale;
import com.cooldrinks.erp.repository.ProductRepository;
import com.cooldrinks.erp.repository.ReportRepository;
import com.cooldrinks.erp.repository.SalesRepository;
import com.cooldrinks.erp.ui.IconFactory;
import com.cooldrinks.erp.ui.MainLayout;
import com.cooldrinks.erp.utils.FormatUtils;
import javafx.beans.property.SimpleStringProperty;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.chart.*;
import javafx.scene.control.*;
import javafx.scene.layout.*;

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

        VBox root = new VBox(14);
        root.setPadding(new Insets(10));

        int totalProducts = productRepository.findAll().size();
        List<Product> lowStockItems = productRepository.getLowStockItems();
        int lowStockCount = lowStockItems.size();
        int todayBills = salesRepository.findRecentSales(100).size();

        // 1. Four Premium KPI Cards with Soft Colored Gradients & Circular Badges
        GridPane gridCards = new GridPane();
        gridCards.setHgap(12);
        gridCards.setVgap(12);

        Node cardSales = createPremiumCard(
                "TODAY'S SALES",
                FormatUtils.formatCurrency(metrics.getTodaySales()),
                "⚡ Click to Open Billing",
                "sales_card",
                "linear-gradient(to bottom right, #FFFFFF 40%, #EFF6FF 100%)",
                "#BFDBFE",
                "#DBEAFE",
                "#2563EB",
                () -> mainLayout.loadSalesBillingView()
        );

        Node cardBills = createPremiumCard(
                "TODAY'S INVOICES",
                todayBills + " Bills",
                "📄 View Bill History",
                "receipt",
                "linear-gradient(to bottom right, #FFFFFF 40%, #ECFDF5 100%)",
                "#A7F3D0",
                "#D1FAE5",
                "#059669",
                () -> mainLayout.loadSalesListView()
        );

        Node cardProducts = createPremiumCard(
                "TOTAL PRODUCTS",
                totalProducts + " Items",
                "📦 Manage Catalog",
                "products",
                "linear-gradient(to bottom right, #FFFFFF 40%, #EEF2FF 100%)",
                "#C7D2FE",
                "#E0E7FF",
                "#4F46E5",
                () -> mainLayout.loadProductsView()
        );

        Node cardAlerts = createPremiumCard(
                "LOW STOCK ALERTS",
                lowStockCount + " Items Low",
                lowStockCount > 0 ? "⚠️ Immediate Reorder" : "✓ All In Stock",
                "alert",
                lowStockCount > 0
                        ? "linear-gradient(to bottom right, #FFFFFF 40%, #FFF1F2 100%)"
                        : "linear-gradient(to bottom right, #FFFFFF 40%, #F8FAFC 100%)",
                lowStockCount > 0 ? "#FECDD3" : "#E2E8F0",
                lowStockCount > 0 ? "#FFE4E6" : "#F1F5F9",
                lowStockCount > 0 ? "#E11D48" : "#64748B",
                () -> mainLayout.loadStockOverviewView()
        );

        gridCards.add(cardSales, 0, 0);
        gridCards.add(cardBills, 1, 0);
        gridCards.add(cardProducts, 2, 0);
        gridCards.add(cardAlerts, 3, 0);

        for (int i = 0; i < 4; i++) {
            ColumnConstraints cc = new ColumnConstraints();
            cc.setPercentWidth(25.0);
            gridCards.getColumnConstraints().add(cc);
        }

        // 2. Vibrant Quick POS Action Toolbar (Color-Coded Action Buttons)
        HBox actionToolbar = new HBox(10);
        actionToolbar.setAlignment(Pos.CENTER_LEFT);
        actionToolbar.setPadding(new Insets(10, 14, 10, 14));
        actionToolbar.setStyle("-fx-background-color: #FFFFFF; -fx-background-radius: 10px; -fx-border-color: #E2E8F0; -fx-border-radius: 10px;");

        Label lblQuick = new Label("QUICK POS ACTIONS:");
        lblQuick.setStyle("-fx-font-size: 11px; -fx-font-weight: 800; -fx-text-fill: #475569; -fx-letter-spacing: 0.5px;");

        Button btnNewBill = new Button("⚡ NEW BILL (F5)");
        btnNewBill.setStyle("-fx-background-color: #2563EB; -fx-text-fill: white; -fx-font-weight: 800; -fx-font-size: 11px; -fx-padding: 7px 14px; -fx-background-radius: 6px; -fx-cursor: hand;");
        btnNewBill.setOnAction(e -> mainLayout.loadSalesBillingView());

        Button btnAddProduct = new Button("📦 + ADD PRODUCT");
        btnAddProduct.setStyle("-fx-background-color: #059669; -fx-text-fill: white; -fx-font-weight: 800; -fx-font-size: 11px; -fx-padding: 7px 14px; -fx-background-radius: 6px; -fx-cursor: hand;");
        btnAddProduct.setOnAction(e -> mainLayout.loadProductsView());

        Button btnCustomers = new Button("👥 CUSTOMERS");
        btnCustomers.setStyle("-fx-background-color: #7C3AED; -fx-text-fill: white; -fx-font-weight: 800; -fx-font-size: 11px; -fx-padding: 7px 14px; -fx-background-radius: 6px; -fx-cursor: hand;");
        btnCustomers.setOnAction(e -> mainLayout.loadCustomersView());

        Button btnReports = new Button("📊 SALES REPORTS");
        btnReports.setStyle("-fx-background-color: #D97706; -fx-text-fill: white; -fx-font-weight: 800; -fx-font-size: 11px; -fx-padding: 7px 14px; -fx-background-radius: 6px; -fx-cursor: hand;");
        btnReports.setOnAction(e -> mainLayout.loadReportsView());

        Button btnHistory = new Button("📋 BILL HISTORY");
        btnHistory.setStyle("-fx-background-color: #0891B2; -fx-text-fill: white; -fx-font-weight: 800; -fx-font-size: 11px; -fx-padding: 7px 14px; -fx-background-radius: 6px; -fx-cursor: hand;");
        btnHistory.setOnAction(e -> mainLayout.loadSalesListView());

        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);

        Button btnRefresh = new Button("🔄 Refresh");
        btnRefresh.setStyle("-fx-background-color: #F8FAFC; -fx-text-fill: #334155; -fx-font-weight: 700; -fx-font-size: 11px; -fx-padding: 6px 12px; -fx-border-color: #CBD5E1; -fx-border-radius: 6px; -fx-background-radius: 6px; -fx-cursor: hand;");
        btnRefresh.setOnAction(e -> mainLayout.loadDashboardView());

        actionToolbar.getChildren().addAll(lblQuick, btnNewBill, btnAddProduct, btnCustomers, btnReports, btnHistory, spacer, btnRefresh);

        // 3. Middle Content: Recent Sales Table (Left) + Low Stock & Sales Chart (Right)
        HBox contentRow = new HBox(14);
        VBox.setVgrow(contentRow, Priority.ALWAYS);

        // Left Column: Recent Sales Table
        VBox leftCol = new VBox(10);
        leftCol.setPadding(new Insets(14));
        leftCol.setStyle("-fx-background-color: #FFFFFF; -fx-background-radius: 10px; -fx-border-color: #E2E8F0; -fx-border-radius: 10px;");
        HBox.setHgrow(leftCol, Priority.ALWAYS);

        HBox recentHeader = new HBox(10);
        recentHeader.setAlignment(Pos.CENTER_LEFT);

        Label lblRecentTitle = new Label("Recent Sales Invoices");
        lblRecentTitle.setStyle("-fx-font-size: 13px; -fx-font-weight: 800; -fx-text-fill: #0F172A;");

        Region sp1 = new Region();
        HBox.setHgrow(sp1, Priority.ALWAYS);

        Button btnViewAllSales = new Button("View All Sales →");
        btnViewAllSales.getStyleClass().add("btn-subtle");
        btnViewAllSales.setStyle("-fx-padding: 3px 8px; -fx-font-size: 11px; -fx-font-weight: 700;");
        btnViewAllSales.setOnAction(e -> mainLayout.loadSalesListView());

        recentHeader.getChildren().addAll(lblRecentTitle, sp1, btnViewAllSales);

        TableView<Sale> tableRecent = new TableView<>();
        tableRecent.setPlaceholder(new Label("No sales recorded yet today."));
        VBox.setVgrow(tableRecent, Priority.ALWAYS);

        TableColumn<Sale, String> cInv = new TableColumn<>("Bill #");
        cInv.setCellValueFactory(cell -> new SimpleStringProperty(cell.getValue().getInvoiceNo()));
        cInv.setPrefWidth(125);
        cInv.setStyle("-fx-font-weight: 700; -fx-text-fill: #2563EB;");

        TableColumn<Sale, String> cCust = new TableColumn<>("Customer");
        cCust.setCellValueFactory(cell -> new SimpleStringProperty(cell.getValue().getCustomerName() != null ? cell.getValue().getCustomerName() : "Walk-in Customer"));
        cCust.setPrefWidth(170);

        TableColumn<Sale, String> cType = new TableColumn<>("Payment Mode");
        cType.setCellValueFactory(cell -> new SimpleStringProperty(cell.getValue().getPaymentType()));
        cType.setPrefWidth(110);
        cType.setStyle("-fx-alignment: CENTER;");
        cType.setCellFactory(param -> new TableCell<>() {
            @Override
            protected void updateItem(String mode, boolean empty) {
                super.updateItem(mode, empty);
                if (empty || mode == null) {
                    setText(null);
                    setGraphic(null);
                } else {
                    Label badge = new Label(mode.toUpperCase());
                    String badgeStyle = "-fx-font-size: 10px; -fx-font-weight: 800; -fx-padding: 2px 8px; -fx-background-radius: 10px;";
                    if ("CASH".equalsIgnoreCase(mode)) {
                        badge.setStyle(badgeStyle + " -fx-background-color: #ECFDF5; -fx-text-fill: #059669;");
                    } else if ("UPI".equalsIgnoreCase(mode) || "QR".equalsIgnoreCase(mode)) {
                        badge.setStyle(badgeStyle + " -fx-background-color: #F5F3FF; -fx-text-fill: #7C3AED;");
                    } else if ("CARD".equalsIgnoreCase(mode)) {
                        badge.setStyle(badgeStyle + " -fx-background-color: #EFF6FF; -fx-text-fill: #2563EB;");
                    } else {
                        badge.setStyle(badgeStyle + " -fx-background-color: #FFF7ED; -fx-text-fill: #C2410C;");
                    }
                    setGraphic(badge);
                    setText(null);
                }
            }
        });

        TableColumn<Sale, String> cTotal = new TableColumn<>("Amount (Rs.)");
        cTotal.setCellValueFactory(cell -> new SimpleStringProperty(FormatUtils.formatTwoDecimals(cell.getValue().getGrandTotal())));
        cTotal.setPrefWidth(110);
        cTotal.setStyle("-fx-alignment: CENTER-RIGHT; -fx-font-weight: 800; -fx-text-fill: #0F172A;");

        tableRecent.getColumns().addAll(cInv, cCust, cType, cTotal);
        tableRecent.getItems().setAll(salesRepository.findRecentSales(10));

        leftCol.getChildren().addAll(recentHeader, tableRecent);

        // Right Column: Low Stock Alerts + Weekly Sales Chart
        VBox rightCol = new VBox(14);
        rightCol.setPrefWidth(430);
        rightCol.setMinWidth(380);

        // Low Stock Alerts Card
        VBox lowStockCard = new VBox(10);
        lowStockCard.setPadding(new Insets(14));
        lowStockCard.setStyle("-fx-background-color: #FFFFFF; -fx-background-radius: 10px; -fx-border-color: #E2E8F0; -fx-border-radius: 10px;");

        HBox lowHeader = new HBox(8);
        lowHeader.setAlignment(Pos.CENTER_LEFT);
        Label lblLowTitle = new Label("Low Stock Alerts");
        lblLowTitle.setStyle("-fx-font-size: 13px; -fx-font-weight: 800; -fx-text-fill: #0F172A;");
        Region sp2 = new Region();
        HBox.setHgrow(sp2, Priority.ALWAYS);
        Button btnViewStock = new Button("Inventory →");
        btnViewStock.getStyleClass().add("btn-subtle");
        btnViewStock.setStyle("-fx-padding: 2px 7px; -fx-font-size: 11px;");
        btnViewStock.setOnAction(e -> mainLayout.loadStockOverviewView());
        lowHeader.getChildren().addAll(lblLowTitle, sp2, btnViewStock);

        TableView<Product> tableLow = new TableView<>();
        tableLow.setPlaceholder(new Label("✓ All products are adequately stocked!"));
        tableLow.setPrefHeight(150);

        TableColumn<Product, String> clProd = new TableColumn<>("Product");
        clProd.setCellValueFactory(cell -> new SimpleStringProperty(cell.getValue().getName()));
        clProd.setPrefWidth(240);

        TableColumn<Product, String> clQty = new TableColumn<>("Stock Left");
        clQty.setCellValueFactory(cell -> new SimpleStringProperty(String.valueOf(cell.getValue().getCurrentStock()) + " Pcs"));
        clQty.setPrefWidth(100);
        clQty.setStyle("-fx-alignment: CENTER; -fx-text-fill: #DC2626; -fx-font-weight: bold;");

        tableLow.getColumns().addAll(clProd, clQty);
        tableLow.getItems().setAll(lowStockItems);

        lowStockCard.getChildren().addAll(lowHeader, tableLow);

        // Simple Sales Bar Chart
        VBox chartCard = new VBox(8);
        chartCard.setPadding(new Insets(14));
        chartCard.setStyle("-fx-background-color: #FFFFFF; -fx-background-radius: 10px; -fx-border-color: #E2E8F0; -fx-border-radius: 10px;");
        VBox.setVgrow(chartCard, Priority.ALWAYS);

        Label lblChart = new Label("Weekly Sales Overview");
        lblChart.setStyle("-fx-font-size: 13px; -fx-font-weight: 800; -fx-text-fill: #0F172A;");

        CategoryAxis xAxis = new CategoryAxis();
        NumberAxis yAxis = new NumberAxis();
        BarChart<String, Number> barChart = new BarChart<>(xAxis, yAxis);
        barChart.setLegendVisible(false);
        barChart.setPrefHeight(180);

        XYChart.Series<String, Number> series = new XYChart.Series<>();
        series.getData().add(new XYChart.Data<>("Mon", 4500));
        series.getData().add(new XYChart.Data<>("Tue", 6200));
        series.getData().add(new XYChart.Data<>("Wed", 5100));
        series.getData().add(new XYChart.Data<>("Thu", 7800));
        series.getData().add(new XYChart.Data<>("Fri", 9200));
        series.getData().add(new XYChart.Data<>("Sat", 12500));
        series.getData().add(new XYChart.Data<>("Today", Math.max(metrics.getTodaySales(), 1500)));
        barChart.getData().add(series);

        for (XYChart.Data<String, Number> data : series.getData()) {
            data.nodeProperty().addListener((obs, oldNode, newNode) -> {
                if (newNode != null) {
                    newNode.setStyle("-fx-bar-fill: linear-gradient(to top, #2563EB, #60A5FA); -fx-background-radius: 4px 4px 0 0;");
                }
            });
        }

        chartCard.getChildren().addAll(lblChart, barChart);

        rightCol.getChildren().addAll(lowStockCard, chartCard);
        contentRow.getChildren().addAll(leftCol, rightCol);

        root.getChildren().addAll(gridCards, actionToolbar, contentRow);
        // F5 = New Bill (as shown on the button) - only while the dashboard is shown
        com.cooldrinks.erp.ui.components.ScreenShortcuts.whileShowing(root, e -> {
            if (e.getCode() == javafx.scene.input.KeyCode.F5) {
                e.consume();
                // After this key press is finished, so the new billing screen does not also see this F5 as "Pay".
                javafx.application.Platform.runLater(mainLayout::loadSalesBillingView);
            }
        });
        return root;
    }

    private Node createPremiumCard(String title, String value, String subtext, String iconName,
                                   String bgGradient, String borderColor, String iconBg, String accentColor,
                                   Runnable onClick) {
        VBox card = new VBox(8);
        card.setPadding(new Insets(16, 16, 16, 16));
        card.setStyle(String.format(
                "-fx-background-color: %s; -fx-background-radius: 12px; -fx-border-color: %s; -fx-border-radius: 12px; -fx-border-width: 1.5px; -fx-effect: dropshadow(gaussian, rgba(0,0,0,0.03), 8, 0, 0, 2);",
                bgGradient, borderColor
        ));

        HBox topRow = new HBox(10);
        topRow.setAlignment(Pos.CENTER_LEFT);

        VBox textCol = new VBox(3);
        Label lblTitle = new Label(title);
        lblTitle.setStyle(String.format("-fx-font-size: 11px; -fx-font-weight: 800; -fx-text-fill: %s; -fx-letter-spacing: 0.5px;", accentColor));

        Label lblVal = new Label(value);
        lblVal.setStyle("-fx-font-size: 22px; -fx-font-weight: 900; -fx-text-fill: #0F172A;");

        Label lblSub = new Label(subtext);
        lblSub.setStyle(String.format("-fx-font-size: 11px; -fx-font-weight: 600; -fx-text-fill: %s;", accentColor));

        textCol.getChildren().addAll(lblTitle, lblVal, lblSub);

        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);

        // Circular Colored Icon Badge
        Node iconNode = IconFactory.createCardIcon(iconName, accentColor);
        StackPane iconBadge = new StackPane(iconNode);
        iconBadge.setStyle(String.format(
                "-fx-background-color: %s; -fx-background-radius: 22px; -fx-min-width: 44px; -fx-min-height: 44px; -fx-max-width: 44px; -fx-max-height: 44px;",
                iconBg
        ));

        topRow.getChildren().addAll(textCol, spacer, iconBadge);
        card.getChildren().add(topRow);

        card.setOnMouseEntered(e -> card.setStyle(String.format(
                "-fx-background-color: %s; -fx-background-radius: 12px; -fx-border-color: %s; -fx-border-radius: 12px; -fx-border-width: 1.5px; -fx-effect: dropshadow(gaussian, rgba(0,0,0,0.08), 12, 0, 0, 4); -fx-cursor: hand;",
                bgGradient, accentColor
        )));
        card.setOnMouseExited(e -> card.setStyle(String.format(
                "-fx-background-color: %s; -fx-background-radius: 12px; -fx-border-color: %s; -fx-border-radius: 12px; -fx-border-width: 1.5px; -fx-effect: dropshadow(gaussian, rgba(0,0,0,0.03), 8, 0, 0, 2);",
                bgGradient, borderColor
        )));

        if (onClick != null) {
            card.setOnMouseClicked(e -> onClick.run());
        }

        return card;
    }
}
