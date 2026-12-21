package com.cooldrinks.erp.ui.views;

import com.cooldrinks.erp.database.DatabaseManager;
import com.cooldrinks.erp.model.Product;
import com.cooldrinks.erp.repository.CategoryRepository;
import com.cooldrinks.erp.repository.ProductRepository;
import com.cooldrinks.erp.repository.ProductRepository.BatchInfo;
import com.cooldrinks.erp.utils.AlertUtils;
import com.cooldrinks.erp.utils.ExcelExporter;
import com.cooldrinks.erp.utils.ExcelInventoryImporter;
import com.cooldrinks.erp.utils.FormatUtils;
import javafx.beans.property.SimpleDoubleProperty;
import javafx.beans.property.SimpleIntegerProperty;
import javafx.beans.property.SimpleStringProperty;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.*;
import javafx.scene.layout.*;
import javafx.stage.FileChooser;
import javafx.stage.Modality;
import javafx.stage.Stage;

import java.io.File;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

public class StockOverviewView {
    private final ProductRepository productRepository = new ProductRepository();
    private final CategoryRepository categoryRepository = new CategoryRepository();

    private TableView<Product> tableMasterStock;
    private TableView<Product> tableLowStock;
    private TableView<BatchInfo> tableBatches;
    private TableView<CategorySummary> tableCategorySummary;

    private ComboBox<String> comboCategoryFilter;
    private TextField txtSearchMaster;
    private Label lblTotalValuation;
    private Label lblTotalItemsCount;
    private Label lblTotalStockUnits;

    public static String formatCaseStock(int stock, int packSize) {
        if (packSize <= 1) {
            return stock + " Pcs";
        }
        boolean isNegative = stock < 0;
        int absStock = Math.abs(stock);
        int cases = absStock / packSize;
        int loose = absStock % packSize;

        StringBuilder sb = new StringBuilder();
        if (isNegative) sb.append("-");
        if (cases > 0 && loose > 0) {
            sb.append(cases).append(" Cases + ").append(loose).append(" Pcs");
        } else if (cases > 0) {
            sb.append(cases).append(" Cases");
        } else {
            sb.append(loose).append(" Pcs");
        }
        return sb.toString();
    }

    public Node getView() {
        VBox root = new VBox(12);
        root.setPadding(new Insets(10));

        // 1. Modern Header Bar
        HBox headerBar = new HBox(12);
        headerBar.setAlignment(Pos.CENTER_LEFT);
        headerBar.setStyle("-fx-background-color: #FFFFFF; -fx-padding: 12px 18px; -fx-background-radius: 10px; -fx-border-color: #E2E8F0; -fx-border-radius: 10px;");

        StackPane iconBadge = new StackPane(com.cooldrinks.erp.ui.IconFactory.createCardIcon("inventory", "#2563EB"));
        iconBadge.setPrefSize(36, 36);
        iconBadge.setStyle("-fx-background-color: #EFF6FF; -fx-background-radius: 8px; -fx-border-color: #BFDBFE; -fx-border-radius: 8px;");

        Label lblTitle = new Label("Stock Overview");
        lblTitle.setStyle("-fx-font-size: 17px; -fx-font-weight: 800; -fx-text-fill: #0F172A;");
        Label lblSub = new Label("Case-wise inventory, low stock alerts & batch expiry");
        lblSub.setStyle("-fx-font-size: 11.5px; -fx-text-fill: #64748B;");
        VBox titleBox = new VBox(1, lblTitle, lblSub);

        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);

        MenuButton btnExcelMenu = new MenuButton("Excel (Import / Export)");
        btnExcelMenu.setGraphic(com.cooldrinks.erp.ui.IconFactory.createSidebarIcon("reports", "#FFFFFF"));
        btnExcelMenu.getStyleClass().add("btn-success");
        btnExcelMenu.setMinWidth(Region.USE_PREF_SIZE);
        MenuItem miExport = new MenuItem("Export Full Inventory (.xlsx)");
        miExport.setOnAction(e -> exportStockReport());
        MenuItem miImport = new MenuItem("Import Stock / Inventory (.xlsx)");
        miImport.setOnAction(e -> importInventoryExcel());
        MenuItem miSample = new MenuItem("Sample Stock Import Template");
        miSample.setOnAction(e -> downloadSampleInventoryTemplate());
        btnExcelMenu.getItems().addAll(miExport, miImport, miSample);

        Button btnAdjust = new Button("Stock Adjustment");
        btnAdjust.setGraphic(com.cooldrinks.erp.ui.IconFactory.createSidebarIcon("edit", "#334155"));
        btnAdjust.getStyleClass().add("btn-subtle");
        btnAdjust.setMinWidth(Region.USE_PREF_SIZE);
        btnAdjust.setOnAction(e -> showStockAdjustmentDialog());

        headerBar.getChildren().addAll(iconBadge, titleBox, spacer, btnExcelMenu, btnAdjust);

        // Summary KPI Cards Row (Modern Light Gradient Banner)
        HBox kpiBar = new HBox(14);
        kpiBar.setAlignment(Pos.CENTER);

        lblTotalItemsCount = new Label("Total Products: 0");
        lblTotalItemsCount.setStyle("-fx-font-size: 18px; -fx-font-weight: 800; -fx-text-fill: #0F172A;");
        VBox card1 = createGradientKpiCard("TOTAL PRODUCTS", lblTotalItemsCount, "products", "#2563EB", "#EFF6FF", "#BFDBFE");

        lblTotalStockUnits = new Label("Total Stock: 0 Cases");
        lblTotalStockUnits.setStyle("-fx-font-size: 18px; -fx-font-weight: 800; -fx-text-fill: #059669;");
        VBox card2 = createGradientKpiCard("CASE-WISE TOTAL STOCK", lblTotalStockUnits, "inventory", "#059669", "#ECFDF5", "#A7F3D0");

        lblTotalValuation = new Label("₹ 0.00");
        lblTotalValuation.setStyle("-fx-font-size: 18px; -fx-font-weight: 800; -fx-text-fill: #D97706;");
        VBox card3 = createGradientKpiCard("TOTAL STOCK VALUATION", lblTotalValuation, "sales_card", "#D97706", "#FFFBEB", "#FDE68A");

        HBox.setHgrow(card1, Priority.ALWAYS);
        HBox.setHgrow(card2, Priority.ALWAYS);
        HBox.setHgrow(card3, Priority.ALWAYS);
        kpiBar.getChildren().addAll(card1, card2, card3);

        // 2. TabPane for Stock Management
        TabPane tabPane = new TabPane();
        tabPane.setTabClosingPolicy(TabPane.TabClosingPolicy.UNAVAILABLE);
        VBox.setVgrow(tabPane, Priority.ALWAYS);

        Tab tabMaster = new Tab("All Stock Overview (Case & Pcs)", buildMasterStockView());
        Tab tabLowStock = new Tab("Low Stock Alerts", buildLowStockView());
        Tab tabExpiry = new Tab("Expiry & Batch Management", buildExpiryView());
        Tab tabCategory = new Tab("Category-wise Summary", buildCategorySummaryView());

        tabPane.getTabs().addAll(tabMaster, tabLowStock, tabExpiry, tabCategory);

        root.getChildren().addAll(headerBar, kpiBar, tabPane);

        // Load initial data
        refreshAllData();

        return root;
    }

    private VBox createGradientKpiCard(String title, Label valueLabel, String iconName, String accentHex, String tintHex, String borderHex) {
        VBox box = new VBox(6);
        box.setPadding(new Insets(14, 18, 14, 18));
        box.setStyle(String.format(
                "-fx-background-color: linear-gradient(to bottom right, #FFFFFF, %s); -fx-border-color: %s; -fx-border-radius: 10px; -fx-background-radius: 10px;",
                tintHex, borderHex));
        HBox head = new HBox(8);
        head.setAlignment(Pos.CENTER_LEFT);
        StackPane iconPill = new StackPane(com.cooldrinks.erp.ui.IconFactory.createSidebarIcon(iconName, accentHex));
        iconPill.setPrefSize(26, 26);
        iconPill.setStyle("-fx-background-color: #FFFFFF; -fx-background-radius: 6px; -fx-border-color: " + borderHex + "; -fx-border-radius: 6px;");
        Label lblT = new Label(title);
        lblT.setStyle(String.format("-fx-font-size: 11px; -fx-font-weight: 800; -fx-text-fill: %s; -fx-letter-spacing: 0.4px;", accentHex));
        head.getChildren().addAll(iconPill, lblT);
        box.getChildren().addAll(head, valueLabel);
        return box;
    }

    // --- TAB 1: MASTER STOCK VIEW ---
    private Node buildMasterStockView() {
        VBox box = new VBox(10);
        box.setPadding(new Insets(10, 0, 0, 0));

        HBox filterBar = new HBox(12);
        filterBar.setAlignment(Pos.CENTER_LEFT);
        filterBar.setStyle("-fx-background-color: #FFFFFF; -fx-padding: 10px; -fx-background-radius: 8px; -fx-border-color: #E2E8F0;");

        comboCategoryFilter = new ComboBox<>();
        comboCategoryFilter.getItems().add("ALL CATEGORIES");
        comboCategoryFilter.getSelectionModel().select(0);
        comboCategoryFilter.setOnAction(e -> filterMasterTable());

        txtSearchMaster = new TextField();
        txtSearchMaster.setPromptText("Search by Product name, code, barcode...");
        txtSearchMaster.setPrefWidth(280);
        txtSearchMaster.textProperty().addListener((obs, oldVal, newVal) -> filterMasterTable());

        filterBar.getChildren().addAll(new Label("CATEGORY:"), comboCategoryFilter, new Label("Search:"), txtSearchMaster);

        tableMasterStock = new TableView<>();
        VBox.setVgrow(tableMasterStock, Priority.ALWAYS);

        TableColumn<Product, String> colCode = new TableColumn<>("Code");
        colCode.setCellValueFactory(cell -> new SimpleStringProperty(cell.getValue().getCode()));

        TableColumn<Product, String> colName = new TableColumn<>("Product Name");
        colName.setCellValueFactory(cell -> new SimpleStringProperty(cell.getValue().getName()));
        colName.setPrefWidth(200);

        TableColumn<Product, String> colCat = new TableColumn<>("Category");
        colCat.setCellValueFactory(cell -> new SimpleStringProperty(cell.getValue().getCategoryName() != null ? cell.getValue().getCategoryName() : "General"));
        colCat.setPrefWidth(120);

        TableColumn<Product, String> colPack = new TableColumn<>("Pack Size");
        colPack.setCellValueFactory(cell -> new SimpleStringProperty((cell.getValue().getPackSize() > 0 ? cell.getValue().getPackSize() : 1) + " / Case"));

        TableColumn<Product, String> colCaseStock = new TableColumn<>("Stock (Cases + Pcs)");
        colCaseStock.setPrefWidth(180);
        colCaseStock.setCellValueFactory(cell -> new SimpleStringProperty(formatCaseStock(cell.getValue().getCurrentStock(), cell.getValue().getPackSize())));
        colCaseStock.setCellFactory(param -> new TableCell<>() {
            @Override
            protected void updateItem(String item, boolean empty) {
                super.updateItem(item, empty);
                if (empty || item == null) {
                    setText(null);
                    setGraphic(null);
                } else {
                    setText(item);
                    setStyle("-fx-font-weight: bold; -fx-text-fill: #16A34A;");
                }
            }
        });

        TableColumn<Product, Integer> colTotalPcs = new TableColumn<>("Total Pcs");
        colTotalPcs.setCellValueFactory(cell -> new SimpleIntegerProperty(cell.getValue().getCurrentStock()).asObject());

        TableColumn<Product, Integer> colMin = new TableColumn<>("Min Stock");
        colMin.setCellValueFactory(cell -> new SimpleIntegerProperty(cell.getValue().getMinStock()).asObject());

        TableColumn<Product, Double> colRate = new TableColumn<>("Pur. Rate (₹)");
        colRate.setCellValueFactory(cell -> new SimpleDoubleProperty(cell.getValue().getPurchaseRate()).asObject());

        TableColumn<Product, Double> colSell = new TableColumn<>("Sell Rate (₹)");
        colSell.setCellValueFactory(cell -> new SimpleDoubleProperty(cell.getValue().getSellingRate()).asObject());

        TableColumn<Product, String> colVal = new TableColumn<>("Stock Value (₹)");
        colVal.setCellValueFactory(cell -> new SimpleStringProperty(FormatUtils.formatCurrency(cell.getValue().getCurrentStock() * cell.getValue().getPurchaseRate())));
        colVal.setPrefWidth(110);

        TableColumn<Product, Void> colStatus = new TableColumn<>("Status");
        colStatus.setPrefWidth(110);
        colStatus.setCellFactory(param -> new TableCell<>() {
            private final Label badge = new Label();
            @Override
            protected void updateItem(Void item, boolean empty) {
                super.updateItem(item, empty);
                if (empty || getIndex() < 0 || getIndex() >= getTableView().getItems().size()) {
                    setGraphic(null);
                } else {
                    Product p = getTableView().getItems().get(getIndex());
                    if (p.getCurrentStock() <= 0) {
                        badge.setText("OUT OF STOCK");
                        badge.setStyle("-fx-background-color: #FEE2E2; -fx-text-fill: #DC2626; -fx-font-weight: bold; -fx-font-size: 10px; -fx-padding: 3px 6px; -fx-background-radius: 4px;");
                    } else if (p.getCurrentStock() <= p.getMinStock()) {
                        badge.setText("LOW STOCK");
                        badge.setStyle("-fx-background-color: #FEF3C7; -fx-text-fill: #D97706; -fx-font-weight: bold; -fx-font-size: 10px; -fx-padding: 3px 6px; -fx-background-radius: 4px;");
                    } else {
                        badge.setText("IN STOCK");
                        badge.setStyle("-fx-background-color: #DCFCE7; -fx-text-fill: #16A34A; -fx-font-weight: bold; -fx-font-size: 10px; -fx-padding: 3px 6px; -fx-background-radius: 4px;");
                    }
                    setGraphic(badge);
                }
            }
        });

        TableColumn<Product, Void> colActions = new TableColumn<>("Actions");
        colActions.setPrefWidth(150);
        colActions.setCellFactory(param -> new TableCell<>() {
            private final Button btnEdit = new Button();
            private final Button btnInward = new Button();
            private final HBox container = new HBox(6, btnEdit, btnInward);

            {
                btnEdit.setGraphic(com.cooldrinks.erp.ui.IconFactory.createIcon("edit", "#334155", 0.62));
                btnEdit.getStyleClass().add("btn-action-icon");
                btnEdit.setTooltip(new Tooltip("Edit Stock"));
                btnEdit.setOnAction(e -> {
                    Product p = getTableView().getItems().get(getIndex());
                    showQuickStockEditDialog(p);
                });

                btnInward.setGraphic(com.cooldrinks.erp.ui.IconFactory.createIcon("add", "#059669", 0.62));
                btnInward.getStyleClass().add("btn-action-icon");
                btnInward.setTooltip(new Tooltip("Add Stock Inward"));
                btnInward.setOnAction(e -> {
                    Product p = getTableView().getItems().get(getIndex());
                    showStockInwardDialog(p);
                });
                container.setAlignment(Pos.CENTER);
            }

            @Override
            protected void updateItem(Void item, boolean empty) {
                super.updateItem(item, empty);
                if (empty) setGraphic(null);
                else setGraphic(container);
            }
        });

        tableMasterStock.getColumns().addAll(java.util.List.of(colCode, colName, colCat, colPack, colCaseStock, colTotalPcs, colMin, colRate, colSell, colVal, colStatus, colActions));
        box.getChildren().addAll(filterBar, tableMasterStock);
        return box;
    }

    // --- TAB 2: LOW STOCK ALERTS VIEW ---
    private Node buildLowStockView() {
        VBox box = new VBox(10);
        box.setPadding(new Insets(10, 0, 0, 0));

        Label lblInfo = new Label("Products currently running below minimum safety stock levels:");
        lblInfo.setGraphic(com.cooldrinks.erp.ui.IconFactory.createSidebarIcon("alert", "#D97706"));
        lblInfo.setStyle("-fx-font-weight: bold; -fx-text-fill: #DC2626;");

        tableLowStock = new TableView<>();
        VBox.setVgrow(tableLowStock, Priority.ALWAYS);

        TableColumn<Product, String> colCode = new TableColumn<>("Code");
        colCode.setCellValueFactory(cell -> new SimpleStringProperty(cell.getValue().getCode()));

        TableColumn<Product, String> colName = new TableColumn<>("Product Name");
        colName.setCellValueFactory(cell -> new SimpleStringProperty(cell.getValue().getName()));
        colName.setPrefWidth(220);

        TableColumn<Product, String> colCat = new TableColumn<>("Category");
        colCat.setCellValueFactory(cell -> new SimpleStringProperty(cell.getValue().getCategoryName() != null ? cell.getValue().getCategoryName() : "General"));

        TableColumn<Product, String> colCaseStock = new TableColumn<>("Current Stock (Case + Pcs)");
        colCaseStock.setPrefWidth(180);
        colCaseStock.setCellValueFactory(cell -> new SimpleStringProperty(formatCaseStock(cell.getValue().getCurrentStock(), cell.getValue().getPackSize())));
        colCaseStock.setStyle("-fx-font-weight: bold; -fx-text-fill: #DC2626;");

        TableColumn<Product, Integer> colTotalPcs = new TableColumn<>("Total Pcs");
        colTotalPcs.setCellValueFactory(cell -> new SimpleIntegerProperty(cell.getValue().getCurrentStock()).asObject());

        TableColumn<Product, Integer> colMin = new TableColumn<>("Min Stock");
        colMin.setCellValueFactory(cell -> new SimpleIntegerProperty(cell.getValue().getMinStock()).asObject());

        tableLowStock.getColumns().addAll(java.util.List.of(colCode, colName, colCat, colCaseStock, colTotalPcs, colMin));
        box.getChildren().addAll(lblInfo, tableLowStock);
        return box;
    }

    // --- TAB 3: EXPIRY & BATCH MANAGEMENT VIEW ---
    private Node buildExpiryView() {
        VBox box = new VBox(10);
        box.setPadding(new Insets(10, 0, 0, 0));

        Label lblInfo = new Label("⌛ Active Stock Batches & Expiration Dates:");
        lblInfo.setStyle("-fx-font-weight: bold; -fx-text-fill: #475569;");

        tableBatches = new TableView<>();
        VBox.setVgrow(tableBatches, Priority.ALWAYS);

        TableColumn<BatchInfo, String> colCode = new TableColumn<>("Product Code");
        colCode.setCellValueFactory(cell -> new SimpleStringProperty(cell.getValue().getProductCode()));

        TableColumn<BatchInfo, String> colName = new TableColumn<>("Product Name");
        colName.setCellValueFactory(cell -> new SimpleStringProperty(cell.getValue().getProductName()));
        colName.setPrefWidth(200);

        TableColumn<BatchInfo, String> colBatch = new TableColumn<>("Batch No");
        colBatch.setCellValueFactory(cell -> new SimpleStringProperty(cell.getValue().getBatchNo()));

        TableColumn<BatchInfo, Integer> colQty = new TableColumn<>("Batch Qty (Pcs)");
        colQty.setCellValueFactory(cell -> new SimpleIntegerProperty(cell.getValue().getQuantity()).asObject());

        TableColumn<BatchInfo, String> colExp = new TableColumn<>("Expiry Date");
        colExp.setCellValueFactory(cell -> new SimpleStringProperty(cell.getValue().getExpiryDate()));

        TableColumn<BatchInfo, String> colStatus = new TableColumn<>("Days to Expiry");
        colStatus.setCellValueFactory(cell -> {
            try {
                LocalDate exp = LocalDate.parse(cell.getValue().getExpiryDate());
                long days = java.time.temporal.ChronoUnit.DAYS.between(LocalDate.now(), exp);
                if (days < 0) return new SimpleStringProperty("EXPIRED (" + Math.abs(days) + " days ago)");
                return new SimpleStringProperty(days + " days remaining");
            } catch (Exception e) {
                return new SimpleStringProperty("N/A");
            }
        });

        tableBatches.getColumns().addAll(java.util.List.of(colCode, colName, colBatch, colQty, colExp, colStatus));
        box.getChildren().addAll(lblInfo, tableBatches);
        return box;
    }

    // --- TAB 4: CATEGORY-WISE SUMMARY VIEW ---
    private Node buildCategorySummaryView() {
        VBox box = new VBox(10);
        box.setPadding(new Insets(10, 0, 0, 0));

        tableCategorySummary = new TableView<>();
        VBox.setVgrow(tableCategorySummary, Priority.ALWAYS);

        TableColumn<CategorySummary, String> colCat = new TableColumn<>("Category Name");
        colCat.setCellValueFactory(cell -> new SimpleStringProperty(cell.getValue().getCategoryName()));
        colCat.setPrefWidth(200);

        TableColumn<CategorySummary, Integer> colProds = new TableColumn<>("Products SKUs");
        colProds.setCellValueFactory(cell -> new SimpleIntegerProperty(cell.getValue().getProductCount()).asObject());

        TableColumn<CategorySummary, String> colCases = new TableColumn<>("Stock (Cases + Pcs)");
        colCases.setCellValueFactory(cell -> new SimpleStringProperty(cell.getValue().getCaseBreakdown()));
        colCases.setPrefWidth(220);
        colCases.setStyle("-fx-font-weight: bold; -fx-text-fill: #2563EB;");

        TableColumn<CategorySummary, Integer> colQty = new TableColumn<>("Total Stock Qty (Pcs)");
        colQty.setCellValueFactory(cell -> new SimpleIntegerProperty(cell.getValue().getTotalStockQty()).asObject());

        TableColumn<CategorySummary, String> colVal = new TableColumn<>("Category Valuation (₹)");
        colVal.setCellValueFactory(cell -> new SimpleStringProperty(FormatUtils.formatCurrency(cell.getValue().getTotalValuation())));
        colVal.setPrefWidth(160);

        tableCategorySummary.getColumns().addAll(java.util.List.of(colCat, colProds, colCases, colQty, colVal));
        box.getChildren().add(tableCategorySummary);
        return box;
    }

    private void refreshAllData() {
        List<Product> products = productRepository.findAll();

        // 1. Populate Category Dropdown filter
        comboCategoryFilter.getItems().clear();
        comboCategoryFilter.getItems().add("ALL CATEGORIES");
        List<String> dbCategories = categoryRepository.findAllNames();
        if (dbCategories.isEmpty()) {
            dbCategories = products.stream()
                    .map(p -> p.getCategoryName() != null ? p.getCategoryName() : "General")
                    .distinct()
                    .collect(Collectors.toList());
        }
        comboCategoryFilter.getItems().addAll(dbCategories);
        comboCategoryFilter.getSelectionModel().select(0);

        // 2. Master Table
        filterMasterTable();

        // 3. Low Stock Table
        List<Product> lowStockList = products.stream()
                .filter(p -> p.getCurrentStock() <= p.getMinStock())
                .collect(Collectors.toList());
        tableLowStock.getItems().setAll(lowStockList);

        // 4. Batches Table
        List<BatchInfo> batches = productRepository.findAllBatches();
        tableBatches.getItems().setAll(batches);

        // 5. Category Summary Table
        Map<String, CategorySummary> catMap = new HashMap<>();
        for (Product p : products) {
            String cat = p.getCategoryName() != null ? p.getCategoryName() : "General";
            CategorySummary cs = catMap.computeIfAbsent(cat, k -> new CategorySummary(k));
            cs.addProduct(p);
        }
        tableCategorySummary.getItems().setAll(new ArrayList<>(catMap.values()));

        // 6. Update Top KPI Cards
        int totalItems = products.size();
        int totalCases = 0;
        int totalLoose = 0;
        int totalPcs = 0;
        double totalVal = 0.0;

        for (Product p : products) {
            int stock = p.getCurrentStock();
            totalPcs += stock;
            totalVal += (stock * p.getPurchaseRate());
            int packSize = p.getPackSize() > 0 ? p.getPackSize() : 1;
            if (stock > 0 && packSize > 1) {
                totalCases += stock / packSize;
                totalLoose += stock % packSize;
            } else if (stock > 0) {
                totalLoose += stock;
            }
        }

        lblTotalItemsCount.setText(totalItems + " Products");
        lblTotalStockUnits.setText(String.format("%d Cases + %d Pcs (%s Pcs)", totalCases, totalLoose, FormatUtils.formatInteger(totalPcs)));
        lblTotalValuation.setText(FormatUtils.formatCurrency(totalVal));
    }

    private void filterMasterTable() {
        String cat = comboCategoryFilter.getValue();
        String q = txtSearchMaster.getText() != null ? txtSearchMaster.getText().trim().toLowerCase() : "";

        List<Product> products = productRepository.findAll();
        List<Product> filtered = products.stream().filter(p -> {
            boolean matchCat = cat == null || "ALL CATEGORIES".equalsIgnoreCase(cat)
                    || (p.getCategoryName() != null && p.getCategoryName().equalsIgnoreCase(cat));

            boolean matchQ = q.isEmpty()
                    || (p.getName() != null && p.getName().toLowerCase().contains(q))
                    || (p.getCode() != null && p.getCode().toLowerCase().contains(q))
                    || (p.getBarcode() != null && p.getBarcode().toLowerCase().contains(q));

            return matchCat && matchQ;
        }).collect(Collectors.toList());

        if (!q.isEmpty()) {
            ProductRepository.sortByRelevance(filtered, q);
        }

        tableMasterStock.getItems().setAll(filtered);
    }

    private void exportStockReport() {
        FileChooser chooser = new FileChooser();
        chooser.setTitle("Save Full Inventory Excel Report");
        chooser.setInitialFileName("inventory_full_" + System.currentTimeMillis() + ".xlsx");
        chooser.getExtensionFilters().add(new FileChooser.ExtensionFilter("Excel Files", "*.xlsx"));
        File file = chooser.showSaveDialog(tableMasterStock.getScene().getWindow());

        if (file != null) {
            boolean ok = ExcelInventoryImporter.exportInventoryToExcel(file, productRepository);
            if (ok) {
                AlertUtils.showSuccess("Exported", "Full inventory (Stock, Batches & Category Summary) exported to " + file.getName());
            } else {
                AlertUtils.showError("Export Failed", "Could not export inventory report.");
            }
        }
    }

    private void importInventoryExcel() {
        FileChooser chooser = new FileChooser();
        chooser.setTitle("Select Inventory Excel File (.xlsx / .xls)");
        chooser.getExtensionFilters().add(new FileChooser.ExtensionFilter("Excel Files", "*.xlsx", "*.xls"));
        File file = chooser.showOpenDialog(tableMasterStock.getScene().getWindow());

        if (file != null) {
            ExcelInventoryImporter.ImportResult result = ExcelInventoryImporter.importInventoryFromExcel(file, productRepository);
            if (result.getUpdatedProducts() > 0 || result.getBatchesUpdated() > 0) {
                String msg = String.format("Products Updated: %d  |  Stock Adjustments: %d  |  Batches: %d  |  Failed: %d",
                        result.getUpdatedProducts(), result.getStockAdjustments(), result.getBatchesUpdated(), result.getFailedCount());
                if (!result.getErrors().isEmpty()) {
                    msg += "\n\nNotes:\n" + result.getErrors().stream().limit(5).collect(Collectors.joining("\n"));
                }
                AlertUtils.showSuccess("Inventory Imported", msg);
                refreshAllData();
            } else {
                AlertUtils.showError("Import Failed", "No inventory records were imported.\n" + String.join("\n", result.getErrors().stream().limit(8).toList()));
            }
        }
    }

    private void downloadSampleInventoryTemplate() {
        FileChooser chooser = new FileChooser();
        chooser.setTitle("Save Sample Inventory Import Template");
        chooser.setInitialFileName("Sample_Inventory_Import_Template.xlsx");
        chooser.getExtensionFilters().add(new FileChooser.ExtensionFilter("Excel Files", "*.xlsx"));
        File file = chooser.showSaveDialog(tableMasterStock.getScene().getWindow());

        if (file != null) {
            boolean ok = ExcelInventoryImporter.generateSampleTemplate(file);
            if (ok) {
                AlertUtils.showSuccess("Template Saved", "Sample inventory template saved to " + file.getName());
            } else {
                AlertUtils.showError("Save Failed", "Could not generate sample template.");
            }
        }
    }

    private void showQuickStockEditDialog(Product p) {
        Stage dialog = new Stage();
        dialog.initModality(Modality.APPLICATION_MODAL);
        dialog.setTitle("Update Stock: " + p.getName());

        VBox root = new VBox(15);
        root.setPadding(new Insets(20));
        root.setAlignment(Pos.CENTER);

        Label lbl = new Label("Edit Current Stock Balance for " + p.getName());
        lbl.setStyle("-fx-font-weight: bold;");

        int packSize = p.getPackSize() > 0 ? p.getPackSize() : 1;
        Label lblPackInfo = new Label("Pack Size: " + packSize + " Pcs / Case");
        lblPackInfo.setStyle("-fx-font-size: 11px; -fx-text-fill: #64748B;");

        Spinner<Integer> spinStock = new Spinner<>(-10000, 100000, p.getCurrentStock());
        spinStock.setEditable(true);

        Label lblCaseCalc = new Label(formatCaseStock(p.getCurrentStock(), packSize));
        lblCaseCalc.setStyle("-fx-font-weight: bold; -fx-text-fill: #2563EB;");

        spinStock.valueProperty().addListener((obs, oldV, newV) -> {
            if (newV != null) {
                lblCaseCalc.setText(formatCaseStock(newV, packSize));
            }
        });

        Button btnSave = new Button("SAVE NEW STOCK");
        btnSave.setGraphic(com.cooldrinks.erp.ui.IconFactory.createSidebarIcon("check", "#FFFFFF"));
        btnSave.getStyleClass().add("btn-primary");
        btnSave.setOnAction(e -> {
            int newQty = spinStock.getValue();
            try (Connection conn = DatabaseManager.getConnection()) {
                productRepository.updateStock(conn, p.getId(), newQty - p.getCurrentStock());
                AlertUtils.showSuccess("Stock Updated", "Stock balance updated successfully!");
                dialog.close();
                refreshAllData();
            } catch (Exception ex) {
                AlertUtils.showError("Error", "Could not update stock.");
            }
        });

        root.getChildren().addAll(lbl, lblPackInfo, new Label("Enter Total Pcs Stock:"), spinStock, lblCaseCalc, btnSave);
        dialog.setScene(new Scene(root, 360, 260));
        dialog.show();
    }

    private void showStockInwardDialog(Product p) {
        Stage dialog = new Stage();
        dialog.initModality(Modality.APPLICATION_MODAL);
        dialog.setTitle("Stock Inward Entry: " + p.getName());

        VBox root = new VBox(15);
        root.setPadding(new Insets(20));
        root.setAlignment(Pos.CENTER);

        Label lbl = new Label("Stock Purchase Inward for " + p.getName());
        lbl.setStyle("-fx-font-weight: bold;");

        int packSize = p.getPackSize() > 0 ? p.getPackSize() : 1;

        HBox caseBox = new HBox(10);
        caseBox.setAlignment(Pos.CENTER_LEFT);
        Spinner<Integer> spinCases = new Spinner<>(0, 10000, 1);
        spinCases.setEditable(true);
        caseBox.getChildren().addAll(new Label("Cases/Boxes:"), spinCases);

        HBox pcsBox = new HBox(10);
        pcsBox.setAlignment(Pos.CENTER_LEFT);
        Spinner<Integer> spinLoose = new Spinner<>(0, 1000, 0);
        spinLoose.setEditable(true);
        pcsBox.getChildren().addAll(new Label("Loose Pcs:"), spinLoose);

        Label lblTotalAdded = new Label("Total Inward Qty: " + (spinCases.getValue() * packSize + spinLoose.getValue()) + " Pcs");
        lblTotalAdded.setStyle("-fx-font-weight: bold; -fx-text-fill: #16A34A;");

        Runnable calcTotal = () -> {
            int total = (spinCases.getValue() * packSize) + spinLoose.getValue();
            lblTotalAdded.setText(String.format("Total Inward Qty: %d Cases + %d Pcs (%d Pcs)", spinCases.getValue(), spinLoose.getValue(), total));
        };

        spinCases.valueProperty().addListener((obs, o, n) -> calcTotal.run());
        spinLoose.valueProperty().addListener((obs, o, n) -> calcTotal.run());

        Button btnSave = new Button("ADD STOCK INWARD");
        btnSave.setGraphic(com.cooldrinks.erp.ui.IconFactory.createSidebarIcon("add", "#FFFFFF"));
        btnSave.setStyle("-fx-background-color: #10B981; -fx-text-fill: white; -fx-font-weight: bold; -fx-padding: 8px 16px; -fx-cursor: hand;");
        btnSave.setOnAction(e -> {
            int totalInwardPcs = (spinCases.getValue() * packSize) + spinLoose.getValue();
            if (totalInwardPcs <= 0) {
                AlertUtils.showError("Required", "Please enter valid inward quantity.");
                return;
            }
            try (Connection conn = DatabaseManager.getConnection()) {
                productRepository.updateStock(conn, p.getId(), totalInwardPcs);
                AlertUtils.showSuccess("Inward Added", totalInwardPcs + " Pcs added to stock balance!");
                dialog.close();
                refreshAllData();
            } catch (Exception ex) {
                AlertUtils.showError("Error", "Could not process stock inward.");
            }
        });

        root.getChildren().addAll(lbl, caseBox, pcsBox, lblTotalAdded, btnSave);
        dialog.setScene(new Scene(root, 380, 260));
        dialog.show();
    }

    private void showStockAdjustmentDialog() {
        Stage dialog = new Stage();
        dialog.initModality(Modality.APPLICATION_MODAL);
        dialog.setTitle("Category-wise Stock Adjustment Entry");

        GridPane grid = new GridPane();
        grid.setHgap(15); grid.setVgap(10); grid.setPadding(new Insets(20));

        ComboBox<String> comboCat = new ComboBox<>();
        comboCat.getItems().add("ALL CATEGORIES");
        List<Product> allProds = productRepository.findAll();
        List<String> categories = categoryRepository.findAllNames();
        if (categories.isEmpty()) {
            categories = allProds.stream()
                    .map(p -> p.getCategoryName() != null ? p.getCategoryName() : "General")
                    .distinct()
                    .collect(Collectors.toList());
        }
        comboCat.getItems().addAll(categories);
        comboCat.getSelectionModel().select(0);

        com.cooldrinks.erp.ui.components.ProductSearchField comboProd = new com.cooldrinks.erp.ui.components.ProductSearchField(() -> {
            String selCat = comboCat.getValue();
            if (selCat == null || "ALL CATEGORIES".equalsIgnoreCase(selCat)) return allProds;
            return allProds.stream()
                    .filter(p -> selCat.equalsIgnoreCase(p.getCategoryName() != null ? p.getCategoryName() : "General"))
                    .collect(Collectors.toList());
        });
        comboProd.setPrefWidth(320);

        comboCat.setOnAction(e -> {
            comboProd.refresh();
            comboProd.clearSelection();
        });

        ComboBox<String> comboType = new ComboBox<>();
        comboType.getItems().addAll("ADD STOCK (Inward/Correction)", "REDUCE STOCK (Damage/Expiry/Spoilage)");
        comboType.getSelectionModel().select(0);

        ComboBox<String> comboReason = new ComboBox<>();
        comboReason.getItems().addAll("Damage", "Expiry", "Breakage", "Free Sample", "Shortage", "Excess Inventory", "Audit Correction");
        comboReason.getSelectionModel().select("Audit Correction");

        Spinner<Integer> spinCases = new Spinner<>(0, 1000, 1);
        spinCases.setEditable(true);

        Spinner<Integer> spinLoose = new Spinner<>(0, 1000, 0);
        spinLoose.setEditable(true);

        Label lblAdjustCalc = new Label();
        lblAdjustCalc.setStyle("-fx-font-weight: bold; -fx-text-fill: #2563EB;");

        Runnable calcAdjust = () -> {
            Product selP = comboProd.getSelectedProduct();
            int packSize = (selP != null && selP.getPackSize() > 0) ? selP.getPackSize() : 1;
            int totalAdjustPcs = (spinCases.getValue() * packSize) + spinLoose.getValue();
            lblAdjustCalc.setText(String.format("Total Adjustment Qty: %d Cases + %d Pcs (%d Total Pcs)", spinCases.getValue(), spinLoose.getValue(), totalAdjustPcs));
        };
        comboProd.setOnProductSelected(prod -> calcAdjust.run());
        spinCases.valueProperty().addListener((o, oldV, newV) -> calcAdjust.run());
        spinLoose.valueProperty().addListener((o, oldV, newV) -> calcAdjust.run());
        calcAdjust.run();

        grid.add(new Label("1. Select Category:"), 0, 0); grid.add(comboCat, 1, 0);
        grid.add(new Label("2. Select Product:"), 0, 1); grid.add(comboProd, 1, 1);
        grid.add(new Label("3. Adjustment Type:"), 0, 2); grid.add(comboType, 1, 2);
        grid.add(new Label("4. Reason:"), 0, 3); grid.add(comboReason, 1, 3);
        grid.add(new Label("5. Adjustment Cases:"), 0, 4); grid.add(spinCases, 1, 4);
        grid.add(new Label("6. Adjustment Loose Pcs:"), 0, 5); grid.add(spinLoose, 1, 5);
        grid.add(lblAdjustCalc, 1, 6);

        Button btnSave = new Button("CONFIRM STOCK ADJUSTMENT");
        btnSave.setGraphic(com.cooldrinks.erp.ui.IconFactory.createSidebarIcon("check", "#FFFFFF"));
        btnSave.getStyleClass().add("btn-primary");
        btnSave.setOnAction(e -> {
            Product p = comboProd.getSelectedProduct();
            if (p == null) {
                AlertUtils.showError("Product Required", "Please select a product.");
                return;
            }
            int packSize = p.getPackSize() > 0 ? p.getPackSize() : 1;
            int totalAdjustPcs = (spinCases.getValue() * packSize) + spinLoose.getValue();
            if (totalAdjustPcs <= 0) {
                AlertUtils.showError("Quantity Required", "Adjustment quantity must be greater than zero.");
                return;
            }

            boolean isAdd = comboType.getValue().startsWith("ADD");
            int change = isAdd ? totalAdjustPcs : -totalAdjustPcs;
            try {
                DatabaseManager.executeTransaction(conn -> {
                    productRepository.updateStock(conn, p.getId(), change);
                });
                AlertUtils.showSuccess("Stock Adjusted", "Product stock adjusted successfully!");
                dialog.close();
                refreshAllData();
            } catch (Exception ex) {
                AlertUtils.showError("Error", "Could not save stock adjustment.");
            }
        });

        VBox rootBox = new VBox(15, grid, btnSave);
        rootBox.setAlignment(Pos.CENTER);
        dialog.setScene(new Scene(rootBox, 500, 420));
        dialog.show();
    }

    public static class CategorySummary {
        private final String categoryName;
        private int productCount = 0;
        private int totalCases = 0;
        private int totalLoosePcs = 0;
        private int totalStockQty = 0;
        private double totalValuation = 0.0;

        public CategorySummary(String categoryName) {
            this.categoryName = categoryName;
        }

        public void addProduct(Product p) {
            productCount++;
            int stock = p.getCurrentStock();
            totalStockQty += stock;
            totalValuation += (stock * p.getPurchaseRate());

            int packSize = p.getPackSize() > 0 ? p.getPackSize() : 1;
            if (stock > 0 && packSize > 1) {
                totalCases += (stock / packSize);
                totalLoosePcs += (stock % packSize);
            } else if (stock > 0) {
                totalLoosePcs += stock;
            }
        }

        public String getCategoryName() { return categoryName; }
        public int getProductCount() { return productCount; }
        public int getTotalCases() { return totalCases; }
        public int getTotalLoosePcs() { return totalLoosePcs; }
        public String getCaseBreakdown() {
            if (totalCases > 0 && totalLoosePcs > 0) {
                return String.format("%d Cases + %d Pcs", totalCases, totalLoosePcs);
            } else if (totalCases > 0) {
                return String.format("%d Cases", totalCases);
            } else {
                return String.format("%d Pcs", totalLoosePcs);
            }
        }
        public int getTotalStockQty() { return totalStockQty; }
        public double getTotalValuation() { return totalValuation; }
    }
}
