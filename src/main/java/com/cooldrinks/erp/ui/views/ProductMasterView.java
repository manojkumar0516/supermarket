package com.cooldrinks.erp.ui.views;

import com.cooldrinks.erp.config.AppConfig;
import com.cooldrinks.erp.model.Product;
import com.cooldrinks.erp.repository.CategoryRepository;
import com.cooldrinks.erp.repository.ProductRepository;
import com.cooldrinks.erp.utils.AlertUtils;
import com.cooldrinks.erp.utils.ExcelProductImporter;
import com.cooldrinks.erp.utils.FormatUtils;
import javafx.application.Platform;
import javafx.beans.property.SimpleIntegerProperty;
import javafx.beans.property.SimpleStringProperty;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.*;
import javafx.scene.image.Image;
import javafx.scene.image.ImageView;
import javafx.scene.layout.*;
import javafx.scene.shape.Rectangle;
import javafx.stage.FileChooser;
import javafx.stage.Modality;
import javafx.stage.Stage;

import java.io.File;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.util.List;
import java.util.stream.Collectors;

public class ProductMasterView {
    private final ProductRepository productRepository = new ProductRepository();
    private final CategoryRepository categoryRepository = new CategoryRepository();
    private TableView<Product> tableProducts;
    private final ObservableList<Product> productList = FXCollections.observableArrayList();
    private TextField txtSearch;
    private ComboBox<String> comboCategoryFilter;
    private Label lblCount;
    private java.util.function.Consumer<Product> onExternalSaved;
    private List<Product> allProductsCache = List.of();

    public static void showProductFormDialog(javafx.stage.Window owner, Product existing,
                                             java.util.function.Consumer<Product> onSaved) {
        ProductMasterView view = new ProductMasterView();
        view.onExternalSaved = onSaved;
        view.showProductForm(existing, owner);
    }

    public Node getView() {
        VBox root = new VBox(12);
        root.setPadding(new Insets(10));

        // 1. Clean Header & Search Toolbar Card
        VBox topCard = new VBox(10);
        topCard.setPadding(new Insets(14, 16, 14, 16));
        topCard.setStyle("-fx-background-color: #FFFFFF; -fx-background-radius: 10px; -fx-border-color: #E2E8F0; -fx-border-radius: 10px;");

        HBox titleRow = new HBox(10);
        titleRow.setAlignment(Pos.CENTER_LEFT);
        Label lblPageHead = new Label("Products Catalog");
        lblPageHead.setStyle("-fx-font-size: 18px; -fx-font-weight: 800; -fx-text-fill: #0F172A;");
        lblCount = new Label();
        lblCount.setStyle("-fx-font-size: 11.5px; -fx-text-fill: #475569; -fx-font-weight: 700; -fx-background-color: #F1F5F9; -fx-padding: 3px 10px; -fx-background-radius: 12px;");
        Region titleSpacer = new Region();
        HBox.setHgrow(titleSpacer, Priority.ALWAYS);

        Button btnManageCategories = new Button("Categories");
        btnManageCategories.setGraphic(com.cooldrinks.erp.ui.IconFactory.createSidebarIcon("inventory", "#334155"));
        btnManageCategories.getStyleClass().add("btn-subtle");
        btnManageCategories.setTooltip(new Tooltip("Add, rename, or delete categories"));
        btnManageCategories.setOnAction(e -> new CategoryManagerDialog(() -> {
            reloadCategoryFilter();
            refreshData();
        }).show(root.getScene().getWindow()));

        MenuButton btnExcelMenu = new MenuButton("Excel");
        btnExcelMenu.getStyleClass().add("btn-subtle");
        btnExcelMenu.setMinWidth(Region.USE_PREF_SIZE);
        MenuItem miExport = new MenuItem("Export Products (.xlsx)");
        miExport.setOnAction(e -> exportExcelProducts());
        MenuItem miImport = new MenuItem("Import Products (.xlsx)");
        miImport.setOnAction(e -> importExcelProducts());
        MenuItem miSample = new MenuItem("Sample Template");
        miSample.setOnAction(e -> downloadSampleExcelTemplate());
        btnExcelMenu.getItems().addAll(miExport, miImport, miSample);

        Button btnAddProduct = new Button("+ Add Product");
        btnAddProduct.getStyleClass().add("btn-primary");
        btnAddProduct.setMinWidth(Region.USE_PREF_SIZE);
        btnAddProduct.setOnAction(e -> showProductForm(null));
        titleRow.getChildren().addAll(lblPageHead, lblCount, titleSpacer, btnExcelMenu, btnManageCategories, btnAddProduct);

        HBox toolbar = new HBox(10);
        toolbar.setAlignment(Pos.CENTER_LEFT);

        txtSearch = new TextField();
        txtSearch.setPromptText("Search by code (101), product name, Tamil name, or barcode...");
        HBox.setHgrow(txtSearch, Priority.ALWAYS);
        txtSearch.textProperty().addListener((obs, oldV, newV) -> filterProducts());

        comboCategoryFilter = new ComboBox<>();
        comboCategoryFilter.setPrefWidth(210);
        reloadCategoryFilter();
        comboCategoryFilter.setOnAction(e -> filterProducts());

        toolbar.getChildren().addAll(txtSearch, comboCategoryFilter);
        topCard.getChildren().addAll(titleRow, toolbar);

        // 2. Clean Product Table (Columns: Item Code, Name + Image + Tamil, Barcode, Category, Piece Price, Box Price, Stock, Status, Actions)
        tableProducts = new TableView<>(productList);
        tableProducts.setPlaceholder(new Label("No products found. Click '+ ADD PRODUCT' to create one."));
        VBox.setVgrow(tableProducts, Priority.ALWAYS);

        TableColumn<Product, String> colCode = new TableColumn<>("Item Code");
        colCode.setCellValueFactory(cell -> new SimpleStringProperty(cell.getValue().getCode()));
        colCode.setPrefWidth(85);
        colCode.setStyle("-fx-alignment: CENTER; -fx-font-weight: bold; -fx-text-fill: #2563EB;");

        TableColumn<Product, Void> colName = new TableColumn<>("Product Name");
        colName.setPrefWidth(280);
        colName.setCellFactory(param -> new TableCell<>() {
            private final ImageView imgThumb = new ImageView();
            private final StackPane imgContainer = new StackPane(imgThumb);
            private final Label lblEn = new Label();
            private final Label lblTa = new Label();
            private final VBox textContainer = new VBox(2, lblEn, lblTa);
            private final HBox cellBox = new HBox(8, imgContainer, textContainer);
            {
                imgThumb.setFitWidth(32);
                imgThumb.setFitHeight(32);
                imgThumb.setPreserveRatio(true);
                imgContainer.setPrefSize(32, 32);
                imgContainer.setMinSize(32, 32);
                imgContainer.setMaxSize(32, 32);
                imgContainer.setStyle("-fx-background-color: #F1F5F9; -fx-background-radius: 6px; -fx-border-color: #E2E8F0; -fx-border-radius: 6px;");

                Rectangle clip = new Rectangle(32, 32);
                clip.setArcWidth(6);
                clip.setArcHeight(6);
                imgThumb.setClip(clip);

                lblEn.setStyle("-fx-font-weight: 600; -fx-text-fill: #0F172A; -fx-font-size: 12px;");
                lblTa.setStyle("-fx-font-size: 11px; -fx-text-fill: #64748B;");
                textContainer.setAlignment(Pos.CENTER_LEFT);
                cellBox.setAlignment(Pos.CENTER_LEFT);
            }
            @Override
            protected void updateItem(Void item, boolean empty) {
                super.updateItem(item, empty);
                if (empty || getIndex() < 0 || getIndex() >= getTableView().getItems().size()) {
                    setGraphic(null);
                } else {
                    Product p = getTableView().getItems().get(getIndex());
                    String bc = (p.getBarcode() != null && !p.getBarcode().isBlank()) ? "  •  " + p.getBarcode() : "";
                    String exp = (p.getExpiryDate() != null && !p.getExpiryDate().isBlank()) ? "  •  Exp: " + p.getExpiryDate() : "";
                    lblEn.setText(p.getName());
                    String taTxt = (p.getNameTamil() != null && !p.getNameTamil().trim().isEmpty()) ? p.getNameTamil() : "";
                    String subTxt = taTxt + bc + exp;
                    if (!subTxt.isBlank()) {
                        lblTa.setText(subTxt.trim());
                        lblTa.setVisible(true);
                        lblTa.setManaged(true);
                    } else {
                        lblTa.setText("");
                        lblTa.setVisible(false);
                        lblTa.setManaged(false);
                    }

                    // Load thumbnail if image exists
                    boolean hasImg = false;
                    if (p.getImagePath() != null && !p.getImagePath().trim().isEmpty()) {
                        try {
                            File f = new File(p.getImagePath());
                            if (f.exists()) {
                                Image img = new Image(f.toURI().toString(), 32, 32, true, true);
                                imgThumb.setImage(img);
                                hasImg = true;
                            }
                        } catch (Exception ignored) {}
                    }
                    if (!hasImg) {
                        imgThumb.setImage(null);
                    }
                    setGraphic(cellBox);
                }
            }
        });

        TableColumn<Product, String> colBar = new TableColumn<>("Barcode");
        colBar.setCellValueFactory(cell -> new SimpleStringProperty(cell.getValue().getBarcode() != null && !cell.getValue().getBarcode().isEmpty() ? cell.getValue().getBarcode() : "-"));
        colBar.setPrefWidth(120);

        TableColumn<Product, String> colCat = new TableColumn<>("Category");
        colCat.setCellValueFactory(cell -> new SimpleStringProperty(cell.getValue().getCategoryName() != null ? cell.getValue().getCategoryName() : "General"));
        colCat.setPrefWidth(140);

        TableColumn<Product, String> colSell = new TableColumn<>("Piece Price (Rs.)");
        colSell.setCellValueFactory(cell -> new SimpleStringProperty(FormatUtils.formatTwoDecimals(cell.getValue().getSellingRate())));
        colSell.setPrefWidth(110);
        colSell.setStyle("-fx-alignment: CENTER-RIGHT; -fx-font-weight: 700;");

        TableColumn<Product, String> colWholesale = new TableColumn<>("Wholesale (Rs.)");
        colWholesale.setCellValueFactory(cell -> {
            double ws = cell.getValue().getWholesaleRate();
            return new SimpleStringProperty(ws > 0 ? FormatUtils.formatTwoDecimals(ws) : "-");
        });
        colWholesale.setPrefWidth(115);
        colWholesale.setStyle("-fx-alignment: CENTER-RIGHT; -fx-font-weight: 700; -fx-text-fill: #B45309;");

        TableColumn<Product, String> colBox = new TableColumn<>("Box Price (Rs.)");
        colBox.setCellValueFactory(cell -> {
            Product p = cell.getValue();
            int pack = p.getPackSize() > 0 ? p.getPackSize() : 1;
            double boxPrice = p.getBoxSellingPrice();
            if (boxPrice <= 0 && pack <= 1) {
                return new SimpleStringProperty(FormatUtils.formatTwoDecimals(0.0));
            }
            return new SimpleStringProperty(FormatUtils.formatTwoDecimals(boxPrice) + " (" + pack + " pcs)");
        });
        colBox.setPrefWidth(130);
        colBox.setStyle("-fx-alignment: CENTER-RIGHT; -fx-font-weight: 700; -fx-text-fill: #2563EB;");

        TableColumn<Product, Integer> colStock = new TableColumn<>("Stock (Pcs)");
        colStock.setCellValueFactory(cell -> new SimpleIntegerProperty(cell.getValue().getCurrentStock()).asObject());
        colStock.setPrefWidth(90);
        colStock.setStyle("-fx-alignment: CENTER;");

        TableColumn<Product, String> colStatus = new TableColumn<>("Status");
        colStatus.setPrefWidth(100);
        colStatus.setStyle("-fx-alignment: CENTER;");
        colStatus.setCellValueFactory(cell -> {
            int st = cell.getValue().getCurrentStock();
            if (st <= 0) return new SimpleStringProperty("Out of Stock");
            if (st <= 10) return new SimpleStringProperty("Low Stock");
            return new SimpleStringProperty("In Stock");
        });
        colStatus.setCellFactory(param -> new TableCell<>() {
            private final Label badge = new Label();
            {
                badge.setMinWidth(Region.USE_PREF_SIZE);
            }
            @Override
            protected void updateItem(String item, boolean empty) {
                super.updateItem(item, empty);
                if (empty || item == null) {
                    setText(null);
                    setGraphic(null);
                } else {
                    setText(null);
                    badge.setText("• " + item);
                    if ("Out of Stock".equals(item)) {
                        badge.setStyle("-fx-background-color: #FEF2F2; -fx-text-fill: #DC2626; -fx-font-weight: 700; -fx-font-size: 11px; -fx-padding: 3px 9px; -fx-background-radius: 12px;");
                    } else if ("Low Stock".equals(item)) {
                        badge.setStyle("-fx-background-color: #FEF3C7; -fx-text-fill: #D97706; -fx-font-weight: 700; -fx-font-size: 11px; -fx-padding: 3px 9px; -fx-background-radius: 12px;");
                    } else {
                        badge.setStyle("-fx-background-color: #ECFDF5; -fx-text-fill: #059669; -fx-font-weight: 700; -fx-font-size: 11px; -fx-padding: 3px 9px; -fx-background-radius: 12px;");
                    }
                    setGraphic(badge);
                }
            }
        });

        TableColumn<Product, Void> colAction = new TableColumn<>("Actions");
        colAction.setPrefWidth(95);
        colAction.setMinWidth(90);
        colAction.setStyle("-fx-alignment: CENTER;");
        colAction.setCellFactory(param -> new TableCell<>() {
            private final Button btnDelete = new Button();
            private final Button btnEdit = new Button();
            private final HBox container = new HBox(6, btnEdit, btnDelete);
            {
                btnEdit.setGraphic(com.cooldrinks.erp.ui.IconFactory.createIcon("edit", "#334155", 0.62));
                btnEdit.getStyleClass().add("btn-action-icon");
                btnEdit.setTooltip(new Tooltip("Edit Product"));

                btnDelete.setGraphic(com.cooldrinks.erp.ui.IconFactory.createIcon("delete", "#DC2626", 0.62));
                btnDelete.getStyleClass().add("btn-action-icon");
                btnDelete.setTooltip(new Tooltip("Delete Product"));
                container.setAlignment(Pos.CENTER);

                btnEdit.setOnAction(e -> {
                    Product p = getTableView().getItems().get(getIndex());
                    showProductForm(p);
                });

                btnDelete.setOnAction(e -> {
                    Product p = getTableView().getItems().get(getIndex());
                    if (AlertUtils.showConfirmation("Delete Product", "Are you sure you want to delete product '" + p.getName() + "'?")) {
                        if (productRepository.delete(p.getId())) {
                            AlertUtils.showSuccess("Deleted", "Product deleted successfully!");
                            refreshData();
                        } else {
                            AlertUtils.showError("Failed", "Unable to delete product.");
                        }
                    }
                });
            }

            @Override
            protected void updateItem(Void val, boolean empty) {
                super.updateItem(val, empty);
                setGraphic(empty ? null : container);
            }
        });

        tableProducts.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_ALL_COLUMNS);
        colCode.setMaxWidth(90);
        colStock.setMaxWidth(95);
        colStatus.setMinWidth(105);
        tableProducts.getColumns().addAll(java.util.List.of(colCode, colName, colCat, colSell, colWholesale, colBox, colStock, colStatus, colAction));

        root.getChildren().addAll(topCard, tableProducts);

        refreshData();
        return root;
    }

    private void reloadCategoryFilter() {
        if (comboCategoryFilter == null) return;
        String prev = comboCategoryFilter.getValue();
        javafx.event.EventHandler<javafx.event.ActionEvent> handler = comboCategoryFilter.getOnAction();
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
        java.util.concurrent.CompletableFuture.runAsync(() -> {
            List<Product> all = productRepository.findAll();
            Platform.runLater(() -> {
                allProductsCache = all;
                filterProducts();
            });
        });
    }

    private void filterProducts() {
        String q = txtSearch.getText().toLowerCase().trim();
        String cat = comboCategoryFilter.getValue();

        List<Product> source = allProductsCache.isEmpty() ? productRepository.findAll() : allProductsCache;
        if (allProductsCache.isEmpty()) allProductsCache = source;

        List<Product> filtered = source.stream()
                .filter(p -> {
                    boolean matchQ = q.isEmpty() ||
                            (p.getCode() != null && p.getCode().toLowerCase().contains(q)) ||
                            (p.getName() != null && p.getName().toLowerCase().contains(q)) ||
                            (p.getNameTamil() != null && p.getNameTamil().toLowerCase().contains(q)) ||
                            (p.getBarcode() != null && p.getBarcode().toLowerCase().contains(q)) ||
                            (p.getTags() != null && p.getTags().toLowerCase().contains(q)) ||
                            (p.getCategoryName() != null && p.getCategoryName().toLowerCase().contains(q));
                    boolean matchCat = cat == null || "All Categories".equals(cat) || (p.getCategoryName() != null && p.getCategoryName().equalsIgnoreCase(cat));
                    return matchQ && matchCat;
                })
                .collect(Collectors.toList());

        productList.setAll(filtered);
        boolean unfiltered = q.isEmpty() && (cat == null || "All Categories".equals(cat));
        lblCount.setText(filtered.size() + (unfiltered ? " Products in Supermarket" : " Products"));
    }

    private VBox createFormField(String labelText, Node input) {
        VBox box = new VBox(5);
        Label lbl = new Label(labelText);
        lbl.setStyle("-fx-font-size: 11.5px; -fx-font-weight: 700; -fx-text-fill: #334155;");
        if (input instanceof Region r) {
            r.setMaxWidth(Double.MAX_VALUE);
            r.setMinHeight(38);
            r.setPrefHeight(Region.USE_COMPUTED_SIZE);
        }
        box.getChildren().addAll(lbl, input);
        box.setMinWidth(0);
        HBox.setHgrow(box, Priority.ALWAYS);
        return box;
    }

    private GridPane createFormGrid(int cols) {
        GridPane gp = new GridPane();
        gp.setHgap(12);
        gp.setVgap(10);
        for (int i = 0; i < cols; i++) {
            ColumnConstraints cc = new ColumnConstraints();
            cc.setPercentWidth(100.0 / cols);
            cc.setMinWidth(0);
            gp.getColumnConstraints().add(cc);
        }
        return gp;
    }

    private VBox createFormSection(String title, Node... rows) {
        VBox section = new VBox(10);
        section.setPadding(new Insets(12, 14, 14, 14));
        section.setStyle("-fx-background-color: #FFFFFF; -fx-background-radius: 10px; -fx-border-color: #E2E8F0; -fx-border-radius: 10px;");
        Label lbl = new Label(title);
        lbl.setStyle("-fx-font-size: 11px; -fx-font-weight: 800; -fx-text-fill: #2563EB; -fx-letter-spacing: 0.4px;");
        section.getChildren().add(lbl);
        section.getChildren().addAll(rows);
        return section;
    }

    private double parseCleanDouble(TextField field, String fieldLabel, double defaultIfEmpty) {
        field.getStyleClass().remove("input-error");
        String raw = field.getText() == null ? "" : field.getText().trim();
        if (raw.isEmpty()) return defaultIfEmpty;
        String cleaned = raw.replaceAll("(?i)(rs\\.?|inr|₹|%|/-|,|\\s+)", "");
        if (cleaned.isEmpty()) return defaultIfEmpty;
        try {
            double val = Double.parseDouble(cleaned);
            if (Double.isNaN(val) || Double.isInfinite(val) || val < 0) {
                if (!field.getStyleClass().contains("input-error")) field.getStyleClass().add("input-error");
                field.requestFocus();
                throw new IllegalArgumentException(fieldLabel + " must be 0 or greater.");
            }
            return val;
        } catch (NumberFormatException e) {
            if (!field.getStyleClass().contains("input-error")) field.getStyleClass().add("input-error");
            field.requestFocus();
            field.selectAll();
            throw new IllegalArgumentException("Invalid number in '" + fieldLabel + "': \"" + raw + "\".\nPlease enter numbers only (e.g. 50 or 12.5).");
        }
    }

    private int parseCleanInt(TextField field, String fieldLabel, int defaultIfEmpty) {
        field.getStyleClass().remove("input-error");
        String raw = field.getText() == null ? "" : field.getText().trim();
        if (raw.isEmpty()) return defaultIfEmpty;
        String cleaned = raw.replaceAll("(?i)(pcs|pieces|box|boxes|,|\\s+)", "");
        if (cleaned.isEmpty()) return defaultIfEmpty;
        try {
            int val = (int) Math.round(Double.parseDouble(cleaned));
            if (val < 0) {
                if (!field.getStyleClass().contains("input-error")) field.getStyleClass().add("input-error");
                field.requestFocus();
                throw new IllegalArgumentException(fieldLabel + " cannot be negative.");
            }
            return val;
        } catch (NumberFormatException e) {
            if (!field.getStyleClass().contains("input-error")) field.getStyleClass().add("input-error");
            field.requestFocus();
            field.selectAll();
            throw new IllegalArgumentException("Invalid whole number in '" + fieldLabel + "': \"" + raw + "\".\nPlease enter numbers only (e.g. 10 or 50).");
        }
    }

    private void showProductForm(Product existing) {
        showProductForm(existing, null);
    }

    private void showProductForm(Product existing, javafx.stage.Window owner) {
        Stage formStage = new Stage();
        formStage.initModality(Modality.APPLICATION_MODAL);
        if (owner != null) formStage.initOwner(owner);
        formStage.setTitle(existing == null ? "Add New Product" : "Edit Product - " + existing.getName());
        formStage.setResizable(true);
        formStage.setMinWidth(1020);
        formStage.setMinHeight(520);

        BorderPane shell = new BorderPane();
        shell.setStyle("-fx-background-color: #F8FAFC;");

        // --- HEADER BAR ---
        HBox headerBar = new HBox(12);
        headerBar.setAlignment(Pos.CENTER_LEFT);
        headerBar.setPadding(new Insets(12, 18, 12, 18));
        headerBar.setStyle("-fx-background-color: #FFFFFF; -fx-border-color: transparent transparent #E2E8F0 transparent; -fx-border-width: 0 0 1px 0;");

        StackPane iconBadge = new StackPane(com.cooldrinks.erp.ui.IconFactory.createCardIcon("products", "#2563EB"));
        iconBadge.setPrefSize(36, 36);
        iconBadge.setStyle("-fx-background-color: #EFF6FF; -fx-background-radius: 8px; -fx-border-color: #BFDBFE; -fx-border-radius: 8px;");

        Label lblTitle = new Label(existing == null ? "Add New Product" : "Edit Product Details");
        lblTitle.setStyle("-fx-font-size: 16px; -fx-font-weight: 800; -fx-text-fill: #0F172A;");
        Label lblSub = new Label("Enter product identity, pricing, GST, stock, and photo");
        lblSub.setStyle("-fx-font-size: 11.5px; -fx-text-fill: #64748B;");
        VBox titleBox = new VBox(1, lblTitle, lblSub);

        Region headSpacer = new Region();
        HBox.setHgrow(headSpacer, Priority.ALWAYS);

        ComboBox<String> comboCat = new ComboBox<>();
        comboCat.setEditable(true);
        comboCat.setPromptText("Select or type category");
        comboCat.setStyle("-fx-padding: 0 2px 0 2px;");
        comboCat.setMaxWidth(Double.MAX_VALUE);
        comboCat.setMinHeight(33);
        comboCat.setPrefHeight(33);
        HBox.setHgrow(comboCat, Priority.ALWAYS);

        List<String> dbCats = categoryRepository.findAllNames();
        if (dbCats.isEmpty()) {
            categoryRepository.getOrCreateCategory("General");
            dbCats = categoryRepository.findAllNames();
        }
        comboCat.getItems().setAll(dbCats);
        if (existing != null && existing.getCategoryName() != null && !existing.getCategoryName().trim().isEmpty()) {
            comboCat.setValue(existing.getCategoryName());
        } else {
            String activeFilterCat = comboCategoryFilter != null ? comboCategoryFilter.getValue() : null;
            if (activeFilterCat != null && !"All Categories".equals(activeFilterCat) && comboCat.getItems().contains(activeFilterCat)) {
                comboCat.setValue(activeFilterCat);
            } else if (!comboCat.getItems().isEmpty()) {
                comboCat.getSelectionModel().select(0);
            }
        }

        // Auto-generate serial product code for the chosen category
        String initialCode = existing != null
                ? existing.getCode()
                : productRepository.generateNextProductCodeForCategory(comboCat.getValue());
        Label lblCodeBadge = new Label("CODE: " + initialCode);
        lblCodeBadge.setStyle("-fx-background-color: #EFF6FF; -fx-text-fill: #1D4ED8; -fx-font-weight: 800; -fx-font-size: 12px; -fx-padding: 5px 12px; -fx-background-radius: 16px; -fx-border-color: #BFDBFE; -fx-border-radius: 16px;");

        headerBar.getChildren().addAll(iconBadge, titleBox, headSpacer, lblCodeBadge);
        shell.setTop(headerBar);

        // --- FORM FIELDS (LEFT SECTION) ---
        VBox formFieldsBox = new VBox(12);
        HBox.setHgrow(formFieldsBox, Priority.ALWAYS);

        TextField txtCode = new TextField(initialCode);
        txtCode.setPromptText("e.g. 101");

        final boolean[] manualCodeEdit = {false};
        final boolean[] updatingCode = {false};
        txtCode.textProperty().addListener((o, a, b) -> {
            lblCodeBadge.setText("CODE: " + (b == null || b.isBlank() ? "-" : b.trim()));
            if (existing == null && !updatingCode[0]) {
                manualCodeEdit[0] = b != null && !b.trim().isEmpty();
            }
        });
        if (existing == null) {
            Runnable refreshCodeForCategory = () -> {
                if (manualCodeEdit[0]) return;
                String chosenCat = comboCat.getValue();
                if ((chosenCat == null || chosenCat.isBlank()) && comboCat.getEditor() != null) {
                    chosenCat = comboCat.getEditor().getText();
                }
                String next = productRepository.generateNextProductCodeForCategory(chosenCat);
                updatingCode[0] = true;
                txtCode.setText(next);
                updatingCode[0] = false;
            };
            comboCat.valueProperty().addListener((o, ov, nv) -> refreshCodeForCategory.run());
        }

        TextField txtBarcode = new TextField(existing != null && existing.getBarcode() != null ? existing.getBarcode() : "");
        txtBarcode.setPromptText("Scan barcode (optional)");

        TextField txtName = new TextField(existing != null ? existing.getName() : "");
        txtName.setPromptText("e.g. Ponni Boiled Rice 1kg");

        TextField txtNameTamil = new TextField(existing != null && existing.getNameTamil() != null ? existing.getNameTamil() : "");
        txtNameTamil.setPromptText("e.g. பொன்னி புழுங்கல் அரிசி 1கிலோ");
        HBox.setHgrow(txtNameTamil, Priority.ALWAYS);

        Button btnAutoTamil = new Button("Auto");
        btnAutoTamil.getStyleClass().add("btn-subtle");
        btnAutoTamil.setStyle("-fx-font-size: 11px; -fx-font-weight: 700; -fx-padding: 6px 10px; -fx-cursor: hand;");
        btnAutoTamil.setTooltip(new Tooltip("Auto-translate English name to Tamil"));
        HBox tamilInputRow = new HBox(6, txtNameTamil, btnAutoTamil);
        tamilInputRow.setAlignment(Pos.CENTER_LEFT);

        final boolean[] programmaticTamilUpdate = {false};
        final boolean[] userEditedTamil = {existing != null && existing.getNameTamil() != null && !existing.getNameTamil().trim().isEmpty()};
        txtNameTamil.textProperty().addListener((obs, o, n) -> {
            if (!programmaticTamilUpdate[0]) {
                userEditedTamil[0] = (n != null && !n.trim().isEmpty());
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
            com.cooldrinks.erp.service.TamilTranslator.translateAsync(en, ta -> Platform.runLater(() -> {
                if (!userEditedTamil[0] && en.equals(txtName.getText() == null ? "" : txtName.getText().trim())) {
                    programmaticTamilUpdate[0] = true;
                    txtNameTamil.setText(ta);
                    programmaticTamilUpdate[0] = false;
                }
            }));
        };

        javafx.animation.PauseTransition tamilDebounce = new javafx.animation.PauseTransition(javafx.util.Duration.millis(480));
        tamilDebounce.setOnFinished(ev -> runAutoTranslate.run());
        txtName.textProperty().addListener((obs, o, n) -> {
            if (!userEditedTamil[0]) {
                tamilDebounce.playFromStart();
            }
        });
        btnAutoTamil.setOnAction(e -> {
            userEditedTamil[0] = false;
            runAutoTranslate.run();
        });

        TextField txtTags = new TextField(existing != null && existing.getTags() != null ? existing.getTags() : "");
        txtTags.setPromptText("Short search words staff type, e.g. arisi rice ponni");

        Button btnQuickAddCat = new Button("+");
        btnQuickAddCat.getStyleClass().add("btn-subtle");
        btnQuickAddCat.setMinSize(33, 33);
        btnQuickAddCat.setPrefSize(33, 33);
        btnQuickAddCat.setStyle("-fx-padding: 0; -fx-font-size: 16px; -fx-font-weight: 800; -fx-text-fill: #2563EB;");
        btnQuickAddCat.setTooltip(new Tooltip("Add New Category"));
        btnQuickAddCat.setOnAction(e -> CategoryManagerDialog.promptQuickAdd(categoryRepository).ifPresent(newName -> {
            comboCat.getItems().setAll(categoryRepository.findAllNames());
            comboCat.setValue(newName);
            reloadCategoryFilter();
        }));

        HBox catInputBox = new HBox(6, comboCat, btnQuickAddCat);
        catInputBox.setAlignment(Pos.CENTER_LEFT);

        TextField txtPackSize = new TextField(existing != null && existing.getPackSize() > 0 ? String.valueOf(existing.getPackSize()) : "10");
        txtPackSize.setPromptText("Pcs per Box (e.g. 10)");

        TextField txtPurPrice = new TextField(existing != null ? String.valueOf(existing.getPurchaseRate()) : "0.00");
        TextField txtSellPrice = new TextField(existing != null ? String.valueOf(existing.getSellingRate()) : "0.00");

        double initWholesale = existing != null ? existing.getWholesaleRate() : 0.0;
        TextField txtWholesalePrice = new TextField(initWholesale > 0 ? String.valueOf(initWholesale) : "0.00");
        txtWholesalePrice.setPromptText("Wholesale rate per piece");

        double initBoxPrice = existing != null ? existing.getBoxSellingPrice() : 0.0;
        TextField txtBoxSellPrice = new TextField(initBoxPrice > 0 ? String.valueOf(initBoxPrice) : "0.00");
        txtBoxSellPrice.setPromptText("Full Box Rate (Bundle)");

        // Auto calculate box rate when piece rate or pack size changes (only for multi-piece packs)
        Runnable autoCalcBox = () -> {
            try {
                double piece = parseCleanDouble(txtSellPrice, "Piece Selling Price", 0.0);
                int pack = parseCleanInt(txtPackSize, "Pack Size", 1);
                if (piece > 0 && pack > 1) {
                    double calculated = Math.round(piece * pack * 100.0) / 100.0;
                    txtBoxSellPrice.setText(String.valueOf(calculated));
                }
            } catch (Exception ignored) {}
        };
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

        TextField txtMrp = new TextField(existing != null ? String.valueOf(existing.getMrp()) : "0.00");
        TextField txtGst = new TextField(existing != null ? String.valueOf(existing.getGstPercent()) : "0.0");
        txtGst.setPromptText("0, 5, 12, 18");
        TextField txtHsn = new TextField(existing != null && existing.getHsnCode() != null ? existing.getHsnCode() : "");
        txtHsn.setPromptText("HSN (optional)");
        DatePicker dpExpiry = new DatePicker();
        dpExpiry.setPromptText("YYYY-MM-DD (optional)");
        if (existing != null && existing.getExpiryDate() != null && !existing.getExpiryDate().isBlank()) {
            try {
                dpExpiry.setValue(java.time.LocalDate.parse(existing.getExpiryDate().trim()));
            } catch (Exception ignored) {}
        }
        int initStock = existing != null ? existing.getCurrentStock() : 0;
        TextField txtOpeningStock = new TextField(String.valueOf(initStock));
        TextField txtMinStock = new TextField(existing != null ? String.valueOf(existing.getMinStock()) : "10");

        // Live Profit Margin Badge
        Label lblMarginBadge = new Label("Margin: ₹ 0.00 (0%)");
        lblMarginBadge.setStyle("-fx-font-size: 11px; -fx-font-weight: 700; -fx-text-fill: #059669; -fx-background-color: #ECFDF5; -fx-padding: 3px 9px; -fx-background-radius: 12px; -fx-border-color: #A7F3D0; -fx-border-radius: 12px;");
        Runnable updateMargin = () -> {
            try {
                double buy = Double.parseDouble(txtPurPrice.getText().trim());
                double sell = Double.parseDouble(txtSellPrice.getText().trim());
                double diff = sell - buy;
                double pct = buy > 0 ? (diff / buy) * 100.0 : 0.0;
                lblMarginBadge.setText(String.format("Margin: ₹ %.2f (%.1f%%)", diff, pct));
                lblMarginBadge.setStyle(diff >= 0
                        ? "-fx-font-size: 11px; -fx-font-weight: 700; -fx-text-fill: #059669; -fx-background-color: #ECFDF5; -fx-padding: 3px 9px; -fx-background-radius: 12px; -fx-border-color: #A7F3D0; -fx-border-radius: 12px;"
                        : "-fx-font-size: 11px; -fx-font-weight: 700; -fx-text-fill: #DC2626; -fx-background-color: #FEF2F2; -fx-padding: 3px 9px; -fx-background-radius: 12px; -fx-border-color: #FECACA; -fx-border-radius: 12px;");
            } catch (Exception ignored) {}
        };
        txtPurPrice.textProperty().addListener((o, a, b) -> updateMargin.run());
        txtSellPrice.textProperty().addListener((o, a, b) -> updateMargin.run());
        updateMargin.run();

        // Section 1: Basic Identity (Essential)
        GridPane gDetails1 = createFormGrid(2);
        gDetails1.add(createFormField("Product Name (English) *", txtName), 0, 0);
        gDetails1.add(createFormField("Tamil Name (Auto-translated)", tamilInputRow), 1, 0);

        GridPane gDetails2 = createFormGrid(2);
        gDetails2.add(createFormField("Category", catInputBox), 0, 0);
        gDetails2.add(createFormField("Item Code *", txtCode), 1, 0);

        GridPane gDetails3 = createFormGrid(2);
        gDetails3.add(createFormField("Barcode (Scan / Optional)", txtBarcode), 0, 0);
        gDetails3.add(createFormField("Expiry Date (Optional)", dpExpiry), 1, 0);

        VBox secDetails = createFormSection("1. PRODUCT IDENTITY", gDetails1, gDetails2, gDetails3);

        // Section 2: Pricing & Stock (Essential) with quick Pack Size chips & live Margin
        HBox packChips = new HBox(4);
        packChips.setAlignment(Pos.CENTER_LEFT);
        for (int pVal : new int[]{1, 6, 10, 12, 20, 24}) {
            Button chip = new Button(String.valueOf(pVal));
            chip.setStyle("-fx-background-color: #F1F5F9; -fx-text-fill: #334155; -fx-font-size: 10.5px; -fx-font-weight: 700; -fx-padding: 2px 7px; -fx-background-radius: 10px; -fx-border-color: #E2E8F0; -fx-border-radius: 10px; -fx-cursor: hand;");
            chip.setOnAction(e -> {
                txtPackSize.setText(String.valueOf(pVal));
                autoCalcBox.run();
            });
            packChips.getChildren().add(chip);
        }
        VBox packBox = new VBox(4, txtPackSize, packChips);

        GridPane gPricing = createFormGrid(3);
        gPricing.add(createFormField("Buy Price (Rs.)", txtPurPrice), 0, 0);
        gPricing.add(createFormField("Selling Price (Rs.) *", txtSellPrice), 1, 0);
        gPricing.add(createFormField("MRP (Rs.)", txtMrp), 2, 0);
        gPricing.add(createFormField("Pack Size (Pcs / Box)", packBox), 0, 1);
        gPricing.add(createFormField("Box / Bundle Price (Rs.)", txtBoxSellPrice), 1, 1);
        gPricing.add(createFormField(existing == null ? "Opening Stock (Pcs)" : "Current Stock (Pcs)", txtOpeningStock), 2, 1);

        VBox secPricing = new VBox(10);
        secPricing.setPadding(new Insets(12, 14, 14, 14));
        secPricing.setStyle("-fx-background-color: #FFFFFF; -fx-background-radius: 10px; -fx-border-color: #E2E8F0; -fx-border-radius: 10px;");
        Label lblPriceSec = new Label("2. PRICING & STOCK");
        lblPriceSec.setStyle("-fx-font-size: 11px; -fx-font-weight: 800; -fx-text-fill: #2563EB; -fx-letter-spacing: 0.4px;");
        Region prSp = new Region();
        HBox.setHgrow(prSp, Priority.ALWAYS);
        HBox priceHead = new HBox(8, lblPriceSec, prSp, lblMarginBadge);
        priceHead.setAlignment(Pos.CENTER_LEFT);
        secPricing.getChildren().addAll(priceHead, gPricing);

        // Section 3: Collapsible More Options (Wholesale, GST % presets, HSN, Tags, Low Stock Alert)
        HBox gstChips = new HBox(4);
        gstChips.setAlignment(Pos.CENTER_LEFT);
        for (int gVal : new int[]{0, 5, 12, 18, 28}) {
            Button chip = new Button(gVal + "%");
            chip.setStyle("-fx-background-color: #F1F5F9; -fx-text-fill: #334155; -fx-font-size: 10.5px; -fx-font-weight: 700; -fx-padding: 2px 7px; -fx-background-radius: 10px; -fx-border-color: #E2E8F0; -fx-border-radius: 10px; -fx-cursor: hand;");
            chip.setOnAction(e -> txtGst.setText(String.valueOf(gVal)));
            gstChips.getChildren().add(chip);
        }
        VBox gstBox = new VBox(4, txtGst, gstChips);

        GridPane gAdv = createFormGrid(3);
        gAdv.add(createFormField("Wholesale Price (Rs.)", txtWholesalePrice), 0, 0);
        gAdv.add(createFormField("GST Rate (%)", gstBox), 1, 0);
        gAdv.add(createFormField("HSN Code (Optional)", txtHsn), 2, 0);
        gAdv.add(createFormField("Search Tags (e.g. arisi rice)", txtTags), 0, 1, 2, 1);
        gAdv.add(createFormField("Low Stock Alert (Pcs)", txtMinStock), 2, 1);

        TitledPane secAdvanced = new TitledPane("3. MORE OPTIONS (Wholesale, GST %, HSN, Tags, Low Stock)", gAdv);
        boolean hasAdvData = existing != null && (existing.getWholesaleRate() > 0 || existing.getGstPercent() > 0
                || (existing.getHsnCode() != null && !existing.getHsnCode().isBlank())
                || (existing.getTags() != null && !existing.getTags().isBlank()));
        secAdvanced.setExpanded(hasAdvData);
        secAdvanced.setStyle("-fx-background-color: #FFFFFF; -fx-border-color: #E2E8F0; -fx-border-radius: 10px; -fx-background-radius: 10px;");

        // --- PRODUCT IMAGE SECTION (RIGHT SECTION) ---
        VBox imageCard = new VBox(12);
        imageCard.setAlignment(Pos.TOP_CENTER);
        imageCard.setPrefWidth(210);
        imageCard.setMinWidth(200);
        imageCard.setStyle("-fx-background-color: #FFFFFF; -fx-background-radius: 10px; -fx-border-color: #E2E8F0; -fx-border-radius: 10px; -fx-padding: 16;");

        Label lblImgTitle = new Label("PRODUCT PHOTO");
        lblImgTitle.setStyle("-fx-font-size: 11px; -fx-font-weight: 800; -fx-text-fill: #2563EB; -fx-letter-spacing: 0.4px;");

        ImageView imgPreview = new ImageView();
        imgPreview.setFitWidth(156);
        imgPreview.setFitHeight(156);
        imgPreview.setPreserveRatio(true);

        Label lblNoPhoto = new Label("No Image Uploaded\n(Optional)");
        lblNoPhoto.setAlignment(Pos.CENTER);
        lblNoPhoto.setStyle("-fx-text-fill: #94A3B8; -fx-font-size: 11.5px; -fx-text-alignment: center;");

        StackPane imgBox = new StackPane(lblNoPhoto, imgPreview);
        imgBox.setPrefSize(156, 156);
        imgBox.setMinSize(156, 156);
        imgBox.setMaxSize(156, 156);
        imgBox.setStyle("-fx-background-color: #F8FAFC; -fx-border-color: #CBD5E1; -fx-border-style: dashed; -fx-border-radius: 10px; -fx-background-radius: 10px;");

        final String[] currentImagePath = new String[]{existing != null ? existing.getImagePath() : null};
        Runnable updatePreview = () -> {
            if (currentImagePath[0] != null && !currentImagePath[0].trim().isEmpty()) {
                try {
                    File f = new File(currentImagePath[0]);
                    if (f.exists()) {
                        Image img = new Image(f.toURI().toString(), 140, 140, true, true);
                        imgPreview.setImage(img);
                        lblNoPhoto.setVisible(false);
                        return;
                    }
                } catch (Exception ignored) {}
            }
            imgPreview.setImage(null);
            lblNoPhoto.setVisible(true);
        };
        updatePreview.run();

        Button btnUpload = new Button("Upload Photo");
        btnUpload.setGraphic(com.cooldrinks.erp.ui.IconFactory.createSidebarIcon("upload", "#334155"));
        btnUpload.getStyleClass().add("btn-subtle");
        btnUpload.setMaxWidth(Double.MAX_VALUE);
        btnUpload.setStyle("-fx-font-size: 11px; -fx-font-weight: 700; -fx-padding: 6px 10px; -fx-cursor: hand;");
        btnUpload.setOnAction(e -> {
            FileChooser fc = new FileChooser();
            fc.setTitle("Select Product Image");
            fc.getExtensionFilters().addAll(
                new FileChooser.ExtensionFilter("Image Files (*.png, *.jpg, *.jpeg, *.bmp, *.gif)", "*.png", "*.jpg", "*.jpeg", "*.bmp", "*.gif")
            );
            File selected = fc.showOpenDialog(formStage);
            if (selected != null) {
                try {
                    String destDir = AppConfig.getImagesDirectory();
                    String ext = "";
                    int dotIdx = selected.getName().lastIndexOf('.');
                    if (dotIdx > 0) ext = selected.getName().substring(dotIdx);
                    String codeStr = txtCode.getText().trim().isEmpty() ? "prod" : txtCode.getText().trim();
                    String newFileName = "prod_" + codeStr + "_" + System.currentTimeMillis() + ext;
                    File dest = new File(destDir, newFileName);
                    Files.copy(selected.toPath(), dest.toPath(), StandardCopyOption.REPLACE_EXISTING);
                    currentImagePath[0] = dest.getAbsolutePath();
                    updatePreview.run();
                } catch (Exception ex) {
                    AlertUtils.showError("Upload Error", "Failed to save image: " + ex.getMessage());
                }
            }
        });

        Button btnRemoveImg = new Button("Remove Photo");
        btnRemoveImg.setStyle("-fx-background-color: transparent; -fx-text-fill: #EF4444; -fx-font-size: 11px; -fx-cursor: hand; -fx-font-weight: 600;");
        btnRemoveImg.setOnAction(e -> {
            currentImagePath[0] = null;
            updatePreview.run();
        });

        Label lblImgHelp = new Label("Supports JPG, PNG\nSquare photo is best");
        lblImgHelp.setAlignment(Pos.CENTER);
        lblImgHelp.setStyle("-fx-font-size: 10px; -fx-text-fill: #94A3B8; -fx-text-alignment: center;");

        imageCard.getChildren().addAll(lblImgTitle, imgBox, btnUpload, btnRemoveImg, lblImgHelp);

        // --- ASSEMBLE 3-COLUMN LANDSCAPE BODY (IDENTITY + PRICING/STOCK + PHOTO) ---
        VBox leftCol = new VBox(12, secDetails, secAdvanced);
        HBox.setHgrow(leftCol, Priority.ALWAYS);

        VBox midCol = new VBox(12, secPricing);
        midCol.setPrefWidth(390);
        midCol.setMinWidth(350);
        HBox.setHgrow(midCol, Priority.SOMETIMES);

        imageCard.setPrefWidth(195);
        imageCard.setMinWidth(185);

        HBox modalBody = new HBox(14, leftCol, midCol, imageCard);
        modalBody.setPadding(new Insets(14, 18, 14, 18));

        ScrollPane scroll = new ScrollPane(modalBody);
        scroll.setFitToWidth(true);
        scroll.setStyle("-fx-background-color: #F8FAFC; -fx-background: #F8FAFC; -fx-padding: 0;");
        shell.setCenter(scroll);

        // --- ACTION BUTTONS (BOTTOM) ---
        HBox btnRow = new HBox(10);
        btnRow.setAlignment(Pos.CENTER_RIGHT);
        btnRow.setPadding(new Insets(12, 18, 12, 18));
        btnRow.setStyle("-fx-background-color: #FFFFFF; -fx-border-color: #E2E8F0 transparent transparent transparent; -fx-border-width: 1px 0 0 0;");

        Label lblEscHint = new Label("Esc: Cancel");
        lblEscHint.setStyle("-fx-font-size: 11px; -fx-text-fill: #64748B;");
        Region footSp = new Region();
        HBox.setHgrow(footSp, Priority.ALWAYS);

        Button btnCancel = new Button("Cancel");
        btnCancel.getStyleClass().add("btn-subtle");
        btnCancel.setOnAction(e -> formStage.close());

        Button btnSave = new Button("Save Product");
        btnSave.setGraphic(com.cooldrinks.erp.ui.IconFactory.createSidebarIcon("check", "#FFFFFF"));
        btnSave.getStyleClass().add("btn-primary");
        btnSave.setOnAction(e -> {
            String name = txtName.getText().trim();
            String code = txtCode.getText().trim();
            if (name.isEmpty() || code.isEmpty()) {
                AlertUtils.showWarning("Missing Details", "Please enter product name and item code.");
                return;
            }
            // Code and barcode must be unique: billing looks products up by them.
            int selfId = existing != null ? existing.getId() : -1;
            for (Product other : productRepository.findAll()) {
                if (other.getId() == selfId) continue;
                boolean codeClash = code.equalsIgnoreCase(other.getCode())
                        || code.equals(other.getBarcode());
                String bc = txtBarcode.getText().trim();
                boolean barcodeClash = !bc.isEmpty() && (bc.equals(other.getBarcode()) || bc.equalsIgnoreCase(other.getCode()));
                if (codeClash || barcodeClash) {
                    AlertUtils.showWarning("Code Already Used",
                            (codeClash ? "Item code " + code : "Barcode " + bc) + " is already used by: ["
                                    + other.getCode() + "] " + other.getName() + "\nPlease use a different one.");
                    return;
                }
            }

            try {
                double sell = parseCleanDouble(txtSellPrice, "Piece Selling Price (Rs.)", 0.0);
                if (sell <= 0) {
                    if (!txtSellPrice.getStyleClass().contains("input-error")) txtSellPrice.getStyleClass().add("input-error");
                    txtSellPrice.requestFocus();
                    AlertUtils.showWarning("Missing Price", "Please enter a Piece Selling Price greater than 0.");
                    return;
                }
                double pur = parseCleanDouble(txtPurPrice, "Purchase Price (Rs.)", 0.0);
                double wholesale = parseCleanDouble(txtWholesalePrice, "Wholesale Price (Rs.)", 0.0);
                int pack = Math.max(1, parseCleanInt(txtPackSize, "Pack Size (Pcs per Box)", 1));
                double boxSell = parseCleanDouble(txtBoxSellPrice, "Box / Bundle Price (Rs.)", 0.0);
                if (boxSell <= 0 && pack > 1) {
                    boxSell = Math.round(sell * pack * 100.0) / 100.0;
                }
                double mrpVal = parseCleanDouble(txtMrp, "MRP (Rs.)", 0.0);
                double gstVal = parseCleanDouble(txtGst, "GST Rate (%)", 0.0);
                int opStock = parseCleanInt(txtOpeningStock, existing == null ? "Opening Stock (Pcs)" : "Current Stock (Pcs)", 0);
                int minStk = parseCleanInt(txtMinStock, "Low Stock Alert (Pcs)", 10);

                Product prod = existing != null ? existing : new Product();
                prod.setCode(code);
                prod.setName(name);
                prod.setNameTamil(txtNameTamil.getText().trim());
                prod.setTags(com.cooldrinks.erp.repository.ProductRepository.normalizeTags(txtTags.getText()));
                prod.setBarcode(txtBarcode.getText().trim());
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
                prod.setImagePath(currentImagePath[0]);

                boolean ok = existing != null ? productRepository.update(prod) : productRepository.save(prod);
                if (ok) {
                    AlertUtils.showSuccess("Success", "Product '" + name + "' saved with Code " + code + "!");
                    formStage.close();
                    if (onExternalSaved != null) {
                        onExternalSaved.accept(prod);
                    }
                    if (tableProducts != null) {
                        reloadCategoryFilter();
                        refreshData();
                    }
                } else {
                    AlertUtils.showError("Save Error", "Unable to save product. Check if Code already exists.");
                }
            } catch (IllegalArgumentException ex) {
                AlertUtils.showError("Invalid Input", ex.getMessage());
            }
        });

        btnRow.getChildren().addAll(lblEscHint, footSp, btnCancel, btnSave);
        shell.setBottom(btnRow);

        Scene scene = new Scene(shell, 1180, 560);
        scene.setOnKeyPressed(e -> {
            if (e.getCode() == javafx.scene.input.KeyCode.ESCAPE) formStage.close();
        });
        try {
            scene.getStylesheets().add(getClass().getResource("/css/styles.css").toExternalForm());
        } catch (Exception ignored) {}

        formStage.setScene(scene);
        Platform.runLater(txtName::requestFocus);
        formStage.showAndWait();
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
                AlertUtils.showSuccess("Exported", "All products exported to " + file.getName() + " successfully.");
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
                AlertUtils.showSuccess("Template Saved", "Sample products template saved to " + file.getName());
            } else {
                AlertUtils.showError("Save Failed", "Could not generate sample template.");
            }
        }
    }
}
