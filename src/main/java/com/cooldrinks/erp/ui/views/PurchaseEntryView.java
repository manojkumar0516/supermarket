package com.cooldrinks.erp.ui.views;

import com.cooldrinks.erp.model.Product;
import com.cooldrinks.erp.model.Purchase;
import com.cooldrinks.erp.model.PurchaseItem;
import com.cooldrinks.erp.model.Supplier;
import com.cooldrinks.erp.repository.CategoryRepository;
import com.cooldrinks.erp.repository.ProductRepository;
import com.cooldrinks.erp.repository.PurchaseRepository;
import com.cooldrinks.erp.repository.SupplierRepository;
import com.cooldrinks.erp.service.AuthenticationService;
import com.cooldrinks.erp.service.PurchasePdfGenerator;
import com.cooldrinks.erp.ui.MainLayout;
import com.cooldrinks.erp.ui.components.ProductCell;
import com.cooldrinks.erp.ui.components.ScreenShortcuts;
import com.cooldrinks.erp.utils.AlertUtils;
import com.cooldrinks.erp.utils.FormatUtils;
import javafx.application.Platform;
import javafx.beans.property.SimpleDoubleProperty;
import javafx.beans.property.SimpleIntegerProperty;
import javafx.beans.property.SimpleStringProperty;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.*;
import javafx.scene.image.ImageView;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.layout.*;
import javafx.stage.Modality;
import javafx.stage.Stage;

import java.time.LocalDate;
import java.util.*;
import java.util.function.BiConsumer;
import java.util.function.Function;
import java.util.stream.Collectors;

public class PurchaseEntryView {
    private static final String UNIT_BOX = "BOX / CASE";
    private static final String UNIT_PIECE = "PIECE / BOTTLE";

    private final MainLayout mainLayout;
    private final SupplierRepository supplierRepository = new SupplierRepository();
    private final ProductRepository productRepository = new ProductRepository();
    private final CategoryRepository categoryRepository = new CategoryRepository();
    private final PurchaseRepository purchaseRepository = new PurchaseRepository();

    private boolean isEditMode = false;
    private Purchase editingPurchase = null;

    // Supplier & Tax Invoice Header
    private ComboBox<Supplier> comboSupplier;
    private Label lblSupplierOutstanding;
    private TextField txtInvoiceNo;
    private DatePicker datePicker;
    private DatePicker dueDateState;
    private ComboBox<String> comboPaymentType;
    private TextField txtPoNo;
    private DatePicker dpPoDate;
    private TextField txtVehicleNo;
    private TextField txtEwayBillNo;
    private TextField txtNotes;

    // Left Panel: Billing-style Category-Wise Product Catalog
    private TextField txtCatalogSearch;
    private ToggleButton btnBoxMode;
    private ToggleButton btnPieceMode;
    private boolean isBoxMode = false; // Default Piece (EA) matches supplier invoices cleanly; switch to Box anytime
    private HBox categoryPillsBar;
    private String selectedCategory = "ALL";
    private ListView<Product> listCatalogProducts;
    private Label lblCatalogStatus;
    private List<Product> allProductsCache = new ArrayList<>();

    // Right Panel: Supplier Tax Invoice Table, Category Split & Totals
    private TableView<PurchaseItem> tableItems;
    private final ObservableList<PurchaseItem> itemList = FXCollections.observableArrayList();
    private FlowPane categoryBreakdownBar;
    private Label lblSubtotal;
    private Label lblDiscountTotal;
    private Label lblCgst;
    private Label lblSgst;
    private Label lblRoundOff;
    private TextField txtTcsAmount;
    private Label lblGrandTotal;
    private TextField txtPaidAmount;
    private Label lblBalTag;
    private Label lblBalanceAmount;
    private boolean manualPaidOverride = false;
    private boolean programmaticPaidUpdate = false;
    private CheckBox chkUpdateBuyPrice;

    public PurchaseEntryView(MainLayout mainLayout) {
        this(mainLayout, null);
    }

    public PurchaseEntryView(MainLayout mainLayout, Purchase purchaseToEdit) {
        this.mainLayout = mainLayout;
        this.editingPurchase = purchaseToEdit;
        this.isEditMode = (purchaseToEdit != null);
    }

    public Node getView() {
        BorderPane root = new BorderPane();
        root.setPadding(new Insets(8));

        root.setTop(createTopRibbon());

        HBox centerSplit = new HBox(10);
        centerSplit.setPadding(new Insets(8, 0, 0, 0));
        VBox.setVgrow(centerSplit, Priority.ALWAYS);

        VBox leftCatalog = createCategoryCatalogPanel();
        VBox rightWorkspace = createPurchaseWorkspacePanel();

        leftCatalog.prefWidthProperty().bind(centerSplit.widthProperty().multiply(0.35));
        leftCatalog.setMinWidth(300);
        leftCatalog.setMaxWidth(430);
        rightWorkspace.setMinWidth(0);
        HBox.setHgrow(rightWorkspace, Priority.ALWAYS);

        centerSplit.getChildren().addAll(leftCatalog, rightWorkspace);
        root.setCenter(centerSplit);

        loadDefaultsAndEditState();
        ScreenShortcuts.whileShowing(root, this::handleShortcuts);

        Platform.runLater(() -> {
            if (txtCatalogSearch != null) {
                txtCatalogSearch.requestFocus();
            }
        });

        return root;
    }

    private HBox createTopRibbon() {
        HBox bar = new HBox(10);
        bar.setAlignment(Pos.CENTER_LEFT);
        bar.setStyle("-fx-background-color: #FFFFFF; -fx-padding: 10px 16px; -fx-background-radius: 10px; -fx-border-color: #E2E8F0; -fx-border-radius: 10px;");

        Label lblTitle = new Label(isEditMode
                ? "Edit Purchase: " + editingPurchase.getInvoiceNo()
                : "Purchase Entry");
        lblTitle.setStyle("-fx-font-size: 16px; -fx-font-weight: 800; -fx-text-fill: " + (isEditMode ? "#D97706;" : "#0F172A;"));
        lblTitle.setMinWidth(0);

        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);

        Button btnNewProdTop = new Button("+ New Product");
        btnNewProdTop.setStyle("-fx-background-color: #ECFDF5; -fx-text-fill: #059669; -fx-border-color: #A7F3D0; -fx-border-radius: 8px; -fx-background-radius: 8px; -fx-font-weight: 700; -fx-cursor: hand; -fx-padding: 6px 12px;");
        btnNewProdTop.setMinWidth(Region.USE_PREF_SIZE);
        btnNewProdTop.setOnAction(e -> showQuickAddProductDialog());

        Button btnRefreshCatalog = new Button("Refresh");
        btnRefreshCatalog.getStyleClass().add("btn-subtle");
        btnRefreshCatalog.setStyle("-fx-font-weight: 700; -fx-cursor: hand; -fx-padding: 6px 12px;");
        btnRefreshCatalog.setMinWidth(Region.USE_PREF_SIZE);
        btnRefreshCatalog.setOnAction(e -> {
            reloadProductCatalog();
            lblCatalogStatus.setText("Catalog refreshed (" + allProductsCache.size() + " active products)");
        });

        Button btnAllPurchases = new Button("All Purchases");
        btnAllPurchases.setStyle("-fx-background-color: #EFF6FF; -fx-text-fill: #2563EB; -fx-border-color: #BFDBFE; -fx-border-radius: 8px; -fx-background-radius: 8px; -fx-font-weight: 700; -fx-cursor: hand; -fx-padding: 6px 12px;");
        btnAllPurchases.setMinWidth(Region.USE_PREF_SIZE);
        btnAllPurchases.setOnAction(e -> showAllPurchasesDialog());

        bar.getChildren().addAll(lblTitle, spacer, btnNewProdTop, btnRefreshCatalog, btnAllPurchases);
        return bar;
    }

    private VBox createCategoryCatalogPanel() {
        VBox panel = new VBox(8);
        panel.setPadding(new Insets(10));
        panel.setStyle("-fx-background-color: #FFFFFF; -fx-background-radius: 8px; -fx-border-color: #E2E8F0; -fx-border-radius: 8px;");

        // Header + Box / Piece Mode Switch
        HBox headerRow = new HBox(6);
        headerRow.setAlignment(Pos.CENTER_LEFT);

        Label lblCatHead = new Label("PRODUCTS");
        lblCatHead.setStyle("-fx-font-size: 12px; -fx-font-weight: 800; -fx-text-fill: #334155;");
        lblCatHead.setMinWidth(Region.USE_PREF_SIZE);

        Region headSpacer = new Region();
        HBox.setHgrow(headSpacer, Priority.ALWAYS);

        ToggleGroup modeGroup = new ToggleGroup();
        btnBoxMode = new ToggleButton("Box");
        btnPieceMode = new ToggleButton("Piece (EA)");
        btnBoxMode.setToggleGroup(modeGroup);
        btnPieceMode.setToggleGroup(modeGroup);
        btnPieceMode.setSelected(true);
        btnBoxMode.setMinWidth(Region.USE_PREF_SIZE);
        btnPieceMode.setMinWidth(Region.USE_PREF_SIZE);
        styleModeToggleButtons();

        modeGroup.selectedToggleProperty().addListener((obs, oldT, newT) -> {
            if (newT == null) {
                if (oldT != null) oldT.setSelected(true);
                return;
            }
            isBoxMode = (newT == btnBoxMode);
            styleModeToggleButtons();
            if (listCatalogProducts != null) listCatalogProducts.refresh();
        });

        HBox modeSwitch = new HBox(3, btnPieceMode, btnBoxMode);
        modeSwitch.setAlignment(Pos.CENTER);
        modeSwitch.setStyle("-fx-background-color: #F1F5F9; -fx-padding: 3px; -fx-background-radius: 7px; -fx-border-color: #E2E8F0; -fx-border-radius: 7px;");

        headerRow.getChildren().addAll(lblCatHead, headSpacer, modeSwitch);

        // Live Search Input
        txtCatalogSearch = new TextField();
        txtCatalogSearch.setPromptText("Search name, Tamil, code, HSN, tag or barcode (F2)");
        txtCatalogSearch.setStyle("-fx-font-size: 13px; -fx-padding: 6px 9px;");
        txtCatalogSearch.textProperty().addListener((obs, oldV, newV) -> {
            filterCatalogProducts();
            if (!listCatalogProducts.getItems().isEmpty()) {
                listCatalogProducts.getSelectionModel().select(0);
            }
        });
        txtCatalogSearch.setOnKeyPressed(e -> {
            if (e.getCode() == KeyCode.ENTER) {
                Product pick = findBestEnterMatch(txtCatalogSearch.getText());
                if (pick != null) {
                    addProductToPurchase(pick, isBoxMode);
                    txtCatalogSearch.clear();
                    txtCatalogSearch.requestFocus();
                }
            } else if (e.getCode() == KeyCode.DOWN) {
                listCatalogProducts.requestFocus();
                if (!listCatalogProducts.getItems().isEmpty()) {
                    listCatalogProducts.getSelectionModel().select(0);
                }
            }
        });

        // Category Pills (single-row horizontal scroll, no vertical clipping)
        categoryPillsBar = new HBox(6);
        categoryPillsBar.setAlignment(Pos.CENTER_LEFT);
        categoryPillsBar.setPadding(new Insets(2, 2, 2, 2));

        ScrollPane catScroll = new ScrollPane(categoryPillsBar);
        catScroll.setFitToHeight(true);
        catScroll.setHbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
        catScroll.setVbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
        catScroll.getStyleClass().add("hidden-scroll");
        catScroll.setMinHeight(Region.USE_PREF_SIZE);
        catScroll.setPrefHeight(Region.USE_COMPUTED_SIZE);
        catScroll.setStyle("-fx-background-color: transparent; -fx-background: transparent; -fx-padding: 0;");
        catScroll.addEventFilter(javafx.scene.input.ScrollEvent.SCROLL, ev -> {
            double delta = Math.abs(ev.getDeltaX()) > Math.abs(ev.getDeltaY()) ? ev.getDeltaX() : ev.getDeltaY();
            if (delta != 0) {
                double contentW = categoryPillsBar.getWidth() - catScroll.getViewportBounds().getWidth();
                if (contentW > 0) {
                    catScroll.setHvalue(Math.max(0, Math.min(1, catScroll.getHvalue() - delta / contentW)));
                }
                ev.consume();
            }
        });

        Button btnCatLeft = new Button("<");
        btnCatLeft.getStyleClass().add("cat-scroll-btn");
        btnCatLeft.setFocusTraversable(false);
        btnCatLeft.setOnAction(e -> catScroll.setHvalue(Math.max(0, catScroll.getHvalue() - 0.35)));

        Button btnCatRight = new Button(">");
        btnCatRight.getStyleClass().add("cat-scroll-btn");
        btnCatRight.setFocusTraversable(false);
        btnCatRight.setOnAction(e -> catScroll.setHvalue(Math.min(1, catScroll.getHvalue() + 0.35)));

        HBox catBarWrapper = new HBox(4, btnCatLeft, catScroll, btnCatRight);
        catBarWrapper.setAlignment(Pos.CENTER_LEFT);
        catBarWrapper.setMinHeight(Region.USE_PREF_SIZE);
        HBox.setHgrow(catScroll, Priority.ALWAYS);

        // Catalog Product List
        listCatalogProducts = new ListView<>();
        listCatalogProducts.getStyleClass().add("no-hscroll");
        VBox.setVgrow(listCatalogProducts, Priority.ALWAYS);
        listCatalogProducts.setCellFactory(lv -> new ListCell<>() {
            @Override
            protected void updateItem(Product item, boolean empty) {
                super.updateItem(item, empty);
                if (empty || item == null) {
                    setText(null);
                    setGraphic(null);
                } else {
                    setText(null);
                    setGraphic(buildCatalogCell(item));
                }
            }
        });
        listCatalogProducts.setOnKeyPressed(e -> {
            if (e.getCode() == KeyCode.ENTER) {
                Product sel = listCatalogProducts.getSelectionModel().getSelectedItem();
                if (sel != null) {
                    addProductToPurchase(sel, isBoxMode);
                    txtCatalogSearch.clear();
                    txtCatalogSearch.requestFocus();
                }
            }
        });

        lblCatalogStatus = new Label("Click a category above and use + Pc or + Box to add items.");
        lblCatalogStatus.setStyle("-fx-font-size: 11px; -fx-text-fill: #64748B;");
        lblCatalogStatus.setWrapText(true);

        panel.getChildren().addAll(headerRow, txtCatalogSearch, catBarWrapper, listCatalogProducts, lblCatalogStatus);
        return panel;
    }

    private void styleModeToggleButtons() {
        String base = "-fx-font-size: 11px; -fx-font-weight: 700; -fx-padding: 4px 10px; -fx-background-radius: 5px; -fx-cursor: hand; -fx-border-color: transparent;";
        if (btnBoxMode.isSelected()) {
            btnBoxMode.setStyle(base + "-fx-background-color: #2563EB; -fx-text-fill: #FFFFFF;");
            btnPieceMode.setStyle(base + "-fx-background-color: transparent; -fx-text-fill: #475569;");
        } else {
            btnBoxMode.setStyle(base + "-fx-background-color: transparent; -fx-text-fill: #475569;");
            btnPieceMode.setStyle(base + "-fx-background-color: #059669; -fx-text-fill: #FFFFFF;");
        }
    }

    private VBox buildCatalogCell(Product item) {
        VBox card = new VBox(6);
        card.setStyle("-fx-background-color: #FFFFFF; -fx-border-color: #E2E8F0; -fx-border-width: 1px; -fx-border-radius: 8px; -fx-background-radius: 8px; -fx-padding: 8px 10px;");
        card.prefWidthProperty().bind(listCatalogProducts.widthProperty().subtract(30));
        card.setMaxWidth(Region.USE_PREF_SIZE);

        // Line 1: Code badge + full English Product Name (never squished!)
        HBox topRow = new HBox(7);
        topRow.setAlignment(Pos.CENTER_LEFT);

        Label code = new Label(item.getCode() != null ? item.getCode() : "-");
        code.getStyleClass().add("product-cell-code");
        code.setMinWidth(Region.USE_PREF_SIZE);
        topRow.getChildren().add(code);

        ImageView thumb = ProductCell.thumbnail(item, 28);
        if (thumb != null) topRow.getChildren().add(thumb);

        VBox nameBox = new VBox(1);
        HBox.setHgrow(nameBox, Priority.ALWAYS);
        nameBox.setMinWidth(0);

        Label name = new Label(item.getName());
        name.getStyleClass().add("product-cell-name");
        name.setStyle("-fx-font-size: 13px; -fx-font-weight: 700;");
        name.setWrapText(true);
        name.setMaxWidth(Double.MAX_VALUE);
        nameBox.getChildren().add(name);

        if (item.getNameTamil() != null && !item.getNameTamil().isBlank()) {
            Label ta = new Label(item.getNameTamil());
            ta.getStyleClass().add("product-cell-tamil");
            ta.setStyle("-fx-font-size: 12px;");
            ta.setWrapText(true);
            ta.setMaxWidth(Double.MAX_VALUE);
            nameBox.getChildren().add(ta);
        }

        String cat = (item.getCategoryName() != null && !item.getCategoryName().isBlank()) ? item.getCategoryName() : "Uncategorized";
        int pack = item.getPackSize() > 0 ? item.getPackSize() : 1;
        String metaTxt = cat + " • Stk: " + item.getCurrentStock() + " • Box=" + pack + "pc";
        Label meta = new Label(metaTxt);
        meta.getStyleClass().add(item.getCurrentStock() <= item.getMinStock() ? "product-cell-meta-low" : "product-cell-meta");
        meta.setWrapText(true);
        nameBox.getChildren().add(meta);

        topRow.getChildren().add(nameBox);

        // Line 2: Clear Purchase Prices on left + [+ Pc] [+ Box] [Edit] on right
        HBox bottomRow = new HBox(6);
        bottomRow.setAlignment(Pos.CENTER_LEFT);
        bottomRow.setPadding(new Insets(1, 0, 0, 0));

        Label lblPieceRate = new Label("Pc ₹" + FormatUtils.formatTwoDecimals(item.getPurchaseRate()));
        lblPieceRate.setStyle(!isBoxMode
                ? "-fx-font-size: 12px; -fx-font-weight: 800; -fx-text-fill: #059669;"
                : "-fx-font-size: 11px; -fx-font-weight: 600; -fx-text-fill: #64748B;");
        lblPieceRate.setMinWidth(Region.USE_PREF_SIZE);

        Label lblSep = new Label("|");
        lblSep.setStyle("-fx-text-fill: #CBD5E1;");

        Label lblBoxRate = new Label("Box ₹" + FormatUtils.formatTwoDecimals(item.getBoxBuyPrice()));
        lblBoxRate.setStyle(isBoxMode
                ? "-fx-font-size: 12px; -fx-font-weight: 800; -fx-text-fill: #1D4ED8;"
                : "-fx-font-size: 11px; -fx-font-weight: 600; -fx-text-fill: #64748B;");
        lblBoxRate.setMinWidth(Region.USE_PREF_SIZE);

        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);

        Button btnAddPc = new Button("+ Pc");
        btnAddPc.setStyle("-fx-background-color: #ECFDF5; -fx-text-fill: #059669; -fx-border-color: #A7F3D0; -fx-border-radius: 4px; -fx-background-radius: 4px; -fx-font-size: 11px; -fx-font-weight: 700; -fx-padding: 3px 8px; -fx-cursor: hand;");
        btnAddPc.setMinWidth(Region.USE_PREF_SIZE);
        btnAddPc.setOnAction(ev -> {
            addProductToPurchase(item, false);
            txtCatalogSearch.requestFocus();
        });

        Button btnAddBox = new Button("+ Box");
        btnAddBox.setStyle("-fx-background-color: #EFF6FF; -fx-text-fill: #1D4ED8; -fx-border-color: #BFDBFE; -fx-border-radius: 4px; -fx-background-radius: 4px; -fx-font-size: 11px; -fx-font-weight: 700; -fx-padding: 3px 8px; -fx-cursor: hand;");
        btnAddBox.setMinWidth(Region.USE_PREF_SIZE);
        btnAddBox.setOnAction(ev -> {
            addProductToPurchase(item, true);
            txtCatalogSearch.requestFocus();
        });

        Button btnEditProd = new Button();
        btnEditProd.setGraphic(com.cooldrinks.erp.ui.IconFactory.createIcon("edit", "#475569", 0.54));
        btnEditProd.getStyleClass().add("btn-action-icon");
        btnEditProd.setTooltip(new Tooltip("Edit Product Details"));
        btnEditProd.setOnAction(ev -> showQuickEditProductDialog(item));

        bottomRow.getChildren().addAll(lblPieceRate, lblSep, lblBoxRate, spacer, btnAddPc, btnAddBox, btnEditProd);

        card.getChildren().addAll(topRow, bottomRow);
        return card;
    }

    private VBox createPurchaseWorkspacePanel() {
        VBox panel = new VBox(8);
        panel.setPadding(new Insets(10));
        panel.setStyle("-fx-background-color: #FFFFFF; -fx-background-radius: 8px; -fx-border-color: #E2E8F0; -fx-border-radius: 8px;");

        // 1. Supplier Tax Invoice Header Card (with PO No, PO Date, Vehicle, E-Way Bill)
        VBox headerCard = createSupplierHeaderCard();

        // 2. Supplier Bill Items Table
        tableItems = createPurchaseItemsTable();
        VBox.setVgrow(tableItems, Priority.ALWAYS);

        // 3. Live Category-Wise Purchase Breakdown Strip
        HBox breakdownWrapper = new HBox(8);
        breakdownWrapper.setAlignment(Pos.CENTER_LEFT);
        breakdownWrapper.setStyle("-fx-background-color: #F8FAFC; -fx-padding: 5px 10px; -fx-background-radius: 6px; -fx-border-color: #E2E8F0; -fx-border-radius: 6px;");

        Label lblCatSplitTag = new Label("Category Split:");
        lblCatSplitTag.setStyle("-fx-font-size: 11px; -fx-font-weight: 800; -fx-text-fill: #334155;");
        lblCatSplitTag.setMinWidth(Region.USE_PREF_SIZE);

        categoryBreakdownBar = new FlowPane();
        categoryBreakdownBar.setHgap(6);
        categoryBreakdownBar.setVgap(4);
        HBox.setHgrow(categoryBreakdownBar, Priority.ALWAYS);
        breakdownWrapper.getChildren().addAll(lblCatSplitTag, categoryBreakdownBar);

        // 4. Bottom Totals & Save Bar
        VBox bottomSection = createTotalsAndActionsSection();

        panel.getChildren().addAll(headerCard, tableItems, breakdownWrapper, bottomSection);
        return panel;
    }

    private VBox createSupplierHeaderCard() {
        VBox card = new VBox(8);
        card.setStyle("-fx-background-color: #F8FAFC; -fx-padding: 10px 12px; -fx-background-radius: 8px; -fx-border-color: #E2E8F0; -fx-border-radius: 8px;");

        // Row 1: Responsive GridPane (Supplier + Due | Invoice No | Date)
        GridPane row1 = new GridPane();
        row1.setHgap(8);
        row1.setVgap(3);
        for (double pct : new double[]{46, 27, 27}) {
            ColumnConstraints cc = new ColumnConstraints();
            cc.setPercentWidth(pct);
            cc.setMinWidth(0);
            row1.getColumnConstraints().add(cc);
        }

        comboSupplier = new ComboBox<>();
        comboSupplier.setPromptText("Choose Supplier...");
        comboSupplier.setMaxWidth(Double.MAX_VALUE);
        HBox.setHgrow(comboSupplier, Priority.ALWAYS);
        comboSupplier.setOnAction(e -> updateSupplierOutstandingLabel());

        Button btnAddSup = new Button();
        btnAddSup.setGraphic(com.cooldrinks.erp.ui.IconFactory.createIcon("add", "#2563EB", 0.62));
        btnAddSup.getStyleClass().add("btn-action-icon");
        btnAddSup.setTooltip(new Tooltip("Quick Add New Supplier"));
        btnAddSup.setOnAction(e -> showQuickAddSupplierDialog());

        lblSupplierOutstanding = new Label("Due: ₹ 0.00");
        lblSupplierOutstanding.setStyle("-fx-font-size: 11px; -fx-font-weight: 700; -fx-text-fill: #DC2626; -fx-background-color: #FEF2F2; -fx-padding: 2px 7px; -fx-background-radius: 6px;");
        lblSupplierOutstanding.setMinWidth(Region.USE_PREF_SIZE);

        HBox supHead = new HBox(6, mkHdrLbl("Supplier"), lblSupplierOutstanding);
        supHead.setAlignment(Pos.CENTER_LEFT);
        HBox supInput = new HBox(6, comboSupplier, btnAddSup);
        supInput.setAlignment(Pos.CENTER_LEFT);

        txtInvoiceNo = new TextField("PINV-" + String.format("%04d", (int) (Math.random() * 9000) + 1000));
        txtInvoiceNo.setMaxWidth(Double.MAX_VALUE);

        datePicker = new DatePicker(LocalDate.now());
        datePicker.setMaxWidth(Double.MAX_VALUE);

        row1.add(supHead, 0, 0);
        row1.add(mkHdrLbl("Invoice No"), 1, 0);
        row1.add(mkHdrLbl("Date"), 2, 0);
        row1.add(supInput, 0, 1);
        row1.add(txtInvoiceNo, 1, 1);
        row1.add(datePicker, 2, 1);

        // Row 2: Responsive GridPane (Payment | Due Date | Notes)
        GridPane row2 = new GridPane();
        row2.setHgap(8);
        row2.setVgap(3);
        for (double pct : new double[]{24, 28, 48}) {
            ColumnConstraints cc = new ColumnConstraints();
            cc.setPercentWidth(pct);
            cc.setMinWidth(0);
            row2.getColumnConstraints().add(cc);
        }

        comboPaymentType = new ComboBox<>();
        comboPaymentType.getItems().addAll("CREDIT", "CASH", "BANK", "UPI");
        comboPaymentType.getSelectionModel().select("CREDIT");
        comboPaymentType.setMaxWidth(Double.MAX_VALUE);
        comboPaymentType.setOnAction(e -> handlePaymentTypeChange());

        dueDateState = new DatePicker(LocalDate.now().plusDays(30));
        dueDateState.setMaxWidth(Double.MAX_VALUE);

        txtNotes = new TextField();
        txtNotes.setPromptText("Remarks / note (optional)");
        txtNotes.setMaxWidth(Double.MAX_VALUE);

        row2.add(mkHdrLbl("Payment"), 0, 0);
        row2.add(mkHdrLbl("Due Date"), 1, 0);
        row2.add(mkHdrLbl("Notes"), 2, 0);
        row2.add(comboPaymentType, 0, 1);
        row2.add(dueDateState, 1, 1);
        row2.add(txtNotes, 2, 1);

        // Collapsible Optional Details (PO No, PO Date, Vehicle No, E-Way Bill)
        GridPane optRow = new GridPane();
        optRow.setHgap(8);
        optRow.setVgap(4);
        for (int i = 0; i < 4; i++) {
            ColumnConstraints cc = new ColumnConstraints();
            cc.setPercentWidth(25);
            cc.setMinWidth(0);
            optRow.getColumnConstraints().add(cc);
        }

        txtPoNo = new TextField();
        txtPoNo.setPromptText("PO No");
        txtPoNo.setMaxWidth(Double.MAX_VALUE);

        dpPoDate = new DatePicker(LocalDate.now());
        dpPoDate.setMaxWidth(Double.MAX_VALUE);

        txtVehicleNo = new TextField();
        txtVehicleNo.setPromptText("Vehicle No");
        txtVehicleNo.setMaxWidth(Double.MAX_VALUE);

        txtEwayBillNo = new TextField();
        txtEwayBillNo.setPromptText("E-Way Bill No");
        txtEwayBillNo.setMaxWidth(Double.MAX_VALUE);

        optRow.add(mkHdrLbl("PO No"), 0, 0);
        optRow.add(mkHdrLbl("PO Date"), 1, 0);
        optRow.add(mkHdrLbl("Vehicle"), 2, 0);
        optRow.add(mkHdrLbl("E-Way Bill"), 3, 0);
        optRow.add(txtPoNo, 0, 1);
        optRow.add(dpPoDate, 1, 1);
        optRow.add(txtVehicleNo, 2, 1);
        optRow.add(txtEwayBillNo, 3, 1);

        TitledPane morePane = new TitledPane("More Details (PO, Vehicle, E-Way Bill)", optRow);
        morePane.setExpanded(isEditMode);
        morePane.setStyle("-fx-font-size: 11px;");

        card.getChildren().addAll(row1, row2, morePane);
        return card;
    }

    private static Label mkHdrLbl(String txt) {
        Label l = new Label(txt);
        l.setStyle("-fx-font-weight: 700; -fx-font-size: 11.5px; -fx-text-fill: #334155;");
        l.setMinWidth(Region.USE_PREF_SIZE);
        return l;
    }

    private TableView<PurchaseItem> createPurchaseItemsTable() {
        TableView<PurchaseItem> table = new TableView<>(itemList);
        table.setEditable(true);
        table.setFixedCellSize(64);
        table.setPlaceholder(new Label("No items in supplier invoice yet.\nSelect a Category on the left and click + Pc or + Box (or click + New Product above)."));

        TableColumn<PurchaseItem, Integer> colIndex = new TableColumn<>("#");
        colIndex.setCellValueFactory(cell -> new SimpleIntegerProperty(itemList.indexOf(cell.getValue()) + 1).asObject());
        colIndex.setPrefWidth(30);
        colIndex.setMinWidth(28);
        colIndex.setMaxWidth(38);
        colIndex.setStyle("-fx-alignment: CENTER;");

        TableColumn<PurchaseItem, String> colProd = new TableColumn<>("Item Description");
        colProd.setPrefWidth(165);
        colProd.setMinWidth(145);
        colProd.setCellValueFactory(cell -> new SimpleStringProperty(cell.getValue().getProductName()));
        colProd.setCellFactory(param -> new TableCell<>() {
            @Override
            protected void updateItem(String val, boolean empty) {
                super.updateItem(val, empty);
                if (empty || getIndex() < 0 || getIndex() >= getTableView().getItems().size()) {
                    setGraphic(null);
                    setText(null);
                    return;
                }
                PurchaseItem itm = getTableView().getItems().get(getIndex());
                Label lblName = new Label(itm.getProductName() != null ? itm.getProductName() : "");
                lblName.setStyle("-fx-font-weight: 700; -fx-font-size: 11.5px; -fx-text-fill: #0F172A;");
                String cat = (itm.getCategoryName() != null && !itm.getCategoryName().isBlank()) ? itm.getCategoryName() : "Uncategorized";
                Label lblSub = new Label(cat + " • Box=" + itm.getPackSize() + "pc");
                lblSub.setStyle("-fx-font-size: 9.5px; -fx-text-fill: #64748B;");
                VBox box = new VBox(1, lblName, lblSub);
                box.setMinWidth(0);
                setGraphic(box);
            }
        });

        // Inline Editable HSN Code
        TableColumn<PurchaseItem, String> colHsn = makeTextEditCol("HSN", 72,
                PurchaseItem::getHsn,
                (itm, txt) -> itm.setHsn(txt.trim()),
                Pos.CENTER);

        // Inline Editable MRP
        TableColumn<PurchaseItem, Double> colMrp = makeDoubleEditCol("MRP", 58,
                PurchaseItem::getMrp,
                (itm, val) -> itm.setMrp(Math.max(0, val)));

        // Interactive Unit (Box / Pc) Toggle
        TableColumn<PurchaseItem, Void> colUnit = new TableColumn<>("Unit");
        colUnit.setPrefWidth(50);
        colUnit.setMinWidth(46);
        colUnit.setMaxWidth(60);
        colUnit.setStyle("-fx-alignment: CENTER;");
        colUnit.setCellFactory(param -> new TableCell<>() {
            private final Button btnToggle = new Button();
            {
                btnToggle.setOnAction(e -> {
                    if (getIndex() < 0 || getIndex() >= getTableView().getItems().size()) return;
                    toggleItemUnitAndRate(getTableView().getItems().get(getIndex()));
                });
            }

            @Override
            protected void updateItem(Void val, boolean empty) {
                super.updateItem(val, empty);
                if (empty || getIndex() < 0 || getIndex() >= getTableView().getItems().size()) {
                    setGraphic(null);
                    return;
                }
                PurchaseItem item = getTableView().getItems().get(getIndex());
                boolean box = isBoxUnit(item.getUnit());
                btnToggle.setText(box ? "Box" : "EA");
                btnToggle.setTooltip(new Tooltip("Click to switch between EA (Piece) and Box (" + item.getPackSize() + " pcs/box)"));
                btnToggle.setStyle(box
                        ? "-fx-background-color: #EFF6FF; -fx-text-fill: #1D4ED8; -fx-border-color: #BFDBFE; -fx-border-radius: 4px; -fx-font-size: 10.5px; -fx-font-weight: 700; -fx-padding: 3px 6px; -fx-cursor: hand;"
                        : "-fx-background-color: #ECFDF5; -fx-text-fill: #059669; -fx-border-color: #A7F3D0; -fx-border-radius: 4px; -fx-font-size: 10.5px; -fx-font-weight: 700; -fx-padding: 3px 7px; -fx-cursor: hand;");
                setGraphic(btnToggle);
            }
        });

        // Inline Editable Pcs/Box
        TableColumn<PurchaseItem, Integer> colPack = new TableColumn<>("Pack");
        colPack.setPrefWidth(52);
        colPack.setMinWidth(48);
        colPack.setMaxWidth(62);
        colPack.setStyle("-fx-alignment: CENTER;");
        colPack.setCellValueFactory(cell -> new SimpleIntegerProperty(cell.getValue().getPackSize()).asObject());
        colPack.setCellFactory(param -> new TableCell<>() {
            private final TextField txtPack = new TextField();
            {
                txtPack.setPrefWidth(44);
                txtPack.setAlignment(Pos.CENTER);
                Runnable commitPack = () -> {
                    if (getIndex() < 0 || getIndex() >= getTableView().getItems().size()) return;
                    PurchaseItem item = getTableView().getItems().get(getIndex());
                    try {
                        int pack = Integer.parseInt(txtPack.getText().trim());
                        if (pack >= 1 && pack != item.getPackSize()) {
                            item.setPackSize(pack);
                            tableItems.refresh();
                            recalculateTotals();
                        } else {
                            txtPack.setText(String.valueOf(item.getPackSize()));
                        }
                    } catch (Exception ex) {
                        txtPack.setText(String.valueOf(item.getPackSize()));
                    }
                };
                txtPack.setOnAction(e -> commitPack.run());
                txtPack.focusedProperty().addListener((obs, wasF, isF) -> { if (!isF) commitPack.run(); });
            }

            @Override
            protected void updateItem(Integer val, boolean empty) {
                super.updateItem(val, empty);
                if (empty || getIndex() < 0 || getIndex() >= getTableView().getItems().size()) {
                    setGraphic(null);
                } else {
                    PurchaseItem item = getTableView().getItems().get(getIndex());
                    txtPack.setText(String.valueOf(item.getPackSize()));
                    txtPack.setStyle(isBoxUnit(item.getUnit())
                            ? "-fx-font-size: 11px; -fx-font-weight: 800; -fx-text-fill: #1D4ED8; -fx-padding: 2px 3px;"
                            : "-fx-font-size: 11px; -fx-text-fill: #64748B; -fx-padding: 2px 3px;");
                    setGraphic(txtPack);
                }
            }
        });

        // Inline Qty (- [qty] +) with Total Pcs
        TableColumn<PurchaseItem, Integer> colQty = new TableColumn<>("Qty");
        colQty.setPrefWidth(112);
        colQty.setMinWidth(104);
        colQty.setStyle("-fx-alignment: CENTER;");
        colQty.setCellValueFactory(cell -> new SimpleIntegerProperty(cell.getValue().getQty()).asObject());
        colQty.setCellFactory(param -> new TableCell<>() {
            private final Button btnMinus = new Button("-");
            private final TextField txtQty = new TextField();
            private final Button btnPlus = new Button("+");
            private final HBox rowBox = new HBox(2, btnMinus, txtQty, btnPlus);
            private final Label lblTotalPcs = new Label();
            private final VBox box = new VBox(1, rowBox, lblTotalPcs);
            {
                btnMinus.getStyleClass().add("btn-subtle");
                btnMinus.setStyle("-fx-padding: 1px 5px; -fx-font-weight: bold; -fx-cursor: hand;");
                btnPlus.getStyleClass().add("btn-subtle");
                btnPlus.setStyle("-fx-padding: 1px 5px; -fx-font-weight: bold; -fx-cursor: hand;");
                txtQty.setPrefWidth(34);
                txtQty.setAlignment(Pos.CENTER);
                txtQty.setStyle("-fx-font-size: 11px; -fx-font-weight: 700; -fx-padding: 2px 2px;");
                rowBox.setAlignment(Pos.CENTER);
                lblTotalPcs.setStyle("-fx-font-size: 9px; -fx-font-weight: 700; -fx-text-fill: #2563EB;");
                box.setAlignment(Pos.CENTER);

                btnMinus.setOnAction(e -> {
                    if (getIndex() < 0 || getIndex() >= getTableView().getItems().size()) return;
                    PurchaseItem item = getTableView().getItems().get(getIndex());
                    if (item.getQty() > 1) {
                        item.setQty(item.getQty() - 1);
                        updateItemCalculations(item);
                        tableItems.refresh();
                        recalculateTotals();
                    } else {
                        itemList.remove(item);
                        recalculateTotals();
                    }
                });
                btnPlus.setOnAction(e -> {
                    if (getIndex() < 0 || getIndex() >= getTableView().getItems().size()) return;
                    PurchaseItem item = getTableView().getItems().get(getIndex());
                    item.setQty(item.getQty() + 1);
                    updateItemCalculations(item);
                    tableItems.refresh();
                    recalculateTotals();
                });

                Runnable commitQty = () -> {
                    if (getIndex() < 0 || getIndex() >= getTableView().getItems().size()) return;
                    PurchaseItem item = getTableView().getItems().get(getIndex());
                    try {
                        int q = Integer.parseInt(txtQty.getText().trim());
                        if (q >= 1 && q != item.getQty()) {
                            item.setQty(q);
                            updateItemCalculations(item);
                            tableItems.refresh();
                            recalculateTotals();
                        } else {
                            txtQty.setText(String.valueOf(item.getQty()));
                        }
                    } catch (Exception ex) {
                        txtQty.setText(String.valueOf(item.getQty()));
                    }
                };
                txtQty.setOnAction(e -> commitQty.run());
                txtQty.focusedProperty().addListener((obs, wasF, isF) -> { if (!isF) commitQty.run(); });
            }

            @Override
            protected void updateItem(Integer val, boolean empty) {
                super.updateItem(val, empty);
                if (empty || getIndex() < 0 || getIndex() >= getTableView().getItems().size()) {
                    setGraphic(null);
                } else {
                    PurchaseItem item = getTableView().getItems().get(getIndex());
                    int q = val != null ? val : 1;
                    txtQty.setText(String.valueOf(q));
                    int pcs = isBoxUnit(item.getUnit()) ? q * item.getPackSize() : q;
                    lblTotalPcs.setText("= " + pcs + " pcs");
                    setGraphic(box);
                }
            }
        });

        // Inline Editable Buy Price / Landed Cost (with GST) -> auto-computes Basic Rate ex-GST
        TableColumn<PurchaseItem, Double> colLanded = new TableColumn<>("Buy (₹)");
        colLanded.setPrefWidth(84);
        colLanded.setMinWidth(78);
        colLanded.setCellValueFactory(cell -> new SimpleDoubleProperty(cell.getValue().getLandedCost()).asObject());
        colLanded.setCellFactory(param -> new TableCell<>() {
            private final TextField tf = new TextField();
            private boolean updating = false;
            {
                tf.setAlignment(Pos.CENTER_RIGHT);
                tf.setStyle("-fx-font-size: 11.5px; -fx-font-weight: 700; -fx-text-fill: #1D4ED8; -fx-background-color: #EFF6FF; -fx-border-color: #BFDBFE; -fx-border-radius: 4px; -fx-background-radius: 4px; -fx-padding: 2px 5px;");
                tf.setTooltip(new Tooltip("Editable Buy Price INCLUDING GST (Landed Cost) - auto-calculates Ex-GST Rate & Total"));
                tf.textProperty().addListener((obs, o, n) -> {
                    if (updating || getIndex() < 0 || getIndex() >= getTableView().getItems().size()) return;
                    try {
                        double landed = Math.max(0, Double.parseDouble(n.trim()));
                        PurchaseItem item = getTableView().getItems().get(getIndex());
                        setRateFromLanded(item, landed);
                        updateItemCalculations(item);
                        recalculateTotals();
                    } catch (Exception ignored) {}
                });
                Runnable commit = () -> {
                    if (getIndex() < 0 || getIndex() >= getTableView().getItems().size()) return;
                    PurchaseItem item = getTableView().getItems().get(getIndex());
                    try {
                        double landed = Math.max(0, Double.parseDouble(tf.getText().trim()));
                        setRateFromLanded(item, landed);
                        updateItemCalculations(item);
                        tableItems.refresh();
                        recalculateTotals();
                    } catch (Exception ex) {
                        updating = true;
                        tf.setText(FormatUtils.formatTwoDecimals(item.getLandedCost()));
                        updating = false;
                    }
                };
                tf.setOnAction(e -> commit.run());
                tf.focusedProperty().addListener((obs, w, f) -> { if (!f) commit.run(); });
            }

            @Override
            protected void updateItem(Double val, boolean empty) {
                super.updateItem(val, empty);
                if (empty || getIndex() < 0 || getIndex() >= getTableView().getItems().size()) {
                    setGraphic(null);
                } else {
                    updating = true;
                    tf.setText(FormatUtils.formatTwoDecimals(val != null ? val : 0.0));
                    updating = false;
                    setGraphic(tf);
                }
            }
        });

        // Inline Editable Basic Rate (ex-GST) -> auto-computes Buy Price / Landed Cost
        TableColumn<PurchaseItem, Double> colRate = new TableColumn<>("Ex-GST (₹)");
        colRate.setPrefWidth(76);
        colRate.setMinWidth(68);
        colRate.setCellValueFactory(cell -> new SimpleDoubleProperty(cell.getValue().getPurchaseRate()).asObject());
        colRate.setCellFactory(param -> new TableCell<>() {
            private final TextField tf = new TextField();
            private boolean updating = false;
            {
                tf.setAlignment(Pos.CENTER_RIGHT);
                tf.setStyle("-fx-font-size: 11.5px; -fx-font-weight: 700; -fx-text-fill: #0F172A; -fx-background-color: #F8FAFC; -fx-border-color: #CBD5E1; -fx-border-radius: 4px; -fx-background-radius: 4px; -fx-padding: 2px 5px;");
                tf.setTooltip(new Tooltip("Editable Basic Rate EXCLUDING GST - auto-calculates Buy Price (Incl. GST) & Total"));
                tf.textProperty().addListener((obs, o, n) -> {
                    if (updating || getIndex() < 0 || getIndex() >= getTableView().getItems().size()) return;
                    try {
                        double basic = Math.max(0, Double.parseDouble(n.trim()));
                        PurchaseItem item = getTableView().getItems().get(getIndex());
                        setLandedFromBasicRate(item, basic);
                        updateItemCalculations(item);
                        recalculateTotals();
                    } catch (Exception ignored) {}
                });
                Runnable commit = () -> {
                    if (getIndex() < 0 || getIndex() >= getTableView().getItems().size()) return;
                    PurchaseItem item = getTableView().getItems().get(getIndex());
                    try {
                        double basic = Math.max(0, Double.parseDouble(tf.getText().trim()));
                        setLandedFromBasicRate(item, basic);
                        updateItemCalculations(item);
                        tableItems.refresh();
                        recalculateTotals();
                    } catch (Exception ex) {
                        updating = true;
                        tf.setText(FormatUtils.formatTwoDecimals(item.getPurchaseRate()));
                        updating = false;
                    }
                };
                tf.setOnAction(e -> commit.run());
                tf.focusedProperty().addListener((obs, w, f) -> { if (!f) commit.run(); });
            }

            @Override
            protected void updateItem(Double val, boolean empty) {
                super.updateItem(val, empty);
                if (empty || getIndex() < 0 || getIndex() >= getTableView().getItems().size()) {
                    setGraphic(null);
                } else {
                    updating = true;
                    tf.setText(FormatUtils.formatTwoDecimals(val != null ? val : 0.0));
                    updating = false;
                    setGraphic(tf);
                }
            }
        });

        // Inline Editable Discount Amount
        TableColumn<PurchaseItem, Double> colDis = makeDoubleEditCol("Dis (₹)", 54,
                PurchaseItem::getDiscount,
                (itm, val) -> {
                    itm.setDiscount(Math.max(0, val));
                    updateItemCalculations(itm);
                });

        // Computed Taxable Value
        TableColumn<PurchaseItem, String> colTaxable = new TableColumn<>("Taxable");
        colTaxable.setCellValueFactory(cell -> new SimpleStringProperty(FormatUtils.formatTwoDecimals(cell.getValue().getTaxableAmount())));
        colTaxable.setPrefWidth(68);
        colTaxable.setMinWidth(60);
        colTaxable.setStyle("-fx-alignment: CENTER-RIGHT;");

        // Inline Editable GST % (shows SGST+CGST half breakdown)
        TableColumn<PurchaseItem, Double> colGst = new TableColumn<>("GST%");
        colGst.setPrefWidth(68);
        colGst.setMinWidth(64);
        colGst.setStyle("-fx-alignment: CENTER;");
        colGst.setCellValueFactory(cell -> new SimpleDoubleProperty(cell.getValue().getGstPercent()).asObject());
        colGst.setCellFactory(param -> new TableCell<>() {
            private final TextField tf = new TextField();
            private final Label lblSplit = new Label();
            private final VBox box = new VBox(1, tf, lblSplit);
            {
                tf.setPrefWidth(46);
                tf.setAlignment(Pos.CENTER);
                tf.setStyle("-fx-font-size: 10.5px; -fx-padding: 2px 3px;");
                lblSplit.setStyle("-fx-font-size: 8.5px; -fx-text-fill: #64748B;");
                box.setAlignment(Pos.CENTER);
                Runnable commit = () -> {
                    if (getIndex() < 0 || getIndex() >= getTableView().getItems().size()) return;
                    PurchaseItem item = getTableView().getItems().get(getIndex());
                    try {
                        double g = Math.max(0, Math.min(100, Double.parseDouble(tf.getText().trim())));
                        item.setGstPercent(g);
                        if (item.getLandedCost() > 0) setRateFromLanded(item, item.getLandedCost());
                        updateItemCalculations(item);
                        tableItems.refresh();
                        recalculateTotals();
                    } catch (Exception ex) {
                        tf.setText(String.format("%.1f", item.getGstPercent()));
                    }
                };
                tf.setOnAction(e -> commit.run());
                tf.focusedProperty().addListener((obs, w, f) -> { if (!f) commit.run(); });
            }

            @Override
            protected void updateItem(Double val, boolean empty) {
                super.updateItem(val, empty);
                if (empty || getIndex() < 0 || getIndex() >= getTableView().getItems().size()) {
                    setGraphic(null);
                } else {
                    double g = val != null ? val : 0.0;
                    tf.setText(g == Math.rint(g) ? String.valueOf((long) g) : String.valueOf(g));
                    double half = g / 2.0;
                    lblSplit.setText(String.format("%.1f+%.1f", half, half));
                    setGraphic(box);
                }
            }
        });

        TableColumn<PurchaseItem, String> colTot = new TableColumn<>("Total (₹)");
        colTot.setCellValueFactory(cell -> new SimpleStringProperty(FormatUtils.formatTwoDecimals(cell.getValue().getTotal())));
        colTot.setPrefWidth(84);
        colTot.setMinWidth(78);
        colTot.setStyle("-fx-alignment: CENTER-RIGHT; -fx-font-weight: 800;");

        TableColumn<PurchaseItem, Void> colAct = new TableColumn<>("Actions");
        colAct.setPrefWidth(76);
        colAct.setMinWidth(72);
        colAct.setMaxWidth(86);
        colAct.setStyle("-fx-alignment: CENTER;");
        colAct.setCellFactory(param -> new TableCell<>() {
            private final Button btnEdit = new Button();
            private final Button btnDel = new Button();
            private final HBox box = new HBox(4, btnEdit, btnDel);
            {
                box.setAlignment(Pos.CENTER);
                btnEdit.setGraphic(com.cooldrinks.erp.ui.IconFactory.createIcon("edit", "#334155", 0.58));
                btnEdit.getStyleClass().add("btn-action-icon");
                btnEdit.setTooltip(new Tooltip("Edit Product Details"));
                btnEdit.setOnAction(e -> {
                    if (getIndex() >= 0 && getIndex() < getTableView().getItems().size()) {
                        PurchaseItem itm = getTableView().getItems().get(getIndex());
                        productRepository.findById(itm.getProductId()).ifPresent(PurchaseEntryView.this::showQuickEditProductDialog);
                    }
                });

                btnDel.setGraphic(com.cooldrinks.erp.ui.IconFactory.createIcon("delete", "#DC2626", 0.58));
                btnDel.getStyleClass().add("btn-action-icon");
                btnDel.setTooltip(new Tooltip("Remove Item"));
                btnDel.setOnAction(e -> {
                    if (getIndex() >= 0 && getIndex() < getTableView().getItems().size()) {
                        itemList.remove(getTableView().getItems().get(getIndex()));
                        recalculateTotals();
                    }
                });
            }

            @Override
            protected void updateItem(Void item, boolean empty) {
                super.updateItem(item, empty);
                setGraphic(empty ? null : box);
            }
        });

        TableColumn<PurchaseItem, String> colExpiry = makeTextEditCol("Expiry", 108,
                PurchaseItem::getExpiryDate, PurchaseItem::setExpiryDate, Pos.CENTER);
        colExpiry.setMinWidth(104);

        table.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_ALL_COLUMNS);
        table.getColumns().addAll(java.util.List.of(colIndex, colProd, colUnit, colPack, colQty, colLanded, colGst, colExpiry, colTot, colAct));
        return table;
    }

    private TableColumn<PurchaseItem, String> makeTextEditCol(
            String title, double width, Function<PurchaseItem, String> getter,
            BiConsumer<PurchaseItem, String> setter, Pos align) {
        TableColumn<PurchaseItem, String> col = new TableColumn<>(title);
        col.setPrefWidth(width);
        col.setMinWidth(width - 8);
        col.setCellValueFactory(cell -> new SimpleStringProperty(getter.apply(cell.getValue())));
        col.setCellFactory(param -> new TableCell<>() {
            private final TextField tf = new TextField();
            {
                tf.setAlignment(align);
                tf.setStyle("-fx-font-size: 10.5px; -fx-padding: 2px 4px;");
                Runnable commit = () -> {
                    if (getIndex() >= 0 && getIndex() < getTableView().getItems().size()) {
                        setter.accept(getTableView().getItems().get(getIndex()), tf.getText());
                    }
                };
                tf.setOnAction(e -> commit.run());
                tf.focusedProperty().addListener((obs, w, f) -> { if (!f) commit.run(); });
            }

            @Override
            protected void updateItem(String val, boolean empty) {
                super.updateItem(val, empty);
                if (empty || getIndex() < 0 || getIndex() >= getTableView().getItems().size()) {
                    setGraphic(null);
                } else {
                    tf.setText(val != null ? val : "");
                    setGraphic(tf);
                }
            }
        });
        return col;
    }

    private TableColumn<PurchaseItem, Double> makeDoubleEditCol(
            String title, double width, Function<PurchaseItem, Double> getter,
            BiConsumer<PurchaseItem, Double> setter) {
        TableColumn<PurchaseItem, Double> col = new TableColumn<>(title);
        col.setPrefWidth(width);
        col.setMinWidth(width - 6);
        col.setCellValueFactory(cell -> new SimpleDoubleProperty(getter.apply(cell.getValue())).asObject());
        col.setCellFactory(param -> new TableCell<>() {
            private final TextField tf = new TextField();
            {
                tf.setAlignment(Pos.CENTER_RIGHT);
                tf.setStyle("-fx-font-size: 10.5px; -fx-padding: 2px 4px;");
                Runnable commit = () -> {
                    if (getIndex() < 0 || getIndex() >= getTableView().getItems().size()) return;
                    PurchaseItem itm = getTableView().getItems().get(getIndex());
                    try {
                        double v = Double.parseDouble(tf.getText().trim());
                        setter.accept(itm, v);
                        tableItems.refresh();
                        recalculateTotals();
                    } catch (Exception ex) {
                        tf.setText(FormatUtils.formatTwoDecimals(getter.apply(itm)));
                    }
                };
                tf.setOnAction(e -> commit.run());
                tf.focusedProperty().addListener((obs, w, f) -> { if (!f) commit.run(); });
            }

            @Override
            protected void updateItem(Double val, boolean empty) {
                super.updateItem(val, empty);
                if (empty || getIndex() < 0 || getIndex() >= getTableView().getItems().size()) {
                    setGraphic(null);
                } else {
                    tf.setText(FormatUtils.formatTwoDecimals(val != null ? val : 0.0));
                    setGraphic(tf);
                }
            }
        });
        return col;
    }

    private VBox createTotalsAndActionsSection() {
        VBox box = new VBox(8);
        box.setStyle("-fx-background-color: #FFFFFF; -fx-padding: 12px 16px; -fx-background-radius: 10px; -fx-border-color: #E2E8F0; -fx-border-radius: 10px;");

        HBox topSummaryRow = new HBox(14);
        topSummaryRow.setAlignment(Pos.CENTER_LEFT);

        VBox taxStats = new VBox(2);
        taxStats.setMinWidth(0);
        HBox.setHgrow(taxStats, Priority.SOMETIMES);

        HBox line1 = new HBox(10);
        lblSubtotal = new Label("Taxable: ₹ 0.00");
        lblSubtotal.setStyle("-fx-font-size: 11.5px; -fx-text-fill: #1E293B; -fx-font-weight: 700;");
        lblSubtotal.setMinWidth(Region.USE_PREF_SIZE);
        lblDiscountTotal = new Label("Dis: ₹ 0.00");
        lblDiscountTotal.setStyle("-fx-font-size: 11.5px; -fx-text-fill: #64748B;");
        lblDiscountTotal.setMinWidth(Region.USE_PREF_SIZE);
        line1.getChildren().addAll(lblSubtotal, lblDiscountTotal);

        HBox gstRow = new HBox(10);
        lblCgst = new Label("CGST: ₹ 0.00");
        lblCgst.setStyle("-fx-font-size: 11px; -fx-text-fill: #64748B;");
        lblCgst.setMinWidth(Region.USE_PREF_SIZE);
        lblSgst = new Label("SGST: ₹ 0.00");
        lblSgst.setStyle("-fx-font-size: 11px; -fx-text-fill: #64748B;");
        lblSgst.setMinWidth(Region.USE_PREF_SIZE);
        lblRoundOff = new Label("Round Off: ₹ 0.00");
        lblRoundOff.setStyle("-fx-font-size: 11px; -fx-text-fill: #64748B;");
        lblRoundOff.setMinWidth(Region.USE_PREF_SIZE);
        gstRow.getChildren().addAll(lblCgst, lblSgst, lblRoundOff);
        taxStats.getChildren().addAll(line1, gstRow);

        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);

        // TCS + Paid + Balance
        HBox payInputs = new HBox(8);
        payInputs.setAlignment(Pos.CENTER_RIGHT);
        payInputs.setMinWidth(Region.USE_PREF_SIZE);

        Label lblTcsTag = new Label("TCS (₹):");
        lblTcsTag.setStyle("-fx-font-size: 11px; -fx-font-weight: 700; -fx-text-fill: #475569;");
        lblTcsTag.setMinWidth(Region.USE_PREF_SIZE);

        txtTcsAmount = new TextField("0.00");
        txtTcsAmount.setPrefWidth(56);
        txtTcsAmount.setAlignment(Pos.CENTER_RIGHT);
        txtTcsAmount.setStyle("-fx-font-weight: bold; -fx-font-size: 11.5px;");
        txtTcsAmount.textProperty().addListener((obs, o, n) -> recalculateTotals());

        Label lblPaidTag = new Label("Pay / Given (₹):");
        lblPaidTag.setStyle("-fx-font-size: 11px; -fx-font-weight: 700; -fx-text-fill: #1E293B;");
        lblPaidTag.setMinWidth(Region.USE_PREF_SIZE);

        txtPaidAmount = new TextField("0.00");
        txtPaidAmount.setPrefWidth(88);
        txtPaidAmount.setAlignment(Pos.CENTER_RIGHT);
        txtPaidAmount.setStyle("-fx-font-weight: bold; -fx-font-size: 12px;");
        txtPaidAmount.textProperty().addListener((obs, oldVal, newVal) -> {
            if (!programmaticPaidUpdate) {
                manualPaidOverride = true;
            }
            updateBalanceCalculation();
        });

        Button btnPayFull = new Button("Full");
        btnPayFull.setTooltip(new Tooltip("Fill full invoice total as Paid / Amount Given"));
        btnPayFull.setStyle("-fx-background-color: #EFF6FF; -fx-text-fill: #1D4ED8; -fx-border-color: #BFDBFE; -fx-border-radius: 5px; -fx-background-radius: 5px; -fx-font-size: 10.5px; -fx-font-weight: 700; -fx-padding: 4px 8px; -fx-cursor: hand;");
        btnPayFull.setMinWidth(Region.USE_PREF_SIZE);
        btnPayFull.setOnAction(e -> {
            manualPaidOverride = false;
            setPaidAmountProgrammatically(computeGrandTotal());
            updateBalanceCalculation();
        });

        VBox balBox = new VBox(0);
        balBox.setAlignment(Pos.CENTER_RIGHT);
        balBox.setMinWidth(Region.USE_PREF_SIZE);
        lblBalTag = new Label("OUTSTANDING");
        lblBalTag.setStyle("-fx-font-size: 9px; -fx-font-weight: 700; -fx-text-fill: #DC2626;");
        lblBalTag.setMinWidth(Region.USE_PREF_SIZE);
        lblBalanceAmount = new Label("₹ 0.00");
        lblBalanceAmount.setStyle("-fx-font-size: 13px; -fx-font-weight: 800; -fx-text-fill: #DC2626;");
        lblBalanceAmount.setMinWidth(Region.USE_PREF_SIZE);
        balBox.getChildren().addAll(lblBalTag, lblBalanceAmount);

        payInputs.getChildren().addAll(lblTcsTag, txtTcsAmount, lblPaidTag, txtPaidAmount, btnPayFull, balBox);

        VBox grandBox = new VBox(0);
        grandBox.setAlignment(Pos.CENTER_RIGHT);
        grandBox.setMinWidth(Region.USE_PREF_SIZE);
        Label lblGrandTag = new Label("TOTAL INVOICE");
        lblGrandTag.setStyle("-fx-font-size: 9.5px; -fx-font-weight: 700; -fx-text-fill: #64748B;");
        lblGrandTag.setMinWidth(Region.USE_PREF_SIZE);
        lblGrandTotal = new Label("₹ 0.00");
        lblGrandTotal.setStyle("-fx-font-size: 20px; -fx-font-weight: 900; -fx-text-fill: #059669;");
        lblGrandTotal.setMinWidth(Region.USE_PREF_SIZE);
        grandBox.getChildren().addAll(lblGrandTag, lblGrandTotal);

        topSummaryRow.getChildren().addAll(taxStats, spacer, payInputs, grandBox);

        HBox actionRow = new HBox(8);
        actionRow.setAlignment(Pos.CENTER_RIGHT);

        chkUpdateBuyPrice = new CheckBox("Update Master Buy Price");
        chkUpdateBuyPrice.setSelected(true);
        chkUpdateBuyPrice.setStyle("-fx-font-size: 11.5px; -fx-font-weight: 700; -fx-text-fill: #2563EB;");
        chkUpdateBuyPrice.setTooltip(new Tooltip("When checked, modified buy prices in this bill also update each product's master buy price."));
        chkUpdateBuyPrice.setMinWidth(0);

        Region actSpacer = new Region();
        HBox.setHgrow(actSpacer, Priority.ALWAYS);

        Button btnCancel = new Button("Cancel");
        btnCancel.getStyleClass().add("btn-danger");
        btnCancel.setMinWidth(Region.USE_PREF_SIZE);
        btnCancel.setOnAction(e -> confirmLeaveScreen());

        Button btnSave = new Button(isEditMode ? "Update (F6)" : "Save (F6)");
        btnSave.getStyleClass().add("btn-primary");
        btnSave.setMinWidth(Region.USE_PREF_SIZE);
        btnSave.setOnAction(e -> savePurchase(false));

        Button btnSavePdf = new Button("Save & PDF (F7)");
        btnSavePdf.setGraphic(com.cooldrinks.erp.ui.IconFactory.createSidebarIcon("file", "#059669"));
        btnSavePdf.getStyleClass().add("btn-success");
        btnSavePdf.setMinWidth(Region.USE_PREF_SIZE);
        btnSavePdf.setOnAction(e -> savePurchase(true));

        actionRow.getChildren().addAll(chkUpdateBuyPrice, actSpacer, btnCancel, btnSave, btnSavePdf);
        box.getChildren().addAll(topSummaryRow, actionRow);
        return box;
    }

    private void loadDefaultsAndEditState() {
        List<Supplier> suppliers = supplierRepository.findAll();
        comboSupplier.getItems().setAll(suppliers);
        reloadProductCatalog();

        if (isEditMode && editingPurchase != null) {
            for (Supplier s : suppliers) {
                if (s.getId() == editingPurchase.getSupplierId()) {
                    comboSupplier.getSelectionModel().select(s);
                    break;
                }
            }
            updateSupplierOutstandingLabel();

            txtInvoiceNo.setText(editingPurchase.getInvoiceNo());
            try { datePicker.setValue(LocalDate.parse(editingPurchase.getInvoiceDate())); } catch (Exception ignored) {}
            try { dueDateState.setValue(LocalDate.parse(editingPurchase.getDueDate())); } catch (Exception ignored) {}
            if (editingPurchase.getPoNo() != null) txtPoNo.setText(editingPurchase.getPoNo());
            try { if (editingPurchase.getPoDate() != null && !editingPurchase.getPoDate().isBlank()) dpPoDate.setValue(LocalDate.parse(editingPurchase.getPoDate())); } catch (Exception ignored) {}
            if (editingPurchase.getVehicleNo() != null) txtVehicleNo.setText(editingPurchase.getVehicleNo());
            if (editingPurchase.getEwayBillNo() != null) txtEwayBillNo.setText(editingPurchase.getEwayBillNo());
            if (editingPurchase.getNotes() != null) txtNotes.setText(editingPurchase.getNotes());
            txtTcsAmount.setText(String.format("%.2f", editingPurchase.getTcsAmount()));
            manualPaidOverride = true;
            setPaidAmountProgrammatically(editingPurchase.getPaidAmount());

            List<PurchaseItem> items = purchaseRepository.findPurchaseItems(editingPurchase.getId());
            for (PurchaseItem itm : items) {
                updateItemCalculations(itm);
            }
            itemList.setAll(items);
            recalculateTotals();
        } else {
            if (!suppliers.isEmpty()) comboSupplier.getSelectionModel().select(0);
            updateSupplierOutstandingLabel();
            recalculateTotals();
        }
    }

    private void reloadProductCatalog() {
        allProductsCache = productRepository.findAll().stream()
                .filter(Product::isActive)
                .collect(Collectors.toList());
        buildCategoryPills();
        filterCatalogProducts();
    }

    private void buildCategoryPills() {
        categoryPillsBar.getChildren().clear();

        Map<String, Long> countByCategory = allProductsCache.stream()
                .collect(Collectors.groupingBy(
                        p -> (p.getCategoryName() != null && !p.getCategoryName().isBlank()) ? p.getCategoryName().trim() : "Uncategorized",
                        Collectors.counting()));

        List<String> categories = new ArrayList<>();
        categories.add("ALL");
        for (String name : categoryRepository.findAllNames()) {
            if (categories.stream().noneMatch(c -> c.equalsIgnoreCase(name))) {
                categories.add(name);
            }
        }
        if (countByCategory.containsKey("Uncategorized")) categories.add("Uncategorized");

        if (!"ALL".equals(selectedCategory) && categories.stream().noneMatch(c -> c.equalsIgnoreCase(selectedCategory))) {
            selectedCategory = "ALL";
        }

        for (String cat : categories) {
            long count = "ALL".equals(cat) ? allProductsCache.size() : countByCategory.getOrDefault(cat, 0L);
            if (!"ALL".equals(cat) && count == 0) continue;

            Button pill = new Button(cat + " (" + count + ")");
            boolean selected = cat.equalsIgnoreCase(selectedCategory);
            pill.setStyle(selected
                    ? "-fx-background-color: #2563EB; -fx-text-fill: white; -fx-font-weight: bold; -fx-font-size: 11px; -fx-padding: 4px 10px; -fx-background-radius: 14px; -fx-cursor: hand;"
                    : "-fx-background-color: #FFFFFF; -fx-text-fill: #334155; -fx-border-color: #E2E8F0; -fx-border-radius: 14px; -fx-font-size: 11px; -fx-padding: 4px 10px; -fx-background-radius: 14px; -fx-cursor: hand;");
            pill.setMinWidth(Region.USE_PREF_SIZE);
            pill.setMinHeight(Region.USE_PREF_SIZE);
            pill.setOnAction(e -> {
                selectedCategory = cat;
                buildCategoryPills();
                filterCatalogProducts();
            });
            categoryPillsBar.getChildren().add(pill);
        }
    }

    private void filterCatalogProducts() {
        String query = txtCatalogSearch != null ? txtCatalogSearch.getText() : "";
        List<Product> catFiltered = allProductsCache.stream()
                .filter(p -> {
                    if ("ALL".equalsIgnoreCase(selectedCategory)) return true;
                    String c = (p.getCategoryName() != null && !p.getCategoryName().isBlank()) ? p.getCategoryName().trim() : "Uncategorized";
                    return c.equalsIgnoreCase(selectedCategory);
                })
                .collect(Collectors.toList());

        List<Product> result = (query == null || query.isBlank())
                ? catFiltered
                : ProductRepository.rank(catFiltered, query, 80);

        listCatalogProducts.getItems().setAll(result);
        if (lblCatalogStatus != null) {
            lblCatalogStatus.setText("Showing " + result.size() + " product(s)"
                    + ("ALL".equalsIgnoreCase(selectedCategory) ? "" : " in " + selectedCategory));
        }
    }

    private Product findBestEnterMatch(String rawQuery) {
        if (rawQuery != null && !rawQuery.isBlank()) {
            String q = rawQuery.trim();
            for (Product p : allProductsCache) {
                if (q.equalsIgnoreCase(p.getBarcode()) || q.equalsIgnoreCase(p.getCode())) {
                    return p;
                }
            }
        }
        return listCatalogProducts.getItems().isEmpty() ? null : listCatalogProducts.getItems().get(0);
    }

    private void addProductToPurchase(Product p, boolean asBox) {
        if (p == null) return;

        int qty = 1;
        String batch = "BAT-AUTO";
        String expiry = (p.getExpiryDate() != null && !p.getExpiryDate().isBlank())
                ? p.getExpiryDate().trim()
                : LocalDate.now().plusMonths(12).toString();
        String unit = asBox ? UNIT_BOX : UNIT_PIECE;
        int pack = p.getPackSize() > 0 ? p.getPackSize() : 1;
        double landed = asBox ? p.getBoxBuyPrice() : p.getPurchaseRate();
        double mrp = asBox ? (p.getMrp() * pack) : p.getMrp();
        String cat = (p.getCategoryName() != null && !p.getCategoryName().isBlank()) ? p.getCategoryName() : "Uncategorized";

        for (PurchaseItem existing : itemList) {
            if (existing.getProductId() == p.getId()
                    && batch.equalsIgnoreCase(existing.getBatchNo())
                    && unit.equalsIgnoreCase(existing.getUnit())) {
                existing.setQty(existing.getQty() + qty);
                if (existing.getLandedCost() == 0 && landed > 0) {
                    setRateFromLanded(existing, landed);
                }
                existing.setPackSize(pack);
                existing.setCategoryName(cat);
                updateItemCalculations(existing);
                tableItems.refresh();
                recalculateTotals();
                return;
            }
        }

        PurchaseItem item = new PurchaseItem();
        item.setProductId(p.getId());
        item.setProductName(p.getName());
        item.setProductCode(p.getCode());
        item.setCategoryName(cat);
        item.setPackSize(pack);
        item.setHsn(p.getHsnCode() != null ? p.getHsnCode() : "");
        item.setMrp(Math.round(mrp * 100.0) / 100.0);
        item.setBatchNo(batch);
        item.setExpiryDate(expiry);
        item.setQty(qty);
        item.setUnit(unit);
        item.setGstPercent(p.getGstPercent());
        setRateFromLanded(item, landed);
        updateItemCalculations(item);

        itemList.add(item);
        tableItems.refresh();
        tableItems.scrollTo(item);
        recalculateTotals();
        lblCatalogStatus.setText("Added " + p.getName() + " (" + qty + " " + (asBox ? "Box" : "EA") + " @ Landed ₹" + FormatUtils.formatTwoDecimals(landed) + ")");
    }

    private static void setRateFromLanded(PurchaseItem item, double landedCost) {
        item.setLandedCost(Math.round(landedCost * 100.0) / 100.0);
        double gst = item.getGstPercent();
        double basic = gst > 0 ? landedCost / (1.0 + gst / 100.0) : landedCost;
        item.setPurchaseRate(Math.round(basic * 100.0) / 100.0);
    }

    private static void setLandedFromBasicRate(PurchaseItem item, double basicRate) {
        item.setPurchaseRate(Math.round(basicRate * 100.0) / 100.0);
        double gst = item.getGstPercent();
        double landed = basicRate * (1.0 + gst / 100.0);
        item.setLandedCost(Math.round(landed * 100.0) / 100.0);
    }

    private void toggleItemUnitAndRate(PurchaseItem item) {
        if (item == null) return;
        Optional<Product> prodOpt = productRepository.findById(item.getProductId());
        int pack = item.getPackSize() > 1 ? item.getPackSize() : prodOpt.map(p -> Math.max(1, p.getPackSize())).orElse(1);
        item.setPackSize(pack);

        boolean currentlyBox = isBoxUnit(item.getUnit());
        if (currentlyBox) {
            item.setUnit(UNIT_PIECE);
            if (item.getLandedCost() > 0) setRateFromLanded(item, item.getLandedCost() / pack);
            else prodOpt.ifPresent(p -> setRateFromLanded(item, p.getPurchaseRate()));
            if (item.getMrp() > 0) item.setMrp(Math.round((item.getMrp() / pack) * 100.0) / 100.0);
        } else {
            item.setUnit(UNIT_BOX);
            if (item.getLandedCost() > 0) setRateFromLanded(item, item.getLandedCost() * pack);
            else prodOpt.ifPresent(p -> setRateFromLanded(item, p.getBoxBuyPrice()));
            if (item.getMrp() > 0) item.setMrp(Math.round((item.getMrp() * pack) * 100.0) / 100.0);
        }
        updateItemCalculations(item);
        tableItems.refresh();
        recalculateTotals();
    }

    private static boolean isBoxUnit(String unit) {
        return unit != null && unit.toUpperCase().contains("BOX");
    }

    private void updateItemCalculations(PurchaseItem item) {
        double basicAmt = Math.round((item.getQty() * item.getPurchaseRate()) * 100.0) / 100.0;
        double dis = Math.max(0.0, item.getDiscount());
        double taxable = Math.max(0.0, Math.round((basicAmt - dis) * 100.0) / 100.0);
        double halfTax = Math.round((taxable * (item.getGstPercent() / 100.0) / 2.0) * 100.0) / 100.0;
        double total = Math.round((taxable + halfTax * 2.0) * 100.0) / 100.0;
        item.setTaxableAmount(taxable);
        item.setTotal(total);
    }

    private double parseTcs() {
        try {
            if (txtTcsAmount != null && !txtTcsAmount.getText().trim().isEmpty()) {
                return Math.max(0.0, Double.parseDouble(txtTcsAmount.getText().trim()));
            }
        } catch (Exception ignored) {}
        return 0.0;
    }

    private double computeGrandTotal() {
        double lineSum = itemList.stream().mapToDouble(PurchaseItem::getTotal).sum();
        return Math.round(lineSum + parseTcs());
    }

    private void recalculateTotals() {
        double subtotal = itemList.stream().mapToDouble(PurchaseItem::getTaxableAmount).sum();
        double totalDiscount = itemList.stream().mapToDouble(PurchaseItem::getDiscount).sum();
        double cgstSum = 0.0;
        double sgstSum = 0.0;
        for (PurchaseItem item : itemList) {
            double half = Math.round((item.getTaxableAmount() * (item.getGstPercent() / 100.0) / 2.0) * 100.0) / 100.0;
            cgstSum += half;
            sgstSum += half;
        }
        double totalBeforeRound = subtotal + cgstSum + sgstSum + parseTcs();
        double grandTotal = Math.round(totalBeforeRound);
        double roundOff = Math.round((grandTotal - totalBeforeRound) * 100.0) / 100.0;

        lblSubtotal.setText("Taxable: " + FormatUtils.formatCurrency(subtotal));
        lblDiscountTotal.setText("Dis: " + FormatUtils.formatCurrency(totalDiscount));
        lblCgst.setText("CGST: " + FormatUtils.formatCurrency(cgstSum));
        lblSgst.setText("SGST: " + FormatUtils.formatCurrency(sgstSum));
        lblRoundOff.setText(String.format("Round Off: %s%.2f", (roundOff >= 0 ? "+₹" : "-₹"), Math.abs(roundOff)));
        lblGrandTotal.setText(FormatUtils.formatCurrency(grandTotal));

        String payment = comboPaymentType.getSelectionModel().getSelectedItem();
        if (!manualPaidOverride && ("CASH".equalsIgnoreCase(payment) || "UPI".equalsIgnoreCase(payment) || "BANK".equalsIgnoreCase(payment))) {
            setPaidAmountProgrammatically(grandTotal);
        }
        updateBalanceCalculation();
        refreshCategoryBreakdownBar();
    }

    private void refreshCategoryBreakdownBar() {
        if (categoryBreakdownBar == null) return;
        categoryBreakdownBar.getChildren().clear();

        if (itemList.isEmpty()) {
            Label empty = new Label("Add items to see category-wise split");
            empty.setStyle("-fx-font-size: 11px; -fx-text-fill: #94A3B8;");
            categoryBreakdownBar.getChildren().add(empty);
            return;
        }

        Map<String, List<PurchaseItem>> byCat = itemList.stream()
                .collect(Collectors.groupingBy(
                        i -> (i.getCategoryName() != null && !i.getCategoryName().isBlank()) ? i.getCategoryName() : "Uncategorized",
                        LinkedHashMap::new,
                        Collectors.toList()));

        for (Map.Entry<String, List<PurchaseItem>> entry : byCat.entrySet()) {
            String cat = entry.getKey();
            int boxes = 0, pcs = 0;
            double sum = 0.0;
            for (PurchaseItem i : entry.getValue()) {
                if (isBoxUnit(i.getUnit())) boxes += i.getQty();
                else pcs += i.getQty();
                sum += i.getTotal();
            }
            StringBuilder qtyTxt = new StringBuilder();
            if (boxes > 0) qtyTxt.append(boxes).append(" Box");
            if (pcs > 0) {
                if (qtyTxt.length() > 0) qtyTxt.append(" + ");
                qtyTxt.append(pcs).append(" EA");
            }

            Button badge = new Button(cat + ": " + qtyTxt + " (" + FormatUtils.formatCurrency(sum) + ")");
            badge.setStyle("-fx-background-color: #EFF6FF; -fx-text-fill: #1E40AF; -fx-border-color: #BFDBFE; -fx-border-radius: 12px; -fx-background-radius: 12px; -fx-font-size: 10.5px; -fx-font-weight: 700; -fx-padding: 2px 8px; -fx-cursor: hand;");
            badge.setMinWidth(Region.USE_PREF_SIZE);
            badge.setOnAction(e -> {
                selectedCategory = cat;
                buildCategoryPills();
                filterCatalogProducts();
            });
            categoryBreakdownBar.getChildren().add(badge);
        }
    }

    private void updateSupplierOutstandingLabel() {
        Supplier s = comboSupplier.getSelectionModel().getSelectedItem();
        if (s != null) {
            lblSupplierOutstanding.setText(String.format("Due: %s", FormatUtils.formatCurrency(s.getOutstanding())));
        }
    }

    private void setPaidAmountProgrammatically(double amount) {
        if (txtPaidAmount == null) return;
        programmaticPaidUpdate = true;
        try {
            txtPaidAmount.setText(String.format("%.2f", Math.max(0.0, amount)));
        } finally {
            programmaticPaidUpdate = false;
        }
    }

    private void handlePaymentTypeChange() {
        manualPaidOverride = false;
        String payment = comboPaymentType.getSelectionModel().getSelectedItem();
        double grandTotal = computeGrandTotal();
        if ("CASH".equalsIgnoreCase(payment) || "UPI".equalsIgnoreCase(payment) || "BANK".equalsIgnoreCase(payment)) {
            setPaidAmountProgrammatically(grandTotal);
        } else if ("CREDIT".equalsIgnoreCase(payment)) {
            setPaidAmountProgrammatically(0.0);
        }
        updateBalanceCalculation();
    }

    private void updateBalanceCalculation() {
        double grandTotal = computeGrandTotal();
        double paid = 0.0;
        try {
            if (txtPaidAmount != null && !txtPaidAmount.getText().trim().isEmpty()) {
                paid = Math.max(0.0, Double.parseDouble(txtPaidAmount.getText().trim()));
            }
        } catch (Exception ignored) {}

        if (lblBalanceAmount != null && lblBalTag != null) {
            if (grandTotal > 0 && paid > grandTotal + 0.009) {
                lblBalTag.setText("CHANGE / EXCESS");
                lblBalTag.setStyle("-fx-font-size: 9px; -fx-font-weight: 700; -fx-text-fill: #2563EB;");
                lblBalanceAmount.setText(FormatUtils.formatCurrency(paid - grandTotal));
                lblBalanceAmount.setStyle("-fx-font-size: 13px; -fx-font-weight: 800; -fx-text-fill: #2563EB;");
            } else if (grandTotal > 0 && Math.abs(grandTotal - paid) < 0.01) {
                lblBalTag.setText("SETTLED");
                lblBalTag.setStyle("-fx-font-size: 9px; -fx-font-weight: 700; -fx-text-fill: #059669;");
                lblBalanceAmount.setText("₹ 0.00");
                lblBalanceAmount.setStyle("-fx-font-size: 13px; -fx-font-weight: 800; -fx-text-fill: #059669;");
            } else {
                lblBalTag.setText("OUTSTANDING");
                lblBalTag.setStyle("-fx-font-size: 9px; -fx-font-weight: 700; -fx-text-fill: #DC2626;");
                lblBalanceAmount.setText(FormatUtils.formatCurrency(Math.max(0.0, grandTotal - paid)));
                lblBalanceAmount.setStyle("-fx-font-size: 13px; -fx-font-weight: 800; -fx-text-fill: #DC2626;");
            }
        }
    }

    private void savePurchase(boolean openPdfAfterSave) {
        if (tableItems != null) tableItems.requestFocus();

        Supplier s = comboSupplier.getSelectionModel().getSelectedItem();
        if (s == null) {
            AlertUtils.showError("Validation Error", "Please select a Supplier before saving.");
            return;
        }
        if (itemList.isEmpty()) {
            AlertUtils.showError("Validation Error", "Please add at least one product item to the purchase entry.");
            return;
        }

        for (PurchaseItem itm : itemList) {
            updateItemCalculations(itm);
        }

        double subtotal = itemList.stream().mapToDouble(PurchaseItem::getTaxableAmount).sum();
        double totalDis = itemList.stream().mapToDouble(PurchaseItem::getDiscount).sum();
        double cgstSum = 0.0;
        double sgstSum = 0.0;
        for (PurchaseItem item : itemList) {
            double half = Math.round((item.getTaxableAmount() * (item.getGstPercent() / 100.0) / 2.0) * 100.0) / 100.0;
            cgstSum += half;
            sgstSum += half;
        }
        double tcs = parseTcs();
        double totalBeforeRound = subtotal + cgstSum + sgstSum + tcs;
        double grandTotal = Math.round(totalBeforeRound);
        double roundOff = Math.round((grandTotal - totalBeforeRound) * 100.0) / 100.0;

        double paidAmount = 0.0;
        try {
            if (txtPaidAmount != null && !txtPaidAmount.getText().trim().isEmpty()) {
                paidAmount = Double.parseDouble(txtPaidAmount.getText().trim());
            } else {
                paidAmount = "CREDIT".equalsIgnoreCase(comboPaymentType.getValue()) ? 0.0 : grandTotal;
            }
        } catch (Exception e) {
            paidAmount = 0.0;
        }
        paidAmount = Math.max(0.0, Math.min(grandTotal, paidAmount));
        double balanceAmount = Math.max(0.0, grandTotal - paidAmount);

        Purchase p = isEditMode && editingPurchase != null ? editingPurchase : new Purchase();
        p.setInvoiceNo(txtInvoiceNo.getText().trim());
        p.setInvoiceDate(datePicker.getValue().toString());
        p.setDueDate(dueDateState.getValue().toString());
        p.setSupplierId(s.getId());
        p.setSupplierName(s.getName());
        p.setSupplierGstin(s.getGstin());
        p.setPoNo(txtPoNo.getText().trim());
        p.setPoDate(dpPoDate.getValue() != null ? dpPoDate.getValue().toString() : "");
        p.setVehicleNo(txtVehicleNo.getText().trim());
        p.setEwayBillNo(txtEwayBillNo.getText().trim());
        p.setNotes(txtNotes.getText().trim());
        p.setTcsAmount(tcs);
        p.setRoundOff(roundOff);
        p.setSubtotal(subtotal);
        p.setDiscount(totalDis);
        p.setCgst(cgstSum);
        p.setSgst(sgstSum);
        p.setGrandTotal(grandTotal);
        p.setPaidAmount(paidAmount);
        p.setBalanceAmount(balanceAmount);
        p.setStatus(balanceAmount <= 0.01 ? "PAID" : (paidAmount <= 0.01 ? "CREDIT" : "PARTIAL"));
        p.setCreatedBy(AuthenticationService.getCurrentUser() != null ? AuthenticationService.getCurrentUser().getUsername() : "admin");
        p.setUpdateMasterBuyPrice(chkUpdateBuyPrice == null || chkUpdateBuyPrice.isSelected());
        p.setItems(new ArrayList<>(itemList));

        boolean success = isEditMode
                ? purchaseRepository.updatePurchaseInTransaction(p)
                : purchaseRepository.savePurchaseInTransaction(p);

        if (success) {
            if (openPdfAfterSave) {
                PurchasePdfGenerator.saveAndOpenPdf(p);
            }
            String msg = isEditMode
                    ? "Purchase Invoice " + p.getInvoiceNo() + " updated successfully!\nStock and Supplier Ledger recalculated."
                    : "Purchase Invoice " + p.getInvoiceNo() + " saved successfully!\nStock increased and Supplier Ledger updated.";
            AlertUtils.showSuccess(isEditMode ? "Purchase Entry Updated" : "Purchase Entry Saved", msg);
            mainLayout.loadSalesBillingView();
        } else {
            AlertUtils.showError("Failed", "Could not save/update purchase entry. Check Invoice No is unique.");
        }
    }

    private void handleShortcuts(KeyEvent e) {
        if (e.getCode() == KeyCode.F2 && txtCatalogSearch != null) {
            txtCatalogSearch.requestFocus();
            e.consume();
        } else if (e.getCode() == KeyCode.F6) {
            savePurchase(false);
            e.consume();
        } else if (e.getCode() == KeyCode.F7) {
            savePurchase(true);
            e.consume();
        } else if (e.getCode() == KeyCode.ESCAPE) {
            confirmLeaveScreen();
            e.consume();
        }
    }

    private void confirmLeaveScreen() {
        if (itemList.isEmpty() || AlertUtils.showConfirmation("Discard Purchase",
                "This purchase has " + itemList.size() + " item(s) that are not saved.\nLeave and discard them?")) {
            mainLayout.loadSalesBillingView();
        }
    }

    // ---- Quick Add Supplier right inside Purchase ----
    private void showQuickAddSupplierDialog() {
        Stage dialog = new Stage();
        dialog.initModality(Modality.APPLICATION_MODAL);
        dialog.setTitle("Quick Add Supplier / Vendor");
        dialog.setResizable(false);

        GridPane grid = new GridPane();
        grid.setHgap(12);
        grid.setVgap(10);
        grid.setPadding(new Insets(18));

        TextField txtName = new TextField();
        txtName.setPromptText("e.g. NAGA LIMITED");
        TextField txtMob = new TextField();
        txtMob.setPromptText("Mobile / Phone");
        TextField txtGst = new TextField();
        txtGst.setPromptText("GSTIN (optional)");
        TextField txtAddr = new TextField();
        txtAddr.setPromptText("Address / Depot (optional)");

        grid.add(new Label("Supplier Name *:"), 0, 0); grid.add(txtName, 1, 0);
        grid.add(new Label("Mobile / Phone:"), 0, 1); grid.add(txtMob, 1, 1);
        grid.add(new Label("GSTIN:"), 0, 2); grid.add(txtGst, 1, 2);
        grid.add(new Label("Address:"), 0, 3); grid.add(txtAddr, 1, 3);

        Button btnSave = new Button("Save & Select Supplier");
        btnSave.getStyleClass().add("btn-primary");
        btnSave.setOnAction(e -> {
            String n = txtName.getText().trim();
            if (n.isEmpty()) {
                AlertUtils.showWarning("Required", "Please enter Supplier Name.");
                return;
            }
            Supplier sup = new Supplier();
            sup.setCode("SUP-" + (System.currentTimeMillis() % 10000));
            sup.setName(n);
            sup.setMobile(txtMob.getText().trim());
            sup.setGstin(txtGst.getText().trim().toUpperCase());
            sup.setAddress(txtAddr.getText().trim());
            sup.setActive(true);
            if (supplierRepository.save(sup)) {
                List<Supplier> all = supplierRepository.findAll();
                comboSupplier.getItems().setAll(all);
                all.stream().filter(x -> x.getName().equalsIgnoreCase(n)).findFirst()
                        .ifPresent(x -> comboSupplier.getSelectionModel().select(x));
                updateSupplierOutstandingLabel();
                dialog.close();
            } else {
                AlertUtils.showError("Error", "Could not save supplier.");
            }
        });

        VBox root = new VBox(12, grid, new HBox(btnSave) {{ setAlignment(Pos.CENTER_RIGHT); setPadding(new Insets(0, 18, 14, 18)); }});
        dialog.setScene(new Scene(root, 400, 250));
        Platform.runLater(txtName::requestFocus);
        dialog.showAndWait();
    }

    // ---- Quick Add Product right inside Purchase (with HSN, MRP, Landed Cost, Pcs/Box, GST%) ----
    private void showQuickAddProductDialog() {
        javafx.stage.Window owner = txtCatalogSearch != null && txtCatalogSearch.getScene() != null
                ? txtCatalogSearch.getScene().getWindow() : null;
        ProductMasterView.showProductFormDialog(owner, null, savedProd -> {
            reloadProductCatalog();
            if (savedProd != null) {
                addProductToPurchase(savedProd, isBoxMode);
            }
        });
    }

    private void showLegacyQuickAddUnused() {
        Stage dialog = new Stage();
        dialog.initModality(Modality.APPLICATION_MODAL);
        dialog.setTitle("Quick Add Product & Add to Purchase");
        dialog.setResizable(false);

        GridPane grid = new GridPane();
        grid.setHgap(12);
        grid.setVgap(9);
        grid.setPadding(new Insets(18));

        TextField txtCode = new TextField(productRepository.generateNextProductCode());
        TextField txtName = new TextField();
        txtName.setPromptText("e.g. Naga Suji 200G + 50G");
        TextField txtTamil = new TextField();
        txtTamil.setPromptText("Tamil Name (optional)");

        ComboBox<String> comboCat = new ComboBox<>();
        comboCat.getItems().setAll(categoryRepository.findAllNames());
        if (!"ALL".equalsIgnoreCase(selectedCategory) && comboCat.getItems().contains(selectedCategory)) {
            comboCat.setValue(selectedCategory);
        } else if (!comboCat.getItems().isEmpty()) {
            comboCat.getSelectionModel().select(0);
        }

        TextField txtHsn = new TextField("11010000");
        TextField txtMrp = new TextField("0.00");
        TextField txtLanded = new TextField("0.00");
        TextField txtSell = new TextField("0.00");
        TextField txtGst = new TextField("5.0");
        TextField txtPack = new TextField("1");

        grid.add(new Label("Item Code *:"), 0, 0); grid.add(txtCode, 1, 0);
        grid.add(new Label("Item Description *:"), 0, 1); grid.add(txtName, 1, 1);
        grid.add(new Label("Tamil Name:"), 0, 2); grid.add(txtTamil, 1, 2);
        grid.add(new Label("Category:"), 0, 3); grid.add(comboCat, 1, 3);
        grid.add(new Label("HSN Code:"), 0, 4); grid.add(txtHsn, 1, 4);
        grid.add(new Label("MRP (₹):"), 0, 5); grid.add(txtMrp, 1, 5);
        grid.add(new Label("Landed Cost (Buy ₹):"), 0, 6); grid.add(txtLanded, 1, 6);
        grid.add(new Label("Selling Price (₹) *:"), 0, 7); grid.add(txtSell, 1, 7);
        grid.add(new Label("GST % (e.g. 5, 18):"), 0, 8); grid.add(txtGst, 1, 8);
        grid.add(new Label("Pcs per Box:"), 0, 9); grid.add(txtPack, 1, 9);

        Button btnSave = new Button("Save & Add to Invoice");
        btnSave.getStyleClass().add("btn-primary");
        btnSave.setOnAction(e -> {
            String n = txtName.getText().trim();
            if (n.isEmpty()) {
                AlertUtils.showWarning("Required", "Please enter Item Description.");
                return;
            }
            try {
                Product p = new Product();
                p.setCode(txtCode.getText().trim());
                p.setName(n);
                p.setNameTamil(txtTamil.getText().trim());
                p.setCategoryName(comboCat.getValue() != null ? comboCat.getValue() : "Groceries & Staples");
                p.setHsnCode(txtHsn.getText().trim());
                double mrp = Double.parseDouble(txtMrp.getText().trim());
                double landed = Double.parseDouble(txtLanded.getText().trim());
                double sell = Double.parseDouble(txtSell.getText().trim());
                double gst = Double.parseDouble(txtGst.getText().trim());
                int pack = Math.max(1, Integer.parseInt(txtPack.getText().trim()));

                p.setMrp(mrp > 0 ? mrp : sell);
                p.setPurchaseRate(landed);
                p.setSellingRate(sell > 0 ? sell : mrp);
                p.setRetailRate(p.getSellingRate());
                p.setBoxSellingPrice(Math.round(p.getSellingRate() * pack * 100.0) / 100.0);
                p.setGstPercent(gst);
                p.setPackSize(pack);
                p.setOpeningStock(0);
                p.setActive(true);

                if (productRepository.save(p)) {
                    reloadProductCatalog();
                    addProductToPurchase(p, isBoxMode);
                    dialog.close();
                } else {
                    AlertUtils.showError("Error", "Could not save product (check Item Code is unique).");
                }
            } catch (NumberFormatException ex) {
                AlertUtils.showWarning("Invalid Number", "Enter valid numbers for MRP, Cost, Selling Price, GST, and Pcs/Box.");
            }
        });

        VBox root = new VBox(10, grid, new HBox(btnSave) {{ setAlignment(Pos.CENTER_RIGHT); setPadding(new Insets(0, 18, 14, 18)); }});
        dialog.setScene(new Scene(root, 430, 460));
        Platform.runLater(txtName::requestFocus);
        dialog.showAndWait();
    }

    private void showAllPurchasesDialog() {
        Stage dialog = new Stage();
        dialog.initModality(Modality.APPLICATION_MODAL);
        dialog.setTitle("All Purchases & Category-Wise Report");

        TabPane tabs = new TabPane();
        tabs.setTabClosingPolicy(TabPane.TabClosingPolicy.UNAVAILABLE);

        // Tab 1: Invoices Register
        VBox invTabContent = new VBox(10);
        invTabContent.setPadding(new Insets(12));

        HBox filterBar = new HBox(10);
        filterBar.setAlignment(Pos.CENTER_LEFT);

        TextField txtSearch = new TextField();
        txtSearch.setPromptText("Search by Bill No or Supplier Name...");
        txtSearch.setPrefWidth(260);

        ComboBox<String> comboCatFilter = new ComboBox<>();
        comboCatFilter.getItems().add("ALL CATEGORIES");
        comboCatFilter.getItems().addAll(categoryRepository.findAllNames());
        comboCatFilter.getSelectionModel().select(0);
        comboCatFilter.setPrefWidth(190);

        filterBar.getChildren().addAll(new Label("Search:"), txtSearch, new Label("Category:"), comboCatFilter);

        TableView<Purchase> table = new TableView<>();
        VBox.setVgrow(table, Priority.ALWAYS);

        TableColumn<Purchase, String> colInv = new TableColumn<>("Supplier Bill No");
        colInv.setCellValueFactory(cell -> new SimpleStringProperty(cell.getValue().getInvoiceNo()));
        colInv.setPrefWidth(125);

        TableColumn<Purchase, String> colDate = new TableColumn<>("Date");
        colDate.setCellValueFactory(cell -> new SimpleStringProperty(FormatUtils.formatDate(cell.getValue().getInvoiceDate())));
        colDate.setPrefWidth(100);

        TableColumn<Purchase, String> colSupp = new TableColumn<>("Supplier");
        colSupp.setCellValueFactory(cell -> new SimpleStringProperty(cell.getValue().getSupplierName()));
        colSupp.setPrefWidth(200);

        TableColumn<Purchase, String> colTot = new TableColumn<>("Invoice Value (₹)");
        colTot.setCellValueFactory(cell -> new SimpleStringProperty(FormatUtils.formatCurrency(cell.getValue().getGrandTotal())));
        colTot.setPrefWidth(120);

        TableColumn<Purchase, String> colPaid = new TableColumn<>("Paid (₹)");
        colPaid.setCellValueFactory(cell -> new SimpleStringProperty(FormatUtils.formatCurrency(cell.getValue().getPaidAmount())));
        colPaid.setPrefWidth(95);

        TableColumn<Purchase, String> colBal = new TableColumn<>("Balance (₹)");
        colBal.setCellValueFactory(cell -> new SimpleStringProperty(FormatUtils.formatCurrency(cell.getValue().getBalanceAmount())));
        colBal.setPrefWidth(95);

        TableColumn<Purchase, String> colStatus = new TableColumn<>("Status");
        colStatus.setCellValueFactory(cell -> new SimpleStringProperty(cell.getValue().getStatus()));
        colStatus.setPrefWidth(80);

        TableColumn<Purchase, Void> colActions = new TableColumn<>("Actions");
        colActions.setPrefWidth(250);
        colActions.setCellFactory(param -> new TableCell<>() {
            private final Button btnView = new Button("View");
            private final Button btnPdf = new Button("PDF");
            private final Button btnEdit = new Button("Edit");
            private final Button btnDelete = new Button("Delete");
            private final HBox box = new HBox(5, btnView, btnPdf, btnEdit, btnDelete);
            {
                btnView.getStyleClass().add("btn-secondary");
                btnView.setStyle("-fx-padding: 3px 7px; -fx-font-size: 11px;");
                btnView.setOnAction(e -> showPurchaseDetailsDialog(getTableView().getItems().get(getIndex())));

                btnPdf.setStyle("-fx-background-color: #ECFDF5; -fx-text-fill: #059669; -fx-border-color: #A7F3D0; -fx-padding: 3px 7px; -fx-font-size: 11px; -fx-font-weight: bold; -fx-cursor: hand;");
                btnPdf.setOnAction(e -> {
                    Purchase p = getTableView().getItems().get(getIndex());
                    p.setItems(purchaseRepository.findPurchaseItems(p.getId()));
                    PurchasePdfGenerator.saveAndOpenPdf(p);
                });

                btnEdit.setStyle("-fx-background-color: #F59E0B; -fx-text-fill: white; -fx-padding: 3px 7px; -fx-font-size: 11px; -fx-font-weight: bold; -fx-cursor: hand;");
                btnEdit.setOnAction(e -> {
                    Purchase p = getTableView().getItems().get(getIndex());
                    dialog.close();
                    mainLayout.loadPurchaseEntryView(p);
                });

                btnDelete.getStyleClass().add("btn-danger");
                btnDelete.setStyle("-fx-padding: 3px 7px; -fx-font-size: 11px;");
                btnDelete.setOnAction(e -> {
                    Purchase p = getTableView().getItems().get(getIndex());
                    Alert alert = new Alert(Alert.AlertType.CONFIRMATION);
                    alert.setTitle("Confirm Delete");
                    alert.setHeaderText("Delete Purchase Invoice " + p.getInvoiceNo() + "?");
                    alert.setContentText("Warning: Product stock and Supplier ledger balance added by this purchase will be automatically reversed!");
                    Optional<ButtonType> result = alert.showAndWait();
                    if (result.isPresent() && result.get() == ButtonType.OK) {
                        if (purchaseRepository.deletePurchaseInTransaction(p.getId())) {
                            AlertUtils.showSuccess("Deleted", "Purchase invoice deleted & stock reversed.");
                            refreshInvoicesTable(table, txtSearch.getText(), comboCatFilter.getValue());
                        } else {
                            AlertUtils.showError("Error", "Could not delete purchase invoice.");
                        }
                    }
                });
            }

            @Override
            protected void updateItem(Void item, boolean empty) {
                super.updateItem(item, empty);
                setGraphic(empty ? null : box);
            }
        });

        table.getColumns().addAll(java.util.List.of(colInv, colDate, colSupp, colTot, colPaid, colBal, colStatus, colActions));
        refreshInvoicesTable(table, "", "ALL CATEGORIES");
        txtSearch.textProperty().addListener((obs, oldVal, newVal) -> refreshInvoicesTable(table, newVal, comboCatFilter.getValue()));
        comboCatFilter.setOnAction(e -> refreshInvoicesTable(table, txtSearch.getText(), comboCatFilter.getValue()));

        invTabContent.getChildren().addAll(filterBar, table);

        VBox catTabContent = buildCategorySummaryTab();

        tabs.getTabs().addAll(
                new Tab("Purchase Invoices", invTabContent),
                new Tab("Category-Wise Purchase Summary", catTabContent)
        );

        dialog.setScene(new Scene(tabs, 1100, 520));
        dialog.show();
    }

    private VBox buildCategorySummaryTab() {
        VBox box = new VBox(10);
        box.setPadding(new Insets(12));

        DatePicker dpFrom = new DatePicker(LocalDate.now().withDayOfMonth(1));
        DatePicker dpTo = new DatePicker(LocalDate.now());
        dpFrom.setPrefWidth(130);
        dpTo.setPrefWidth(130);

        Button btnToday = new Button("Today");
        Button btnMonth = new Button("This Month");
        Button btnAllTime = new Button("All Time");
        Button btnApply = new Button("Apply Filter");
        btnApply.setStyle("-fx-background-color: #2563EB; -fx-text-fill: white; -fx-font-weight: bold; -fx-cursor: hand;");

        HBox filterRow = new HBox(8, new Label("From:"), dpFrom, new Label("To:"), dpTo, btnApply, btnToday, btnMonth, btnAllTime);
        filterRow.setAlignment(Pos.CENTER_LEFT);

        TableView<PurchaseRepository.CategoryPurchaseSummary> catTable = new TableView<>();
        VBox.setVgrow(catTable, Priority.ALWAYS);

        TableColumn<PurchaseRepository.CategoryPurchaseSummary, String> cCat = new TableColumn<>("Category");
        cCat.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().getCategoryName()));
        cCat.setPrefWidth(220);

        TableColumn<PurchaseRepository.CategoryPurchaseSummary, Integer> cInv = new TableColumn<>("Invoices");
        cInv.setCellValueFactory(c -> new SimpleIntegerProperty(c.getValue().getInvoiceCount()).asObject());
        cInv.setPrefWidth(80);

        TableColumn<PurchaseRepository.CategoryPurchaseSummary, Integer> cItems = new TableColumn<>("Line Items");
        cItems.setCellValueFactory(c -> new SimpleIntegerProperty(c.getValue().getItemCount()).asObject());
        cItems.setPrefWidth(85);

        TableColumn<PurchaseRepository.CategoryPurchaseSummary, Integer> cBox = new TableColumn<>("Boxes");
        cBox.setCellValueFactory(c -> new SimpleIntegerProperty(c.getValue().getBoxQty()).asObject());
        cBox.setPrefWidth(80);

        TableColumn<PurchaseRepository.CategoryPurchaseSummary, Integer> cPcs = new TableColumn<>("Pieces");
        cPcs.setCellValueFactory(c -> new SimpleIntegerProperty(c.getValue().getPieceQty()).asObject());
        cPcs.setPrefWidth(80);

        TableColumn<PurchaseRepository.CategoryPurchaseSummary, Integer> cTotPcs = new TableColumn<>("Total Pcs Added");
        cTotPcs.setCellValueFactory(c -> new SimpleIntegerProperty(c.getValue().getTotalPieces()).asObject());
        cTotPcs.setPrefWidth(115);

        TableColumn<PurchaseRepository.CategoryPurchaseSummary, String> cTaxable = new TableColumn<>("Taxable (₹)");
        cTaxable.setCellValueFactory(c -> new SimpleStringProperty(FormatUtils.formatCurrency(c.getValue().getTaxableAmount())));
        cTaxable.setPrefWidth(130);

        TableColumn<PurchaseRepository.CategoryPurchaseSummary, String> cTotAmt = new TableColumn<>("Total Purchase (₹)");
        cTotAmt.setCellValueFactory(c -> new SimpleStringProperty(FormatUtils.formatCurrency(c.getValue().getTotalAmount())));
        cTotAmt.setPrefWidth(150);

        catTable.getColumns().addAll(java.util.List.of(cCat, cInv, cItems, cBox, cPcs, cTotPcs, cTaxable, cTotAmt));

        Label lblCatTotalFooter = new Label("Total: ₹ 0.00");
        lblCatTotalFooter.setStyle("-fx-font-size: 14px; -fx-font-weight: bold; -fx-text-fill: #1D4ED8;");

        BiConsumer<String, String> loadSummary = (from, to) -> {
            List<PurchaseRepository.CategoryPurchaseSummary> rows = purchaseRepository.findCategoryWisePurchaseSummary(from, to);
            catTable.getItems().setAll(rows);
            double grand = rows.stream().mapToDouble(PurchaseRepository.CategoryPurchaseSummary::getTotalAmount).sum();
            int boxes = rows.stream().mapToInt(PurchaseRepository.CategoryPurchaseSummary::getBoxQty).sum();
            int pcs = rows.stream().mapToInt(PurchaseRepository.CategoryPurchaseSummary::getPieceQty).sum();
            lblCatTotalFooter.setText(String.format("Categories: %d  |  Boxes: %d  |  Pieces: %d  |  Total Purchase: %s",
                    rows.size(), boxes, pcs, FormatUtils.formatCurrency(grand)));
        };

        btnApply.setOnAction(e -> loadSummary.accept(
                dpFrom.getValue() != null ? dpFrom.getValue().toString() : null,
                dpTo.getValue() != null ? dpTo.getValue().toString() : null));
        btnToday.setOnAction(e -> {
            LocalDate today = LocalDate.now();
            dpFrom.setValue(today); dpTo.setValue(today);
            loadSummary.accept(today.toString(), today.toString());
        });
        btnMonth.setOnAction(e -> {
            LocalDate start = LocalDate.now().withDayOfMonth(1), today = LocalDate.now();
            dpFrom.setValue(start); dpTo.setValue(today);
            loadSummary.accept(start.toString(), today.toString());
        });
        btnAllTime.setOnAction(e -> {
            dpFrom.setValue(null); dpTo.setValue(null);
            loadSummary.accept(null, null);
        });

        loadSummary.accept(null, null);

        box.getChildren().addAll(filterRow, catTable, lblCatTotalFooter);
        return box;
    }

    private void refreshInvoicesTable(TableView<Purchase> table, String query, String categoryFilter) {
        List<Purchase> purchases = purchaseRepository.findAllPurchases();
        if (query != null && !query.trim().isEmpty()) {
            String q = query.trim().toLowerCase();
            purchases = purchases.stream().filter(p ->
                    (p.getInvoiceNo() != null && p.getInvoiceNo().toLowerCase().contains(q)) ||
                    (p.getSupplierName() != null && p.getSupplierName().toLowerCase().contains(q))
            ).collect(Collectors.toList());
        }
        if (categoryFilter != null && !"ALL CATEGORIES".equalsIgnoreCase(categoryFilter)) {
            purchases = purchases.stream().filter(p -> {
                List<PurchaseItem> items = purchaseRepository.findPurchaseItems(p.getId());
                return items.stream().anyMatch(i -> categoryFilter.equalsIgnoreCase(i.getCategoryName()));
            }).collect(Collectors.toList());
        }
        table.getItems().setAll(purchases);
    }

    private void showPurchaseDetailsDialog(Purchase purchase) {
        Stage detailStage = new Stage();
        detailStage.initModality(Modality.APPLICATION_MODAL);
        detailStage.setTitle("Purchase Tax Invoice - " + purchase.getInvoiceNo());

        VBox root = new VBox(12);
        root.setPadding(new Insets(15));

        GridPane infoGrid = new GridPane();
        infoGrid.setHgap(15); infoGrid.setVgap(6);
        infoGrid.setStyle("-fx-background-color: #F8FAFC; -fx-padding: 10px; -fx-background-radius: 6px;");
        infoGrid.add(new Label("Invoice No: " + purchase.getInvoiceNo()), 0, 0);
        infoGrid.add(new Label("Date: " + FormatUtils.formatDate(purchase.getInvoiceDate())), 1, 0);
        infoGrid.add(new Label("Supplier: " + purchase.getSupplierName()), 2, 0);
        infoGrid.add(new Label("PO No: " + (purchase.getPoNo() != null && !purchase.getPoNo().isBlank() ? purchase.getPoNo() : "-")), 0, 1);
        infoGrid.add(new Label("Vehicle: " + (purchase.getVehicleNo() != null && !purchase.getVehicleNo().isBlank() ? purchase.getVehicleNo() : "-")), 1, 1);
        infoGrid.add(new Label("Status: " + purchase.getStatus()), 2, 1);

        TableView<PurchaseItem> detailTable = new TableView<>();
        VBox.setVgrow(detailTable, Priority.ALWAYS);

        TableColumn<PurchaseItem, String> colProd = new TableColumn<>("Item Description");
        colProd.setCellValueFactory(cell -> new SimpleStringProperty(cell.getValue().getProductName()));
        colProd.setPrefWidth(185);

        TableColumn<PurchaseItem, String> colHsn = new TableColumn<>("HSN");
        colHsn.setCellValueFactory(cell -> new SimpleStringProperty(cell.getValue().getHsn()));
        colHsn.setPrefWidth(75);

        TableColumn<PurchaseItem, String> colMrp = new TableColumn<>("MRP");
        colMrp.setCellValueFactory(cell -> new SimpleStringProperty(FormatUtils.formatTwoDecimals(cell.getValue().getMrp())));
        colMrp.setPrefWidth(65);

        TableColumn<PurchaseItem, String> colLanded = new TableColumn<>("Landed");
        colLanded.setCellValueFactory(cell -> new SimpleStringProperty(FormatUtils.formatTwoDecimals(cell.getValue().getLandedCost())));
        colLanded.setPrefWidth(70);

        TableColumn<PurchaseItem, Integer> colQty = new TableColumn<>("Qty");
        colQty.setCellValueFactory(cell -> new SimpleIntegerProperty(cell.getValue().getQty()).asObject());
        colQty.setPrefWidth(55);

        TableColumn<PurchaseItem, String> colRate = new TableColumn<>("Rate");
        colRate.setCellValueFactory(cell -> new SimpleStringProperty(FormatUtils.formatTwoDecimals(cell.getValue().getPurchaseRate())));
        colRate.setPrefWidth(70);

        TableColumn<PurchaseItem, String> colTax = new TableColumn<>("Taxable");
        colTax.setCellValueFactory(cell -> new SimpleStringProperty(FormatUtils.formatTwoDecimals(cell.getValue().getTaxableAmount())));
        colTax.setPrefWidth(80);

        TableColumn<PurchaseItem, String> colTot = new TableColumn<>("Total (₹)");
        colTot.setCellValueFactory(cell -> new SimpleStringProperty(FormatUtils.formatCurrency(cell.getValue().getTotal())));
        colTot.setPrefWidth(95);

        detailTable.getColumns().addAll(java.util.List.of(colProd, colHsn, colMrp, colLanded, colQty, colRate, colTax, colTot));
        List<PurchaseItem> loadedItems = purchaseRepository.findPurchaseItems(purchase.getId());
        detailTable.getItems().setAll(loadedItems);
        purchase.setItems(loadedItems);

        HBox totalsBox = new HBox(16);
        totalsBox.setAlignment(Pos.CENTER_RIGHT);
        Label lblG = new Label("Invoice Value: " + FormatUtils.formatCurrency(purchase.getGrandTotal())
                + " | Paid: " + FormatUtils.formatCurrency(purchase.getPaidAmount())
                + " | Balance: " + FormatUtils.formatCurrency(purchase.getBalanceAmount()));
        lblG.setStyle("-fx-font-weight: bold; -fx-font-size: 13px; -fx-text-fill: #2563EB;");

        Button btnOpenPdf = new Button("Open Tax Invoice PDF");
        btnOpenPdf.setStyle("-fx-background-color: #059669; -fx-text-fill: white; -fx-font-weight: bold; -fx-cursor: hand;");
        btnOpenPdf.setOnAction(e -> PurchasePdfGenerator.saveAndOpenPdf(purchase));

        totalsBox.getChildren().addAll(lblG, btnOpenPdf);

        root.getChildren().addAll(infoGrid, detailTable, totalsBox);
        detailStage.setScene(new Scene(root, 780, 460));
        dialogShowWait(detailStage);
    }

    private static void dialogShowWait(Stage stage) {
        stage.show();
    }

    private void showQuickEditProductDialog(Product p) {
        if (p == null) return;
        javafx.stage.Window owner = txtCatalogSearch != null && txtCatalogSearch.getScene() != null
                ? txtCatalogSearch.getScene().getWindow() : null;
        Product fresh = productRepository.findById(p.getId()).orElse(p);
        ProductMasterView.showProductFormDialog(owner, fresh, updated -> {
            reloadProductCatalog();
            if (updated != null) {
                int pack = Math.max(1, updated.getPackSize());
                for (PurchaseItem itm : itemList) {
                    if (itm.getProductId() == updated.getId()) {
                        itm.setProductName(updated.getName());
                        itm.setHsn(updated.getHsnCode() != null ? updated.getHsnCode() : itm.getHsn());
                        itm.setPackSize(pack);
                        itm.setGstPercent(updated.getGstPercent());
                        boolean isBox = isBoxUnit(itm.getUnit());
                        double landed = isBox ? updated.getBoxBuyPrice() : updated.getPurchaseRate();
                        double mrp = isBox ? (updated.getMrp() * pack) : updated.getMrp();
                        itm.setMrp(Math.round(mrp * 100.0) / 100.0);
                        setRateFromLanded(itm, landed);
                        updateItemCalculations(itm);
                    }
                }
                if (tableItems != null) tableItems.refresh();
                recalculateTotals();
            }
        });
    }

    private void showLegacyQuickEditUnused(Product p) {
        if (p == null) return;

        Stage dialog = new Stage();
        dialog.initModality(Modality.APPLICATION_MODAL);
        dialog.setTitle("Quick Edit Product Prices & HSN: " + p.getName());

        GridPane grid = new GridPane();
        grid.setHgap(15);
        grid.setVgap(10);
        grid.setPadding(new Insets(18));
        grid.setStyle("-fx-background-color: #FFFFFF;");

        TextField txtName = new TextField(p.getName() != null ? p.getName() : "");
        TextField txtHsn = new TextField(p.getHsnCode() != null ? p.getHsnCode() : "");
        TextField txtQtyPerBox = new TextField(String.valueOf(p.getPackSize()));
        TextField txtBuyPrice = new TextField(String.format("%.4f", p.getPurchaseRate()));
        TextField txtBoxBuyPrice = new TextField(String.format("%.2f", p.getBoxBuyPrice()));
        TextField txtRetailPrice = new TextField(String.valueOf(p.getSellingRate()));
        TextField txtBoxSellPrice = new TextField(String.format("%.2f", p.getBoxSellingPrice()));
        TextField txtWholesalePrice = new TextField(String.valueOf(p.getWholesaleRate() > 0 ? p.getWholesaleRate() : p.getSellingRate()));
        TextField txtMrp = new TextField(String.valueOf(p.getMrp()));
        TextField txtGst = new TextField(String.valueOf(p.getGstPercent()));

        txtBuyPrice.textProperty().addListener((obs, o, n) -> {
            if (txtBuyPrice.isFocused()) {
                try {
                    double pc = Double.parseDouble(n.trim());
                    int pack = Math.max(1, Integer.parseInt(txtQtyPerBox.getText().trim()));
                    txtBoxBuyPrice.setText(String.format("%.2f", pc * pack));
                } catch (Exception ignored) {}
            }
        });
        txtBoxBuyPrice.textProperty().addListener((obs, o, n) -> {
            if (txtBoxBuyPrice.isFocused()) {
                try {
                    double boxP = Double.parseDouble(n.trim());
                    int pack = Math.max(1, Integer.parseInt(txtQtyPerBox.getText().trim()));
                    txtBuyPrice.setText(String.format("%.4f", boxP / pack));
                } catch (Exception ignored) {}
            }
        });
        txtQtyPerBox.textProperty().addListener((obs, o, n) -> {
            if (txtQtyPerBox.isFocused()) {
                try {
                    int pack = Math.max(1, Integer.parseInt(n.trim()));
                    double boxP = Double.parseDouble(txtBoxBuyPrice.getText().trim());
                    txtBuyPrice.setText(String.format("%.4f", boxP / pack));
                    double pcSell = Double.parseDouble(txtRetailPrice.getText().trim());
                    double curBoxSell = Double.parseDouble(txtBoxSellPrice.getText().trim());
                    if (curBoxSell <= 0 || Math.abs(curBoxSell - pcSell) < 0.01) {
                        txtBoxSellPrice.setText(String.format("%.2f", pcSell * pack));
                    }
                } catch (Exception ignored) {}
            }
        });

        grid.add(new Label("Product Name:"), 0, 0); grid.add(txtName, 1, 0);
        grid.add(new Label("HSN Code:"), 0, 1); grid.add(txtHsn, 1, 1);
        grid.add(new Label("Qty Per Box (Pcs/Box):"), 0, 2); grid.add(txtQtyPerBox, 1, 2);
        grid.add(new Label("Piece Landed Cost (₹):"), 0, 3); grid.add(txtBuyPrice, 1, 3);
        grid.add(new Label("Box Landed Cost (₹):"), 0, 4); grid.add(txtBoxBuyPrice, 1, 4);
        grid.add(new Label("Customer Piece Price (₹):"), 0, 5); grid.add(txtRetailPrice, 1, 5);
        grid.add(new Label("Customer Box Price (₹):"), 0, 6); grid.add(txtBoxSellPrice, 1, 6);
        grid.add(new Label("Wholesale Piece Price (₹):"), 0, 7); grid.add(txtWholesalePrice, 1, 7);
        grid.add(new Label("MRP (₹):"), 0, 8); grid.add(txtMrp, 1, 8);
        grid.add(new Label("GST Tax Rate (%):"), 0, 9); grid.add(txtGst, 1, 9);

        Button btnSave = new Button("Save & Update Product Master");
        btnSave.getStyleClass().add("btn-primary");
        btnSave.setStyle("-fx-background-color: #2563EB; -fx-text-fill: white; -fx-font-weight: bold; -fx-padding: 8px 16px; -fx-cursor: hand;");

        btnSave.setOnAction(e -> {
            try {
                p.setName(txtName.getText().trim());
                p.setHsnCode(txtHsn.getText().trim());
                int pack = Math.max(1, Integer.parseInt(txtQtyPerBox.getText().trim()));
                p.setPackSize(pack);

                if (!txtBoxBuyPrice.getText().trim().isEmpty() && (txtBoxBuyPrice.isFocused() || !txtBuyPrice.isFocused())) {
                    p.setPurchaseRate(Double.parseDouble(txtBoxBuyPrice.getText().trim()) / pack);
                } else {
                    p.setPurchaseRate(Double.parseDouble(txtBuyPrice.getText().trim()));
                }

                double pcSell = Double.parseDouble(txtRetailPrice.getText().trim());
                p.setSellingRate(pcSell);
                p.setRetailRate(pcSell);
                double boxSell = Double.parseDouble(txtBoxSellPrice.getText().trim());
                p.setBoxSellingPrice(boxSell > 0 ? boxSell : Math.round(pcSell * pack * 100.0) / 100.0);
                p.setWholesaleRate(Double.parseDouble(txtWholesalePrice.getText().trim()));
                p.setMrp(Double.parseDouble(txtMrp.getText().trim()));
                p.setGstPercent(Double.parseDouble(txtGst.getText().trim()));

                if (productRepository.update(p)) {
                    for (PurchaseItem itm : itemList) {
                        if (itm.getProductId() == p.getId()) {
                            itm.setProductName(p.getName());
                            itm.setHsn(p.getHsnCode());
                            itm.setPackSize(pack);
                            itm.setGstPercent(p.getGstPercent());
                            boolean box = isBoxUnit(itm.getUnit());
                            itm.setMrp(box ? p.getMrp() * pack : p.getMrp());
                            setRateFromLanded(itm, box ? p.getBoxBuyPrice() : p.getPurchaseRate());
                            updateItemCalculations(itm);
                        }
                    }
                    tableItems.refresh();
                    recalculateTotals();
                    reloadProductCatalog();
                    AlertUtils.showSuccess("Product Updated", "Prices, HSN & Pack Size updated in Master & Invoice!");
                    dialog.close();
                } else {
                    AlertUtils.showError("Error", "Could not update product master.");
                }
            } catch (NumberFormatException ex) {
                AlertUtils.showError("Invalid Input", "Please enter valid numbers for price and tax fields.");
            }
        });

        HBox btnBox = new HBox(btnSave);
        btnBox.setAlignment(Pos.CENTER);
        VBox layout = new VBox(12, grid, btnBox);
        layout.setPadding(new Insets(10));
        dialog.setScene(new Scene(layout, 480, 490));
        dialog.showAndWait();
    }
}
