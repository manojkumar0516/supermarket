package com.cooldrinks.erp.ui.views;

import com.cooldrinks.erp.database.DatabaseManager;
import com.cooldrinks.erp.model.Product;
import com.cooldrinks.erp.repository.CategoryRepository;
import com.cooldrinks.erp.repository.ProductRepository;
import com.cooldrinks.erp.repository.ProductRepository.BatchInfo;
import com.cooldrinks.erp.ui.IconFactory;
import com.cooldrinks.erp.ui.components.*;
import com.cooldrinks.erp.ui.design.DesignTokens;
import com.cooldrinks.erp.utils.AlertUtils;
import com.cooldrinks.erp.utils.ExcelInventoryImporter;
import com.cooldrinks.erp.utils.FormatUtils;
import javafx.application.Platform;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.*;
import javafx.scene.layout.*;
import javafx.stage.FileChooser;
import javafx.stage.Window;

import java.io.File;
import java.sql.Connection;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.stream.Collectors;

public class StockOverviewView {
    private final ProductRepository productRepository = new ProductRepository();
    private final CategoryRepository categoryRepository = new CategoryRepository();

    private DataTable<Product> dtMasterStock;
    private DataTable<Product> dtLowStock;
    private DataTable<BatchInfo> dtBatches;
    private DataTable<CategorySummary> dtCategorySummary;

    private ComboBox<String> comboCategoryFilter;
    private SearchInput searchMaster;
    private MetricCard cardTotalProducts;
    private MetricCard cardCaseStock;
    private MetricCard cardValuation;
    private List<Product> cachedProducts = List.of();

    public static String formatCaseStock(int stock, int packSize) {
        if (packSize <= 1) return stock + " Pcs";
        boolean isNegative = stock < 0;
        int absStock = Math.abs(stock);
        int cases = absStock / packSize;
        int loose = absStock % packSize;
        StringBuilder sb = new StringBuilder();
        if (isNegative) sb.append("-");
        if (cases > 0 && loose > 0) sb.append(cases).append(" Cases + ").append(loose).append(" Pcs");
        else if (cases > 0) sb.append(cases).append(" Cases");
        else sb.append(loose).append(" Pcs");
        return sb.toString();
    }

    public Node getView() {
        VBox root = new VBox(16);
        root.getStyleClass().add("page-container");

        MenuButton btnExcelMenu = new MenuButton("Excel");
        btnExcelMenu.setGraphic(IconFactory.createIcon("download", DesignTokens.TEXT_SECONDARY, 0.68));
        btnExcelMenu.getStyleClass().add("btn-subtle");
        btnExcelMenu.setMinWidth(Region.USE_PREF_SIZE);
        MenuItem miExport = new MenuItem("Export Full Inventory (.xlsx)");
        miExport.setOnAction(e -> exportStockReport());
        MenuItem miImport = new MenuItem("Import Stock / Inventory (.xlsx)");
        miImport.setOnAction(e -> importInventoryExcel());
        MenuItem miSample = new MenuItem("Sample Stock Import Template");
        miSample.setOnAction(e -> downloadSampleInventoryTemplate());
        btnExcelMenu.getItems().addAll(miExport, miImport, miSample);

        Button btnAdjust = new Button("Stock Adjustment");
        btnAdjust.setGraphic(IconFactory.createIcon("edit", "#FFFFFF", 0.70));
        btnAdjust.getStyleClass().add("btn-primary");
        btnAdjust.setMinWidth(Region.USE_PREF_SIZE);
        btnAdjust.setOnAction(e -> showStockAdjustmentDialog(root));

        PageHeader header = new PageHeader(
                "Stock Management",
                "Case-wise inventory levels, low stock alerts, batch expiry tracking, and stock adjustments.",
                btnExcelMenu, btnAdjust
        );

        cardTotalProducts = new MetricCard("Total Products", "0", "Active SKUs", DesignTokens.PRIMARY);
        cardCaseStock = new MetricCard("Case-wise Total Stock", "0 Pcs", "Across store", DesignTokens.SUCCESS);
        cardValuation = new MetricCard("Total Stock Valuation", "₹0.00", "At purchase cost", DesignTokens.WARNING);
        HBox kpiBar = new HBox(14, cardTotalProducts, cardCaseStock, cardValuation);
        for (Node n : kpiBar.getChildren()) HBox.setHgrow(n, Priority.ALWAYS);

        TabPane tabPane = new TabPane();
        tabPane.setTabClosingPolicy(TabPane.TabClosingPolicy.UNAVAILABLE);
        VBox.setVgrow(tabPane, Priority.ALWAYS);

        tabPane.getTabs().addAll(
                new Tab("All Stock (Case & Pcs)", buildMasterStockView()),
                new Tab("Low Stock Alerts", buildLowStockView()),
                new Tab("Expiry & Batches", buildExpiryView()),
                new Tab("Category Summary", buildCategorySummaryView())
        );

        root.getChildren().addAll(header, kpiBar, tabPane);
        refreshAllData();
        return root;
    }

    private Node buildMasterStockView() {
        TableToolbar toolbar = new TableToolbar();
        searchMaster = new SearchInput("Search products, code, or barcode...", q -> filterMasterTable());
        HBox.setHgrow(searchMaster, Priority.ALWAYS);

        comboCategoryFilter = new ComboBox<>();
        comboCategoryFilter.getItems().add("All Categories");
        comboCategoryFilter.getSelectionModel().select(0);
        comboCategoryFilter.setPrefWidth(185);
        comboCategoryFilter.setOnAction(e -> filterMasterTable());

        dtMasterStock = new DataTable<Product>().setEntityName("items");
        dtMasterStock.setPaginationEnabled(true);
        VBox.setVgrow(dtMasterStock, Priority.ALWAYS);

        toolbar.addLeft(searchMaster);
        toolbar.addRight(comboCategoryFilter);
        toolbar.addColumnsButton(dtMasterStock);
        toolbar.addRefreshButton(this::refreshAllData);

        TableColumn<Product, String> colProd = DataTable.twoLineColumn(
                "Product",
                230,
                "cube",
                Product::getName,
                p -> p.getCode() + " · " + (p.getCategoryName() != null ? p.getCategoryName() : "General")
                        + " · Pack " + (p.getPackSize() > 0 ? p.getPackSize() : 1),
                Product::getImagePath
        );
        TableColumn<Product, String> colCaseStock = DataTable.textColumn("Cases + Pcs", 150,
                p -> formatCaseStock(p.getCurrentStock(), p.getPackSize()));
        TableColumn<Product, Number> colTotalPcs = DataTable.intColumn("Pcs", 72, Product::getCurrentStock);
        TableColumn<Product, Number> colMin = DataTable.intColumn("Min", 64, Product::getMinStock);
        TableColumn<Product, Number> colSell = DataTable.currencyColumn("Sell Rate", 95, Product::getSellingRate);
        TableColumn<Product, Number> colVal = DataTable.currencyColumn("Stock Value", 110,
                p -> p.getCurrentStock() * p.getPurchaseRate());

        TableColumn<Product, String> colStatus = DataTable.badgeColumn(
                "Status",
                114,
                p -> p.getCurrentStock() <= 0 ? "Out of stock"
                        : (p.getMinStock() > 0 && p.getCurrentStock() <= p.getMinStock() ? "Low stock" : "In stock"),
                p -> p.getCurrentStock() <= 0 ? StatusBadge.Tone.DANGER
                        : (p.getMinStock() > 0 && p.getCurrentStock() <= p.getMinStock() ? StatusBadge.Tone.WARNING : StatusBadge.Tone.SUCCESS)
        );

        TableColumn<Product, Void> colActions = DataTable.actionsMenuColumn(p -> {
            MenuItem miEdit = new MenuItem("Edit Stock Balance", IconFactory.createIcon("edit", DesignTokens.TEXT_SECONDARY, 0.65));
            miEdit.setOnAction(e -> showQuickStockEditDialog(p));
            MenuItem miInward = new MenuItem("Add Stock Inward", IconFactory.createIcon("plus", DesignTokens.SUCCESS, 0.65));
            miInward.setOnAction(e -> showStockInwardDialog(p));
            return List.of(miEdit, miInward);
        });

        dtMasterStock.getTable().getColumns().addAll(List.of(colProd, colCaseStock, colTotalPcs, colMin, colSell, colVal, colStatus, colActions));
        dtMasterStock.getTable().setRowFactory(tv -> {
            TableRow<Product> row = new TableRow<>();
            row.setOnMouseClicked(e -> {
                if (e.getClickCount() == 2 && !row.isEmpty()) showQuickStockEditDialog(row.getItem());
            });
            return row;
        });

        VBox card = new VBox(12, toolbar, dtMasterStock);
        card.getStyleClass().add("table-card");
        VBox.setMargin(card, new javafx.geometry.Insets(10, 0, 0, 0));
        return card;
    }

    private Node buildLowStockView() {
        dtLowStock = new DataTable<Product>().setEntityName("low stock items");
        dtLowStock.setPaginationEnabled(true);
        VBox.setVgrow(dtLowStock, Priority.ALWAYS);

        TableColumn<Product, String> colProd = DataTable.twoLineColumn(
                "Product", 240, "alert", Product::getName,
                p -> p.getCode() + " · " + (p.getCategoryName() != null ? p.getCategoryName() : "General"),
                Product::getImagePath
        );
        TableColumn<Product, String> colCaseStock = DataTable.textColumn("Current Stock", 160,
                p -> formatCaseStock(p.getCurrentStock(), p.getPackSize()));
        TableColumn<Product, Number> colTotalPcs = DataTable.intColumn("Pcs", 80, Product::getCurrentStock);
        TableColumn<Product, Number> colMin = DataTable.intColumn("Min Alert", 90, Product::getMinStock);
        TableColumn<Product, String> colStatus = DataTable.badgeColumn("Alert", 114,
                p -> p.getCurrentStock() <= 0 ? "Out of stock" : "Low stock",
                p -> p.getCurrentStock() <= 0 ? StatusBadge.Tone.DANGER : StatusBadge.Tone.WARNING);
        TableColumn<Product, Void> colAct = DataTable.actionsMenuColumn(p -> {
            MenuItem miInward = new MenuItem("Add Stock Inward", IconFactory.createIcon("plus", DesignTokens.SUCCESS, 0.65));
            miInward.setOnAction(e -> showStockInwardDialog(p));
            return List.of(miInward);
        });

        dtLowStock.getTable().getColumns().addAll(List.of(colProd, colCaseStock, colTotalPcs, colMin, colStatus, colAct));

        VBox card = new VBox(12, dtLowStock);
        card.getStyleClass().add("table-card");
        VBox.setMargin(card, new javafx.geometry.Insets(10, 0, 0, 0));
        return card;
    }

    private Node buildExpiryView() {
        dtBatches = new DataTable<BatchInfo>().setEntityName("batches");
        dtBatches.setPaginationEnabled(true);
        VBox.setVgrow(dtBatches, Priority.ALWAYS);

        TableColumn<BatchInfo, String> colProd = DataTable.twoLineColumn(
                "Product", 240, "calendar", BatchInfo::getProductName,
                b -> b.getProductCode() + " · Batch " + b.getBatchNo(), null
        );
        TableColumn<BatchInfo, Number> colQty = DataTable.intColumn("Batch Qty", 100, BatchInfo::getQuantity);
        TableColumn<BatchInfo, String> colExp = DataTable.textColumn("Expiry Date", 120, BatchInfo::getExpiryDate);
        TableColumn<BatchInfo, String> colStatus = DataTable.badgeColumn("Expiry Status", 160,
                b -> {
                    try {
                        LocalDate exp = LocalDate.parse(b.getExpiryDate());
                        long days = ChronoUnit.DAYS.between(LocalDate.now(), exp);
                        if (days < 0) return "Expired (" + Math.abs(days) + "d ago)";
                        return days + " days left";
                    } catch (Exception e) { return "N/A"; }
                },
                b -> {
                    try {
                        long days = ChronoUnit.DAYS.between(LocalDate.now(), LocalDate.parse(b.getExpiryDate()));
                        if (days < 0) return StatusBadge.Tone.DANGER;
                        if (days <= 30) return StatusBadge.Tone.WARNING;
                        return StatusBadge.Tone.SUCCESS;
                    } catch (Exception e) { return StatusBadge.Tone.NEUTRAL; }
                }
        );

        dtBatches.getTable().getColumns().addAll(List.of(colProd, colQty, colExp, colStatus));

        VBox card = new VBox(12, dtBatches);
        card.getStyleClass().add("table-card");
        VBox.setMargin(card, new javafx.geometry.Insets(10, 0, 0, 0));
        return card;
    }

    private Node buildCategorySummaryView() {
        dtCategorySummary = new DataTable<CategorySummary>().setEntityName("categories");
        dtCategorySummary.setPaginationEnabled(true);
        VBox.setVgrow(dtCategorySummary, Priority.ALWAYS);

        TableColumn<CategorySummary, String> colCat = DataTable.twoLineColumn(
                "Category", 220, "tag", CategorySummary::getCategoryName,
                c -> c.getProductCount() + " SKUs", null
        );
        TableColumn<CategorySummary, String> colCases = DataTable.textColumn("Stock (Cases + Pcs)", 200, CategorySummary::getCaseBreakdown);
        TableColumn<CategorySummary, Number> colQty = DataTable.intColumn("Total Pcs", 110, CategorySummary::getTotalStockQty);
        TableColumn<CategorySummary, Number> colVal = DataTable.currencyColumn("Category Valuation", 150, CategorySummary::getTotalValuation);

        dtCategorySummary.getTable().getColumns().addAll(List.of(colCat, colCases, colQty, colVal));

        VBox card = new VBox(12, dtCategorySummary);
        card.getStyleClass().add("table-card");
        VBox.setMargin(card, new javafx.geometry.Insets(10, 0, 0, 0));
        return card;
    }

    private void refreshAllData() {
        dtMasterStock.setLoading("Loading stock inventory...");
        CompletableFuture.supplyAsync(() -> {
            List<Product> products = productRepository.findAll();
            List<String> cats = categoryRepository.findAllNames();
            List<BatchInfo> batches = productRepository.findAllBatches();
            return new Object[]{products, cats, batches};
        }).thenAccept(res -> Platform.runLater(() -> {
            @SuppressWarnings("unchecked")
            List<Product> products = (List<Product>) res[0];
            @SuppressWarnings("unchecked")
            List<String> dbCats = (List<String>) res[1];
            @SuppressWarnings("unchecked")
            List<BatchInfo> batches = (List<BatchInfo>) res[2];

            cachedProducts = products;

            String prevCat = comboCategoryFilter.getValue();
            comboCategoryFilter.getItems().setAll("All Categories");
            if (dbCats.isEmpty()) {
                dbCats = products.stream()
                        .map(p -> p.getCategoryName() != null ? p.getCategoryName() : "General")
                        .distinct().collect(Collectors.toList());
            }
            comboCategoryFilter.getItems().addAll(dbCats);
            comboCategoryFilter.setValue(prevCat != null && comboCategoryFilter.getItems().contains(prevCat) ? prevCat : "All Categories");

            dtMasterStock.setItems(products);
            filterMasterTable();

            List<Product> lowList = products.stream().filter(p -> p.getCurrentStock() <= p.getMinStock()).collect(Collectors.toList());
            dtLowStock.setItems(lowList);
            if (lowList.isEmpty()) dtLowStock.setEmpty("check", "All Stock Healthy", "No items are below their minimum stock threshold.");

            dtBatches.setItems(batches);
            if (batches.isEmpty()) dtBatches.setEmpty("calendar", "No Batch Expiry Records", "Batch expiry tracking appears here when batches have dates.");

            Map<String, CategorySummary> catMap = new HashMap<>();
            for (Product p : products) {
                String cat = p.getCategoryName() != null ? p.getCategoryName() : "General";
                catMap.computeIfAbsent(cat, CategorySummary::new).addProduct(p);
            }
            dtCategorySummary.setItems(new ArrayList<>(catMap.values()));

            int totalItems = products.size(), totalCases = 0, totalLoose = 0, totalPcs = 0;
            double totalVal = 0.0;
            for (Product p : products) {
                int stock = p.getCurrentStock();
                totalPcs += stock;
                totalVal += (stock * p.getPurchaseRate());
                int packSize = p.getPackSize() > 0 ? p.getPackSize() : 1;
                if (stock > 0 && packSize > 1) {
                    totalCases += stock / packSize;
                    totalLoose += stock % packSize;
                } else if (stock > 0) totalLoose += stock;
            }
            cardTotalProducts.setValue(totalItems + " SKUs");
            cardCaseStock.setValue(totalCases + " Cases + " + totalLoose + " Pcs");
            cardCaseStock.setSubtitle(FormatUtils.formatInteger(totalPcs) + " total pieces");
            cardValuation.setValue(FormatUtils.formatCurrency(totalVal));
        }));
    }

    private void filterMasterTable() {
        String cat = comboCategoryFilter != null ? comboCategoryFilter.getValue() : null;
        String q = searchMaster != null ? searchMaster.getText().trim().toLowerCase() : "";

        dtMasterStock.setPredicate(p -> {
            boolean matchCat = cat == null || "All Categories".equalsIgnoreCase(cat)
                    || (p.getCategoryName() != null && p.getCategoryName().equalsIgnoreCase(cat));
            boolean matchQ = q.isEmpty()
                    || (p.getName() != null && p.getName().toLowerCase().contains(q))
                    || (p.getCode() != null && p.getCode().toLowerCase().contains(q))
                    || (p.getBarcode() != null && p.getBarcode().toLowerCase().contains(q));
            return matchCat && matchQ;
        });

        if (dtMasterStock.getFilteredCount() == 0) {
            dtMasterStock.setEmpty("cube", "No Matching Stock", "Try another keyword or category.");
        }
    }

    private Window getOwner() {
        return dtMasterStock.getScene() != null ? dtMasterStock.getScene().getWindow() : null;
    }

    private void exportStockReport() {
        FileChooser chooser = new FileChooser();
        chooser.setTitle("Save Full Inventory Excel Report");
        chooser.setInitialFileName("inventory_full_" + System.currentTimeMillis() + ".xlsx");
        chooser.getExtensionFilters().add(new FileChooser.ExtensionFilter("Excel Files", "*.xlsx"));
        File file = chooser.showSaveDialog(getOwner());
        if (file != null) {
            if (ExcelInventoryImporter.exportInventoryToExcel(file, productRepository)) {
                Notification.success("Exported inventory to " + file.getName());
            } else {
                AlertUtils.showError("Export Failed", "Could not export inventory report.");
            }
        }
    }

    private void importInventoryExcel() {
        FileChooser chooser = new FileChooser();
        chooser.setTitle("Select Inventory Excel File (.xlsx / .xls)");
        chooser.getExtensionFilters().add(new FileChooser.ExtensionFilter("Excel Files", "*.xlsx", "*.xls"));
        File file = chooser.showOpenDialog(getOwner());
        if (file != null) {
            ExcelInventoryImporter.ImportResult result = ExcelInventoryImporter.importInventoryFromExcel(file, productRepository);
            if (result.getUpdatedProducts() > 0 || result.getBatchesUpdated() > 0) {
                String msg = String.format("Products Updated: %d  |  Stock Adjustments: %d  |  Batches: %d  |  Failed: %d",
                        result.getUpdatedProducts(), result.getStockAdjustments(), result.getBatchesUpdated(), result.getFailedCount());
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
        File file = chooser.showSaveDialog(getOwner());
        if (file != null) {
            if (ExcelInventoryImporter.generateSampleTemplate(file)) {
                Notification.success("Template saved: " + file.getName());
            } else {
                AlertUtils.showError("Save Failed", "Could not generate sample template.");
            }
        }
    }

    private void showQuickStockEditDialog(Product p) {
        int packSize = p.getPackSize() > 0 ? p.getPackSize() : 1;
        AppDialog dialog = new AppDialog(getOwner(), "Update Stock Balance",
                p.getName() + " · Pack Size: " + packSize + " Pcs / Case", AppDialog.Size.SMALL);

        Spinner<Integer> spinStock = new Spinner<>(-10000, 100000, p.getCurrentStock());
        spinStock.setEditable(true);
        spinStock.setMaxWidth(Double.MAX_VALUE);

        StatusBadge casePreview = StatusBadge.of(formatCaseStock(p.getCurrentStock(), packSize), StatusBadge.Tone.INFO);
        spinStock.valueProperty().addListener((obs, oldV, newV) -> {
            if (newV != null) casePreview.setText(formatCaseStock(newV, packSize));
        });

        FormField fStock = new FormField("New Total Stock (Pcs)", true, spinStock);
        dialog.setContent(new VBox(12, fStock, casePreview));

        dialog.getFooter().addCancel("Cancel", dialog::closeForce);
        dialog.getFooter().addPrimary("Save Stock", () -> {
            int newQty = spinStock.getValue();
            try (Connection conn = DatabaseManager.getConnection()) {
                productRepository.updateStock(conn, p.getId(), newQty - p.getCurrentStock());
                dialog.closeForce();
                Notification.success("Updated stock for " + p.getName() + ".");
                refreshAllData();
            } catch (Exception ex) {
                AlertUtils.showError("Error", "Could not update stock.");
            }
        });
        dialog.showAndWait();
    }

    private void showStockInwardDialog(Product p) {
        int packSize = p.getPackSize() > 0 ? p.getPackSize() : 1;
        AppDialog dialog = new AppDialog(getOwner(), "Add Stock Inward",
                p.getName() + " · Pack Size: " + packSize + " Pcs / Case", AppDialog.Size.SMALL);

        Spinner<Integer> spinCases = new Spinner<>(0, 10000, 1);
        spinCases.setEditable(true);
        spinCases.setMaxWidth(Double.MAX_VALUE);

        Spinner<Integer> spinLoose = new Spinner<>(0, 1000, 0);
        spinLoose.setEditable(true);
        spinLoose.setMaxWidth(Double.MAX_VALUE);

        StatusBadge totalPreview = StatusBadge.of("Inward: " + packSize + " Pcs", StatusBadge.Tone.SUCCESS);
        Runnable calcTotal = () -> {
            int total = (spinCases.getValue() * packSize) + spinLoose.getValue();
            totalPreview.setText(String.format("Inward: %d Cases + %d Pcs (%d Pcs)", spinCases.getValue(), spinLoose.getValue(), total));
        };
        spinCases.valueProperty().addListener((o, a, b) -> calcTotal.run());
        spinLoose.valueProperty().addListener((o, a, b) -> calcTotal.run());

        FormSection sec = new FormSection("Quantity to Add", null, 2);
        sec.add(new FormField("Cases / Boxes", false, spinCases), 0, 0)
           .add(new FormField("Loose Pcs", false, spinLoose), 1, 0);

        dialog.setContent(new VBox(12, sec, totalPreview));
        dialog.getFooter().addCancel("Cancel", dialog::closeForce);
        dialog.getFooter().addPrimary("Add Stock Inward", () -> {
            int totalInwardPcs = (spinCases.getValue() * packSize) + spinLoose.getValue();
            if (totalInwardPcs <= 0) {
                AlertUtils.showWarning("Quantity Required", "Enter a positive inward quantity.");
                return;
            }
            try (Connection conn = DatabaseManager.getConnection()) {
                productRepository.updateStock(conn, p.getId(), totalInwardPcs);
                dialog.closeForce();
                Notification.success("Added " + totalInwardPcs + " Pcs to " + p.getName() + ".");
                refreshAllData();
            } catch (Exception ex) {
                AlertUtils.showError("Error", "Could not process stock inward.");
            }
        });
        dialog.showAndWait();
    }

    private void showStockAdjustmentDialog(Node anchor) {
        Window owner = anchor.getScene() != null ? anchor.getScene().getWindow() : getOwner();
        AppDialog dialog = new AppDialog(owner, "Stock Adjustment",
                "Add or reduce inventory for damage, expiry, audit correction, or manual inward.", AppDialog.Size.MEDIUM);

        ComboBox<String> comboCat = new ComboBox<>();
        comboCat.setMaxWidth(Double.MAX_VALUE);
        comboCat.getItems().add("All Categories");
        List<Product> allProds = cachedProducts.isEmpty() ? productRepository.findAll() : cachedProducts;
        List<String> categories = categoryRepository.findAllNames();
        if (categories.isEmpty()) {
            categories = allProds.stream().map(p -> p.getCategoryName() != null ? p.getCategoryName() : "General")
                    .distinct().collect(Collectors.toList());
        }
        comboCat.getItems().addAll(categories);
        comboCat.getSelectionModel().select(0);

        ProductSearchField comboProd = new ProductSearchField(() -> {
            String selCat = comboCat.getValue();
            if (selCat == null || "All Categories".equalsIgnoreCase(selCat)) return allProds;
            return allProds.stream()
                    .filter(p -> selCat.equalsIgnoreCase(p.getCategoryName() != null ? p.getCategoryName() : "General"))
                    .collect(Collectors.toList());
        });
        comboProd.setMaxWidth(Double.MAX_VALUE);
        comboCat.setOnAction(e -> { comboProd.refresh(); comboProd.clearSelection(); });

        ComboBox<String> comboType = new ComboBox<>();
        comboType.setMaxWidth(Double.MAX_VALUE);
        comboType.getItems().addAll("ADD STOCK (Inward / Correction)", "REDUCE STOCK (Damage / Expiry / Spoilage)");
        comboType.getSelectionModel().select(0);

        ComboBox<String> comboReason = new ComboBox<>();
        comboReason.setMaxWidth(Double.MAX_VALUE);
        comboReason.getItems().addAll("Damage", "Expiry", "Breakage", "Free Sample", "Shortage", "Excess Inventory", "Audit Correction");
        comboReason.getSelectionModel().select("Audit Correction");

        Spinner<Integer> spinCases = new Spinner<>(0, 1000, 1);
        spinCases.setEditable(true);
        spinCases.setMaxWidth(Double.MAX_VALUE);

        Spinner<Integer> spinLoose = new Spinner<>(0, 1000, 0);
        spinLoose.setEditable(true);
        spinLoose.setMaxWidth(Double.MAX_VALUE);

        StatusBadge preview = StatusBadge.of("Adjustment: 0 Pcs", StatusBadge.Tone.INFO);
        Runnable calcAdjust = () -> {
            Product selP = comboProd.getSelectedProduct();
            int packSize = (selP != null && selP.getPackSize() > 0) ? selP.getPackSize() : 1;
            int total = (spinCases.getValue() * packSize) + spinLoose.getValue();
            preview.setText(String.format("Total Adjustment: %d Cases + %d Pcs (%d Pcs)", spinCases.getValue(), spinLoose.getValue(), total));
        };
        comboProd.setOnProductSelected(prod -> calcAdjust.run());
        spinCases.valueProperty().addListener((o, a, b) -> calcAdjust.run());
        spinLoose.valueProperty().addListener((o, a, b) -> calcAdjust.run());
        calcAdjust.run();

        FormField fProd = new FormField("Product", true, comboProd);
        FormSection sec = new FormSection("Adjustment Details", null, 2);
        sec.add(new FormField("Filter Category", false, comboCat), 0, 0)
           .add(fProd, 1, 0)
           .add(new FormField("Adjustment Type", true, comboType), 0, 1)
           .add(new FormField("Reason", true, comboReason), 1, 1)
           .add(new FormField("Cases", false, spinCases), 0, 2)
           .add(new FormField("Loose Pcs", false, spinLoose), 1, 2);

        dialog.setContent(new VBox(12, sec, preview));
        dialog.getFooter().addCancel("Cancel", dialog::closeForce);
        dialog.getFooter().addPrimary("Confirm Adjustment", () -> {
            fProd.clearError();
            Product p = comboProd.getSelectedProduct();
            if (p == null) {
                fProd.setError("Please select a product.");
                return;
            }
            int packSize = p.getPackSize() > 0 ? p.getPackSize() : 1;
            int totalAdjustPcs = (spinCases.getValue() * packSize) + spinLoose.getValue();
            if (totalAdjustPcs <= 0) {
                AlertUtils.showWarning("Quantity Required", "Adjustment quantity must be greater than zero.");
                return;
            }
            boolean isAdd = comboType.getValue().startsWith("ADD");
            int change = isAdd ? totalAdjustPcs : -totalAdjustPcs;
            try {
                DatabaseManager.executeTransaction(conn -> productRepository.updateStock(conn, p.getId(), change));
                dialog.closeForce();
                Notification.success("Stock adjusted for " + p.getName() + ".");
                refreshAllData();
            } catch (Exception ex) {
                AlertUtils.showError("Error", "Could not save stock adjustment.");
            }
        });
        dialog.showAndWait();
    }

    public static class CategorySummary {
        private final String categoryName;
        private int productCount = 0;
        private int totalCases = 0;
        private int totalLoosePcs = 0;
        private int totalStockQty = 0;
        private double totalValuation = 0.0;

        public CategorySummary(String categoryName) { this.categoryName = categoryName; }

        public void addProduct(Product p) {
            productCount++;
            int stock = p.getCurrentStock();
            totalStockQty += stock;
            totalValuation += (stock * p.getPurchaseRate());
            int packSize = p.getPackSize() > 0 ? p.getPackSize() : 1;
            if (stock > 0 && packSize > 1) {
                totalCases += (stock / packSize);
                totalLoosePcs += (stock % packSize);
            } else if (stock > 0) totalLoosePcs += stock;
        }

        public String getCategoryName() { return categoryName; }
        public int getProductCount() { return productCount; }
        public String getCaseBreakdown() {
            if (totalCases > 0 && totalLoosePcs > 0) return String.format("%d Cases + %d Pcs", totalCases, totalLoosePcs);
            if (totalCases > 0) return String.format("%d Cases", totalCases);
            return String.format("%d Pcs", totalLoosePcs);
        }
        public int getTotalStockQty() { return totalStockQty; }
        public double getTotalValuation() { return totalValuation; }
    }
}
