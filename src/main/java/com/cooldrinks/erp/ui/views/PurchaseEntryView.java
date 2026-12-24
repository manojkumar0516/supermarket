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
import com.cooldrinks.erp.ui.IconFactory;
import com.cooldrinks.erp.ui.MainLayout;
import com.cooldrinks.erp.ui.components.AppDialog;
import com.cooldrinks.erp.ui.components.DataTable;
import com.cooldrinks.erp.ui.components.FormField;
import com.cooldrinks.erp.ui.components.FormSection;
import com.cooldrinks.erp.ui.components.Notification;
import com.cooldrinks.erp.ui.components.ScreenShortcuts;
import com.cooldrinks.erp.ui.components.SearchInput;
import com.cooldrinks.erp.ui.components.StatusBadge;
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
import javafx.scene.control.*;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.layout.*;
import javafx.stage.Window;

import java.time.LocalDate;
import java.util.*;
import java.util.function.BiConsumer;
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
    private SearchInput searchCatalogInput;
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
        root.getStyleClass().add("page-container");
        root.setPadding(new Insets(16, 20, 16, 20));

        root.setTop(createTopRibbon());

        HBox centerSplit = new HBox(14);
        centerSplit.setPadding(new Insets(14, 0, 0, 0));
        VBox.setVgrow(centerSplit, Priority.ALWAYS);

        VBox leftCatalog = createCategoryCatalogPanel();
        VBox rightWorkspace = createPurchaseWorkspacePanel();

        leftCatalog.prefWidthProperty().bind(centerSplit.widthProperty().multiply(0.34));
        leftCatalog.setMinWidth(310);
        leftCatalog.setMaxWidth(420);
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
        HBox bar = new HBox(12);
        bar.setAlignment(Pos.CENTER_LEFT);
        bar.getStyleClass().add("surface-card");
        bar.setPadding(new Insets(12, 16, 12, 16));

        Label lblTitle = new Label(isEditMode
                ? "Edit Purchase: " + editingPurchase.getInvoiceNo()
                : "Purchase Entry");
        lblTitle.getStyleClass().add("page-title");
        if (isEditMode) lblTitle.setStyle("-fx-text-fill: #D97706;");

        Label lblSub = new Label("Add supplier inward stock invoices and update landed costs");
        lblSub.getStyleClass().add("page-subtitle");

        VBox titleBox = new VBox(2, lblTitle, lblSub);
        titleBox.setMinWidth(0);

        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);

        Button btnNewProdTop = new Button("New Product");
        btnNewProdTop.setGraphic(IconFactory.createSidebarIcon("plus", "#FFFFFF"));
        btnNewProdTop.getStyleClass().add("btn-success");
        btnNewProdTop.setMinWidth(Region.USE_PREF_SIZE);
        btnNewProdTop.setOnAction(e -> showQuickAddProductDialog());

        Button btnRefreshCatalog = new Button("Refresh");
        btnRefreshCatalog.setGraphic(IconFactory.createSidebarIcon("refresh", "#334155"));
        btnRefreshCatalog.getStyleClass().add("btn-subtle");
        btnRefreshCatalog.setMinWidth(Region.USE_PREF_SIZE);
        btnRefreshCatalog.setOnAction(e -> {
            reloadProductCatalog();
            lblCatalogStatus.setText("Catalog refreshed (" + allProductsCache.size() + " active products)");
        });

        Button btnAllPurchases = new Button("All Purchases");
        btnAllPurchases.setGraphic(IconFactory.createSidebarIcon("file", "#2563EB"));
        btnAllPurchases.getStyleClass().add("btn-subtle");
        btnAllPurchases.setMinWidth(Region.USE_PREF_SIZE);
        btnAllPurchases.setOnAction(e -> showAllPurchasesDialog());

        bar.getChildren().addAll(titleBox, spacer, btnRefreshCatalog, btnAllPurchases, btnNewProdTop);
        return bar;
    }

    private VBox createCategoryCatalogPanel() {
        VBox panel = new VBox(10);
        panel.setPadding(new Insets(14));
        panel.getStyleClass().add("surface-card");

        // Header + Box / Piece Mode Switch
        HBox headerRow = new HBox(8);
        headerRow.setAlignment(Pos.CENTER_LEFT);

        Label lblCatHead = new Label("Product Catalog");
        lblCatHead.getStyleClass().add("section-title");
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

        HBox modeSwitch = new HBox(4, btnPieceMode, btnBoxMode);
        modeSwitch.setAlignment(Pos.CENTER);
        modeSwitch.setStyle("-fx-background-color: #F1F5F9; -fx-padding: 3px; -fx-background-radius: 7px; -fx-border-color: #E2E8F0; -fx-border-radius: 7px;");

        headerRow.getChildren().addAll(lblCatHead, headSpacer, modeSwitch);

        // Live Search Input
        searchCatalogInput = new SearchInput("Search name, Tamil, code, HSN or barcode (F2)", null);
        searchCatalogInput.setMaxWidth(Double.MAX_VALUE);
        txtCatalogSearch = searchCatalogInput.getField();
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

        // Category Pills
        categoryPillsBar = new HBox(6);
        categoryPillsBar.setAlignment(Pos.CENTER_LEFT);
        categoryPillsBar.setPadding(new Insets(2));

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
        listCatalogProducts.setStyle("-fx-background-color: transparent; -fx-border-color: transparent;");
        VBox.setVgrow(listCatalogProducts, Priority.ALWAYS);
        listCatalogProducts.setCellFactory(lv -> new ListCell<>() {
            @Override
            protected void updateItem(Product item, boolean empty) {
                super.updateItem(item, empty);
                if (empty || item == null) {
                    setText(null);
                    setGraphic(null);
                    setStyle("-fx-background-color: transparent; -fx-padding: 3 0;");
                } else {
                    setText(null);
                    setGraphic(buildCatalogCell(item));
                    setStyle("-fx-background-color: transparent; -fx-padding: 3 0;");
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

        lblCatalogStatus = new Label("Select a category and click + Pc or + Box to add items.");
        lblCatalogStatus.getStyleClass().add("supporting-text");
        lblCatalogStatus.setWrapText(true);

        panel.getChildren().addAll(headerRow, searchCatalogInput, catBarWrapper, listCatalogProducts, lblCatalogStatus);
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
        VBox card = new VBox(5);
        card.setStyle("-fx-background-color: #FFFFFF; -fx-border-color: #E2E8F0; -fx-border-width: 1px; -fx-border-radius: 8px; -fx-background-radius: 8px; -fx-padding: 8px 10px;");
        card.prefWidthProperty().bind(listCatalogProducts.widthProperty().subtract(22));
        card.setMaxWidth(Region.USE_PREF_SIZE);

        // Top row: Name (+ Tamil) on left, compact Stock pill on right
        HBox topRow = new HBox(8);
        topRow.setAlignment(Pos.TOP_LEFT);

        VBox nameBox = new VBox(1);
        HBox.setHgrow(nameBox, Priority.ALWAYS);
        nameBox.setMinWidth(0);

        Label name = new Label(item.getName());
        name.setStyle("-fx-font-size: 12.5px; -fx-font-weight: 700; -fx-text-fill: #0F172A;");
        name.setWrapText(true);
        name.setMaxWidth(Double.MAX_VALUE);
        nameBox.getChildren().add(name);

        if (item.getNameTamil() != null && !item.getNameTamil().isBlank()) {
            Label ta = new Label(item.getNameTamil());
            ta.getStyleClass().add("tamil-text");
            ta.setStyle("-fx-font-size: 11px; -fx-text-fill: #64748B;");
            ta.setMaxWidth(Double.MAX_VALUE);
            nameBox.getChildren().add(ta);
        }

        boolean lowStk = item.getCurrentStock() <= item.getMinStock();
        Label stkBadge = new Label("Stk " + item.getCurrentStock());
        stkBadge.setMinWidth(Region.USE_PREF_SIZE);
        stkBadge.setStyle(lowStk
                ? "-fx-background-color: #FEF2F2; -fx-text-fill: #DC2626; -fx-font-size: 10.5px; -fx-font-weight: 700; -fx-padding: 2px 7px; -fx-background-radius: 999px;"
                : "-fx-background-color: #F1F5F9; -fx-text-fill: #475569; -fx-font-size: 10.5px; -fx-font-weight: 700; -fx-padding: 2px 7px; -fx-background-radius: 999px;");

        topRow.getChildren().addAll(nameBox, stkBadge);

        // Bottom row: Active mode buy rate on left + compact [+ Pc] [+ Box] [Edit] on right
        HBox bottomRow = new HBox(5);
        bottomRow.setAlignment(Pos.CENTER_LEFT);

        int pack = item.getPackSize() > 0 ? item.getPackSize() : 1;
        String rateText = isBoxMode
                ? "Box ₹" + FormatUtils.formatTwoDecimals(item.getBoxBuyPrice()) + " (" + pack + "pc)"
                : "₹" + FormatUtils.formatTwoDecimals(item.getPurchaseRate()) + " / pc";
        Label lblRate = new Label(rateText);
        lblRate.setStyle(isBoxMode
                ? "-fx-font-size: 12px; -fx-font-weight: 800; -fx-text-fill: #2563EB;"
                : "-fx-font-size: 12px; -fx-font-weight: 800; -fx-text-fill: #0F172A;");
        lblRate.setMinWidth(Region.USE_PREF_SIZE);

        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);

        Button btnAddPc = new Button("+ Pc");
        btnAddPc.getStyleClass().add("btn-subtle");
        btnAddPc.setStyle("-fx-font-size: 11px; -fx-padding: 3px 9px;");
        btnAddPc.setMinWidth(Region.USE_PREF_SIZE);
        btnAddPc.setOnAction(ev -> {
            addProductToPurchase(item, false);
            txtCatalogSearch.requestFocus();
        });

        Button btnAddBox = new Button("+ Box");
        btnAddBox.getStyleClass().add("btn-primary");
        btnAddBox.setStyle("-fx-font-size: 11px; -fx-padding: 3px 9px;");
        btnAddBox.setMinWidth(Region.USE_PREF_SIZE);
        btnAddBox.setOnAction(ev -> {
            addProductToPurchase(item, true);
            txtCatalogSearch.requestFocus();
        });

        Button btnEditProd = new Button();
        btnEditProd.setGraphic(IconFactory.createIcon("edit", "#64748B", 0.52));
        btnEditProd.getStyleClass().add("btn-action-icon");
        btnEditProd.setTooltip(new Tooltip("Edit Product Details"));
        btnEditProd.setOnAction(ev -> showQuickEditProductDialog(item));

        bottomRow.getChildren().addAll(lblRate, spacer, btnAddPc, btnAddBox, btnEditProd);

        card.getChildren().addAll(topRow, bottomRow);
        return card;
    }

    private VBox createPurchaseWorkspacePanel() {
        VBox panel = new VBox(10);
        panel.setPadding(new Insets(14));
        panel.getStyleClass().add("surface-card");

        // 1. Supplier Tax Invoice Header Card
        VBox headerCard = createSupplierHeaderCard();

        // 2. Supplier Bill Items Table
        tableItems = createPurchaseItemsTable();
        tableItems.getStyleClass().add("enterprise-table");
        VBox tableCard = new VBox(tableItems);
        tableCard.getStyleClass().add("table-card");
        VBox.setVgrow(tableItems, Priority.ALWAYS);
        VBox.setVgrow(tableCard, Priority.ALWAYS);

        // 3. Live Category-Wise Purchase Breakdown Strip
        HBox breakdownWrapper = new HBox(8);
        breakdownWrapper.setAlignment(Pos.CENTER_LEFT);
        breakdownWrapper.setStyle("-fx-background-color: #F8FAFC; -fx-padding: 6px 12px; -fx-background-radius: 6px; -fx-border-color: #E2E8F0; -fx-border-radius: 6px;");

        Label lblCatSplitTag = new Label("Category Split:");
        lblCatSplitTag.setStyle("-fx-font-size: 11px; -fx-font-weight: 700; -fx-text-fill: #334155;");
        lblCatSplitTag.setMinWidth(Region.USE_PREF_SIZE);

        categoryBreakdownBar = new FlowPane();
        categoryBreakdownBar.setHgap(6);
        categoryBreakdownBar.setVgap(4);
        HBox.setHgrow(categoryBreakdownBar, Priority.ALWAYS);
        breakdownWrapper.getChildren().addAll(lblCatSplitTag, categoryBreakdownBar);

        // 4. Bottom Totals & Save Bar
        VBox bottomSection = createTotalsAndActionsSection();

        panel.getChildren().addAll(headerCard, tableCard, breakdownWrapper, bottomSection);
        return panel;
    }

    private VBox createSupplierHeaderCard() {
        VBox card = new VBox(10);
        card.setStyle("-fx-background-color: #F8FAFC; -fx-padding: 12px 14px; -fx-background-radius: 8px; -fx-border-color: #E2E8F0; -fx-border-radius: 8px;");

        // Row 1: Balanced 3-column grid (Supplier + Due | Invoice No | Date)
        GridPane row1 = new GridPane();
        row1.setHgap(10);
        row1.setVgap(4);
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
        btnAddSup.setGraphic(IconFactory.createIcon("add", "#2563EB", 0.62));
        btnAddSup.getStyleClass().add("btn-action-icon");
        btnAddSup.setTooltip(new Tooltip("Quick Add New Supplier"));
        btnAddSup.setOnAction(e -> showQuickAddSupplierDialog());

        lblSupplierOutstanding = new Label("Due: ₹ 0.00");
        lblSupplierOutstanding.setStyle("-fx-font-size: 11px; -fx-font-weight: 700; -fx-text-fill: #DC2626; -fx-background-color: #FEF2F2; -fx-padding: 2px 8px; -fx-background-radius: 999px;");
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

        // Row 2: Payment | Due Date | Notes + minimal More Details toggle
        GridPane row2 = new GridPane();
        row2.setHgap(10);
        row2.setVgap(4);
        for (double pct : new double[]{22, 24, 54}) {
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
        HBox.setHgrow(txtNotes, Priority.ALWAYS);

        Button btnToggleMore = new Button(isEditMode ? "Hide details ▴" : "More details ▾");
        btnToggleMore.getStyleClass().add("btn-link");
        btnToggleMore.setMinWidth(Region.USE_PREF_SIZE);

        HBox notesRow = new HBox(8, txtNotes, btnToggleMore);
        notesRow.setAlignment(Pos.CENTER_LEFT);

        row2.add(mkHdrLbl("Payment"), 0, 0);
        row2.add(mkHdrLbl("Due Date"), 1, 0);
        row2.add(mkHdrLbl("Notes"), 2, 0);
        row2.add(comboPaymentType, 0, 1);
        row2.add(dueDateState, 1, 1);
        row2.add(notesRow, 2, 1);

        // Minimal Optional Details Grid (PO No, PO Date, Vehicle No, E-Way Bill)
        GridPane optRow = new GridPane();
        optRow.setHgap(10);
        optRow.setVgap(4);
        optRow.setPadding(new Insets(4, 0, 0, 0));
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

        optRow.setVisible(isEditMode);
        optRow.setManaged(isEditMode);

        btnToggleMore.setOnAction(e -> {
            boolean show = !optRow.isVisible();
            optRow.setVisible(show);
            optRow.setManaged(show);
            btnToggleMore.setText(show ? "Hide details ▴" : "More details ▾");
        });

        card.getChildren().addAll(row1, row2, optRow);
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

        // Inline Interactive Unit (Box / Pc) Toggle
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
            String title, double width, java.util.function.Function<PurchaseItem, String> getter,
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

    private VBox createTotalsAndActionsSection() {
        VBox box = new VBox(8);
        box.setStyle("-fx-background-color: #FFFFFF; -fx-padding: 10px 14px; -fx-background-radius: 10px; -fx-border-color: #E2E8F0; -fx-border-radius: 10px;");

        // Row 1: Tax breakdown (left) + Total Invoice (right)
        VBox taxStats = new VBox(2);
        taxStats.setMinWidth(0);

        FlowPane line1 = new FlowPane(8, 2);
        lblSubtotal = new Label("Taxable: ₹ 0.00");
        lblSubtotal.setStyle("-fx-font-size: 11.5px; -fx-text-fill: #1E293B; -fx-font-weight: 700;");
        lblSubtotal.setMinWidth(Region.USE_PREF_SIZE);
        lblDiscountTotal = new Label("Dis: ₹ 0.00");
        lblDiscountTotal.setStyle("-fx-font-size: 11.5px; -fx-text-fill: #64748B;");
        lblDiscountTotal.setMinWidth(Region.USE_PREF_SIZE);
        line1.getChildren().addAll(lblSubtotal, lblDiscountTotal);

        FlowPane gstRow = new FlowPane(8, 2);
        lblCgst = new Label("CGST: ₹ 0.00");
        lblCgst.setStyle("-fx-font-size: 11px; -fx-text-fill: #64748B;");
        lblCgst.setMinWidth(Region.USE_PREF_SIZE);
        lblSgst = new Label("SGST: ₹ 0.00");
        lblSgst.setStyle("-fx-font-size: 11px; -fx-text-fill: #64748B;");
        lblSgst.setMinWidth(Region.USE_PREF_SIZE);
        lblRoundOff = new Label("Round: ₹ 0.00");
        lblRoundOff.setStyle("-fx-font-size: 11px; -fx-text-fill: #64748B;");
        lblRoundOff.setMinWidth(Region.USE_PREF_SIZE);
        gstRow.getChildren().addAll(lblCgst, lblSgst, lblRoundOff);
        taxStats.getChildren().addAll(line1, gstRow);

        Region topSpacer = new Region();
        HBox.setHgrow(topSpacer, Priority.ALWAYS);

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

        HBox topSummaryRow = new HBox(10, taxStats, topSpacer, grandBox);
        topSummaryRow.setAlignment(Pos.CENTER_LEFT);

        // Row 2: TCS + Paid + Outstanding (wraps cleanly on A++)
        FlowPane payAndActionRow = new FlowPane(10, 6);
        payAndActionRow.setAlignment(Pos.CENTER_LEFT);

        HBox payInputs = new HBox(6);
        payInputs.setAlignment(Pos.CENTER_LEFT);
        payInputs.setMinWidth(Region.USE_PREF_SIZE);

        Label lblTcsTag = new Label("TCS:");
        lblTcsTag.setStyle("-fx-font-size: 11px; -fx-font-weight: 700; -fx-text-fill: #475569;");
        lblTcsTag.setMinWidth(Region.USE_PREF_SIZE);

        txtTcsAmount = new TextField("0.00");
        txtTcsAmount.setPrefWidth(62);
        txtTcsAmount.setAlignment(Pos.CENTER_RIGHT);
        txtTcsAmount.setStyle("-fx-font-weight: bold; -fx-font-size: 11.5px;");
        txtTcsAmount.textProperty().addListener((obs, o, n) -> recalculateTotals());

        Label lblPaidTag = new Label("Paid:");
        lblPaidTag.setStyle("-fx-font-size: 11px; -fx-font-weight: 700; -fx-text-fill: #1E293B;");
        lblPaidTag.setMinWidth(Region.USE_PREF_SIZE);

        txtPaidAmount = new TextField("0.00");
        txtPaidAmount.setPrefWidth(82);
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

        chkUpdateBuyPrice = new CheckBox("Update Master Buy Price");
        chkUpdateBuyPrice.setSelected(true);
        chkUpdateBuyPrice.setStyle("-fx-font-size: 11.5px; -fx-font-weight: 700; -fx-text-fill: #2563EB;");
        chkUpdateBuyPrice.setTooltip(new Tooltip("When checked, modified buy prices in this bill also update each product's master buy price."));
        chkUpdateBuyPrice.setMinWidth(Region.USE_PREF_SIZE);

        Button btnCancel = new Button("Cancel");
        btnCancel.getStyleClass().add("btn-danger");
        btnCancel.setMinWidth(Region.USE_PREF_SIZE);
        btnCancel.setOnAction(e -> confirmLeaveScreen());

        Button btnSave = new Button(isEditMode ? "Update (F6)" : "Save (F6)");
        btnSave.getStyleClass().add("btn-primary");
        btnSave.setMinWidth(Region.USE_PREF_SIZE);
        btnSave.setOnAction(e -> savePurchase(false));

        Button btnSavePdf = new Button("Save & PDF (F7)");
        btnSavePdf.setGraphic(com.cooldrinks.erp.ui.IconFactory.createSidebarIcon("file", "#FFFFFF"));
        btnSavePdf.getStyleClass().add("btn-success");
        btnSavePdf.setMinWidth(Region.USE_PREF_SIZE);
        btnSavePdf.setOnAction(e -> savePurchase(true));

        HBox actionButtons = new HBox(8, btnCancel, btnSave, btnSavePdf);
        actionButtons.setAlignment(Pos.CENTER_RIGHT);

        payAndActionRow.getChildren().addAll(payInputs, chkUpdateBuyPrice, actionButtons);
        box.getChildren().addAll(topSummaryRow, payAndActionRow);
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
        Window owner = txtCatalogSearch != null && txtCatalogSearch.getScene() != null
                ? txtCatalogSearch.getScene().getWindow() : null;
        AppDialog dialog = new AppDialog(owner, "Add Supplier", "Create a new vendor and select it for this invoice", AppDialog.Size.SMALL);

        TextField txtName = new TextField();
        txtName.setPromptText("e.g. Naga Limited");
        TextField txtMob = new TextField();
        txtMob.setPromptText("Mobile / Phone");
        TextField txtGst = new TextField();
        txtGst.setPromptText("GSTIN (optional)");
        TextField txtAddr = new TextField();
        txtAddr.setPromptText("Address / Depot (optional)");

        FormField nameField = new FormField("Supplier Name", true, txtName);
        FormSection section = new FormSection("Supplier Details", null, 1);
        section.add(nameField, 0, 0);
        section.add(new FormField("Mobile / Phone", false, txtMob), 0, 1);
        section.add(new FormField("GSTIN", false, txtGst), 0, 2);
        section.add(new FormField("Address / Depot", false, txtAddr), 0, 3);

        VBox content = new VBox(section);
        content.setPadding(new Insets(18));
        dialog.setContent(content);

        dialog.getFooter().addCancel("Cancel", dialog::closeForce);
        dialog.getFooter().addPrimary("Save & Select Supplier", () -> {
            nameField.clearError();
            String n = txtName.getText().trim();
            if (n.isEmpty()) {
                nameField.setError("Supplier name is required");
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
                dialog.closeForce();
                Notification.success(n + " selected.");
            } else {
                AlertUtils.showError("Error", "Could not save supplier.");
            }
        });

        Platform.runLater(txtName::requestFocus);
        dialog.showAndWait();
    }

    // ---- Quick Add Product right inside Purchase (with HSN, MRP, Landed Cost, Pcs/Box, GST%) ----
    private void showQuickAddProductDialog() {
        Window owner = txtCatalogSearch != null && txtCatalogSearch.getScene() != null
                ? txtCatalogSearch.getScene().getWindow() : null;
        ProductMasterView.showProductFormDialog(owner, null, savedProd -> {
            reloadProductCatalog();
            if (savedProd != null) {
                addProductToPurchase(savedProd, isBoxMode);
            }
        });
    }

    private void showAllPurchasesDialog() {
        Window owner = txtCatalogSearch != null && txtCatalogSearch.getScene() != null
                ? txtCatalogSearch.getScene().getWindow() : null;
        AppDialog dialog = new AppDialog(owner, "All Purchases", "Supplier tax invoices and category-wise inward summary", AppDialog.Size.EXPANDED);

        TabPane tabs = new TabPane();
        tabs.setTabClosingPolicy(TabPane.TabClosingPolicy.UNAVAILABLE);
        tabs.getStyleClass().add("surface-card");
        VBox.setVgrow(tabs, Priority.ALWAYS);

        // Tab 1: Invoices Register
        VBox invTabContent = new VBox(12);
        invTabContent.setPadding(new Insets(14));

        ComboBox<String> comboCatFilter = new ComboBox<>();
        comboCatFilter.getItems().add("ALL CATEGORIES");
        comboCatFilter.getItems().addAll(categoryRepository.findAllNames());
        comboCatFilter.getSelectionModel().select(0);
        comboCatFilter.setPrefWidth(200);

        DataTable<Purchase> dt = new DataTable<Purchase>().setEntityName("invoices");
        dt.setEmpty("truck", "No purchase invoices", "No purchase invoices match the current filter.");
        VBox.setVgrow(dt, Priority.ALWAYS);

        SearchInput searchBox = new SearchInput("Search by Bill No or Supplier Name...", q -> refreshInvoicesTable(dt, q, comboCatFilter.getValue()));
        searchBox.setPrefWidth(280);

        HBox filterBar = new HBox(10, searchBox, new Label("Category:"), comboCatFilter);
        filterBar.setAlignment(Pos.CENTER_LEFT);

        TableColumn<Purchase, String> colInv = new TableColumn<>("Supplier Bill No");
        colInv.setCellValueFactory(cell -> new SimpleStringProperty(cell.getValue().getInvoiceNo()));
        colInv.setPrefWidth(135);
        colInv.setStyle("-fx-font-weight: 700; -fx-text-fill: #2563EB;");

        TableColumn<Purchase, String> colDate = new TableColumn<>("Date");
        colDate.setCellValueFactory(cell -> new SimpleStringProperty(FormatUtils.formatDate(cell.getValue().getInvoiceDate())));
        colDate.setPrefWidth(105);

        TableColumn<Purchase, String> colSupp = new TableColumn<>("Supplier");
        colSupp.setCellValueFactory(cell -> new SimpleStringProperty(cell.getValue().getSupplierName()));
        colSupp.setPrefWidth(220);

        TableColumn<Purchase, String> colTot = new TableColumn<>("Invoice Value");
        colTot.setCellValueFactory(cell -> new SimpleStringProperty(FormatUtils.formatCurrency(cell.getValue().getGrandTotal())));
        colTot.setPrefWidth(125);
        colTot.setStyle("-fx-alignment: CENTER-RIGHT; -fx-font-weight: 700;");

        TableColumn<Purchase, String> colPaid = new TableColumn<>("Paid");
        colPaid.setCellValueFactory(cell -> new SimpleStringProperty(FormatUtils.formatCurrency(cell.getValue().getPaidAmount())));
        colPaid.setPrefWidth(110);
        colPaid.setStyle("-fx-alignment: CENTER-RIGHT; -fx-text-fill: #16A34A;");

        TableColumn<Purchase, String> colBal = new TableColumn<>("Balance");
        colBal.setCellValueFactory(cell -> new SimpleStringProperty(FormatUtils.formatCurrency(cell.getValue().getBalanceAmount())));
        colBal.setPrefWidth(110);
        colBal.setStyle("-fx-alignment: CENTER-RIGHT;");

        TableColumn<Purchase, String> colStatus = DataTable.badgeColumn(
                "Status",
                110,
                p -> p.getStatus() != null && !p.getStatus().isBlank() ? p.getStatus().toUpperCase() : (p.getBalanceAmount() <= 0.01 ? "PAID" : "UNPAID"),
                p -> {
                    String st = p.getStatus();
                    boolean paid = p.getBalanceAmount() <= 0.01 && !"UNPAID".equalsIgnoreCase(st) && !"PARTIAL".equalsIgnoreCase(st);
                    return paid ? StatusBadge.Tone.SUCCESS : StatusBadge.Tone.WARNING;
                });

        TableColumn<Purchase, Void> colActions = DataTable.actionsMenuColumn(p -> {
            MenuItem view = new MenuItem("View Invoice Details");
            view.setOnAction(e -> showPurchaseDetailsDialog(p));

            MenuItem pdf = new MenuItem("Open Tax Invoice PDF");
            pdf.setOnAction(e -> {
                p.setItems(purchaseRepository.findPurchaseItems(p.getId()));
                PurchasePdfGenerator.saveAndOpenPdf(p);
            });

            MenuItem edit = new MenuItem("Edit Purchase Invoice");
            edit.setOnAction(e -> {
                dialog.closeForce();
                mainLayout.loadPurchaseEntryView(p);
            });

            MenuItem del = new MenuItem("Delete Invoice");
            del.getStyleClass().add("danger-menu-item");
            del.setOnAction(e -> {
                if (AlertUtils.showConfirmation("Delete Purchase Invoice " + p.getInvoiceNo(),
                        "Product stock and Supplier ledger balance added by this purchase will be automatically reversed.")) {
                    if (purchaseRepository.deletePurchaseInTransaction(p.getId())) {
                        refreshInvoicesTable(dt, searchBox.getText(), comboCatFilter.getValue());
                        Notification.success("Purchase invoice deleted & stock reversed.");
                    } else {
                        AlertUtils.showError("Error", "Could not delete purchase invoice.");
                    }
                }
            });
            return List.of(view, pdf, edit, del);
        });

        dt.getTable().getColumns().addAll(List.of(colInv, colDate, colSupp, colTot, colPaid, colBal, colStatus, colActions));
        refreshInvoicesTable(dt, "", "ALL CATEGORIES");
        searchBox.getField().textProperty().addListener((obs, oldVal, newVal) -> refreshInvoicesTable(dt, newVal, comboCatFilter.getValue()));
        comboCatFilter.setOnAction(e -> refreshInvoicesTable(dt, searchBox.getText(), comboCatFilter.getValue()));

        invTabContent.getChildren().addAll(filterBar, dt);

        VBox catTabContent = buildCategorySummaryTab();

        tabs.getTabs().addAll(
                new Tab("Purchase Invoices", invTabContent),
                new Tab("Category-Wise Purchase Summary", catTabContent)
        );

        VBox wrapper = new VBox(tabs);
        wrapper.setPadding(new Insets(14));
        VBox.setVgrow(tabs, Priority.ALWAYS);
        dialog.setContent(wrapper);
        dialog.getFooter().addSecondaryOutline("Close", dialog::closeForce);
        dialog.showAndWait();
    }

    private VBox buildCategorySummaryTab() {
        VBox box = new VBox(12);
        box.setPadding(new Insets(14));

        DatePicker dpFrom = new DatePicker(LocalDate.now().withDayOfMonth(1));
        DatePicker dpTo = new DatePicker(LocalDate.now());
        dpFrom.setPrefWidth(135);
        dpTo.setPrefWidth(135);

        Button btnToday = new Button("Today");
        btnToday.getStyleClass().add("btn-subtle");
        Button btnMonth = new Button("This Month");
        btnMonth.getStyleClass().add("btn-subtle");
        Button btnAllTime = new Button("All Time");
        btnAllTime.getStyleClass().add("btn-subtle");
        Button btnApply = new Button("Apply Filter");
        btnApply.getStyleClass().add("btn-primary");

        HBox filterRow = new HBox(8, new Label("From:"), dpFrom, new Label("To:"), dpTo, btnApply, btnToday, btnMonth, btnAllTime);
        filterRow.setAlignment(Pos.CENTER_LEFT);

        DataTable<PurchaseRepository.CategoryPurchaseSummary> catDt = new DataTable<PurchaseRepository.CategoryPurchaseSummary>()
                .setEntityName("categories");
        catDt.setEmpty("grid", "No purchases", "No purchases found in selected date range.");
        VBox.setVgrow(catDt, Priority.ALWAYS);

        TableColumn<PurchaseRepository.CategoryPurchaseSummary, String> cCat = new TableColumn<>("Category");
        cCat.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().getCategoryName()));
        cCat.setPrefWidth(210);
        cCat.setStyle("-fx-font-weight: 700;");

        TableColumn<PurchaseRepository.CategoryPurchaseSummary, Integer> cInv = new TableColumn<>("Invoices");
        cInv.setCellValueFactory(c -> new SimpleIntegerProperty(c.getValue().getInvoiceCount()).asObject());
        cInv.setPrefWidth(80);
        cInv.setStyle("-fx-alignment: CENTER;");

        TableColumn<PurchaseRepository.CategoryPurchaseSummary, Integer> cItems = new TableColumn<>("Items");
        cItems.setCellValueFactory(c -> new SimpleIntegerProperty(c.getValue().getItemCount()).asObject());
        cItems.setPrefWidth(75);
        cItems.setStyle("-fx-alignment: CENTER;");

        TableColumn<PurchaseRepository.CategoryPurchaseSummary, Integer> cBox = new TableColumn<>("Boxes");
        cBox.setCellValueFactory(c -> new SimpleIntegerProperty(c.getValue().getBoxQty()).asObject());
        cBox.setPrefWidth(75);
        cBox.setStyle("-fx-alignment: CENTER;");

        TableColumn<PurchaseRepository.CategoryPurchaseSummary, Integer> cPcs = new TableColumn<>("Pieces");
        cPcs.setCellValueFactory(c -> new SimpleIntegerProperty(c.getValue().getPieceQty()).asObject());
        cPcs.setPrefWidth(75);
        cPcs.setStyle("-fx-alignment: CENTER;");

        TableColumn<PurchaseRepository.CategoryPurchaseSummary, Integer> cTotPcs = new TableColumn<>("Total Pcs");
        cTotPcs.setCellValueFactory(c -> new SimpleIntegerProperty(c.getValue().getTotalPieces()).asObject());
        cTotPcs.setPrefWidth(95);
        cTotPcs.setStyle("-fx-alignment: CENTER;");

        TableColumn<PurchaseRepository.CategoryPurchaseSummary, String> cTaxable = new TableColumn<>("Taxable (₹)");
        cTaxable.setCellValueFactory(c -> new SimpleStringProperty(FormatUtils.formatCurrency(c.getValue().getTaxableAmount())));
        cTaxable.setPrefWidth(125);
        cTaxable.setStyle("-fx-alignment: CENTER-RIGHT;");

        TableColumn<PurchaseRepository.CategoryPurchaseSummary, String> cTotAmt = new TableColumn<>("Total Purchase (₹)");
        cTotAmt.setCellValueFactory(c -> new SimpleStringProperty(FormatUtils.formatCurrency(c.getValue().getTotalAmount())));
        cTotAmt.setPrefWidth(145);
        cTotAmt.setStyle("-fx-alignment: CENTER-RIGHT; -fx-font-weight: 700;");

        catDt.getTable().getColumns().addAll(List.of(cCat, cInv, cItems, cBox, cPcs, cTotPcs, cTaxable, cTotAmt));

        Label lblCatTotalFooter = new Label("Total: ₹ 0.00");
        lblCatTotalFooter.setStyle("-fx-font-size: 13.5px; -fx-font-weight: 700; -fx-text-fill: #2563EB;");

        BiConsumer<String, String> loadSummary = (from, to) -> {
            List<PurchaseRepository.CategoryPurchaseSummary> rows = purchaseRepository.findCategoryWisePurchaseSummary(from, to);
            catDt.setItems(rows);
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
            dpFrom.setValue(today);
            dpTo.setValue(today);
            loadSummary.accept(today.toString(), today.toString());
        });
        btnMonth.setOnAction(e -> {
            LocalDate start = LocalDate.now().withDayOfMonth(1), today = LocalDate.now();
            dpFrom.setValue(start);
            dpTo.setValue(today);
            loadSummary.accept(start.toString(), today.toString());
        });
        btnAllTime.setOnAction(e -> {
            dpFrom.setValue(null);
            dpTo.setValue(null);
            loadSummary.accept(null, null);
        });

        loadSummary.accept(null, null);

        box.getChildren().addAll(filterRow, catDt, lblCatTotalFooter);
        return box;
    }

    private void refreshInvoicesTable(DataTable<Purchase> dt, String query, String categoryFilter) {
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
        dt.setItems(purchases);
    }

    private void showPurchaseDetailsDialog(Purchase purchase) {
        Window owner = txtCatalogSearch != null && txtCatalogSearch.getScene() != null
                ? txtCatalogSearch.getScene().getWindow() : null;
        AppDialog detailDialog = new AppDialog(
                owner,
                "Purchase Tax Invoice — " + purchase.getInvoiceNo(),
                purchase.getSupplierName() + "  •  " + FormatUtils.formatDate(purchase.getInvoiceDate()),
                AppDialog.Size.LARGE);

        VBox root = new VBox(14);
        root.setPadding(new Insets(18));

        GridPane infoGrid = new GridPane();
        infoGrid.setHgap(18);
        infoGrid.setVgap(6);
        infoGrid.setStyle("-fx-background-color: #F8FAFC; -fx-padding: 12px 14px; -fx-background-radius: 8px; -fx-border-color: #E2E8F0; -fx-border-radius: 8px;");
        infoGrid.add(new Label("Invoice No: " + purchase.getInvoiceNo()), 0, 0);
        infoGrid.add(new Label("Date: " + FormatUtils.formatDate(purchase.getInvoiceDate())), 1, 0);
        infoGrid.add(new Label("Supplier: " + purchase.getSupplierName()), 2, 0);
        infoGrid.add(new Label("PO No: " + (purchase.getPoNo() != null && !purchase.getPoNo().isBlank() ? purchase.getPoNo() : "-")), 0, 1);
        infoGrid.add(new Label("Vehicle: " + (purchase.getVehicleNo() != null && !purchase.getVehicleNo().isBlank() ? purchase.getVehicleNo() : "-")), 1, 1);
        infoGrid.add(new Label("Status: " + purchase.getStatus()), 2, 1);

        DataTable<PurchaseItem> dtItems = new DataTable<PurchaseItem>()
                .setEntityName("line items")
                .setPaginationEnabled(false);
        VBox.setVgrow(dtItems, Priority.ALWAYS);

        TableColumn<PurchaseItem, String> colProd = new TableColumn<>("Item Description");
        colProd.setCellValueFactory(cell -> new SimpleStringProperty(cell.getValue().getProductName()));
        colProd.setPrefWidth(190);
        colProd.setStyle("-fx-font-weight: 700;");

        TableColumn<PurchaseItem, String> colHsn = new TableColumn<>("HSN");
        colHsn.setCellValueFactory(cell -> new SimpleStringProperty(cell.getValue().getHsn()));
        colHsn.setPrefWidth(80);

        TableColumn<PurchaseItem, String> colMrp = new TableColumn<>("MRP");
        colMrp.setCellValueFactory(cell -> new SimpleStringProperty(FormatUtils.formatTwoDecimals(cell.getValue().getMrp())));
        colMrp.setPrefWidth(70);
        colMrp.setStyle("-fx-alignment: CENTER-RIGHT;");

        TableColumn<PurchaseItem, String> colLanded = new TableColumn<>("Landed");
        colLanded.setCellValueFactory(cell -> new SimpleStringProperty(FormatUtils.formatTwoDecimals(cell.getValue().getLandedCost())));
        colLanded.setPrefWidth(75);
        colLanded.setStyle("-fx-alignment: CENTER-RIGHT;");

        TableColumn<PurchaseItem, Integer> colQty = new TableColumn<>("Qty");
        colQty.setCellValueFactory(cell -> new SimpleIntegerProperty(cell.getValue().getQty()).asObject());
        colQty.setPrefWidth(55);
        colQty.setStyle("-fx-alignment: CENTER;");

        TableColumn<PurchaseItem, String> colRate = new TableColumn<>("Rate");
        colRate.setCellValueFactory(cell -> new SimpleStringProperty(FormatUtils.formatTwoDecimals(cell.getValue().getPurchaseRate())));
        colRate.setPrefWidth(75);
        colRate.setStyle("-fx-alignment: CENTER-RIGHT;");

        TableColumn<PurchaseItem, String> colTax = new TableColumn<>("Taxable");
        colTax.setCellValueFactory(cell -> new SimpleStringProperty(FormatUtils.formatTwoDecimals(cell.getValue().getTaxableAmount())));
        colTax.setPrefWidth(85);
        colTax.setStyle("-fx-alignment: CENTER-RIGHT;");

        TableColumn<PurchaseItem, String> colTot = new TableColumn<>("Total (₹)");
        colTot.setCellValueFactory(cell -> new SimpleStringProperty(FormatUtils.formatCurrency(cell.getValue().getTotal())));
        colTot.setPrefWidth(100);
        colTot.setStyle("-fx-alignment: CENTER-RIGHT; -fx-font-weight: 700;");

        dtItems.getTable().getColumns().addAll(List.of(colProd, colHsn, colMrp, colLanded, colQty, colRate, colTax, colTot));
        List<PurchaseItem> loadedItems = purchaseRepository.findPurchaseItems(purchase.getId());
        dtItems.setItems(loadedItems);
        purchase.setItems(loadedItems);

        Label lblSummary = new Label("Invoice Value: " + FormatUtils.formatCurrency(purchase.getGrandTotal())
                + "   |   Paid: " + FormatUtils.formatCurrency(purchase.getPaidAmount())
                + "   |   Balance: " + FormatUtils.formatCurrency(purchase.getBalanceAmount()));
        lblSummary.setStyle("-fx-font-weight: 700; -fx-font-size: 13px; -fx-text-fill: #0F172A;");

        root.getChildren().addAll(infoGrid, dtItems, lblSummary);
        detailDialog.setContent(root);
        detailDialog.getFooter().addSecondaryOutline("Close", detailDialog::closeForce);
        detailDialog.getFooter().addPrimary("Open Tax Invoice PDF", () -> PurchasePdfGenerator.saveAndOpenPdf(purchase));
        detailDialog.showAndWait();
    }

    private void showQuickEditProductDialog(Product p) {
        if (p == null) return;
        Window owner = txtCatalogSearch != null && txtCatalogSearch.getScene() != null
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
}
