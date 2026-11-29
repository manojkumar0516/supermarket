package com.cooldrinks.erp.ui.views;

import com.cooldrinks.erp.config.AppConfig;
import com.cooldrinks.erp.model.Product;
import com.cooldrinks.erp.repository.CategoryRepository;
import com.cooldrinks.erp.repository.ProductRepository;
import com.cooldrinks.erp.utils.AlertUtils;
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

    public Node getView() {
        VBox root = new VBox(12);
        root.setPadding(new Insets(10));

        // 1. Top Search and Action Toolbar
        HBox toolbar = new HBox(12);
        toolbar.setAlignment(Pos.CENTER_LEFT);
        toolbar.setPadding(new Insets(10, 14, 10, 14));
        toolbar.setStyle("-fx-background-color: #FFFFFF; -fx-background-radius: 8px; -fx-border-color: #E2E8F0; -fx-border-radius: 8px;");

        txtSearch = new TextField();
        txtSearch.setPromptText("Search by code (e.g. 101), name, or barcode...");
        txtSearch.setPrefWidth(340);
        txtSearch.textProperty().addListener((obs, oldV, newV) -> filterProducts());

        comboCategoryFilter = new ComboBox<>();
        comboCategoryFilter.getItems().add("All Categories");
        categoryRepository.findAll().forEach(c -> comboCategoryFilter.getItems().add(c.getName()));
        comboCategoryFilter.getSelectionModel().select(0);
        comboCategoryFilter.setOnAction(e -> filterProducts());

        lblCount = new Label();
        lblCount.setStyle("-fx-font-size: 12px; -fx-text-fill: #64748B; -fx-font-weight: 600;");

        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);

        Button btnAddProduct = new Button("+ ADD PRODUCT");
        btnAddProduct.getStyleClass().add("btn-primary");
        btnAddProduct.setOnAction(e -> showProductForm(null));

        toolbar.getChildren().addAll(txtSearch, comboCategoryFilter, lblCount, spacer, btnAddProduct);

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
                    lblEn.setText(p.getName());
                    if (p.getNameTamil() != null && !p.getNameTamil().trim().isEmpty()) {
                        lblTa.setText(p.getNameTamil());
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
        colCat.setCellValueFactory(cell -> new SimpleStringProperty(cell.getValue().getCategoryName() != null ? cell.getValue().getCategoryName() : "Groceries"));
        colCat.setPrefWidth(140);

        TableColumn<Product, String> colSell = new TableColumn<>("Piece Price (Rs.)");
        colSell.setCellValueFactory(cell -> new SimpleStringProperty(FormatUtils.formatTwoDecimals(cell.getValue().getSellingRate())));
        colSell.setPrefWidth(110);
        colSell.setStyle("-fx-alignment: CENTER-RIGHT; -fx-font-weight: 700;");

        TableColumn<Product, String> colBox = new TableColumn<>("Box Price (Rs.)");
        colBox.setCellValueFactory(cell -> {
            Product p = cell.getValue();
            int pack = p.getPackSize() > 0 ? p.getPackSize() : 1;
            return new SimpleStringProperty(FormatUtils.formatTwoDecimals(p.getBoxSellingPrice()) + " (" + pack + " pcs)");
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
            @Override
            protected void updateItem(String item, boolean empty) {
                super.updateItem(item, empty);
                if (empty || item == null) {
                    setText(null);
                    setStyle("");
                } else {
                    setText(item);
                    if ("Out of Stock".equals(item)) {
                        setStyle("-fx-text-fill: #EF4444; -fx-font-weight: bold;");
                    } else if ("Low Stock".equals(item)) {
                        setStyle("-fx-text-fill: #F59E0B; -fx-font-weight: bold;");
                    } else {
                        setStyle("-fx-text-fill: #10B981; -fx-font-weight: bold;");
                    }
                }
            }
        });

        TableColumn<Product, Void> colAction = new TableColumn<>("Actions");
        colAction.setPrefWidth(130);
        colAction.setStyle("-fx-alignment: CENTER;");
        colAction.setCellFactory(param -> new TableCell<>() {
            private final Button btnEdit = new Button("Edit");
            private final Button btnDelete = new Button("Delete");
            private final HBox container = new HBox(6, btnEdit, btnDelete);
            {
                btnEdit.getStyleClass().add("btn-subtle");
                btnEdit.setStyle("-fx-padding: 3px 8px; -fx-font-size: 11px;");
                btnDelete.setStyle("-fx-background-color: transparent; -fx-text-fill: #EF4444; -fx-font-size: 11px; -fx-cursor: hand;");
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

        tableProducts.getColumns().addAll(colCode, colName, colBar, colCat, colSell, colBox, colStock, colStatus, colAction);

        root.getChildren().addAll(toolbar, tableProducts);

        refreshData();
        return root;
    }

    private void refreshData() {
        List<Product> all = productRepository.findAll();
        productList.setAll(all);
        lblCount.setText(all.size() + " Products in Supermarket");
    }

    private void filterProducts() {
        String q = txtSearch.getText().toLowerCase().trim();
        String cat = comboCategoryFilter.getValue();

        List<Product> filtered = productRepository.findAll().stream()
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
        lblCount.setText(filtered.size() + " Products");
    }

    private VBox createFormField(String labelText, Node input) {
        VBox box = new VBox(4);
        Label lbl = new Label(labelText);
        lbl.setStyle("-fx-font-size: 11px; -fx-font-weight: 700; -fx-text-fill: #334155;");
        if (input instanceof Region r) {
            r.setMaxWidth(Double.MAX_VALUE);
            r.setMinHeight(34);
            r.setPrefHeight(34);
        }
        box.getChildren().addAll(lbl, input);
        HBox.setHgrow(box, Priority.ALWAYS);
        return box;
    }

    private void showProductForm(Product existing) {
        Stage formStage = new Stage();
        formStage.initModality(Modality.APPLICATION_MODAL);
        formStage.setTitle(existing == null ? "Add New Product" : "Edit Product");
        formStage.setResizable(false);

        VBox root = new VBox(14);
        root.setPadding(new Insets(20));
        root.setStyle("-fx-background-color: #FFFFFF;");

        Label lblTitle = new Label(existing == null ? "ADD NEW PRODUCT" : "EDIT PRODUCT DETAILS");
        lblTitle.setStyle("-fx-font-size: 16px; -fx-font-weight: 800; -fx-text-fill: #0F172A;");

        // --- FORM FIELDS (LEFT SECTION) ---
        VBox formFieldsBox = new VBox(10);
        formFieldsBox.setPadding(new Insets(2));
        HBox.setHgrow(formFieldsBox, Priority.ALWAYS);

        // Auto-generate short numeric code for new products (e.g. 101, 102...)
        String initialCode = existing != null ? existing.getCode() : productRepository.generateNextProductCode();
        TextField txtCode = new TextField(initialCode);
        txtCode.setPromptText("Short Code (e.g. 101, 202)");

        TextField txtBarcode = new TextField(existing != null && existing.getBarcode() != null ? existing.getBarcode() : "");
        txtBarcode.setPromptText("Scan or enter barcode (optional)");

        TextField txtName = new TextField(existing != null ? existing.getName() : "");
        txtName.setPromptText("English Name (e.g. Ponni Boiled Rice 1kg)");

        TextField txtNameTamil = new TextField(existing != null && existing.getNameTamil() != null ? existing.getNameTamil() : "");
        txtNameTamil.setPromptText("தமிழ் பெயர் (e.g. பொன்னி புழுங்கல் அரிசி 1கிலோ)");

        TextField txtTags = new TextField(existing != null && existing.getTags() != null ? existing.getTags() : "");
        txtTags.setPromptText("Words staff will type, e.g. arisi rice ponni");

        ComboBox<String> comboCat = new ComboBox<>();
        categoryRepository.findAll().forEach(c -> comboCat.getItems().add(c.getName()));
        if (comboCat.getItems().isEmpty()) {
            comboCat.getItems().addAll("Groceries & Staples", "Dairy & Eggs", "Snacks & Biscuits", "Beverages & Drinks", "Personal Care", "Household & Cleaning", "Spices & Masalas", "Fruits & Vegetables");
        }
        if (existing != null && existing.getCategoryName() != null) {
            comboCat.setValue(existing.getCategoryName());
        } else {
            comboCat.getSelectionModel().select(0);
        }

        TextField txtPackSize = new TextField(existing != null && existing.getPackSize() > 0 ? String.valueOf(existing.getPackSize()) : "10");
        txtPackSize.setPromptText("Pieces per Box / Bundle (e.g. 10, 24)");

        TextField txtPurPrice = new TextField(existing != null ? String.valueOf(existing.getPurchaseRate()) : "0.00");
        TextField txtSellPrice = new TextField(existing != null ? String.valueOf(existing.getSellingRate()) : "0.00");
        
        double initBoxPrice = existing != null ? existing.getBoxSellingPrice() : 0.0;
        TextField txtBoxSellPrice = new TextField(initBoxPrice > 0 ? String.valueOf(initBoxPrice) : "0.00");
        txtBoxSellPrice.setPromptText("Full Box Rate (Wholesale / Bundle)");

        // Auto calculate box rate when piece rate or pack size changes
        Runnable autoCalcBox = () -> {
            try {
                double piece = Double.parseDouble(txtSellPrice.getText().trim());
                int pack = Integer.parseInt(txtPackSize.getText().trim());
                if (piece > 0 && pack > 0) {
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
        TextField txtOpeningStock = new TextField(existing != null ? String.valueOf(existing.getOpeningStock()) : "50");

        // Structured Rows with Stacked Labels (Label always clearly on top of TextField)
        HBox row1 = new HBox(12, createFormField("Item Code (Fast Bill No) *", txtCode), createFormField("Barcode (Scanner)", txtBarcode));
        VBox row2 = createFormField("Product Name (English) *", txtName);
        VBox row3 = createFormField("Tamil Name (தமிழ் பெயர்)", txtNameTamil);
        VBox row3b = createFormField("Search Tags (Tamil words in English letters, separated by space)", txtTags);
        HBox row4 = new HBox(12, createFormField("Category", comboCat), createFormField("Pack Size (Pcs per Box)", txtPackSize));
        HBox row5 = new HBox(12, createFormField("Purchase Price (Rs.)", txtPurPrice), createFormField("Piece Selling Price (Rs.) *", txtSellPrice));
        HBox row6 = new HBox(12, createFormField("Box Selling Price (Rs.) *", txtBoxSellPrice), createFormField("MRP (Rs.)", txtMrp));
        HBox row7 = new HBox(12, createFormField("GST Rate (%)", txtGst), createFormField("Opening Stock (Pieces)", txtOpeningStock));

        formFieldsBox.getChildren().addAll(row1, row2, row3, row3b, row4, row5, row6, row7);

        // --- PRODUCT IMAGE SECTION (RIGHT SECTION) ---
        VBox imageCard = new VBox(10);
        imageCard.setAlignment(Pos.TOP_CENTER);
        imageCard.setPrefWidth(180);
        imageCard.setMinWidth(180);
        imageCard.setStyle("-fx-background-color: #F8FAFC; -fx-background-radius: 8px; -fx-border-color: #E2E8F0; -fx-border-radius: 8px; -fx-padding: 14;");

        Label lblImgTitle = new Label("PRODUCT IMAGE");
        lblImgTitle.setStyle("-fx-font-size: 11px; -fx-font-weight: 700; -fx-text-fill: #475569;");

        ImageView imgPreview = new ImageView();
        imgPreview.setFitWidth(140);
        imgPreview.setFitHeight(140);
        imgPreview.setPreserveRatio(true);

        Label lblNoPhoto = new Label("No Image Uploaded\n(Optional)");
        lblNoPhoto.setAlignment(Pos.CENTER);
        lblNoPhoto.setStyle("-fx-text-fill: #94A3B8; -fx-font-size: 11px; -fx-text-alignment: center;");

        StackPane imgBox = new StackPane(lblNoPhoto, imgPreview);
        imgBox.setPrefSize(140, 140);
        imgBox.setMinSize(140, 140);
        imgBox.setMaxSize(140, 140);
        imgBox.setStyle("-fx-background-color: #FFFFFF; -fx-border-color: #CBD5E1; -fx-border-radius: 8px; -fx-background-radius: 8px;");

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

        Button btnUpload = new Button("📁 Upload Photo");
        btnUpload.getStyleClass().add("btn-subtle");
        btnUpload.setMaxWidth(Double.MAX_VALUE);
        btnUpload.setStyle("-fx-font-size: 11px; -fx-font-weight: 700; -fx-padding: 6px 10px; -fx-cursor: hand;");
        btnUpload.setOnAction(e -> {
            FileChooser fc = new FileChooser();
            fc.setTitle("Select Product Image");
            fc.getExtensionFilters().addAll(
                new FileChooser.ExtensionFilter("Image Files (*.png, *.jpg, *.jpeg, *.webp)", "*.png", "*.jpg", "*.jpeg", "*.webp", "*.bmp")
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

        // --- ASSEMBLE MODAL BODY (LEFT FIELDS + RIGHT IMAGE) ---
        HBox modalBody = new HBox(16, formFieldsBox, imageCard);

        ScrollPane scroll = new ScrollPane(modalBody);
        scroll.setFitToWidth(true);
        scroll.setStyle("-fx-background-color: transparent; -fx-background: transparent; -fx-padding: 0;");
        VBox.setVgrow(scroll, Priority.ALWAYS);

        // --- ACTION BUTTONS (BOTTOM) ---
        HBox btnRow = new HBox(10);
        btnRow.setAlignment(Pos.CENTER_RIGHT);

        Button btnCancel = new Button("Cancel");
        btnCancel.getStyleClass().add("btn-subtle");
        btnCancel.setOnAction(e -> formStage.close());

        Button btnSave = new Button("Save Product");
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
                double sell = Double.parseDouble(txtSellPrice.getText().trim());
                double pur = Double.parseDouble(txtPurPrice.getText().trim());
                int pack = Integer.parseInt(txtPackSize.getText().trim());
                double boxSell = Double.parseDouble(txtBoxSellPrice.getText().trim());
                if (boxSell <= 0) {
                    boxSell = Math.round(sell * (pack > 0 ? pack : 1) * 100.0) / 100.0;
                }
                double mrpVal = Double.parseDouble(txtMrp.getText().trim());
                double gstVal = Double.parseDouble(txtGst.getText().trim());
                int opStock = Integer.parseInt(txtOpeningStock.getText().trim());

                Product prod = existing != null ? existing : new Product();
                prod.setCode(code);
                prod.setName(name);
                prod.setNameTamil(txtNameTamil.getText().trim());
                prod.setTags(com.cooldrinks.erp.repository.ProductRepository.normalizeTags(txtTags.getText()));
                prod.setBarcode(txtBarcode.getText().trim());
                prod.setCategoryName(comboCat.getValue());
                prod.setPackSize(pack > 0 ? pack : 1);
                prod.setPurchaseRate(pur);
                prod.setSellingRate(sell);
                prod.setBoxSellingPrice(boxSell);
                prod.setRetailRate(sell);
                prod.setMrp(mrpVal > 0 ? mrpVal : sell);
                prod.setGstPercent(gstVal);
                prod.setOpeningStock(opStock);
                prod.setImagePath(currentImagePath[0]);
                if (existing == null) {
                    prod.setCurrentStock(opStock);
                }

                boolean ok = existing != null ? productRepository.update(prod) : productRepository.save(prod);
                if (ok) {
                    AlertUtils.showSuccess("Success", "Product '" + name + "' saved with Code " + code + "!");
                    formStage.close();
                    refreshData();
                } else {
                    AlertUtils.showError("Save Error", "Unable to save product. Check if Code already exists.");
                }
            } catch (NumberFormatException ex) {
                AlertUtils.showError("Invalid Input", "Please enter valid numbers for price and stock fields.");
            }
        });

        btnRow.getChildren().addAll(btnCancel, btnSave);

        root.getChildren().addAll(lblTitle, scroll, btnRow);

        Scene scene = new Scene(root, 730, 680);
        try {
            scene.getStylesheets().add(getClass().getResource("/css/styles.css").toExternalForm());
        } catch (Exception ignored) {}

        formStage.setScene(scene);
        Platform.runLater(txtName::requestFocus);
        formStage.showAndWait();
    }
}
