package com.cooldrinks.erp.ui.views;

import com.cooldrinks.erp.model.*;
import com.cooldrinks.erp.repository.*;
import com.cooldrinks.erp.service.AuthenticationService;
import com.cooldrinks.erp.service.PrintService;
import com.cooldrinks.erp.ui.MainLayout;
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
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.layout.*;
import javafx.stage.Modality;
import javafx.stage.Stage;
import javafx.scene.image.Image;
import javafx.scene.image.ImageView;

import java.io.File;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.stream.Collectors;

public class SalesBillingView {
    private final MainLayout mainLayout;
    private final CustomerRepository customerRepository = new CustomerRepository();
    private final ProductRepository productRepository = new ProductRepository();
    private final CategoryRepository categoryRepository = new CategoryRepository();
    private final SalesRepository salesRepository = new SalesRepository();
    private final SettingsRepository settingsRepository = new SettingsRepository();
    private final PrintService printService = new PrintService();

    private boolean isEditMode = false;
    private Sale editingSale = null;

    // Controls
    private TextField txtBarcodeOrCode;
    private TextField txtProductSearch;
    private FlowPane categoryPillsBar;
    private ListView<Product> listQuickProducts;
    private TableView<SaleItem> tableCart;
    private final ObservableList<SaleItem> cartItems = FXCollections.observableArrayList();

    // Summary Labels
    private Label lblItemCount;
    private Label lblSubtotal;
    private Label lblGstTotal;
    private Label lblGrandTotal;
    private Label lblFeedbackStatus;

    // Header fields
    private TextField txtInvoiceNo;
    private Customer currentCustomer;
    private TextField txtCustomerMobile;
    private TextField txtCustomerName;

    private String selectedCategory = "ALL";

    public SalesBillingView(MainLayout mainLayout) {
        this(mainLayout, null);
    }

    public SalesBillingView(MainLayout mainLayout, Sale saleToEdit) {
        this.mainLayout = mainLayout;
        if (saleToEdit != null) {
            this.isEditMode = true;
            this.editingSale = saleToEdit;
        }
    }

    public Node getView() {
        BorderPane root = new BorderPane();
        root.setPadding(new Insets(10));

        // 1. Top Mini Bar
        HBox topBar = createTopBar();
        root.setTop(topBar);

        // 2. Center: Left Section (Scanner, Code & Categories) and Right Section (Cart & Pay)
        HBox centerBox = new HBox(12);
        HBox.setHgrow(centerBox, Priority.ALWAYS);

        VBox leftSection = createLeftScanSection();
        VBox rightSection = createRightCartSection();

        leftSection.setPrefWidth(460);
        leftSection.setMinWidth(400);
        HBox.setHgrow(rightSection, Priority.ALWAYS);

        centerBox.getChildren().addAll(leftSection, rightSection);
        root.setCenter(centerBox);

        initDefaults();

        // Register Global Keyboard Shortcuts
        root.sceneProperty().addListener((obs, oldScene, newScene) -> {
            if (newScene != null) {
                newScene.addEventFilter(KeyEvent.KEY_PRESSED, this::handleKeyboardShortcuts);
            }
        });

        // Auto-focus barcode/code input
        Platform.runLater(() -> {
            if (txtBarcodeOrCode != null) {
                txtBarcodeOrCode.requestFocus();
            }
        });

        return root;
    }

    private HBox createTopBar() {
        HBox bar = new HBox(10);
        bar.setAlignment(Pos.CENTER_LEFT);
        bar.setPadding(new Insets(8, 14, 8, 14));
        bar.setStyle("-fx-background-color: #FFFFFF; -fx-background-radius: 8px; -fx-border-color: #E2E8F0; -fx-border-radius: 8px;");

        Label lblInvTag = new Label("INVOICE #:");
        lblInvTag.setStyle("-fx-font-weight: 700; -fx-text-fill: #64748B; -fx-font-size: 11px;");

        txtInvoiceNo = new TextField();
        txtInvoiceNo.setEditable(false);
        txtInvoiceNo.setPrefWidth(125);
        txtInvoiceNo.setStyle("-fx-font-weight: 700; -fx-background-color: #F8FAFC; -fx-text-fill: #0F172A; -fx-font-size: 12px;");

        Label lblCustTag = new Label("CUSTOMER:");
        lblCustTag.setStyle("-fx-font-weight: 700; -fx-text-fill: #64748B; -fx-font-size: 11px; -fx-padding: 0 0 0 8px;");

        // Customer Name Input
        txtCustomerName = new TextField("Walk-in Customer");
        txtCustomerName.setPromptText("Customer Name");
        txtCustomerName.setPrefWidth(160);
        txtCustomerName.setStyle("-fx-font-size: 12px; -fx-font-weight: 600;");

        Label lblMobTag = new Label("MOBILE:");
        lblMobTag.setStyle("-fx-font-weight: 700; -fx-text-fill: #64748B; -fx-font-size: 11px;");

        // Customer Mobile Input with auto-lookup on enter or when 10 digits typed
        txtCustomerMobile = new TextField();
        txtCustomerMobile.setPromptText("10-digit Mobile No");
        txtCustomerMobile.setPrefWidth(140);
        txtCustomerMobile.setStyle("-fx-font-size: 12px;");
        txtCustomerMobile.textProperty().addListener((obs, oldV, newV) -> {
            if (newV != null && newV.trim().length() == 10) {
                lookupCustomerByMobile(newV.trim());
            }
        });
        txtCustomerMobile.setOnKeyPressed(e -> {
            if (e.getCode() == KeyCode.ENTER) {
                lookupCustomerByMobile(txtCustomerMobile.getText().trim());
                if (txtBarcodeOrCode != null) {
                    txtBarcodeOrCode.requestFocus();
                }
            }
        });

        Button btnChooseCustomer = new Button("Select Existing");
        btnChooseCustomer.getStyleClass().add("btn-subtle");
        btnChooseCustomer.setStyle("-fx-padding: 4px 8px; -fx-font-size: 11px;");
        btnChooseCustomer.setOnAction(e -> promptChangeCustomer());

        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);

        Button btnClearCart = new Button("Clear Cart");
        btnClearCart.getStyleClass().add("btn-subtle");
        btnClearCart.setOnAction(e -> {
            if (!cartItems.isEmpty()) {
                if (AlertUtils.showConfirmation("Clear Bill", "Remove all scanned items in this bill?")) {
                    cartItems.clear();
                    recalculateTotals();
                    txtBarcodeOrCode.requestFocus();
                }
            }
        });

        Button btnSalesHistory = new Button("Bill History");
        btnSalesHistory.getStyleClass().add("btn-subtle");
        btnSalesHistory.setOnAction(e -> mainLayout.loadSalesListView());

        bar.getChildren().addAll(lblInvTag, txtInvoiceNo, lblCustTag, txtCustomerName, lblMobTag, txtCustomerMobile, btnChooseCustomer, spacer, btnClearCart, btnSalesHistory);
        return bar;
    }

    private void lookupCustomerByMobile(String mob) {
        if (mob == null || mob.trim().isEmpty()) return;
        List<Customer> match = customerRepository.search(mob);
        for (Customer c : match) {
            if (mob.equals(c.getMobile())) {
                this.currentCustomer = c;
                txtCustomerName.setText(c.getName());
                if (lblFeedbackStatus != null) {
                    lblFeedbackStatus.setText("Existing Customer: " + c.getName() + " (" + c.getMobile() + ")");
                }
                return;
            }
        }
    }

    private VBox createLeftScanSection() {
        VBox box = new VBox(10);
        box.setPadding(new Insets(12));
        box.setStyle("-fx-background-color: #FFFFFF; -fx-background-radius: 8px; -fx-border-color: #E2E8F0; -fx-border-radius: 8px;");

        Label lblScanHeader = new Label("SEARCH ITEM / SCAN BARCODE / TYPE CODE");
        lblScanHeader.setStyle("-fx-font-size: 12px; -fx-font-weight: 700; -fx-text-fill: #475569;");

        // 1. Single All-in-One Smart Live Search & Barcode Input
        txtBarcodeOrCode = new TextField();
        txtBarcodeOrCode.setPromptText("Type name (e.g. 'c', 'ric'), Code (101) or Scan Barcode...");
        txtBarcodeOrCode.getStyleClass().add("barcode-input-large");
        
        // Instant live filter as each letter is typed (like red line live matching)
        txtBarcodeOrCode.textProperty().addListener((obs, oldV, newV) -> {
            filterQuickProducts(newV);
            if (!listQuickProducts.getItems().isEmpty()) {
                listQuickProducts.getSelectionModel().select(0);
            }
        });

        txtBarcodeOrCode.setOnKeyPressed(e -> {
            if (e.getCode() == KeyCode.ENTER) {
                handleScanOrCodeInput();
            } else if (e.getCode() == KeyCode.DOWN) {
                listQuickProducts.requestFocus();
                if (!listQuickProducts.getItems().isEmpty()) {
                    listQuickProducts.getSelectionModel().select(0);
                }
            }
        });

        // 2. Quick Category Pills (Touch & click friendly)
        categoryPillsBar = new FlowPane();
        categoryPillsBar.setHgap(6);
        categoryPillsBar.setVgap(6);
        buildCategoryPills();

        // 3. Quick Products List
        listQuickProducts = new ListView<>();
        listQuickProducts.setCellFactory(param -> new ListCell<>() {
            @Override
            protected void updateItem(Product item, boolean empty) {
                super.updateItem(item, empty);
                if (empty || item == null) {
                    setText(null);
                    setGraphic(null);
                } else {
                    HBox row = new HBox(8);
                    row.setAlignment(Pos.CENTER_LEFT);

                    Label codeBadge = new Label("[" + item.getCode() + "]");
                    codeBadge.setStyle("-fx-font-weight: 800; -fx-font-size: 12px; -fx-text-fill: #2563EB; -fx-background-color: #EFF6FF; -fx-padding: 3px 6px; -fx-background-radius: 4px;");

                    ImageView imgThumb = null;
                    if (item.getImagePath() != null && !item.getImagePath().trim().isEmpty()) {
                        try {
                            File f = new File(item.getImagePath());
                            if (f.exists()) {
                                Image img = new Image(f.toURI().toString(), 28, 28, true, true);
                                imgThumb = new ImageView(img);
                                imgThumb.setFitWidth(28);
                                imgThumb.setFitHeight(28);
                            }
                        } catch (Exception ignored) {}
                    }

                    VBox info = new VBox(1);
                    Label nameLbl = new Label(item.getName());
                    nameLbl.setStyle("-fx-font-weight: 600; -fx-font-size: 13px; -fx-text-fill: #0F172A;");

                    Label taLbl = null;
                    if (item.getNameTamil() != null && !item.getNameTamil().trim().isEmpty()) {
                        taLbl = new Label(item.getNameTamil());
                        taLbl.setStyle("-fx-font-size: 11px; -fx-text-fill: #475569;");
                    }

                    Label catLbl = new Label((item.getCategoryName() != null ? item.getCategoryName() : "General") + " | Stock: " + item.getCurrentStock());
                    catLbl.setStyle("-fx-font-size: 10px; -fx-text-fill: " + (item.getCurrentStock() <= 5 ? "#EF4444;" : "#64748B;"));
                    
                    if (taLbl != null) {
                        info.getChildren().addAll(nameLbl, taLbl, catLbl);
                    } else {
                        info.getChildren().addAll(nameLbl, catLbl);
                    }

                    Region sp = new Region();
                    HBox.setHgrow(sp, Priority.ALWAYS);

                    VBox priceCol = new VBox(1);
                    priceCol.setAlignment(Pos.CENTER_RIGHT);
                    Label piecePriceLbl = new Label("Pc: " + FormatUtils.formatCurrency(item.getSellingRate()));
                    piecePriceLbl.setStyle("-fx-font-weight: 700; -fx-font-size: 11px; -fx-text-fill: #10B981;");

                    Label boxPriceLbl = new Label("Box: " + FormatUtils.formatCurrency(item.getBoxSellingPrice()));
                    boxPriceLbl.setStyle("-fx-font-weight: 700; -fx-font-size: 11px; -fx-text-fill: #2563EB;");
                    priceCol.getChildren().addAll(piecePriceLbl, boxPriceLbl);

                    HBox actions = new HBox(4);
                    actions.setAlignment(Pos.CENTER_RIGHT);

                    Button btnAddPiece = new Button("+ Pc");
                    btnAddPiece.getStyleClass().add("btn-subtle");
                    btnAddPiece.setStyle("-fx-padding: 3px 7px; -fx-font-size: 11px; -fx-font-weight: bold; -fx-background-color: #ECFDF5; -fx-text-fill: #059669; -fx-cursor: hand;");
                    btnAddPiece.setOnAction(ev -> {
                        addProductToCart(item, 1, false);
                        txtBarcodeOrCode.clear();
                        txtBarcodeOrCode.requestFocus();
                    });

                    Button btnAddBox = new Button("+ Box");
                    btnAddBox.getStyleClass().add("btn-subtle");
                    btnAddBox.setStyle("-fx-padding: 3px 7px; -fx-font-size: 11px; -fx-font-weight: bold; -fx-background-color: #EFF6FF; -fx-text-fill: #2563EB; -fx-cursor: hand;");
                    btnAddBox.setOnAction(ev -> {
                        addProductToCart(item, 1, true);
                        txtBarcodeOrCode.clear();
                        txtBarcodeOrCode.requestFocus();
                    });

                    actions.getChildren().addAll(btnAddPiece, btnAddBox);

                    if (imgThumb != null) {
                        row.getChildren().addAll(codeBadge, imgThumb, info, sp, priceCol, actions);
                    } else {
                        row.getChildren().addAll(codeBadge, info, sp, priceCol, actions);
                    }
                    setGraphic(row);
                }
            }
        });
        listQuickProducts.setOnKeyPressed(e -> {
            if (e.getCode() == KeyCode.ENTER) {
                Product sel = listQuickProducts.getSelectionModel().getSelectedItem();
                if (sel != null) {
                    addProductToCart(sel, 1, false);
                    txtBarcodeOrCode.clear();
                    txtBarcodeOrCode.requestFocus();
                }
            }
        });
        VBox.setVgrow(listQuickProducts, Priority.ALWAYS);

        // Feedback Status
        lblFeedbackStatus = new Label("Type letters, enter 3-digit code (e.g. 101), or scan barcode");
        lblFeedbackStatus.setStyle("-fx-font-size: 12px; -fx-text-fill: #64748B; -fx-padding: 6px; -fx-background-color: #F8FAFC; -fx-background-radius: 6px;");
        lblFeedbackStatus.setMaxWidth(Double.MAX_VALUE);

        box.getChildren().addAll(lblScanHeader, txtBarcodeOrCode, categoryPillsBar, listQuickProducts, lblFeedbackStatus);
        return box;
    }

    private void buildCategoryPills() {
        categoryPillsBar.getChildren().clear();

        List<String> categories = new ArrayList<>();
        categories.add("ALL");
        categoryRepository.findAll().forEach(c -> categories.add(c.getName()));
        if (categories.size() == 1) {
            categories.addAll(List.of("Groceries & Staples", "Dairy & Eggs", "Snacks & Biscuits", "Beverages & Drinks", "Personal Care", "Household & Cleaning", "Spices & Masalas"));
        }

        for (String cat : categories) {
            Button btnPill = new Button(cat);
            btnPill.setStyle(cat.equals(selectedCategory)
                    ? "-fx-background-color: #2563EB; -fx-text-fill: white; -fx-font-weight: bold; -fx-font-size: 11px; -fx-padding: 3px 8px; -fx-background-radius: 12px;"
                    : "-fx-background-color: #F1F5F9; -fx-text-fill: #475569; -fx-font-size: 11px; -fx-padding: 3px 8px; -fx-background-radius: 12px; -fx-cursor: hand;");

            btnPill.setOnAction(e -> {
                selectedCategory = cat;
                buildCategoryPills();
                filterQuickProducts(txtProductSearch.getText());
            });
            categoryPillsBar.getChildren().add(btnPill);
        }
    }

    private VBox createRightCartSection() {
        VBox box = new VBox(10);
        box.setPadding(new Insets(12));
        box.setStyle("-fx-background-color: #FFFFFF; -fx-background-radius: 8px; -fx-border-color: #E2E8F0; -fx-border-radius: 8px;");

        // Table Header
        HBox tblHeader = new HBox(10);
        tblHeader.setAlignment(Pos.CENTER_LEFT);

        Label lblCartTitle = new Label("BILLING CART");
        lblCartTitle.setStyle("-fx-font-size: 13px; -fx-font-weight: 700; -fx-text-fill: #0F172A;");

        lblItemCount = new Label("(0 items)");
        lblItemCount.setStyle("-fx-font-size: 12px; -fx-text-fill: #64748B;");

        Region sp = new Region();
        HBox.setHgrow(sp, Priority.ALWAYS);

        Label lblHelp = new Label("F5: Pay  |  Scan/Enter: Add Item");
        lblHelp.setStyle("-fx-font-size: 11px; -fx-text-fill: #94A3B8;");

        tblHeader.getChildren().addAll(lblCartTitle, lblItemCount, sp, lblHelp);

        // Cart TableView
        tableCart = new TableView<>(cartItems);
        tableCart.setPlaceholder(new Label("No items in cart. Type Code (e.g. 101) or scan barcode to add."));
        VBox.setVgrow(tableCart, Priority.ALWAYS);

        TableColumn<SaleItem, Number> colIndex = new TableColumn<>("#");
        colIndex.setCellValueFactory(cell -> new SimpleIntegerProperty(cartItems.indexOf(cell.getValue()) + 1));
        colIndex.setPrefWidth(35);
        colIndex.setStyle("-fx-alignment: CENTER;");

        TableColumn<SaleItem, String> colName = new TableColumn<>("Product Name");
        colName.setCellValueFactory(cell -> new SimpleStringProperty(cell.getValue().getProductName()));
        colName.setPrefWidth(220);

        TableColumn<SaleItem, Void> colUnit = new TableColumn<>("Unit");
        colUnit.setPrefWidth(95);
        colUnit.setStyle("-fx-alignment: CENTER;");
        colUnit.setCellFactory(param -> new TableCell<>() {
            private final Button btnToggle = new Button();
            {
                btnToggle.setStyle("-fx-font-size: 11px; -fx-font-weight: 700; -fx-padding: 3px 8px; -fx-cursor: hand; -fx-background-radius: 4px;");
                btnToggle.setOnAction(e -> {
                    SaleItem item = getTableView().getItems().get(getIndex());
                    Optional<Product> prodOpt = productRepository.findById(item.getProductId());
                    if (prodOpt.isPresent()) {
                        Product prod = prodOpt.get();
                        boolean wasBox = "BOX".equalsIgnoreCase(item.getUnit());
                        if (wasBox) {
                            item.setUnit("PCS");
                            item.setRate(prod.getSellingRate());
                        } else {
                            item.setUnit("BOX");
                            item.setRate(prod.getBoxSellingPrice());
                        }
                        calculateItemRow(item);
                        tableCart.refresh();
                        recalculateTotals();
                        txtBarcodeOrCode.requestFocus();
                    }
                });
            }

            @Override
            protected void updateItem(Void val, boolean empty) {
                super.updateItem(val, empty);
                if (empty || getIndex() < 0 || getIndex() >= getTableView().getItems().size()) {
                    setGraphic(null);
                } else {
                    SaleItem itm = getTableView().getItems().get(getIndex());
                    boolean isBox = "BOX".equalsIgnoreCase(itm.getUnit());
                    btnToggle.setText(isBox ? "📦 Box" : "🛍️ Piece");
                    if (isBox) {
                        btnToggle.setStyle("-fx-background-color: #EFF6FF; -fx-text-fill: #2563EB; -fx-border-color: #BFDBFE; -fx-border-radius: 4px; -fx-font-size: 11px; -fx-font-weight: 700;");
                    } else {
                        btnToggle.setStyle("-fx-background-color: #F0FDF4; -fx-text-fill: #16A34A; -fx-border-color: #BBF7D0; -fx-border-radius: 4px; -fx-font-size: 11px; -fx-font-weight: 700;");
                    }
                    setGraphic(btnToggle);
                }
            }
        });

        TableColumn<SaleItem, String> colRate = new TableColumn<>("Rate (Rs.)");
        colRate.setCellValueFactory(cell -> new SimpleStringProperty(FormatUtils.formatTwoDecimals(cell.getValue().getRate())));
        colRate.setPrefWidth(85);
        colRate.setStyle("-fx-alignment: CENTER-RIGHT;");

        // Quantity Column with Inline + / - controls
        TableColumn<SaleItem, Void> colQty = new TableColumn<>("Qty");
        colQty.setPrefWidth(125);
        colQty.setStyle("-fx-alignment: CENTER;");
        colQty.setCellFactory(param -> new TableCell<>() {
            private final Button btnMinus = new Button("-");
            private final Label lblQty = new Label();
            private final Button btnPlus = new Button("+");
            private final HBox container = new HBox(4, btnMinus, lblQty, btnPlus);
            {
                btnMinus.getStyleClass().add("btn-subtle");
                btnMinus.setStyle("-fx-padding: 2px 7px; -fx-font-weight: bold; -fx-cursor: hand;");
                btnPlus.getStyleClass().add("btn-subtle");
                btnPlus.setStyle("-fx-padding: 2px 7px; -fx-font-weight: bold; -fx-cursor: hand;");
                lblQty.setStyle("-fx-font-weight: 700; -fx-min-width: 30px; -fx-alignment: CENTER;");
                container.setAlignment(Pos.CENTER);

                btnMinus.setOnAction(e -> {
                    SaleItem item = getTableView().getItems().get(getIndex());
                    if (item.getQty() > 1) {
                        item.setQty(item.getQty() - 1);
                        calculateItemRow(item);
                        tableCart.refresh();
                        recalculateTotals();
                    } else {
                        cartItems.remove(item);
                        recalculateTotals();
                    }
                    txtBarcodeOrCode.requestFocus();
                });

                btnPlus.setOnAction(e -> {
                    SaleItem item = getTableView().getItems().get(getIndex());
                    item.setQty(item.getQty() + 1);
                    calculateItemRow(item);
                    tableCart.refresh();
                    recalculateTotals();
                    txtBarcodeOrCode.requestFocus();
                });
            }

            @Override
            protected void updateItem(Void val, boolean empty) {
                super.updateItem(val, empty);
                if (empty || getIndex() < 0 || getIndex() >= getTableView().getItems().size()) {
                    setGraphic(null);
                } else {
                    SaleItem itm = getTableView().getItems().get(getIndex());
                    lblQty.setText(String.valueOf(itm.getQty()));
                    setGraphic(container);
                }
            }
        });

        TableColumn<SaleItem, String> colGst = new TableColumn<>("GST %");
        colGst.setCellValueFactory(cell -> new SimpleStringProperty(String.format("%.1f%%", cell.getValue().getGstPercent())));
        colGst.setPrefWidth(65);
        colGst.setStyle("-fx-alignment: CENTER;");

        TableColumn<SaleItem, String> colTotal = new TableColumn<>("Total (Rs.)");
        colTotal.setCellValueFactory(cell -> new SimpleStringProperty(FormatUtils.formatTwoDecimals(cell.getValue().getTotal())));
        colTotal.setPrefWidth(110);
        colTotal.setStyle("-fx-alignment: CENTER-RIGHT; -fx-font-weight: 700;");

        TableColumn<SaleItem, Void> colAction = new TableColumn<>("");
        colAction.setPrefWidth(45);
        colAction.setStyle("-fx-alignment: CENTER;");
        colAction.setCellFactory(param -> new TableCell<>() {
            private final Button btnDel = new Button("x");
            {
                btnDel.setStyle("-fx-background-color: transparent; -fx-text-fill: #EF4444; -fx-font-weight: bold; -fx-cursor: hand; -fx-padding: 2px 6px;");
                btnDel.setOnAction(e -> {
                    SaleItem item = getTableView().getItems().get(getIndex());
                    cartItems.remove(item);
                    recalculateTotals();
                    txtBarcodeOrCode.requestFocus();
                });
            }

            @Override
            protected void updateItem(Void val, boolean empty) {
                super.updateItem(val, empty);
                setGraphic(empty ? null : btnDel);
            }
        });

        tableCart.getColumns().addAll(colIndex, colName, colUnit, colRate, colQty, colGst, colTotal, colAction);

        // Bottom Grand Total & Pay Hero Section
        HBox payHeroBox = new HBox(18);
        payHeroBox.setAlignment(Pos.CENTER_RIGHT);
        payHeroBox.setPadding(new Insets(12, 16, 12, 16));
        payHeroBox.setStyle("-fx-background-color: #0F172A; -fx-background-radius: 8px;");

        VBox summaryBox = new VBox(2);
        lblSubtotal = new Label("Subtotal: Rs. 0.00");
        lblSubtotal.setStyle("-fx-font-size: 11px; -fx-text-fill: #94A3B8;");

        lblGstTotal = new Label("Tax / GST: Rs. 0.00");
        lblGstTotal.setStyle("-fx-font-size: 11px; -fx-text-fill: #94A3B8;");

        summaryBox.getChildren().addAll(lblSubtotal, lblGstTotal);

        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);

        VBox totalDisplay = new VBox(0);
        totalDisplay.setAlignment(Pos.CENTER_RIGHT);

        Label lblTotalTag = new Label("GRAND TOTAL");
        lblTotalTag.setStyle("-fx-font-size: 11px; -fx-font-weight: 700; -fx-text-fill: #94A3B8; -fx-letter-spacing: 0.5px;");

        lblGrandTotal = new Label("Rs. 0.00");
        lblGrandTotal.setStyle("-fx-font-size: 30px; -fx-font-weight: 900; -fx-text-fill: #10B981;");

        totalDisplay.getChildren().addAll(lblTotalTag, lblGrandTotal);

        Button btnPay = new Button("PAY NOW (F5)");
        btnPay.getStyleClass().add("btn-pay-hero");
        btnPay.setOnAction(e -> openPaymentDialog());

        payHeroBox.getChildren().addAll(summaryBox, spacer, totalDisplay, btnPay);

        box.getChildren().addAll(tblHeader, tableCart, payHeroBox);
        return box;
    }

    private void initDefaults() {
        currentCustomer = customerRepository.getOrCreateWalkInCustomer();
        if (txtCustomerName != null) {
            txtCustomerName.setText(currentCustomer.getName());
        }
        if (txtCustomerMobile != null) {
            txtCustomerMobile.setText("");
        }

        txtInvoiceNo.setText(settingsRepository.generateNextInvoiceNumber());

        filterQuickProducts("");

        if (isEditMode && editingSale != null) {
            txtInvoiceNo.setText(editingSale.getInvoiceNo());
            if (editingSale.getCustomerName() != null && txtCustomerName != null) {
                txtCustomerName.setText(editingSale.getCustomerName());
            }
            if (editingSale.getItems() != null) {
                cartItems.setAll(editingSale.getItems());
                recalculateTotals();
            }
        }
    }

    private void filterQuickProducts(String query) {
        List<Product> products = productRepository.findAll();
        String q = query != null ? query.toLowerCase().trim() : "";

        List<Product> filtered = products.stream()
                .filter(p -> {
                    boolean matchCat = "ALL".equals(selectedCategory) ||
                            (p.getCategoryName() != null && p.getCategoryName().equalsIgnoreCase(selectedCategory));
                    if (!matchCat) return false;
                    if (q.isEmpty()) return true;

                    String name = p.getName() != null ? p.getName().toLowerCase() : "";
                    String tamil = p.getNameTamil() != null ? p.getNameTamil().toLowerCase() : "";
                    String code = p.getCode() != null ? p.getCode().toLowerCase() : "";
                    String barcode = p.getBarcode() != null ? p.getBarcode().toLowerCase() : "";

                    return code.startsWith(q) || name.startsWith(q) || tamil.startsWith(q) ||
                           name.contains(q) || tamil.contains(q) || barcode.startsWith(q) || barcode.contains(q);
                })
                .sorted((p1, p2) -> {
                    if (q.isEmpty()) return 0;
                    String n1 = p1.getName() != null ? p1.getName().toLowerCase() : "";
                    String n2 = p2.getName() != null ? p2.getName().toLowerCase() : "";
                    String t1 = p1.getNameTamil() != null ? p1.getNameTamil().toLowerCase() : "";
                    String t2 = p2.getNameTamil() != null ? p2.getNameTamil().toLowerCase() : "";
                    String c1 = p1.getCode() != null ? p1.getCode().toLowerCase() : "";
                    String c2 = p2.getCode() != null ? p2.getCode().toLowerCase() : "";

                    // Priority 1: Exact code match
                    if (c1.equals(q) && !c2.equals(q)) return -1;
                    if (c2.equals(q) && !c1.equals(q)) return 1;

                    // Priority 2: Code starts with query
                    if (c1.startsWith(q) && !c2.startsWith(q)) return -1;
                    if (c2.startsWith(q) && !c1.startsWith(q)) return 1;

                    // Priority 3: Name or Tamil starts with query (First letter match to top)
                    boolean starts1 = n1.startsWith(q) || t1.startsWith(q);
                    boolean starts2 = n2.startsWith(q) || t2.startsWith(q);
                    if (starts1 && !starts2) return -1;
                    if (starts2 && !starts1) return 1;

                    // Priority 4: Word inside name starts with query
                    boolean w1 = n1.contains(" " + q) || t1.contains(" " + q);
                    boolean w2 = n2.contains(" " + q) || t2.contains(" " + q);
                    if (w1 && !w2) return -1;
                    if (w2 && !w1) return 1;

                    return n1.compareTo(n2);
                })
                .limit(40)
                .collect(Collectors.toList());

        listQuickProducts.getItems().setAll(filtered);
    }

    private void handleScanOrCodeInput() {
        String rawInput = txtBarcodeOrCode.getText().trim();
        if (rawInput.isEmpty()) return;

        boolean isBox = false;
        String input = rawInput;
        // Support typing e.g. "101b" or "101box" to bill a full box directly
        if (input.toLowerCase().endsWith("b") && input.length() > 1 && Character.isDigit(input.charAt(0))) {
            isBox = true;
            input = input.substring(0, input.length() - 1).trim();
        } else if (input.toLowerCase().endsWith("box") && input.length() > 3 && Character.isDigit(input.charAt(0))) {
            isBox = true;
            input = input.substring(0, input.length() - 3).trim();
        }

        // 1. Try finding by Barcode or Short Code (e.g. 101, 102)
        Optional<Product> prodOpt = productRepository.findByBarcode(input);

        // 2. If not found by exact barcode/code, check top live-filtered item
        if (prodOpt.isEmpty()) {
            if (!listQuickProducts.getItems().isEmpty()) {
                prodOpt = Optional.of(listQuickProducts.getItems().get(0));
            } else {
                List<Product> matches = productRepository.search(input);
                if (!matches.isEmpty()) {
                    prodOpt = Optional.of(matches.get(0));
                }
            }
        }

        if (prodOpt.isPresent()) {
            Product p = prodOpt.get();
            addProductToCart(p, 1, isBox);
            double rate = isBox ? p.getBoxSellingPrice() : p.getSellingRate();
            String unitLabel = isBox ? "Box" : "Piece";
            lblFeedbackStatus.setText("Added " + unitLabel + ": " + p.getName() + " | Price: " + FormatUtils.formatCurrency(rate) + " | Stock: " + p.getCurrentStock());
            txtBarcodeOrCode.clear();
        } else {
            lblFeedbackStatus.setText("Product not found for: " + rawInput);
            txtBarcodeOrCode.selectAll();
        }
    }

    private void addProductToCart(Product p, int qty) {
        addProductToCart(p, qty, false);
    }

    private void addProductToCart(Product p, int qty, boolean isBox) {
        String targetUnit = isBox ? "BOX" : "PCS";
        double targetRate = isBox ? p.getBoxSellingPrice() : p.getSellingRate();

        // If same product AND same unit is already in cart, increment quantity
        for (SaleItem item : cartItems) {
            if (item.getProductId() == p.getId() && targetUnit.equalsIgnoreCase(item.getUnit())) {
                item.setQty(item.getQty() + qty);
                calculateItemRow(item);
                tableCart.refresh();
                recalculateTotals();
                return;
            }
        }

        // Add new item row
        SaleItem item = new SaleItem();
        item.setProductId(p.getId());
        String displayName = p.getName();
        if (p.getNameTamil() != null && !p.getNameTamil().trim().isEmpty()) {
            displayName += " / " + p.getNameTamil();
        }
        item.setProductName(displayName);
        item.setHsn(p.getHsnCode() != null ? p.getHsnCode() : "2202");
        item.setBatchNo("DEFAULT");
        item.setQty(qty);
        item.setUnit(targetUnit);
        item.setRate(targetRate);
        item.setDiscount(0.0);
        item.setGstPercent(p.getGstPercent());

        calculateItemRow(item);
        cartItems.add(item);
        recalculateTotals();
    }

    private void calculateItemRow(SaleItem item) {
        double rate = item.getRate();
        int qty = item.getQty();
        double lineTotal = rate * qty;
        double disc = item.getDiscount();
        double net = Math.max(0, lineTotal - disc);

        double gstPct = item.getGstPercent();
        double taxable;
        double taxAmount;

        if (gstPct > 0) {
            taxable = net / (1.0 + (gstPct / 100.0));
            taxAmount = net - taxable;
        } else {
            taxable = net;
            taxAmount = 0.0;
        }

        item.setTaxableAmount(taxable);
        item.setCgst(taxAmount / 2.0);
        item.setSgst(taxAmount / 2.0);
        item.setIgst(0.0);
        item.setTotal(net);
    }

    private void recalculateTotals() {
        double grandTotal = 0.0;
        double taxable = 0.0;
        double tax = 0.0;
        int totalItems = 0;

        for (SaleItem item : cartItems) {
            grandTotal += item.getTotal();
            taxable += item.getTaxableAmount();
            tax += (item.getCgst() + item.getSgst());
            totalItems += item.getQty();
        }

        lblItemCount.setText("(" + totalItems + " items)");
        lblSubtotal.setText("Subtotal: " + FormatUtils.formatCurrency(taxable));
        lblGstTotal.setText("Tax / GST: " + FormatUtils.formatCurrency(tax));
        lblGrandTotal.setText(FormatUtils.formatCurrency(grandTotal));
    }

    private double calculateGrandTotalValue() {
        return cartItems.stream().mapToDouble(SaleItem::getTotal).sum();
    }

    // --------------------------------------------------------------------------
    // PAYMENT POPUP (Grand Total, Tender & Change Calculator)
    // --------------------------------------------------------------------------
    private void openPaymentDialog() {
        if (cartItems.isEmpty()) {
            AlertUtils.showWarning("Empty Cart", "Please scan or add products before making payment.");
            txtBarcodeOrCode.requestFocus();
            return;
        }

        double grandTotal = calculateGrandTotalValue();

        Stage payStage = new Stage();
        payStage.initModality(Modality.APPLICATION_MODAL);
        payStage.setTitle("Payment - " + txtInvoiceNo.getText());
        payStage.setResizable(false);

        VBox content = new VBox(16);
        content.setPadding(new Insets(20));
        content.setStyle("-fx-background-color: #FFFFFF;");

        VBox totalCard = new VBox(4);
        totalCard.setAlignment(Pos.CENTER);
        totalCard.setPadding(new Insets(14));
        totalCard.setStyle("-fx-background-color: #0F172A; -fx-background-radius: 8px;");

        Label lblTag = new Label("AMOUNT TO PAY");
        lblTag.setStyle("-fx-font-size: 11px; -fx-font-weight: 700; -fx-text-fill: #94A3B8;");

        Label lblAmt = new Label(FormatUtils.formatCurrency(grandTotal));
        lblAmt.setStyle("-fx-font-size: 32px; -fx-font-weight: 900; -fx-text-fill: #10B981;");

        totalCard.getChildren().addAll(lblTag, lblAmt);

        Label lblMethodTag = new Label("PAYMENT METHOD:");
        lblMethodTag.setStyle("-fx-font-size: 11px; -fx-font-weight: 700; -fx-text-fill: #475569;");

        ToggleGroup methodGroup = new ToggleGroup();
        ToggleButton btnCash = new ToggleButton("CASH");
        ToggleButton btnUpi = new ToggleButton("UPI / QR");
        ToggleButton btnCard = new ToggleButton("CARD");
        ToggleButton btnSplit = new ToggleButton("SPLIT");

        for (ToggleButton tb : List.of(btnCash, btnUpi, btnCard, btnSplit)) {
            tb.setToggleGroup(methodGroup);
            tb.setPrefHeight(40);
            tb.setMaxWidth(Double.MAX_VALUE);
            HBox.setHgrow(tb, Priority.ALWAYS);
            tb.setStyle("-fx-font-size: 13px; -fx-font-weight: 700; -fx-cursor: hand;");
        }
        btnCash.setSelected(true);

        HBox methodBox = new HBox(8, btnCash, btnUpi, btnCard, btnSplit);

        GridPane calcGrid = new GridPane();
        calcGrid.setHgap(12);
        calcGrid.setVgap(10);

        Label lblRecTag = new Label("Amount Received (Rs.):");
        lblRecTag.setStyle("-fx-font-weight: 600; -fx-text-fill: #334155;");

        TextField txtReceived = new TextField(String.format("%.2f", grandTotal));
        txtReceived.setStyle("-fx-font-size: 16px; -fx-font-weight: 700;");

        Label lblChangeTag = new Label("Balance / Change to Return:");
        lblChangeTag.setStyle("-fx-font-weight: 600; -fx-text-fill: #334155;");

        Label lblChange = new Label("Rs. 0.00");
        lblChange.setStyle("-fx-font-size: 18px; -fx-font-weight: 800; -fx-text-fill: #2563EB;");

        calcGrid.add(lblRecTag, 0, 0);
        calcGrid.add(txtReceived, 1, 0);
        calcGrid.add(lblChangeTag, 0, 1);
        calcGrid.add(lblChange, 1, 1);

        txtReceived.textProperty().addListener((obs, oldV, newV) -> {
            try {
                double rec = Double.parseDouble(newV.trim());
                double change = rec - grandTotal;
                if (change >= 0) {
                    lblChange.setText(FormatUtils.formatCurrency(change));
                    lblChange.setStyle("-fx-font-size: 18px; -fx-font-weight: 800; -fx-text-fill: #10B981;");
                } else {
                    lblChange.setText("Due: " + FormatUtils.formatCurrency(Math.abs(change)));
                    lblChange.setStyle("-fx-font-size: 18px; -fx-font-weight: 800; -fx-text-fill: #EF4444;");
                }
            } catch (Exception ex) {
                lblChange.setText("Rs. 0.00");
            }
        });

        HBox quickNotesBox = new HBox(8);
        quickNotesBox.setAlignment(Pos.CENTER_LEFT);
        for (double note : new double[]{grandTotal, Math.ceil(grandTotal / 50) * 50, Math.ceil(grandTotal / 100) * 100, 500, 1000}) {
            if (note >= grandTotal) {
                Button btnNote = new Button("Rs. " + (int) note);
                btnNote.getStyleClass().add("btn-subtle");
                btnNote.setStyle("-fx-font-size: 11px; -fx-padding: 3px 8px;");
                btnNote.setOnAction(e -> txtReceived.setText(String.format("%.2f", note)));
                quickNotesBox.getChildren().add(btnNote);
            }
        }

        HBox actionRow = new HBox(12);
        actionRow.setAlignment(Pos.CENTER_RIGHT);

        Button btnCancel = new Button("Cancel (Esc)");
        btnCancel.getStyleClass().add("btn-subtle");
        btnCancel.setOnAction(e -> payStage.close());

        Button btnComplete = new Button("COMPLETE BILL (Enter)");
        btnComplete.getStyleClass().add("btn-pay-hero");
        btnComplete.setOnAction(e -> {
            String selectedMethod = "CASH";
            if (btnUpi.isSelected()) selectedMethod = "UPI";
            else if (btnCard.isSelected()) selectedMethod = "CARD";
            else if (btnSplit.isSelected()) selectedMethod = "SPLIT";

            double paid = grandTotal;
            try {
                paid = Double.parseDouble(txtReceived.getText().trim());
            } catch (Exception ignored) {}

            boolean success = executeFinalizeBill(selectedMethod, paid, grandTotal);
            if (success) {
                payStage.close();
                cartItems.clear();
                recalculateTotals();
                initDefaults();
                txtBarcodeOrCode.requestFocus();
            }
        });

        actionRow.getChildren().addAll(btnCancel, btnComplete);

        content.getChildren().addAll(totalCard, lblMethodTag, methodBox, calcGrid, quickNotesBox, actionRow);

        Scene scene = new Scene(content, 480, 420);
        try {
            scene.getStylesheets().add(getClass().getResource("/css/styles.css").toExternalForm());
        } catch (Exception ignored) {}

        scene.setOnKeyPressed(e -> {
            if (e.getCode() == KeyCode.ESCAPE) {
                payStage.close();
            } else if (e.getCode() == KeyCode.ENTER) {
                btnComplete.fire();
            }
        });

        payStage.setScene(scene);
        Platform.runLater(txtReceived::requestFocus);
        payStage.showAndWait();
    }

    private boolean executeFinalizeBill(String paymentType, double paidAmount, double grandTotal) {
        try {
            // Find or Auto-create customer from entered Name and Mobile
            String cName = (txtCustomerName != null && !txtCustomerName.getText().trim().isEmpty())
                    ? txtCustomerName.getText().trim()
                    : "Walk-in Customer";
            String cMobile = (txtCustomerMobile != null) ? txtCustomerMobile.getText().trim() : "";

            Customer resolvedCustomer = customerRepository.findOrCreateByMobileAndName(cMobile, cName);

            Sale sale = new Sale();
            sale.setInvoiceNo(txtInvoiceNo.getText());
            sale.setInvoiceDate(LocalDate.now().format(DateTimeFormatter.ISO_DATE));
            sale.setCustomerId(resolvedCustomer != null ? resolvedCustomer.getId() : 1);
            sale.setCustomerName(cName);
            sale.setPaymentType(paymentType);

            double taxable = cartItems.stream().mapToDouble(SaleItem::getTaxableAmount).sum();
            double cgst = cartItems.stream().mapToDouble(SaleItem::getCgst).sum();
            double sgst = cartItems.stream().mapToDouble(SaleItem::getSgst).sum();

            sale.setSubtotal(taxable);
            sale.setDiscount(0.0);
            sale.setCgst(cgst);
            sale.setSgst(sgst);
            sale.setIgst(0.0);
            sale.setRoundOff(0.0);
            sale.setGrandTotal(grandTotal);
            sale.setPaidAmount(paidAmount);
            sale.setBalanceAmount(Math.max(0, grandTotal - paidAmount));
            sale.setStatus(sale.getBalanceAmount() <= 0.01 ? "PAID" : "PARTIAL");
            sale.setCreatedBy(AuthenticationService.getCurrentUser() != null ? AuthenticationService.getCurrentUser().getUsername() : "cashier");
            sale.setItems(new ArrayList<>(cartItems));

            boolean ok;
            if (isEditMode && editingSale != null) {
                sale.setId(editingSale.getId());
                ok = salesRepository.updateSaleInTransaction(sale);
            } else {
                ok = salesRepository.saveSaleInTransaction(sale);
            }

            if (ok) {
                AlertUtils.showSuccess("Bill Completed", "Invoice " + sale.getInvoiceNo() + " saved! Preparing next bill...");
                return true;
            } else {
                AlertUtils.showError("Save Failed", "Could not complete invoice: " + salesRepository.getLastErrorMessage());
                return false;
            }
        } catch (Exception ex) {
            AlertUtils.showError("Error", "Error finalizing bill: " + ex.getMessage());
            return false;
        }
    }

    private void promptChangeCustomer() {
        List<Customer> allCustomers = customerRepository.findAll();
        ChoiceDialog<Customer> dialog = new ChoiceDialog<>(currentCustomer, allCustomers);
        dialog.setTitle("Select Customer");
        dialog.setHeaderText("Choose Customer for this Invoice");
        dialog.setContentText("Customer:");
        dialog.showAndWait().ifPresent(c -> {
            this.currentCustomer = c;
            if (txtCustomerName != null) txtCustomerName.setText(c.getName());
            if (txtCustomerMobile != null) txtCustomerMobile.setText(c.getMobile() != null ? c.getMobile() : "");
            txtBarcodeOrCode.requestFocus();
        });
    }

    private void handleKeyboardShortcuts(KeyEvent event) {
        if (event.getCode() == KeyCode.F5) {
            openPaymentDialog();
            event.consume();
        } else if (event.getCode() == KeyCode.F2) {
            if (txtProductSearch != null) txtProductSearch.requestFocus();
            event.consume();
        } else if (event.getCode() == KeyCode.F1) {
            if (txtBarcodeOrCode != null) txtBarcodeOrCode.requestFocus();
            event.consume();
        }
    }
}
