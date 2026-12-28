package com.cooldrinks.erp.ui.views;

import com.cooldrinks.erp.config.AppConfig;
import com.cooldrinks.erp.model.Product;
import com.cooldrinks.erp.repository.CategoryRepository;
import com.cooldrinks.erp.repository.ProductRepository;
import com.cooldrinks.erp.service.TamilTranslator;
import com.cooldrinks.erp.ui.IconFactory;
import com.cooldrinks.erp.ui.components.*;
import com.cooldrinks.erp.ui.design.DesignTokens;
import com.cooldrinks.erp.utils.AlertUtils;
import com.cooldrinks.erp.utils.ExcelProductImporter;
import com.cooldrinks.erp.utils.FormatUtils;
import javafx.animation.PauseTransition;
import javafx.application.Platform;
import javafx.beans.property.SimpleDoubleProperty;
import javafx.event.ActionEvent;
import javafx.event.EventHandler;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.*;
import javafx.scene.layout.*;
import javafx.stage.FileChooser;
import javafx.stage.Window;
import javafx.util.Duration;

import java.io.File;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.time.LocalDate;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.Consumer;
import java.util.stream.Collectors;

public class ProductMasterView {
    private final ProductRepository productRepository = new ProductRepository();
    private final CategoryRepository categoryRepository = new CategoryRepository();
    private DataTable<Product> dataTable;
    private TableView<Product> tableProducts;
    private SearchInput searchInput;
    private ComboBox<String> comboCategoryFilter;
    private ComboBox<String> comboStatusFilter;
    private Label lblCount;
    private Consumer<Product> onExternalSaved;
    private List<Product> allProductsCache = List.of();
    private final AtomicLong loadSeq = new AtomicLong(0);

    public static void showProductFormDialog(Window owner, Product existing,
                                             Consumer<Product> onSaved) {
        ProductMasterView view = new ProductMasterView();
        view.onExternalSaved = onSaved;
        view.showProductForm(existing, owner);
    }

    public Node getView() {
        VBox root = new VBox(16);
        root.getStyleClass().add("page-container");

        // 1. Page Header with Primary & Secondary Actions
        Button btnManageCategories = new Button("Categories");
        btnManageCategories.setGraphic(IconFactory.createIcon("tag", DesignTokens.TEXT_SECONDARY, 0.70));
        btnManageCategories.getStyleClass().add("btn-subtle");
        btnManageCategories.setTooltip(new Tooltip("Add, rename, or configure category loyalty points"));
        btnManageCategories.setOnAction(e -> new CategoryManagerDialog(() -> {
            reloadCategoryFilter();
            refreshData();
        }).show(root.getScene().getWindow()));

        MenuButton btnExcelMenu = new MenuButton("Excel");
        btnExcelMenu.setGraphic(IconFactory.createIcon("download", DesignTokens.TEXT_SECONDARY, 0.68));
        btnExcelMenu.getStyleClass().add("btn-subtle");
        btnExcelMenu.setMinWidth(Region.USE_PREF_SIZE);
        MenuItem miExport = new MenuItem("Export Products (.xlsx)");
        miExport.setOnAction(e -> exportExcelProducts());
        MenuItem miImport = new MenuItem("Import Products (.xlsx)");
        miImport.setOnAction(e -> importExcelProducts());
        MenuItem miSample = new MenuItem("Sample Template");
        miSample.setOnAction(e -> downloadSampleExcelTemplate());
        btnExcelMenu.getItems().addAll(miExport, miImport, miSample);

        Button btnAddProduct = new Button("Add Product");
        btnAddProduct.setGraphic(IconFactory.createIcon("plus", "#FFFFFF", 0.72));
        btnAddProduct.getStyleClass().add("btn-primary");
        btnAddProduct.setMinWidth(Region.USE_PREF_SIZE);
        btnAddProduct.setOnAction(e -> showProductForm(null));

        PageHeader pageHeader = new PageHeader(
                "Products",
                "Manage your supermarket catalog, pricing tiers, GST, and stock.",
                btnManageCategories, btnAddProduct
        );

        // 2. Shared Search & Filter Toolbar inside White Table Card (matching mockup)
        TableToolbar toolbar = new TableToolbar();
        searchInput = new SearchInput("Search products...", q -> filterProducts());
        HBox.setHgrow(searchInput, Priority.ALWAYS);

        comboCategoryFilter = new ComboBox<>();
        comboCategoryFilter.setPrefWidth(175);
        reloadCategoryFilter();
        comboCategoryFilter.setOnAction(e -> filterProducts());

        comboStatusFilter = new ComboBox<>();
        comboStatusFilter.getItems().addAll("All Status", "In Stock", "Low Stock", "Out of Stock");
        comboStatusFilter.getSelectionModel().select(0);
        comboStatusFilter.setPrefWidth(135);
        comboStatusFilter.setOnAction(e -> filterProducts());

        lblCount = new Label();
        lblCount.getStyleClass().addAll("status-badge", "badge-info");
        lblCount.setVisible(false);
        lblCount.setManaged(false);

        toolbar.addLeft(searchInput);
        toolbar.addRight(comboCategoryFilter, comboStatusFilter, lblCount);

        // 3. Enterprise DataTable inside .table-card
        dataTable = new DataTable<Product>().setEntityName("products");
        dataTable.setPaginationEnabled(true);
        tableProducts = dataTable.getTable();
        VBox.setVgrow(dataTable, Priority.ALWAYS);

        toolbar.addColumnsButton(dataTable);
        toolbar.addRight(btnExcelMenu);
        toolbar.addRefreshButton(this::refreshData);

        TableColumn<Product, String> colName = DataTable.twoLineColumn(
                "Product",
                260,
                "cube",
                p -> p.getName() != null ? p.getName() : "",
                p -> {
                    StringBuilder sub = new StringBuilder();
                    if (p.getCode() != null && !p.getCode().isBlank()) sub.append(p.getCode());
                    if (p.getNameTamil() != null && !p.getNameTamil().trim().isEmpty()) {
                        if (!sub.isEmpty()) sub.append(" · ");
                        sub.append(p.getNameTamil().trim());
                    }
                    if (p.getBarcode() != null && !p.getBarcode().isBlank()) {
                        if (!sub.isEmpty()) sub.append(" · ");
                        sub.append(p.getBarcode());
                    }
                    return sub.toString();
                },
                Product::getImagePath
        );

        TableColumn<Product, String> colCat = DataTable.textColumn("Category", 120,
                p -> p.getCategoryName() != null ? p.getCategoryName() : "General");

        TableColumn<Product, Number> colSell = DataTable.currencyColumn("Price", 92, Product::getSellingRate);

        TableColumn<Product, Number> colWholesale = new TableColumn<>("Wholesale");
        colWholesale.setMinWidth(95);
        colWholesale.setCellValueFactory(c -> new SimpleDoubleProperty(c.getValue().getWholesaleRate()));
        colWholesale.setCellFactory(tc -> new TableCell<>() {
            @Override
            protected void updateItem(Number item, boolean empty) {
                super.updateItem(item, empty);
                if (empty || item == null) {
                    setText(null);
                    getStyleClass().remove("table-cell-numeric");
                } else {
                    double ws = item.doubleValue();
                    setText(ws > 0 ? FormatUtils.formatCurrency(ws) : "-");
                    if (!getStyleClass().contains("table-cell-numeric")) {
                        getStyleClass().add("table-cell-numeric");
                    }
                }
            }
        });

        TableColumn<Product, Number> colBox = new TableColumn<>("Box Price");
        colBox.setMinWidth(115);
        colBox.setCellValueFactory(c -> new SimpleDoubleProperty(c.getValue().getBoxSellingPrice()));
        colBox.setCellFactory(tc -> new TableCell<>() {
            @Override
            protected void updateItem(Number item, boolean empty) {
                super.updateItem(item, empty);
                if (empty || getTableRow() == null || getTableRow().getItem() == null) {
                    setText(null);
                    getStyleClass().remove("table-cell-numeric");
                } else {
                    Product p = getTableRow().getItem();
                    int pack = p.getPackSize() > 0 ? p.getPackSize() : 1;
                    double boxPrice = p.getBoxSellingPrice();
                    if (boxPrice <= 0 && pack <= 1) {
                        setText("-");
                    } else {
                        setText(FormatUtils.formatCurrency(boxPrice) + " (" + pack + ")");
                    }
                    if (!getStyleClass().contains("table-cell-numeric")) {
                        getStyleClass().add("table-cell-numeric");
                    }
                }
            }
        });

        TableColumn<Product, Number> colStock = DataTable.intColumn("Stock", 76, Product::getCurrentStock);

        TableColumn<Product, String> colStatus = DataTable.badgeColumn(
                "Status",
                114,
                ProductMasterView::resolveStockStatus,
                p -> switch (resolveStockStatus(p)) {
                    case "Out of Stock" -> StatusBadge.Tone.DANGER;
                    case "Low Stock" -> StatusBadge.Tone.WARNING;
                    default -> StatusBadge.Tone.SUCCESS;
                }
        );

        TableColumn<Product, Void> colAction = DataTable.actionsMenuColumn(p -> {
            MenuItem miEdit = new MenuItem("Edit Product", IconFactory.createIcon("edit", DesignTokens.TEXT_SECONDARY, 0.65));
            miEdit.setOnAction(e -> showProductForm(p));

            MenuItem miDelete = new MenuItem("Delete Product", IconFactory.createIcon("delete", DesignTokens.DANGER, 0.65));
            miDelete.setStyle("-fx-text-fill: " + DesignTokens.DANGER + ";");
            miDelete.setOnAction(e -> {
                if (AlertUtils.showConfirmation("Delete Product",
                        "Are you sure you want to delete product '" + p.getName() + "'?")) {
                    if (productRepository.delete(p.getId())) {
                        Notification.success("Product '" + p.getName() + "' deleted.");
                        refreshData();
                    } else {
                        AlertUtils.showError("Failed", "Unable to delete product.");
                    }
                }
            });
            return List.of(miEdit, miDelete);
        });

        tableProducts.getColumns().addAll(List.of(colName, colCat, colSell, colWholesale, colBox, colStock, colStatus, colAction));
        tableProducts.setRowFactory(tv -> {
            TableRow<Product> row = new TableRow<>();
            row.setOnMouseClicked(e -> {
                if (e.getClickCount() == 2 && !row.isEmpty()) {
                    showProductForm(row.getItem());
                }
            });
            return row;
        });

        VBox tableCard = new VBox(12, toolbar, dataTable);
        tableCard.getStyleClass().add("table-card");
        VBox.setVgrow(tableCard, Priority.ALWAYS);

        root.getChildren().addAll(pageHeader, tableCard);

        refreshData();
        return root;
    }

    private static String resolveStockStatus(Product p) {
        int st = p.getCurrentStock();
        if (st <= 0) return "Out of Stock";
        if (p.getMinStock() > 0 && st <= p.getMinStock()) return "Low Stock";
        return "In Stock";
    }

    private void reloadCategoryFilter() {
        if (comboCategoryFilter == null) return;
        String prev = comboCategoryFilter.getValue();
        EventHandler<ActionEvent> handler = comboCategoryFilter.getOnAction();
        comboCategoryFilter.setOnAction(null);
        comboCategoryFilter.getItems().clear();
        comboCategoryFilter.getItems().add("All Categories");
        comboCategoryFilter.getItems().addAll(categoryRepository.findAllNames());
        if (prev != null && comboCategoryFilter.getItems().contains(prev)) {
            comboCategoryFilter.setValue(prev);
        } else {
            comboCategoryFilter.getSelectionModel().select(0);
        }
        comboCategoryFilter.setOnAction(handler);
    }

    private void refreshData() {
        final long seq = loadSeq.incrementAndGet();
        dataTable.setLoading("Loading supermarket products...");
        CompletableFuture.supplyAsync(productRepository::findAll)
                .thenAccept(all -> Platform.runLater(() -> {
                    if (seq != loadSeq.get()) return;
                    allProductsCache = all != null ? all : List.of();
                    dataTable.setItems(allProductsCache);
                    filterProducts();
                }))
                .exceptionally(ex -> {
                    Platform.runLater(() -> {
                        if (seq != loadSeq.get()) return;
                        dataTable.setError("Failed to Load Products", ex.getMessage(), this::refreshData);
                    });
                    return null;
                });
    }

    private void filterProducts() {
        String q = searchInput != null ? searchInput.getText().toLowerCase() : "";
        String cat = comboCategoryFilter != null ? comboCategoryFilter.getValue() : null;
        String stFilter = comboStatusFilter != null ? comboStatusFilter.getValue() : "All Status";

        dataTable.setPredicate(p -> {
            boolean matchQ = q.isEmpty() ||
                    (p.getCode() != null && p.getCode().toLowerCase().contains(q)) ||
                    (p.getName() != null && p.getName().toLowerCase().contains(q)) ||
                    (p.getNameTamil() != null && p.getNameTamil().toLowerCase().contains(q)) ||
                    (p.getBarcode() != null && p.getBarcode().toLowerCase().contains(q)) ||
                    (p.getTags() != null && p.getTags().toLowerCase().contains(q)) ||
                    (p.getCategoryName() != null && p.getCategoryName().toLowerCase().contains(q));
            boolean matchCat = cat == null || "All Categories".equals(cat)
                    || (p.getCategoryName() != null && p.getCategoryName().equalsIgnoreCase(cat));
            boolean matchSt = stFilter == null || "All Status".equals(stFilter)
                    || stFilter.equals(resolveStockStatus(p));
            return matchQ && matchCat && matchSt;
        });

        int filteredCount = dataTable.getFilteredCount();
        int totalCount = dataTable.getTotalCount();
        if (filteredCount == 0 && totalCount == 0) {
            dataTable.setEmpty("products", "No Products Yet", "Click 'Add Product' to add your first supermarket item.");
        } else if (filteredCount == 0) {
            dataTable.setEmpty("search", "No Matching Products", "Try a different keyword, item code, or filter.");
        }

        if (lblCount != null) {
            lblCount.setText(filteredCount + " / " + totalCount);
            lblCount.setVisible(totalCount > 0);
            lblCount.setManaged(totalCount > 0);
        }
    }

    private double parseCleanDouble(TextField field, FormField ff, String fieldLabel, double defaultIfEmpty) {
        if (ff != null) ff.clearError();
        String raw = field.getText() == null ? "" : field.getText().trim();
        if (raw.isEmpty()) return defaultIfEmpty;
        String cleaned = raw.replaceAll("(?i)(rs\\.?|inr|₹|%|/-|,|\\s+)", "");
        if (cleaned.isEmpty()) return defaultIfEmpty;
        try {
            double val = Double.parseDouble(cleaned);
            if (Double.isNaN(val) || Double.isInfinite(val) || val < 0) {
                if (ff != null) ff.setError(fieldLabel + " must be 0 or more.");
                field.requestFocus();
                throw new IllegalArgumentException(fieldLabel);
            }
            return val;
        } catch (NumberFormatException e) {
            if (ff != null) ff.setError("Enter numbers only (e.g. 50 or 12.5)");
            field.requestFocus();
            field.selectAll();
            throw new IllegalArgumentException(fieldLabel);
        }
    }

    private int parseCleanInt(TextField field, FormField ff, String fieldLabel, int defaultIfEmpty) {
        if (ff != null) ff.clearError();
        String raw = field.getText() == null ? "" : field.getText().trim();
        if (raw.isEmpty()) return defaultIfEmpty;
        String cleaned = raw.replaceAll("(?i)(pcs|pieces|box|boxes|,|\\s+)", "");
        if (cleaned.isEmpty()) return defaultIfEmpty;
        try {
            int val = (int) Math.round(Double.parseDouble(cleaned));
            if (val < 0) {
                if (ff != null) ff.setError(fieldLabel + " cannot be negative.");
                field.requestFocus();
                throw new IllegalArgumentException(fieldLabel);
            }
            return val;
        } catch (NumberFormatException e) {
            if (ff != null) ff.setError("Enter whole numbers only (e.g. 10)");
            field.requestFocus();
            field.selectAll();
            throw new IllegalArgumentException(fieldLabel);
        }
    }

    private void showProductForm(Product existing) {
        Window owner = (tableProducts != null && tableProducts.getScene() != null)
                ? tableProducts.getScene().getWindow() : null;
        showProductForm(existing, owner);
    }

    private void showProductForm(Product existing, Window owner) {
        AppDialog dialog = new AppDialog(
                owner,
                existing == null ? "Add New Product" : "Edit Product",
                existing == null
                        ? "Add product identity, retail/wholesale pricing, inventory, and tax configuration."
                        : "Editing [" + existing.getCode() + "] " + existing.getName(),
                AppDialog.Size.LARGE
        );

        // Track dirty state cleanly after initial setup
        final boolean[] initialized = {false};
        final boolean[] dirty = {false};
        final boolean[] saving = {false};
        Runnable markDirty = () -> { if (initialized[0]) dirty[0] = true; };

        // --- Category Setup (Searchable Autocomplete with Live Suggestions) ---
        ComboBox<String> comboCat = new ComboBox<>();
        comboCat.setEditable(true);
        comboCat.setPromptText("Search or type category...");
        comboCat.setMaxWidth(Double.MAX_VALUE);
        comboCat.setVisibleRowCount(8);
        HBox.setHgrow(comboCat, Priority.ALWAYS);

        List<String> dbCats = categoryRepository.findAllNames();
        if (dbCats.isEmpty()) {
            categoryRepository.getOrCreateCategory("General");
            dbCats = categoryRepository.findAllNames();
        }
        List<String> allCatNames = new java.util.ArrayList<>(dbCats);
        final boolean[] updatingCatItems = {false};

        comboCat.getItems().setAll(allCatNames);
        if (existing != null && existing.getCategoryName() != null && !existing.getCategoryName().trim().isEmpty()) {
            comboCat.setValue(existing.getCategoryName());
        } else {
            String activeFilterCat = comboCategoryFilter != null ? comboCategoryFilter.getValue() : null;
            if (activeFilterCat != null && !"All Categories".equals(activeFilterCat) && allCatNames.contains(activeFilterCat)) {
                comboCat.setValue(activeFilterCat);
            } else if (!allCatNames.isEmpty()) {
                comboCat.getSelectionModel().select(0);
            }
        }

        TextField catEditor = comboCat.getEditor();
        catEditor.textProperty().addListener((obs, oldText, newText) -> {
            if (updatingCatItems[0] || !catEditor.isFocused()) return;
            String typed = newText != null ? newText : "";
            String q = typed.trim().toLowerCase();
            // Skip re-filtering when the editor text matches the currently selected item exactly
            if (comboCat.getSelectionModel().getSelectedItem() != null
                    && comboCat.getSelectionModel().getSelectedItem().equals(typed)) {
                return;
            }
            List<String> matches;
            if (q.isEmpty()) {
                matches = new java.util.ArrayList<>(allCatNames);
            } else {
                List<String> starts = new java.util.ArrayList<>();
                List<String> contains = new java.util.ArrayList<>();
                for (String cName : allCatNames) {
                    String lc = cName.toLowerCase();
                    if (lc.startsWith(q)) starts.add(cName);
                    else if (lc.contains(q)) contains.add(cName);
                }
                matches = new java.util.ArrayList<>(starts.size() + contains.size());
                matches.addAll(starts);
                matches.addAll(contains);
            }
            updatingCatItems[0] = true;
            try {
                int caret = catEditor.getCaretPosition();
                comboCat.getItems().setAll(matches);
                catEditor.setText(typed);
                catEditor.positionCaret(Math.min(caret, typed.length()));
                if (!matches.isEmpty()) {
                    comboCat.show();
                } else {
                    comboCat.hide();
                }
            } finally {
                updatingCatItems[0] = false;
            }
        });
        comboCat.showingProperty().addListener((obs, wasShowing, isShowing) -> {
            if (!isShowing && !updatingCatItems[0]) {
                updatingCatItems[0] = true;
                try {
                    String curText = catEditor.getText();
                    comboCat.getItems().setAll(allCatNames);
                    if (curText != null && !curText.isBlank()) {
                        catEditor.setText(curText);
                    }
                } finally {
                    updatingCatItems[0] = false;
                }
            }
        });

        String initialCode = existing != null
                ? existing.getCode()
                : productRepository.generateNextProductCodeForCategory(comboCat.getValue());
        Label lblCodeBadge = new Label("CODE: " + initialCode);
        lblCodeBadge.getStyleClass().addAll("status-badge", "badge-info");
        dialog.getFooter().addLeft(lblCodeBadge);

        // --- General Information Inputs ---
        TextField txtName = new TextField(existing != null ? existing.getName() : "");
        txtName.setPromptText("e.g. Ponni Boiled Rice 1kg");
        FormField fName = new FormField("English Product Name", true, txtName);

        TextField txtNameTamil = new TextField(existing != null && existing.getNameTamil() != null ? existing.getNameTamil() : "");
        txtNameTamil.setPromptText("e.g. பொன்னி புழுங்கல் அரிசி 1கிலோ");
        txtNameTamil.getStyleClass().add("tamil-text");
        HBox.setHgrow(txtNameTamil, Priority.ALWAYS);

        Button btnAutoTamil = new Button("Auto");
        btnAutoTamil.getStyleClass().add("btn-subtle");
        btnAutoTamil.setTooltip(new Tooltip("Auto-translate English name to Tamil"));
        HBox tamilInputRow = new HBox(6, txtNameTamil, btnAutoTamil);
        tamilInputRow.setAlignment(Pos.CENTER_LEFT);
        FormField fTamil = new FormField("Tamil Name", false, "Auto-translates from English name", tamilInputRow);

        final boolean[] programmaticTamilUpdate = {false};
        final boolean[] userEditedTamil = {existing != null && existing.getNameTamil() != null && !existing.getNameTamil().trim().isEmpty()};
        txtNameTamil.textProperty().addListener((obs, o, n) -> {
            if (!programmaticTamilUpdate[0]) {
                userEditedTamil[0] = (n != null && !n.trim().isEmpty());
                markDirty.run();
            }
        });

        Runnable runAutoTranslate = () -> {
            String en = txtName.getText() == null ? "" : txtName.getText().trim();
            if (en.isEmpty()) {
                if (!userEditedTamil[0]) {
                    programmaticTamilUpdate[0] = true;
                    txtNameTamil.setText("");
                    programmaticTamilUpdate[0] = false;
                }
                return;
            }
            TamilTranslator.translateAsync(en, ta -> Platform.runLater(() -> {
                if (!userEditedTamil[0] && en.equals(txtName.getText() == null ? "" : txtName.getText().trim())) {
                    programmaticTamilUpdate[0] = true;
                    txtNameTamil.setText(ta);
                    programmaticTamilUpdate[0] = false;
                }
            }));
        };

        PauseTransition tamilDebounce = new PauseTransition(Duration.millis(480));
        tamilDebounce.setOnFinished(ev -> runAutoTranslate.run());
        txtName.textProperty().addListener((obs, o, n) -> {
            markDirty.run();
            fName.clearError();
            if (!userEditedTamil[0]) {
                tamilDebounce.playFromStart();
            }
        });
        btnAutoTamil.setOnAction(e -> {
            userEditedTamil[0] = false;
            runAutoTranslate.run();
        });

        Button btnQuickAddCat = new Button();
        btnQuickAddCat.setGraphic(IconFactory.createIcon("plus", DesignTokens.PRIMARY, 0.72));
        btnQuickAddCat.getStyleClass().add("btn-primary-outline");
        btnQuickAddCat.setMinSize(38, 38);
        btnQuickAddCat.setPrefSize(38, 38);
        btnQuickAddCat.setStyle("-fx-padding: 0;");
        btnQuickAddCat.setTooltip(new Tooltip("Add New Category"));
        btnQuickAddCat.setOnAction(e -> CategoryManagerDialog.promptQuickAdd(categoryRepository).ifPresent(newName -> {
            List<String> refreshed = categoryRepository.findAllNames();
            allCatNames.clear();
            allCatNames.addAll(refreshed);
            updatingCatItems[0] = true;
            try {
                comboCat.getItems().setAll(allCatNames);
                comboCat.setValue(newName);
            } finally {
                updatingCatItems[0] = false;
            }
            reloadCategoryFilter();
            markDirty.run();
        }));
        HBox catInputBox = new HBox(6, comboCat, btnQuickAddCat);
        catInputBox.setAlignment(Pos.CENTER_LEFT);
        FormField fCat = new FormField("Category", true, catInputBox);

        TextField txtCode = new TextField(initialCode);
        txtCode.setPromptText("e.g. 101");
        FormField fCode = new FormField("Product Code", true, txtCode);

        final boolean[] manualCodeEdit = {false};
        final boolean[] updatingCode = {false};
        txtCode.textProperty().addListener((o, a, b) -> {
            lblCodeBadge.setText("CODE: " + (b == null || b.isBlank() ? "-" : b.trim()));
            fCode.clearError();
            markDirty.run();
            if (existing == null && !updatingCode[0]) {
                manualCodeEdit[0] = b != null && !b.trim().isEmpty();
            }
        });
        comboCat.valueProperty().addListener((o, ov, nv) -> {
            markDirty.run();
            if (existing == null && !manualCodeEdit[0]) {
                String chosenCat = nv;
                if ((chosenCat == null || chosenCat.isBlank()) && comboCat.getEditor() != null) {
                    chosenCat = comboCat.getEditor().getText();
                }
                String next = productRepository.generateNextProductCodeForCategory(chosenCat);
                updatingCode[0] = true;
                txtCode.setText(next);
                updatingCode[0] = false;
            }
        });

        TextField txtBarcode = new TextField(existing != null && existing.getBarcode() != null ? existing.getBarcode() : "");
        txtBarcode.setPromptText("Scan barcode (optional)");
        FormField fBarcode = new FormField("Barcode", false, txtBarcode);
        txtBarcode.textProperty().addListener((o, a, b) -> { fBarcode.clearError(); markDirty.run(); });

        TextField txtTags = new TextField(existing != null && existing.getTags() != null ? existing.getTags() : "");
        txtTags.setPromptText("Short search words, e.g. arisi rice ponni");
        FormField fTags = new FormField("Search Tags", false, "Comma or space separated quick search keywords", txtTags);
        txtTags.textProperty().addListener((o, a, b) -> markDirty.run());

        FormSection secGeneral = new FormSection("General Information", "Product names, category, item code, barcode, and search tags.", 2);
        secGeneral.add(fName, 0, 0)
                  .add(fTamil, 1, 0)
                  .add(fCat, 0, 1)
                  .add(fCode, 1, 1)
                  .add(fBarcode, 0, 2)
                  .add(fTags, 1, 2);

        // Product Image Upload Component
        ImageUpload imageUpload = new ImageUpload(dialog::getStage, 156);
        imageUpload.loadExisting(existing != null ? existing.getImagePath() : null);

        VBox imageBox = new VBox(10);
        imageBox.getStyleClass().add("form-section-box");
        imageBox.setPrefWidth(220);
        imageBox.setMinWidth(210);
        imageBox.setAlignment(Pos.TOP_CENTER);
        Label lblImgHead = new Label("Product Image");
        lblImgHead.getStyleClass().add("form-section-title");
        Label lblImgHint = new Label("PNG or JPG recommended");
        lblImgHint.getStyleClass().add("text-caption");
        imageBox.getChildren().addAll(lblImgHead, imageUpload, lblImgHint);

        HBox topSplit = new HBox(16, secGeneral, imageBox);
        HBox.setHgrow(secGeneral, Priority.ALWAYS);

        // --- Section 2: Pricing ---
        TextField txtPurPrice = new TextField(existing != null ? String.valueOf(existing.getPurchaseRate()) : "0.00");
        FormField fPur = new FormField("Purchase Price (₹)", false, txtPurPrice);

        TextField txtMrp = new TextField(existing != null ? String.valueOf(existing.getMrp()) : "0.00");
        FormField fMrp = new FormField("MRP (₹)", false, txtMrp);

        TextField txtSellPrice = new TextField(existing != null ? String.valueOf(existing.getSellingRate()) : "0.00");
        FormField fSell = new FormField("Retail Selling Price (₹)", true, txtSellPrice);

        double initWholesale = existing != null ? existing.getWholesaleRate() : 0.0;
        TextField txtWholesalePrice = new TextField(initWholesale > 0 ? String.valueOf(initWholesale) : "0.00");
        FormField fWholesale = new FormField("Wholesale Price (₹)", false, txtWholesalePrice);

        TextField txtPackSize = new TextField(existing != null && existing.getPackSize() > 0 ? String.valueOf(existing.getPackSize()) : "10");
        HBox packChips = new HBox(5);
        packChips.setAlignment(Pos.CENTER_LEFT);

        double initBoxPrice = existing != null ? existing.getBoxSellingPrice() : 0.0;
        TextField txtBoxSellPrice = new TextField(initBoxPrice > 0 ? String.valueOf(initBoxPrice) : "0.00");
        FormField fBoxSell = new FormField("Box Selling Price (₹)", false, "Auto-calculated if left 0 for packs > 1", txtBoxSellPrice);

        Runnable autoCalcBox = () -> {
            try {
                double piece = parseCleanDouble(txtSellPrice, fSell, "Retail Selling Price", 0.0);
                int pack = parseCleanInt(txtPackSize, null, "Pack Size", 1);
                if (piece > 0 && pack > 1) {
                    double calculated = Math.round(piece * pack * 100.0) / 100.0;
                    txtBoxSellPrice.setText(String.valueOf(calculated));
                }
            } catch (Exception ignored) {}
        };

        for (int pVal : new int[]{1, 6, 10, 12, 20, 24}) {
            Button chip = new Button(String.valueOf(pVal));
            chip.getStyleClass().add("btn-subtle");
            chip.setStyle("-fx-padding: 2px 8px; -fx-font-size: 11px; -fx-min-height: 24px;");
            chip.setOnAction(e -> {
                txtPackSize.setText(String.valueOf(pVal));
                autoCalcBox.run();
                markDirty.run();
            });
            packChips.getChildren().add(chip);
        }
        VBox packBox = new VBox(5, txtPackSize, packChips);
        FormField fPack = new FormField("Pack Size (Pcs / Box)", false, packBox);

        txtSellPrice.focusedProperty().addListener((obs, oldV, focused) -> {
            if (!focused && (txtBoxSellPrice.getText().isEmpty() || "0.00".equals(txtBoxSellPrice.getText()) || "0.0".equals(txtBoxSellPrice.getText()))) {
                autoCalcBox.run();
            }
        });
        txtPackSize.focusedProperty().addListener((obs, oldV, focused) -> {
            if (!focused && (txtBoxSellPrice.getText().isEmpty() || "0.00".equals(txtBoxSellPrice.getText()) || "0.0".equals(txtBoxSellPrice.getText()))) {
                autoCalcBox.run();
            }
        });

        StatusBadge marginBadge = StatusBadge.of("Margin: ₹ 0.00 (0.0%)", StatusBadge.Tone.SUCCESS);
        Runnable updateMargin = () -> {
            try {
                double buy = Double.parseDouble(txtPurPrice.getText().trim());
                double sell = Double.parseDouble(txtSellPrice.getText().trim());
                double diff = sell - buy;
                double pct = buy > 0 ? (diff / buy) * 100.0 : 0.0;
                marginBadge.setText(String.format("Margin: ₹ %.2f (%.1f%%)", diff, pct));
                marginBadge.setTone(diff >= 0 ? StatusBadge.Tone.SUCCESS : StatusBadge.Tone.DANGER);
            } catch (Exception ignored) {}
        };
        txtPurPrice.textProperty().addListener((o, a, b) -> { updateMargin.run(); markDirty.run(); });
        txtSellPrice.textProperty().addListener((o, a, b) -> { updateMargin.run(); fSell.clearError(); markDirty.run(); });
        txtMrp.textProperty().addListener((o, a, b) -> markDirty.run());
        txtWholesalePrice.textProperty().addListener((o, a, b) -> markDirty.run());
        txtPackSize.textProperty().addListener((o, a, b) -> markDirty.run());
        txtBoxSellPrice.textProperty().addListener((o, a, b) -> markDirty.run());
        updateMargin.run();

        FormSection secPricing = new FormSection("Pricing", "Purchase cost, MRP, retail, wholesale, pack size, and box selling rates.", 3);
        secPricing.add(fPur, 0, 0)
                  .add(fMrp, 1, 0)
                  .add(fSell, 2, 0)
                  .add(fWholesale, 0, 1)
                  .add(fPack, 1, 1)
                  .add(fBoxSell, 2, 1);
        HBox pricingHead = new HBox(10, new Label(""), marginBadge);
        pricingHead.setAlignment(Pos.CENTER_RIGHT);
        secPricing.getChildren().add(1, pricingHead);

        // --- Section 3: Inventory ---
        int initStock = existing != null ? existing.getCurrentStock() : 0;
        TextField txtOpeningStock = new TextField(String.valueOf(initStock));
        FormField fStock = new FormField(existing == null ? "Opening Stock (Pcs)" : "Current Stock (Pcs)", false, txtOpeningStock);
        txtOpeningStock.textProperty().addListener((o, a, b) -> markDirty.run());

        TextField txtMinStock = new TextField(existing != null ? String.valueOf(existing.getMinStock()) : "10");
        FormField fMinStock = new FormField("Minimum Stock Alert (Pcs)", false, "Triggers Low Stock status badge", txtMinStock);
        txtMinStock.textProperty().addListener((o, a, b) -> markDirty.run());

        DatePicker dpExpiry = new DatePicker();
        dpExpiry.setPromptText("YYYY-MM-DD (optional)");
        dpExpiry.setMaxWidth(Double.MAX_VALUE);
        if (existing != null && existing.getExpiryDate() != null && !existing.getExpiryDate().isBlank()) {
            try {
                dpExpiry.setValue(LocalDate.parse(existing.getExpiryDate().trim()));
            } catch (Exception ignored) {}
        }
        dpExpiry.valueProperty().addListener((o, a, b) -> markDirty.run());
        FormField fExpiry = new FormField("Expiry Date", false, dpExpiry);

        FormSection secInventory = new FormSection("Inventory", "Stock balance, low-stock warning threshold, and product expiry date.", 3);
        secInventory.add(fStock, 0, 0)
                    .add(fMinStock, 1, 0)
                    .add(fExpiry, 2, 0);

        // --- Section 4: Tax & Additional Details ---
        TextField txtHsn = new TextField(existing != null && existing.getHsnCode() != null ? existing.getHsnCode() : "");
        txtHsn.setPromptText("HSN (optional)");
        FormField fHsn = new FormField("HSN Code", false, txtHsn);
        txtHsn.textProperty().addListener((o, a, b) -> markDirty.run());

        TextField txtGst = new TextField(existing != null ? String.valueOf(existing.getGstPercent()) : "0.0");
        txtGst.setPromptText("0, 5, 12, 18");
        txtGst.textProperty().addListener((o, a, b) -> markDirty.run());
        HBox gstChips = new HBox(5);
        gstChips.setAlignment(Pos.CENTER_LEFT);
        for (int gVal : new int[]{0, 5, 12, 18, 28}) {
            Button chip = new Button(gVal + "%");
            chip.getStyleClass().add("btn-subtle");
            chip.setStyle("-fx-padding: 2px 8px; -fx-font-size: 11px; -fx-min-height: 24px;");
            chip.setOnAction(e -> { txtGst.setText(String.valueOf(gVal)); markDirty.run(); });
            gstChips.getChildren().add(chip);
        }
        VBox gstBox = new VBox(5, txtGst, gstChips);
        FormField fGst = new FormField("GST Percentage (%)", false, gstBox);

        FormSection secTax = new FormSection("Tax & Additional Details", "GST slab and HSN classification for tax invoices and reports.", 2);
        secTax.add(fHsn, 0, 0)
              .add(fGst, 1, 0);

        VBox content = new VBox(16, topSplit, secPricing, secInventory, secTax);
        dialog.setContent(content);

        // --- Unsaved Changes Guard ---
        dialog.setBeforeCloseGuard(() -> {
            if (saving[0]) return false;
            boolean imageChanged = imageUpload.getSelectedFile() != null || imageUpload.isRemovedExisting();
            if (!dirty[0] && !imageChanged) return true;
            return AlertUtils.showConfirmation("Unsaved Changes",
                    "You have unsaved changes to this product. Discard changes and close?");
        });

        // --- Footer Actions ---
        dialog.getFooter().addCancel("Cancel", dialog::requestClose);
        Button btnSave = dialog.getFooter().addPrimary(existing == null ? "Save Product" : "Save Changes", null);
        btnSave.setGraphic(IconFactory.createIcon("check", "#FFFFFF", 0.72));

        btnSave.setOnAction(e -> {
            if (saving[0]) return;
            String name = txtName.getText().trim();
            String code = txtCode.getText().trim();
            String bc = txtBarcode.getText().trim();

            if (name.isEmpty()) {
                fName.setError("Product name is required.");
                txtName.requestFocus();
                return;
            }
            if (code.isEmpty()) {
                fCode.setError("Product code is required.");
                txtCode.requestFocus();
                return;
            }

            int selfId = existing != null ? existing.getId() : -1;
            for (Product other : productRepository.findAll()) {
                if (other.getId() == selfId) continue;
                boolean codeClash = code.equalsIgnoreCase(other.getCode()) || code.equals(other.getBarcode());
                boolean barcodeClash = !bc.isEmpty() && (bc.equals(other.getBarcode()) || bc.equalsIgnoreCase(other.getCode()));
                if (codeClash) {
                    fCode.setError("Already used by [" + other.getCode() + "] " + other.getName());
                    txtCode.requestFocus();
                    return;
                }
                if (barcodeClash) {
                    fBarcode.setError("Barcode already used by [" + other.getCode() + "] " + other.getName());
                    txtBarcode.requestFocus();
                    return;
                }
            }

            try {
                double sell = parseCleanDouble(txtSellPrice, fSell, "Retail Selling Price", 0.0);
                if (sell <= 0) {
                    fSell.setError("Selling price must be greater than 0.");
                    txtSellPrice.requestFocus();
                    return;
                }
                double pur = parseCleanDouble(txtPurPrice, fPur, "Purchase Price", 0.0);
                double wholesale = parseCleanDouble(txtWholesalePrice, fWholesale, "Wholesale Price", 0.0);
                int pack = Math.max(1, parseCleanInt(txtPackSize, fPack, "Pack Size", 1));
                double boxSell = parseCleanDouble(txtBoxSellPrice, fBoxSell, "Box Selling Price", 0.0);
                if (boxSell <= 0 && pack > 1) {
                    boxSell = Math.round(sell * pack * 100.0) / 100.0;
                }
                double mrpVal = parseCleanDouble(txtMrp, fMrp, "MRP", 0.0);
                double gstVal = parseCleanDouble(txtGst, fGst, "GST Percentage", 0.0);
                int opStock = parseCleanInt(txtOpeningStock, fStock, existing == null ? "Opening Stock" : "Current Stock", 0);
                int minStk = parseCleanInt(txtMinStock, fMinStock, "Minimum Stock", 10);

                saving[0] = true;
                btnSave.setDisable(true);

                String resolvedImagePath = existing != null ? existing.getImagePath() : null;
                if (imageUpload.isRemovedExisting()) {
                    resolvedImagePath = null;
                } else if (imageUpload.getSelectedFile() != null) {
                    File selected = imageUpload.getSelectedFile();
                    try {
                        String destDir = AppConfig.getImagesDirectory();
                        String ext = "";
                        int dotIdx = selected.getName().lastIndexOf('.');
                        if (dotIdx > 0) ext = selected.getName().substring(dotIdx);
                        String codeStr = code.isEmpty() ? "prod" : code;
                        File dest = new File(destDir, "prod_" + codeStr + "_" + System.currentTimeMillis() + ext);
                        Files.copy(selected.toPath(), dest.toPath(), StandardCopyOption.REPLACE_EXISTING);
                        resolvedImagePath = dest.getAbsolutePath();
                    } catch (Exception ex) {
                        saving[0] = false;
                        btnSave.setDisable(false);
                        AlertUtils.showError("Image Upload Error", "Failed to save image: " + ex.getMessage());
                        return;
                    }
                }

                Product prod = existing != null ? existing : new Product();
                prod.setCode(code);
                prod.setName(name);
                prod.setNameTamil(txtNameTamil.getText().trim());
                prod.setTags(ProductRepository.normalizeTags(txtTags.getText()));
                prod.setBarcode(bc);
                prod.setHsnCode(txtHsn.getText().trim());
                prod.setExpiryDate(dpExpiry.getValue() != null ? dpExpiry.getValue().toString() : null);
                prod.setMinStock(minStk);

                String catText = comboCat.isEditable() ? comboCat.getEditor().getText() : comboCat.getValue();
                if (catText == null || catText.trim().isEmpty()) catText = comboCat.getValue();
                String chosenCat = (catText != null && !catText.trim().isEmpty()) ? catText.trim() : "General";
                prod.setCategoryId(null);
                prod.setCategoryName(chosenCat);

                prod.setPackSize(pack);
                prod.setPurchaseRate(pur);
                prod.setSellingRate(sell);
                prod.setWholesaleRate(wholesale);
                prod.setBoxSellingPrice(boxSell);
                prod.setRetailRate(sell);
                prod.setMrp(mrpVal > 0 ? mrpVal : sell);
                prod.setGstPercent(gstVal);
                if (existing == null) {
                    prod.setOpeningStock(opStock);
                }
                prod.setCurrentStock(opStock);
                prod.setImagePath(resolvedImagePath);

                boolean ok = existing != null ? productRepository.update(prod) : productRepository.save(prod);
                if (ok) {
                    dirty[0] = false;
                    saving[0] = false;
                    dialog.closeForce();
                    Notification.success("Product '" + name + "' saved (" + code + ").");
                    if (onExternalSaved != null) {
                        onExternalSaved.accept(prod);
                    }
                    if (tableProducts != null) {
                        reloadCategoryFilter();
                        refreshData();
                    }
                } else {
                    saving[0] = false;
                    btnSave.setDisable(false);
                    AlertUtils.showError("Save Error", "Unable to save product. Check if Code already exists.");
                }
            } catch (IllegalArgumentException ex) {
                saving[0] = false;
                btnSave.setDisable(false);
            }
        });

        initialized[0] = true;
        Platform.runLater(txtName::requestFocus);
        dialog.showAndWait();
    }

    private void exportExcelProducts() {
        FileChooser chooser = new FileChooser();
        chooser.setTitle("Save Products Excel");
        chooser.setInitialFileName("products_master_" + System.currentTimeMillis() + ".xlsx");
        chooser.getExtensionFilters().add(new FileChooser.ExtensionFilter("Excel Files", "*.xlsx"));
        File file = chooser.showSaveDialog(tableProducts.getScene().getWindow());

        if (file != null) {
            boolean ok = ExcelProductImporter.exportProductsToExcel(file, productRepository);
            if (ok) {
                Notification.success("Exported products to " + file.getName());
            } else {
                AlertUtils.showError("Export Failed", "Could not export products to Excel.");
            }
        }
    }

    private void importExcelProducts() {
        FileChooser chooser = new FileChooser();
        chooser.setTitle("Select Products Excel File (.xlsx / .xls)");
        chooser.getExtensionFilters().add(new FileChooser.ExtensionFilter("Excel Files", "*.xlsx", "*.xls"));
        File file = chooser.showOpenDialog(tableProducts.getScene().getWindow());

        if (file != null) {
            ExcelProductImporter.ImportResult result = ExcelProductImporter.importProductsFromExcel(file, productRepository);
            if (result.getSuccessCount() > 0) {
                String msg = String.format("Added: %d  |  Updated: %d  |  Failed: %d",
                        result.getInsertedCount(), result.getUpdatedCount(), result.getFailedCount());
                if (!result.getErrors().isEmpty()) {
                    msg += "\n\nNotes:\n" + result.getErrors().stream().limit(5).collect(Collectors.joining("\n"));
                }
                AlertUtils.showSuccess("Products Imported", msg);
                reloadCategoryFilter();
                refreshData();
            } else {
                AlertUtils.showError("Import Failed", "No products were imported.\n" + String.join("\n", result.getErrors().stream().limit(8).toList()));
            }
        }
    }

    private void downloadSampleExcelTemplate() {
        FileChooser chooser = new FileChooser();
        chooser.setTitle("Save Sample Products Excel Template");
        chooser.setInitialFileName("Sample_Products_Import_Template.xlsx");
        chooser.getExtensionFilters().add(new FileChooser.ExtensionFilter("Excel Files", "*.xlsx"));
        File file = chooser.showSaveDialog(tableProducts.getScene().getWindow());

        if (file != null) {
            boolean ok = ExcelProductImporter.generateSampleTemplate(file);
            if (ok) {
                Notification.success("Saved template: " + file.getName());
            } else {
                AlertUtils.showError("Save Failed", "Could not generate sample template.");
            }
        }
    }
}
