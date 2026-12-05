package com.cooldrinks.erp.ui.views;

import com.cooldrinks.erp.model.*;
import com.cooldrinks.erp.repository.*;
import com.cooldrinks.erp.service.AuthenticationService;
import com.cooldrinks.erp.service.PrintService;
import com.cooldrinks.erp.service.LoyaltyService;
import com.cooldrinks.erp.service.ReceiptPrinter;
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
    private Label lblPointsBadge;
    private com.cooldrinks.erp.ui.components.CustomerSuggest mobileSuggest;
    private com.cooldrinks.erp.ui.components.CustomerSuggest nameSuggest;
    /** Name filled in from a saved customer (cleared again if the mobile number changes). */
    private String autoFilledName;
    private String lastInvoiceNo;

    private String selectedCategory = "ALL";
    private boolean isWholesaleMode = false;
    /** Points line under the cart: available points and what this bill earns. */
    private Label lblPointsLine;
    /** Money handed over in the payment window (-1 = not given). */
    private double pendingCashReceived = -1;
    private ToggleButton btnRetailMode;
    private ToggleButton btnWholesaleMode;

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

        // Product search gets ~46% of the width so English + Tamil names are readable
        leftSection.prefWidthProperty().bind(centerBox.widthProperty().multiply(0.50));
        leftSection.setMinWidth(420);
        HBox.setHgrow(rightSection, Priority.ALWAYS);

        centerBox.getChildren().addAll(leftSection, rightSection);
        root.setCenter(centerBox);

        initDefaults();

        // Keyboard shortcuts (F1/F2/F5/F9) - active only while this billing screen is shown
        com.cooldrinks.erp.ui.components.ScreenShortcuts.whileShowing(root, this::handleKeyboardShortcuts);

        // Route USB barcode scanner input cleanly to txtBarcodeOrCode even if focus drifted to a button/table
        root.addEventFilter(KeyEvent.KEY_TYPED, event -> {
            if (txtBarcodeOrCode == null || event.isControlDown() || event.isAltDown() || event.isMetaDown() || event.isShortcutDown()) {
                return;
            }
            if (root.getScene() != null && root.getScene().getFocusOwner() instanceof TextInputControl) {
                return;
            }
            String ch = event.getCharacter();
            if (ch != null && !ch.isEmpty() && Character.isLetterOrDigit(ch.charAt(0))) {
                txtBarcodeOrCode.requestFocus();
                txtBarcodeOrCode.appendText(ch);
                txtBarcodeOrCode.positionCaret(txtBarcodeOrCode.getLength());
                event.consume();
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

        javafx.scene.image.ImageView cornerLogo = com.cooldrinks.erp.config.AppConfig.createLogoView(
                settingsRepository.getCompanySettings().getLogoPath(), 34, 34);

        Label lblInvTag = new Label("Bill No:");
        lblInvTag.setStyle("-fx-font-weight: 700; -fx-text-fill: #64748B; -fx-font-size: 11px;");

        txtInvoiceNo = new TextField();
        txtInvoiceNo.setEditable(false);
        txtInvoiceNo.setPrefWidth(160);
        txtInvoiceNo.setStyle("-fx-font-weight: 700; -fx-background-color: #F8FAFC; -fx-text-fill: #0F172A; -fx-font-size: 12px;");

        Label lblCustTag = new Label("Name:");
        lblCustTag.setStyle("-fx-font-weight: 700; -fx-text-fill: #64748B; -fx-font-size: 11px; -fx-padding: 0 0 0 8px;");

        // Customer Name Input
        txtCustomerName = new TextField();
        txtCustomerName.setPromptText("Customer name (optional)");
        txtCustomerName.setPrefWidth(175);
        txtCustomerName.setStyle("-fx-font-size: 12px; -fx-font-weight: 600;");

        Label lblMobTag = new Label("Mobile:");
        lblMobTag.setStyle("-fx-font-weight: 700; -fx-text-fill: #64748B; -fx-font-size: 11px;");

        // Customer Mobile Input with auto-lookup on enter or when 10 digits typed
        txtCustomerMobile = new TextField();
        txtCustomerMobile.setPromptText("10-digit Mobile No");
        // Digits only, max 10
        txtCustomerMobile.setTextFormatter(new TextFormatter<String>(change ->
                change.getControlNewText().matches("\\d{0,10}") ? change : null));
        txtCustomerMobile.setPrefWidth(160);
        txtCustomerMobile.setStyle("-fx-font-size: 12px;");
        txtCustomerMobile.textProperty().addListener((obs, oldV, newV) -> {
            if (newV != null && newV.trim().length() == 10) {
                txtCustomerMobile.getStyleClass().remove("input-error");
                lookupCustomerByMobile(newV.trim());
            } else {
                // Number changed: forget the customer found for the old number (and the name we filled in).
                clearLinkedCustomer();
                showPointsBadge(null);
            }
        });

        lblPointsBadge = new Label();
        lblPointsBadge.getStyleClass().add("points-badge");
        lblPointsBadge.setVisible(false);
        lblPointsBadge.setManaged(false);
        txtCustomerMobile.setOnKeyPressed(e -> {
            if (e.getCode() == KeyCode.ENTER) {
                lookupCustomerByMobile(txtCustomerMobile.getText().trim());
                if (txtBarcodeOrCode != null) {
                    txtBarcodeOrCode.requestFocus();
                }
            }
        });

        // Customer suggestions while typing: digits in Mobile, letters in Name.
        mobileSuggest = new com.cooldrinks.erp.ui.components.CustomerSuggest(txtCustomerMobile, com.cooldrinks.erp.ui.components.CustomerSuggest.Mode.MOBILE,
                customerRepository::findAll, this::pickCustomer);
        nameSuggest = new com.cooldrinks.erp.ui.components.CustomerSuggest(txtCustomerName, com.cooldrinks.erp.ui.components.CustomerSuggest.Mode.NAME,
                customerRepository::findAll, this::pickCustomer);
        txtCustomerMobile.setTooltip(new Tooltip("Type the mobile number - matching customers are shown as you type"));
        txtCustomerName.setTooltip(new Tooltip("Optional. Type a name to find a saved customer"));

        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);

        Button btnClearCart = new Button("Clear");
        btnClearCart.setTooltip(new Tooltip("Remove all items from this bill"));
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

        Button btnPrintLast = new Button("🖨 Last Bill (F9)");
        btnPrintLast.setTooltip(new Tooltip("Print the receipt of the last bill again"));
        btnPrintLast.getStyleClass().add("btn-subtle");
        btnPrintLast.setOnAction(e -> reprintLastBill());

        Button btnBillPdf = new Button("📄 Bill PDF");
        btnBillPdf.setTooltip(new Tooltip("Generate & view the last bill as a PDF (no printer needed)"));
        btnBillPdf.setStyle("-fx-background-color: #ECFDF5; -fx-text-fill: #059669; -fx-border-color: #A7F3D0; -fx-font-weight: 700;");
        btnBillPdf.setOnAction(e -> openLastBillPdf());

        Button btnSalesHistory = new Button("History");
        btnSalesHistory.setTooltip(new Tooltip("Open all old bills"));
        btnSalesHistory.getStyleClass().add("btn-subtle");
        btnSalesHistory.setOnAction(e -> mainLayout.loadSalesListView());

        if (cornerLogo != null) bar.getChildren().add(cornerLogo);
        bar.getChildren().addAll(lblInvTag, txtInvoiceNo, lblCustTag, txtCustomerName, lblMobTag, txtCustomerMobile, lblPointsBadge, spacer, btnClearCart, btnPrintLast, btnBillPdf, btnSalesHistory);
        // Labels and buttons keep their full text; only the text boxes shrink on small screens.
        for (javafx.scene.Node n : bar.getChildren()) {
            if (n instanceof Labeled l) l.setMinWidth(Region.USE_PREF_SIZE);
        }
        txtInvoiceNo.setMinWidth(150);
        txtCustomerName.setMinWidth(120);
        txtCustomerMobile.setMinWidth(150);
        return bar;
    }

    private void lookupCustomerByMobile(String mob) {
        if (mob == null || mob.trim().isEmpty()) return;
        List<Customer> match = customerRepository.search(mob);
        for (Customer c : match) {
            if (mob.equals(c.getMobile()) && !"WALK-IN".equalsIgnoreCase(c.getCode())) {
                this.currentCustomer = c;
                autoFilledName = c.getName();
                if (nameSuggest != null) nameSuggest.setTextQuietly(c.getName()); else txtCustomerName.setText(c.getName());
                if (lblFeedbackStatus != null) {
                    lblFeedbackStatus.setText("Existing Customer: " + c.getName() + " (" + c.getMobile() + ")");
                }
                showPointsBadge(c);
                return;
            }
        }
        // Not saved yet: a new customer. Remove a name left over from a previous number.
        clearLinkedCustomer();
        if (com.cooldrinks.erp.utils.MobileUtils.isValid(mob)) {
            showNewCustomerBadge();
        } else {
            showPointsBadge(null);
        }
    }

    /** A customer was picked from the suggestions under Mobile or Name. */
    private void pickCustomer(Customer c) {
        if (c == null) return;
        if (mobileSuggest != null) mobileSuggest.setTextQuietly(c.getMobile()); else txtCustomerMobile.setText(c.getMobile());
        lookupCustomerByMobile(c.getMobile());
        if (txtBarcodeOrCode != null) Platform.runLater(txtBarcodeOrCode::requestFocus);
    }

    /** Forgets the customer found by mobile number, and clears the name if we filled it in. */
    private void clearLinkedCustomer() {
        if (autoFilledName != null && txtCustomerName != null && autoFilledName.equals(txtCustomerName.getText())) {
            if (nameSuggest != null) nameSuggest.setTextQuietly(""); else txtCustomerName.setText("");
        }
        autoFilledName = null;
        if (currentCustomer == null || !"WALK-IN".equalsIgnoreCase(currentCustomer.getCode())) {
            currentCustomer = customerRepository.getOrCreateWalkInCustomer();
        }
    }

    /** Shows the customer's loyalty points next to the mobile number (hidden for walk-in / unknown). */
    private void showPointsBadge(Customer c) {
        if (lblPointsBadge == null) return;
        LoyaltyService.Rules rules = LoyaltyService.loadRules();
        boolean show = c != null && rules.enabled && !"WALK-IN".equalsIgnoreCase(c.getCode());
        lblPointsBadge.getStyleClass().remove("points-badge-new");
        if (show) {
            int pts = LoyaltyService.getBalance(c.getId());
            lblPointsBadge.setText("⭐ " + pts + " pts");
            lblPointsBadge.setTooltip(new Tooltip("Worth " + FormatUtils.formatCurrency(pts * rules.pointValue)
                    + (pts >= rules.minRedeem ? " - can be used on this bill" : " - needs " + rules.minRedeem + " to use")));
        }
        lblPointsBadge.setVisible(show);
        lblPointsBadge.setManaged(show);
        updatePointsLine();
    }

    /** Shows "New customer" next to a valid mobile number that is not saved yet. */
    private void showNewCustomerBadge() {
        if (lblPointsBadge == null) return;
        lblPointsBadge.setText("New customer");
        lblPointsBadge.setTooltip(new Tooltip("This number is not saved yet. The customer is added when the bill is completed."));
        if (!lblPointsBadge.getStyleClass().contains("points-badge-new")) lblPointsBadge.getStyleClass().add("points-badge-new");
        lblPointsBadge.setVisible(true);
        lblPointsBadge.setManaged(true);
        updatePointsLine();
    }

    private VBox createLeftScanSection() {
        VBox box = new VBox(10);
        box.setPadding(new Insets(12));
        box.setStyle("-fx-background-color: #FFFFFF; -fx-background-radius: 8px; -fx-border-color: #E2E8F0; -fx-border-radius: 8px;");

        Label lblScanHeader = new Label("SEARCH ITEM / SCAN BARCODE / TYPE CODE");
        lblScanHeader.setStyle("-fx-font-size: 12px; -fx-font-weight: 700; -fx-text-fill: #475569;");

        // 1. Single All-in-One Smart Live Search & Barcode Input
        txtBarcodeOrCode = new TextField();
        txtBarcodeOrCode.setPromptText("Type name / Tamil / tag (e.g. 'arisi', 'paal'), code (101), 101b for box, or scan barcode");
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
        listQuickProducts.getStyleClass().add("no-hscroll");
        listQuickProducts.setCellFactory(param -> new ListCell<>() {
            @Override
            protected void updateItem(Product item, boolean empty) {
                super.updateItem(item, empty);
                if (empty || item == null) {
                    setText(null);
                    setGraphic(null);
                } else {
                    HBox row = com.cooldrinks.erp.ui.components.ProductCell.build(item, true, isWholesaleMode);
                    // Fit the row to the list width so prices and buttons stay visible
                    row.prefWidthProperty().bind(listQuickProducts.widthProperty().subtract(32));
                    row.setMaxWidth(Region.USE_PREF_SIZE);

                    VBox actions = new VBox(3);
                    actions.setAlignment(Pos.CENTER);

                    boolean showWsBtn = isWholesaleMode && item.getWholesaleRate() > 0;
                    Button btnAddPiece = new Button(showWsBtn ? "+ WS" : "+ Pc");
                    btnAddPiece.getStyleClass().addAll("btn-subtle", showWsBtn ? "btn-add-ws" : "btn-add-piece");
                    btnAddPiece.setOnAction(ev -> {
                        addProductToCart(item, 1, false);
                        txtBarcodeOrCode.clear();
                        txtBarcodeOrCode.requestFocus();
                    });
                    actions.getChildren().add(btnAddPiece);

                    if (item.getPackSize() > 1 && item.getBoxSellingPrice() > 0) {
                        Button btnAddBox = new Button("+ Box");
                        btnAddBox.getStyleClass().addAll("btn-subtle", "btn-add-box");
                        btnAddBox.setTooltip(new Tooltip("Add 1 Box (" + item.getPackSize() + " pcs) @ " + FormatUtils.formatCurrency(item.getBoxSellingPrice())));
                        btnAddBox.setOnAction(ev -> {
                            addProductToCart(item, 1, true);
                            txtBarcodeOrCode.clear();
                            txtBarcodeOrCode.requestFocus();
                        });
                        actions.getChildren().add(btnAddBox);
                    }

                    actions.setMinWidth(Region.USE_PREF_SIZE);
                    row.getChildren().add(actions);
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
        lblFeedbackStatus.getStyleClass().add("status-line");
        lblFeedbackStatus.setWrapText(true);
        lblFeedbackStatus.setMaxWidth(Double.MAX_VALUE);

        box.getChildren().addAll(lblScanHeader, txtBarcodeOrCode, categoryPillsBar, listQuickProducts, lblFeedbackStatus);
        return box;
    }

    private void buildCategoryPills() {
        categoryPillsBar.getChildren().clear();

        List<String> categories = new ArrayList<>();
        categories.add("ALL");
        categories.addAll(categoryRepository.findAllNames());
        if (!"ALL".equals(selectedCategory) && categories.stream().noneMatch(c -> c.equalsIgnoreCase(selectedCategory))) {
            selectedCategory = "ALL";
        }

        for (String cat : categories) {
            Button btnPill = new Button(cat);
            btnPill.setStyle(cat.equals(selectedCategory)
                    ? "-fx-background-color: #2563EB; -fx-text-fill: white; -fx-font-weight: bold; -fx-font-size: 11px; -fx-padding: 3px 8px; -fx-background-radius: 12px;"
                    : "-fx-background-color: #F1F5F9; -fx-text-fill: #475569; -fx-font-size: 11px; -fx-padding: 3px 8px; -fx-background-radius: 12px; -fx-cursor: hand;");

            btnPill.setOnAction(e -> {
                selectedCategory = cat;
                buildCategoryPills();
                filterQuickProducts(txtBarcodeOrCode.getText());
                if (txtBarcodeOrCode != null) txtBarcodeOrCode.requestFocus();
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
        lblCartTitle.setMinWidth(Region.USE_PREF_SIZE);

        lblItemCount = new Label("(0 items)");
        lblItemCount.setStyle("-fx-font-size: 12px; -fx-text-fill: #64748B;");
        lblItemCount.setMinWidth(Region.USE_PREF_SIZE);

        ToggleGroup priceModeGroup = new ToggleGroup();
        btnRetailMode = new ToggleButton("Retail");
        btnWholesaleMode = new ToggleButton("Wholesale");
        btnRetailMode.setToggleGroup(priceModeGroup);
        btnWholesaleMode.setToggleGroup(priceModeGroup);
        btnRetailMode.setSelected(true);
        btnRetailMode.setMinWidth(Region.USE_PREF_SIZE);
        btnWholesaleMode.setMinWidth(Region.USE_PREF_SIZE);
        btnRetailMode.setTooltip(new Tooltip("Standard Retail price (F4)"));
        btnWholesaleMode.setTooltip(new Tooltip("Switch to Wholesale price (F4)"));
        btnRetailMode.getStyleClass().addAll("price-mode-btn", "price-mode-retail");
        btnWholesaleMode.getStyleClass().addAll("price-mode-btn", "price-mode-ws");

        priceModeGroup.selectedToggleProperty().addListener((obs, oldT, newT) -> {
            if (newT == null) {
                if (oldT != null) oldT.setSelected(true);
                return;
            }
            applyPriceMode(newT == btnWholesaleMode);
        });

        HBox priceModeSwitch = new HBox(4, btnRetailMode, btnWholesaleMode);
        priceModeSwitch.setAlignment(Pos.CENTER);
        priceModeSwitch.setMinWidth(Region.USE_PREF_SIZE);
        priceModeSwitch.setStyle("-fx-background-color: #F1F5F9; -fx-padding: 3px; -fx-background-radius: 8px; -fx-border-color: #E2E8F0; -fx-border-radius: 8px;");

        Region sp = new Region();
        HBox.setHgrow(sp, Priority.ALWAYS);

        Label lblHelp = new Label("F2: Search  |  F4: Wholesale  |  F5: Pay");
        lblHelp.setStyle("-fx-font-size: 11px; -fx-text-fill: #94A3B8;");

        tblHeader.getChildren().addAll(lblCartTitle, lblItemCount, priceModeSwitch, sp, lblHelp);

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
        // English name on the first line, Tamil name below (both readable)
        colName.setCellFactory(param -> new TableCell<>() {
            @Override
            protected void updateItem(String val, boolean empty) {
                super.updateItem(val, empty);
                setText(null);
                if (empty || val == null) {
                    setGraphic(null);
                    return;
                }
                int slash = val.indexOf(" / ");
                Label en = new Label(slash > 0 ? val.substring(0, slash) : val);
                en.getStyleClass().add("cart-name");
                VBox v = new VBox(0, en);
                if (slash > 0) {
                    Label ta = new Label(val.substring(slash + 3));
                    ta.getStyleClass().add("cart-name-tamil");
                    v.getChildren().add(ta);
                }
                v.setMinWidth(0);
                setGraphic(v);
            }
        });

        TableColumn<SaleItem, Void> colUnit = new TableColumn<>("Unit");
        colUnit.setPrefWidth(82);
        colUnit.setMinWidth(74);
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
                        String curUnit = item.getUnit() != null ? item.getUnit().toUpperCase() : "PCS";
                        boolean hasWs = prod.getWholesaleRate() > 0;
                        boolean hasBox = prod.getPackSize() > 1 && prod.getBoxSellingPrice() > 0;

                        if ("PCS".equals(curUnit)) {
                            if (hasWs) {
                                item.setUnit("WS");
                                item.setRate(prod.getWholesaleRate());
                            } else if (hasBox) {
                                item.setUnit("BOX");
                                item.setRate(prod.getBoxSellingPrice());
                            } else {
                                setStatus("No wholesale or box rate set for " + prod.getName() + ". Set them in Products.", false);
                                return;
                            }
                        } else if ("WS".equals(curUnit)) {
                            if (hasBox) {
                                item.setUnit("BOX");
                                item.setRate(prod.getBoxSellingPrice());
                            } else {
                                item.setUnit("PCS");
                                item.setRate(prod.getSellingRate());
                            }
                        } else {
                            item.setUnit("PCS");
                            item.setRate(prod.getSellingRate());
                        }
                        item.setMrp(mrpFor(prod, "BOX".equalsIgnoreCase(item.getUnit())));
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
                    String u = itm.getUnit() != null ? itm.getUnit().toUpperCase() : "PCS";
                    int pack = packSizeFor(itm.getProductId());
                    btnToggle.setTooltip(new Tooltip("Click to switch between Retail (Pc), Wholesale (WS), and Box (" + pack + " pcs)"));
                    if ("BOX".equals(u)) {
                        btnToggle.setText(pack > 1 ? "Box(" + pack + ")" : "Box");
                        btnToggle.setStyle("-fx-background-color: #EFF6FF; -fx-text-fill: #2563EB; -fx-border-color: #BFDBFE; -fx-border-radius: 4px; -fx-font-size: 11px; -fx-font-weight: 700;");
                    } else if ("WS".equals(u)) {
                        btnToggle.setText("WS");
                        btnToggle.setStyle("-fx-background-color: #FEF3C7; -fx-text-fill: #B45309; -fx-border-color: #FCD34D; -fx-border-radius: 4px; -fx-font-size: 11px; -fx-font-weight: 700;");
                    } else {
                        btnToggle.setText("Pc");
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
        // Fit all columns in the visible width (Total must never be cut off on small screens)
        tableCart.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_ALL_COLUMNS);
        colIndex.setMaxWidth(40);
        colAction.setMaxWidth(50);
        colTotal.setMinWidth(90);
        colQty.setMinWidth(110);

        // Bottom Grand Total & Pay Hero Section
        HBox payHeroBox = new HBox(18);
        payHeroBox.setAlignment(Pos.CENTER_RIGHT);
        payHeroBox.setPadding(new Insets(12, 16, 12, 16));
        payHeroBox.setStyle("-fx-background-color: #FFFFFF; -fx-background-radius: 10px; -fx-border-color: #E2E8F0; -fx-border-radius: 10px;");

        VBox summaryBox = new VBox(2);
        lblSubtotal = new Label("Subtotal: Rs. 0.00");
        lblSubtotal.setStyle("-fx-font-size: 11.5px; -fx-text-fill: #334155; -fx-font-weight: 600;");

        lblGstTotal = new Label("Tax / GST: Rs. 0.00");
        lblGstTotal.setStyle("-fx-font-size: 11.5px; -fx-text-fill: #64748B;");

        lblPointsLine = new Label();
        lblPointsLine.getStyleClass().add("bill-points-line");
        lblPointsLine.setWrapText(true);
        lblPointsLine.setMinWidth(0);
        summaryBox.getChildren().addAll(lblSubtotal, lblGstTotal, lblPointsLine);

        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);

        VBox totalDisplay = new VBox(0);
        totalDisplay.setAlignment(Pos.CENTER_RIGHT);

        Label lblTotalTag = new Label("GRAND TOTAL");
        lblTotalTag.setStyle("-fx-font-size: 11px; -fx-font-weight: 700; -fx-text-fill: #64748B; -fx-letter-spacing: 0.5px;");

        lblGrandTotal = new Label("Rs. 0.00");
        lblGrandTotal.setStyle("-fx-font-size: 30px; -fx-font-weight: 900; -fx-text-fill: #059669;");

        totalDisplay.getChildren().addAll(lblTotalTag, lblGrandTotal);

        Button btnPay = new Button("PAY NOW (F5)");
        btnPay.getStyleClass().add("btn-pay-hero");
        btnPay.setOnAction(e -> openPaymentDialog());

        payHeroBox.getChildren().addAll(summaryBox, spacer, totalDisplay, btnPay);
        // Total and Pay button always fully visible; the small summary text wraps instead.
        btnPay.setMinWidth(Region.USE_PREF_SIZE);
        totalDisplay.setMinWidth(Region.USE_PREF_SIZE);
        lblGrandTotal.setMinWidth(Region.USE_PREF_SIZE);
        lblTotalTag.setMinWidth(Region.USE_PREF_SIZE);
        summaryBox.setMinWidth(0);
        HBox.setHgrow(summaryBox, Priority.SOMETIMES);

        box.getChildren().addAll(tblHeader, tableCart, payHeroBox);
        return box;
    }

    private void initDefaults() {
        currentCustomer = customerRepository.getOrCreateWalkInCustomer();
        autoFilledName = null;
        // New bill starts with an empty name and mobile (the mobile number is asked for every bill).
        if (txtCustomerName != null) {
            if (nameSuggest != null) nameSuggest.setTextQuietly(""); else txtCustomerName.setText("");
        }
        if (txtCustomerMobile != null) {
            if (mobileSuggest != null) mobileSuggest.setTextQuietly(""); else txtCustomerMobile.setText("");
        }
        showPointsBadge(null);

        txtInvoiceNo.setText(settingsRepository.generateNextInvoiceNumber());

        reloadProductCache();
        filterQuickProducts("");

        isWholesaleMode = false;
        if (btnRetailMode != null) btnRetailMode.setSelected(true);
        if (listQuickProducts != null) listQuickProducts.refresh();

        if (isEditMode && editingSale != null) {
            txtInvoiceNo.setText(editingSale.getInvoiceNo());
            if (editingSale.getCustomerName() != null && txtCustomerName != null) {
                txtCustomerName.setText(editingSale.getCustomerName());
            }
            // Keep the bill on the same customer: fill in their mobile number too.
            customerRepository.findById(editingSale.getCustomerId()).ifPresent(c -> {
                currentCustomer = c;
                if (txtCustomerMobile != null && c.getMobile() != null && !"WALK-IN".equalsIgnoreCase(c.getCode())) {
                    txtCustomerMobile.setText(c.getMobile());
                }
                if (txtCustomerName != null) txtCustomerName.setText(c.getName());
            });
            if (editingSale.getItems() != null) {
                cartItems.setAll(editingSale.getItems());
                boolean hasWs = cartItems.stream().anyMatch(i -> "WS".equalsIgnoreCase(i.getUnit()));
                boolean hasPcs = cartItems.stream().anyMatch(i -> "PCS".equalsIgnoreCase(i.getUnit()));
                if (hasWs && !hasPcs && btnWholesaleMode != null) {
                    isWholesaleMode = true;
                    btnWholesaleMode.setSelected(true);
                    if (listQuickProducts != null) listQuickProducts.refresh();
                }
                recalculateTotals();
            }
        }
    }

    private List<Product> productCache = new ArrayList<>();

    /** Reload products from the database (after a sale, stock and prices may have changed). */
    private void reloadProductCache() {
        productCache = productRepository.findAll();
    }

    private int packSizeFor(int productId) {
        for (Product p : productCache) {
            if (p.getId() == productId) {
                return p.getPackSize() > 0 ? p.getPackSize() : 1;
            }
        }
        return productRepository.findById(productId)
                .map(p -> p.getPackSize() > 0 ? p.getPackSize() : 1)
                .orElse(1);
    }

    private void filterQuickProducts(String query) {
        if (productCache.isEmpty()) reloadProductCache();
        String q = query != null ? query.trim() : "";

        // Category filter first, then the shared ranking used by every product search
        // (code, barcode, English name, Tamil name, brand, search tags).
        List<Product> inCategory = productCache.stream()
                .filter(p -> "ALL".equals(selectedCategory)
                        || (p.getCategoryName() != null && p.getCategoryName().equalsIgnoreCase(selectedCategory)))
                .collect(Collectors.toList());

        List<Product> filtered = ProductRepository.rank(inCategory, q, 40);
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
            if (isBox && (p.getPackSize() <= 1 || p.getBoxSellingPrice() <= 0)) {
                addProductToCart(p, 1, true); // falls back to piece and shows the reason
                txtBarcodeOrCode.clear();
                return;
            }
            addProductToCartInternal(p, 1, isBox);
            boolean useWs = !isBox && isWholesaleMode && p.getWholesaleRate() > 0;
            double rate = isBox ? p.getBoxSellingPrice() : (useWs ? p.getWholesaleRate() : p.getSellingRate());
            String unitLabel = isBox ? "Box" : (useWs ? "Wholesale" : "Piece");
            if (!warnIfOverStock(p)) {
                String note = (!isBox && isWholesaleMode && p.getWholesaleRate() <= 0) ? " (No wholesale rate set - used retail)" : "";
                setStatus("Added " + unitLabel + ": " + p.getName() + "  |  " + FormatUtils.formatCurrency(rate) + "  |  Stock: " + p.getCurrentStock() + note, true);
            }
            txtBarcodeOrCode.clear();
        } else {
            setStatus("❌ Product not found for: " + rawInput + "  -  try the name, Tamil name or a tag", false);
            txtBarcodeOrCode.selectAll();
        }
    }

    private void addProductToCart(Product p, int qty) {
        addProductToCart(p, qty, false);
    }

    private void addProductToCart(Product p, int qty, boolean isBox) {
        addProductToCartInternal(p, qty, isBox);
        warnIfOverStock(p);
    }

    /** Pieces of this product already in the cart (boxes counted as pack size). */
    private int piecesInCart(Product p) {
        int pcs = 0;
        for (SaleItem it : cartItems) {
            if (it.getProductId() == p.getId()) {
                pcs += "BOX".equalsIgnoreCase(it.getUnit()) ? it.getQty() * Math.max(1, p.getPackSize()) : it.getQty();
            }
        }
        return pcs;
    }

    /** Selling more than the stock is allowed (stock records can lag), but the cashier is told. */
    private boolean warnIfOverStock(Product p) {
        int inCart = piecesInCart(p);
        if (inCart > p.getCurrentStock()) {
            setStatus("⚠ " + p.getName() + ": only " + Math.max(0, p.getCurrentStock()) + " in stock, bill has " + inCart
                    + ". Please check the shelf / update stock.", false);
            return true;
        }
        return false;
    }

    private void addProductToCartInternal(Product p, int qty, boolean isBox) {
        if (isBox && (p.getPackSize() <= 1 || p.getBoxSellingPrice() <= 0)) {
            // No box rate configured: never bill a box at Rs.0, fall back to a single piece.
            isBox = false;
            if (lblFeedbackStatus != null) {
                lblFeedbackStatus.setText("No box rate set for " + p.getName() + " - added as piece. Set pack size & box rate in Products.");
            }
        }
        boolean useWholesale = !isBox && isWholesaleMode && p.getWholesaleRate() > 0;
        String targetUnit = isBox ? "BOX" : (useWholesale ? "WS" : "PCS");
        double targetRate = isBox ? p.getBoxSellingPrice() : (useWholesale ? p.getWholesaleRate() : p.getSellingRate());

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
        item.setProductNameTamil(p.getNameTamil());
        item.setHsn(p.getHsnCode() != null ? p.getHsnCode() : "2202");
        item.setBatchNo("DEFAULT");
        item.setQty(qty);
        item.setUnit(targetUnit);
        item.setRate(targetRate);
        item.setMrp(mrpFor(p, isBox));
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
        updatePointsLine();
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
        if (!checkMobileForBill()) return;

        final double grandTotal = calculateGrandTotalValue();

        // ---- Loyalty points for this customer (only for customers with a mobile number) ----
        LoyaltyService.Rules rules = LoyaltyService.loadRules();
        Customer pointsCustomer = findPointsCustomer();
        int balance = pointsCustomer != null ? LoyaltyService.getBalance(pointsCustomer.getId()) : 0;
        if (isEditMode && editingSale != null && pointsCustomer != null && editingSale.getCustomerId() == pointsCustomer.getId()) {
            // Editing: the old bill's points are given back before the new ones are applied.
            balance += editingSale.getPointsRedeemed() - editingSale.getPointsEarned();
        }
        final int availablePoints = Math.max(0, balance);
        final int maxUse = LoyaltyService.maxRedeemable(availablePoints, grandTotal, rules);
        final int[] pointsUsed = {0};

        Stage payStage = new Stage();
        payStage.initModality(Modality.APPLICATION_MODAL);
        payStage.setTitle("Payment - " + txtInvoiceNo.getText());
        payStage.setResizable(false);

        VBox content = new VBox(14);
        content.setPadding(new Insets(20));
        content.getStyleClass().add("dialog-body");

        VBox totalCard = new VBox(4);
        totalCard.setAlignment(Pos.CENTER);
        totalCard.setPadding(new Insets(14));
        totalCard.getStyleClass().add("pay-total-card");

        Label lblTag = new Label("AMOUNT TO PAY");
        lblTag.getStyleClass().add("pay-total-tag");
        Label lblAmt = new Label(FormatUtils.formatCurrency(grandTotal));
        lblAmt.getStyleClass().add("pay-total-amount");
        Label lblAmtNote = new Label("");
        lblAmtNote.getStyleClass().add("pay-total-tag");
        totalCard.getChildren().addAll(lblTag, lblAmt, lblAmtNote);

        // ---- Points box ----
        VBox pointsBox = new VBox(6);
        pointsBox.getStyleClass().add("points-box");
        CheckBox chkUsePoints = new CheckBox("Use points");
        TextField txtPoints = new TextField(String.valueOf(maxUse));
        txtPoints.setPrefWidth(90);
        Label lblEarnPreview = new Label();
        lblEarnPreview.getStyleClass().add("points-earn-preview");

        if (rules.enabled && pointsCustomer != null) {
            Label lblBal = new Label("⭐ " + pointsCustomer.getName() + " has " + availablePoints + " points (worth "
                    + FormatUtils.formatCurrency(availablePoints * rules.pointValue) + ")");
            lblBal.getStyleClass().add("points-balance");
            pointsBox.getChildren().add(lblBal);
            if (maxUse > 0) {
                HBox useRow = new HBox(10, chkUsePoints, txtPoints, new Label("points  (max " + maxUse + ")"));
                useRow.setAlignment(Pos.CENTER_LEFT);
                txtPoints.setDisable(true);
                pointsBox.getChildren().add(useRow);
            } else {
                Label lblMin = new Label("Needs at least " + rules.minRedeem + " points to use them.");
                lblMin.getStyleClass().add("points-hint");
                pointsBox.getChildren().add(lblMin);
            }
            pointsBox.getChildren().add(lblEarnPreview);
        } else if (rules.enabled && com.cooldrinks.erp.utils.MobileUtils.isValid(txtCustomerMobile.getText())) {
            // New customer: saved together with this bill, so points start from this bill.
            LoyaltyService.BillPointsBreakdown bd = LoyaltyService.previewBreakdown(new ArrayList<>(cartItems), grandTotal, grandTotal);
            String note = bd.thresholdMet()
                    ? "will be added to Customer Manager & earn +" + bd.awardedPoints() + " pts (" + bd.formatCategories() + ")."
                    : "will be added to Customer Manager. Spend " + FormatUtils.formatCurrency(Math.max(0, bd.minBillAmount() - grandTotal))
                        + " more (₹" + (int) bd.minBillAmount() + "+ bill) for category pts.";
            Label lblNew = new Label("⭐ New customer: " + com.cooldrinks.erp.utils.MobileUtils.clean(txtCustomerMobile.getText()) + " " + note);
            lblNew.setWrapText(true);
            lblNew.getStyleClass().add("points-balance");
            pointsBox.getChildren().add(lblNew);
        } else if (rules.enabled) {
            Label lblHint = new Label("Enter customer mobile number to give loyalty points.");
            lblHint.getStyleClass().add("points-hint");
            pointsBox.getChildren().add(lblHint);
        }

        Label lblMethodTag = new Label("PAYMENT METHOD:");
        lblMethodTag.getStyleClass().add("form-label");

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
            tb.getStyleClass().add("pay-method-toggle");
        }
        btnCash.setSelected(true);
        HBox methodBox = new HBox(8, btnCash, btnUpi, btnCard, btnSplit);

        GridPane calcGrid = new GridPane();
        calcGrid.setHgap(12);
        calcGrid.setVgap(10);
        Label lblRecTag = new Label("Amount Received (Rs.):");
        lblRecTag.getStyleClass().add("form-label");
        TextField txtReceived = new TextField(String.format("%.2f", grandTotal));
        txtReceived.getStyleClass().add("pay-received-input");
        Label lblChangeTag = new Label("Balance / Change to Return:");
        lblChangeTag.getStyleClass().add("form-label");
        Label lblChange = new Label("Rs. 0.00");
        lblChange.getStyleClass().add("pay-change-ok");
        calcGrid.add(lblRecTag, 0, 0);
        calcGrid.add(txtReceived, 1, 0);
        calcGrid.add(lblChangeTag, 0, 1);
        calcGrid.add(lblChange, 1, 1);

        HBox quickNotesBox = new HBox(8);
        quickNotesBox.setAlignment(Pos.CENTER_LEFT);

        // Amount still to collect after points
        java.util.function.DoubleSupplier due = () -> Math.max(0, grandTotal - pointsUsed[0] * rules.pointValue);

        Runnable updateChange = () -> {
            try {
                double rec = Double.parseDouble(txtReceived.getText().trim());
                double change = rec - due.getAsDouble();
                lblChange.getStyleClass().removeAll("pay-change-ok", "pay-change-due");
                if (change >= -0.005) {
                    lblChange.setText(FormatUtils.formatCurrency(Math.max(0, change)));
                    lblChange.getStyleClass().add("pay-change-ok");
                } else {
                    lblChange.setText("Balance -> Customer Outstanding: " + FormatUtils.formatCurrency(Math.abs(change)));
                    lblChange.getStyleClass().add("pay-change-due");
                }
            } catch (Exception ex) {
                lblChange.setText("Rs. 0.00");
            }
        };
        txtReceived.textProperty().addListener((obs, oldV, newV) -> updateChange.run());

        Runnable refreshAmounts = () -> {
            double d = due.getAsDouble();
            lblAmt.setText(FormatUtils.formatCurrency(d));
            lblAmtNote.setText(pointsUsed[0] > 0
                    ? "Bill " + FormatUtils.formatCurrency(grandTotal) + "  -  " + pointsUsed[0] + " points " + FormatUtils.formatCurrency(pointsUsed[0] * rules.pointValue)
                    : "");
            txtReceived.setText(String.format("%.2f", d));
            quickNotesBox.getChildren().clear();
            java.util.LinkedHashSet<Integer> notes = new java.util.LinkedHashSet<>();
            for (double note : new double[]{d, Math.ceil(d / 50) * 50, Math.ceil(d / 100) * 100, 500, 1000, 2000}) {
                if (note >= d && note > 0) notes.add((int) Math.ceil(note));
            }
            for (int note : notes) {
                Button btnNote = new Button("Rs. " + note);
                btnNote.getStyleClass().addAll("btn-subtle", "btn-note");
                btnNote.setOnAction(e -> txtReceived.setText(String.format("%.2f", (double) note)));
                quickNotesBox.getChildren().add(btnNote);
            }
            Button btnCreditDue = new Button("Credit / Due (Rs. 0)");
            btnCreditDue.getStyleClass().addAll("btn-subtle", "btn-note");
            btnCreditDue.setStyle("-fx-background-color: #FEF2F2; -fx-text-fill: #DC2626; -fx-border-color: #FECACA;");
            btnCreditDue.setOnAction(e -> txtReceived.setText("0.00"));
            quickNotesBox.getChildren().add(btnCreditDue);
            if (pointsCustomer != null && rules.enabled) {
                LoyaltyService.BillPointsBreakdown bd = LoyaltyService.previewBreakdown(new ArrayList<>(cartItems), d, grandTotal);
                String catStr = bd.formatCategories();
                if (bd.thresholdMet()) {
                    int newTotal = Math.max(0, availablePoints - pointsUsed[0] + bd.awardedPoints());
                    lblEarnPreview.setText("This bill earns +" + bd.awardedPoints() + " pts (" + catStr
                            + ")  |  New Total: " + newTotal + " pts");
                } else if (bd.potentialPoints() > 0) {
                    double rem = Math.max(0, bd.minBillAmount() - grandTotal);
                    lblEarnPreview.setText("Add " + FormatUtils.formatCurrency(rem) + " more (₹" + (int) bd.minBillAmount()
                            + "+ bill) to earn +" + bd.potentialPoints() + " pts (" + catStr + ")");
                } else {
                    lblEarnPreview.setText(hasWholesaleLines() ? "Wholesale items do not earn loyalty points." : "No category points for this bill.");
                }
            }
            updateChange.run();
        };

        Runnable readPoints = () -> {
            int p = 0;
            if (chkUsePoints.isSelected()) {
                try {
                    p = Integer.parseInt(txtPoints.getText().trim());
                } catch (Exception ignored) {}
                p = Math.max(0, Math.min(p, maxUse));
                if (p > 0 && p < rules.minRedeem) p = 0;
            }
            pointsUsed[0] = p;
            refreshAmounts.run();
        };
        chkUsePoints.selectedProperty().addListener((obs, o, n) -> {
            txtPoints.setDisable(!n);
            readPoints.run();
        });
        txtPoints.textProperty().addListener((obs, o, n) -> readPoints.run());
        refreshAmounts.run();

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

            double d = due.getAsDouble();
            double received = d;
            try {
                received = Double.parseDouble(txtReceived.getText().trim());
            } catch (Exception ignored) {}
            // Only the amount kept counts as paid; extra cash is change returned to the customer.
            double paidMoney = Math.min(Math.max(0, received), d);

            // Paying less = the rest is credit (added to the customer's account). Confirm it, and warn over the credit limit.
            double credit = Math.round((d - paidMoney) * 100.0) / 100.0;
            Customer creditCustomer = pointsCustomer != null
                    ? pointsCustomer
                    : (currentCustomer != null && !"WALK-IN".equalsIgnoreCase(currentCustomer.getCode()) ? currentCustomer : null);
            if (credit > 0.005 && !confirmCredit(credit, creditCustomer)) {
                txtReceived.requestFocus();
                return;
            }

            pendingCashReceived = Math.max(0, received);
            boolean success = executeFinalizeBill(selectedMethod, paidMoney, grandTotal, pointsUsed[0]);
            if (success) {
                payStage.close();
                cartItems.clear();
                recalculateTotals();
                initDefaults();
                txtBarcodeOrCode.requestFocus();
            }
        });
        actionRow.getChildren().addAll(btnCancel, btnComplete);

        content.getChildren().add(totalCard);
        if (!pointsBox.getChildren().isEmpty()) content.getChildren().add(pointsBox);
        content.getChildren().addAll(lblMethodTag, methodBox, calcGrid, quickNotesBox, actionRow);

        Scene scene = new Scene(content, 520, pointsBox.getChildren().isEmpty() ? 440 : 560);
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

    /**
     * When Settings say a mobile number is required, a bill cannot be paid without a valid
     * 10-digit number. Editing an old walk-in bill is allowed (it was made before the rule).
     */
    private boolean checkMobileForBill() {
        if (!settingsRepository.getCompanySettings().isMobileRequired()) return true;
        if (isEditMode && editingSale != null) {
            Optional<Customer> old = customerRepository.findById(editingSale.getCustomerId());
            if (old.isPresent() && "WALK-IN".equalsIgnoreCase(old.get().getCode())
                    && txtCustomerMobile.getText().trim().isEmpty()) {
                return true;
            }
        }
        String mob = txtCustomerMobile.getText().trim();
        if (com.cooldrinks.erp.utils.MobileUtils.isValid(mob)) {
            txtCustomerMobile.getStyleClass().remove("input-error");
            return true;
        }
        setStatus(mob.isEmpty()
                ? "📱 Enter customer's 10-digit mobile number to complete the bill"
                : "📱 Mobile number " + mob + " is not valid. It must be 10 digits starting with 6, 7, 8 or 9", false);
        if (!txtCustomerMobile.getStyleClass().contains("input-error")) txtCustomerMobile.getStyleClass().add("input-error");
        txtCustomerMobile.requestFocus();
        txtCustomerMobile.selectAll();
        return false;
    }

    /** The customer typed in the mobile box, if they can earn/use points (not walk-in). */
    private Customer findPointsCustomer() {
        String mob = txtCustomerMobile != null ? txtCustomerMobile.getText().trim() : "";
        if (mob.isEmpty()) return null;
        for (Customer c : customerRepository.search(mob)) {
            if (mob.equals(c.getMobile()) && !"WALK-IN".equalsIgnoreCase(c.getCode())) return c;
        }
        return null;
    }

    private boolean executeFinalizeBill(String paymentType, double paidAmount, double grandTotal) {
        return executeFinalizeBill(paymentType, paidAmount, grandTotal, 0);
    }

    /**
     * Saves the bill. paidAmount = money collected (never more than the amount due);
     * pointsRedeemed = loyalty points used as part payment.
     */
    private boolean executeFinalizeBill(String paymentType, double paidAmount, double grandTotal, int pointsRedeemed) {
        if (!checkMobileForBill()) return false;
        try {
            String cName = (txtCustomerName != null && !txtCustomerName.getText().trim().isEmpty())
                    ? txtCustomerName.getText().trim()
                    : "Walk-in Customer";
            String cMobile = (txtCustomerMobile != null) ? txtCustomerMobile.getText().trim() : "";

            Customer resolvedCustomer = customerRepository.findOrCreateByMobileAndName(cMobile, cName);
            // Name left empty with a mobile number: the bill shows the saved customer's name (e.g. "Customer 3393").
            if (resolvedCustomer != null && !cMobile.isEmpty() && "Walk-in Customer".equals(cName)) {
                cName = resolvedCustomer.getName();
            }

            Sale sale = new Sale();
            sale.setInvoiceNo(txtInvoiceNo.getText());
            sale.setInvoiceDate(isEditMode && editingSale != null && editingSale.getInvoiceDate() != null
                    ? editingSale.getInvoiceDate()
                    : LocalDate.now().format(DateTimeFormatter.ISO_DATE));
            sale.setCustomerId(resolvedCustomer != null ? resolvedCustomer.getId() : 1);
            sale.setCustomerName(cName);
            sale.setPaymentType(paymentType);
            sale.setPriceType(hasWholesaleLines() ? "WHOLESALE" : "RETAIL");
            sale.setCashReceived(pendingCashReceived >= 0 ? pendingCashReceived : paidAmount);
            pendingCashReceived = -1;

            double taxable = cartItems.stream().mapToDouble(SaleItem::getTaxableAmount).sum();
            double cgst = cartItems.stream().mapToDouble(SaleItem::getCgst).sum();
            double sgst = cartItems.stream().mapToDouble(SaleItem::getSgst).sum();

            LoyaltyService.Rules rules = LoyaltyService.loadRules();
            double pointsValue = Math.round(pointsRedeemed * rules.pointValue * 100.0) / 100.0;
            double paidTotal = Math.min(grandTotal, Math.max(0, paidAmount) + pointsValue);

            sale.setSubtotal(taxable);
            sale.setDiscount(0.0);
            sale.setCgst(cgst);
            sale.setSgst(sgst);
            sale.setIgst(0.0);
            sale.setRoundOff(0.0);
            sale.setGrandTotal(grandTotal);
            sale.setPointsRedeemed(pointsRedeemed);
            sale.setPointsValue(pointsValue);
            sale.setPaidAmount(paidTotal);
            sale.setBalanceAmount(Math.max(0, grandTotal - paidTotal));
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
                afterBillSaved(sale);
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

    /**
     * After a bill is saved: show a short green message (no pop-up to close, so the next
     * customer can be billed straight away), print the receipt if auto-print is on, and
     * leave edit mode so the next bill is a new one.
     */
    private void afterBillSaved(Sale sale) {
        lastInvoiceNo = sale.getInvoiceNo();
        StringBuilder msg = new StringBuilder("✅ Bill " + sale.getInvoiceNo() + " saved  -  "
                + FormatUtils.formatCurrency(sale.getGrandTotal()));
        if (sale.getPointsRedeemed() > 0) {
            msg.append("  |  Points used: ").append(sale.getPointsRedeemed());
        }
        if (sale.getPointsEarned() > 0 || sale.getPointsRedeemed() > 0) {
            msg.append("  |  Points earned: ").append(sale.getPointsEarned())
               .append("  |  Balance: ").append(sale.getPointsBalance());
        }

        CompanySettings company = settingsRepository.getCompanySettings();
        if (company.isAutoPrint()) {
            ReceiptPrinter.Result r = printReceipt(lastInvoiceNo, false);
            msg.append(r.ok() ? "  |  🖨 Printed" : "  |  ⚠ Not printed: " + r.message());
        } else {
            msg.append("  |  F9 = print receipt");
        }
        setStatus(msg.toString(), true);

        if (isEditMode) {
            // The edited bill is done: go back to the bill list instead of re-loading it.
            isEditMode = false;
            editingSale = null;
            Platform.runLater(mainLayout::loadSalesListView);
        }
    }

    private ReceiptPrinter.Result printReceipt(String invoiceNo, boolean askPrinter) {
        if (invoiceNo == null) return new ReceiptPrinter.Result(false, "No bill yet.");
        Optional<Sale> saved = salesRepository.getSaleByInvoiceNo(invoiceNo);
        if (saved.isEmpty()) return new ReceiptPrinter.Result(false, "Bill " + invoiceNo + " not found.");
        javafx.stage.Window owner = txtBarcodeOrCode != null && txtBarcodeOrCode.getScene() != null
                ? txtBarcodeOrCode.getScene().getWindow() : null;
        return ReceiptPrinter.print(saved.get(), owner, askPrinter);
    }

    private void reprintLastBill() {
        if (lastInvoiceNo == null) {
            setStatus("No bill completed yet on this screen. Old bills can be printed from Bill History.", false);
            return;
        }
        ReceiptPrinter.Result r = printReceipt(lastInvoiceNo, false);
        setStatus((r.ok() ? "🖨 Receipt: " : "⚠ Could not print ") + lastInvoiceNo + (r.ok() ? " (" + r.message() + ")" : ": " + r.message()), r.ok());
    }

    private void openLastBillPdf() {
        if (lastInvoiceNo == null) {
            setStatus("No bill completed yet on this screen. Old bills can be opened as PDF from History.", false);
            return;
        }
        Optional<Sale> saved = salesRepository.getSaleByInvoiceNo(lastInvoiceNo);
        if (saved.isEmpty()) {
            setStatus("Bill " + lastInvoiceNo + " not found.", false);
            return;
        }
        javafx.stage.Window owner = txtBarcodeOrCode != null && txtBarcodeOrCode.getScene() != null
                ? txtBarcodeOrCode.getScene().getWindow() : null;
        ReceiptPrinter.Result r = ReceiptPrinter.openPdf(saved.get(), owner);
        setStatus((r.ok() ? "📄 " : "⚠ ") + r.message(), r.ok());
    }

    private void setStatus(String text, boolean good) {
        if (lblFeedbackStatus == null) return;
        lblFeedbackStatus.setText(text);
        lblFeedbackStatus.getStyleClass().removeAll("status-good", "status-bad");
        lblFeedbackStatus.getStyleClass().add(good ? "status-good" : "status-bad");
    }

    private boolean hasWholesaleLines() {
        return cartItems.stream().anyMatch(i -> "WS".equalsIgnoreCase(i.getUnit()));
    }

    private static double mrpFor(Product p, boolean isBox) {
        return isBox ? p.getMrp() * Math.max(1, p.getPackSize()) : p.getMrp();
    }

    /** "⭐ Name: 120 pts (worth Rs.120) | This bill earns 8 pts" under the bill total. */
    private void updatePointsLine() {
        if (lblPointsLine == null) return;
        LoyaltyService.Rules rules = LoyaltyService.loadRules();
        if (!rules.enabled) {
            lblPointsLine.setVisible(false);
            lblPointsLine.setManaged(false);
            return;
        }
        double total = calculateGrandTotalValue();
        LoyaltyService.BillPointsBreakdown bd = LoyaltyService.previewBreakdown(new ArrayList<>(cartItems), total, total);
        String catInfo = bd.formatCategories();
        String earnText;
        if (bd.thresholdMet()) {
            earnText = "Bill: +" + bd.awardedPoints() + " pts" + (catInfo.isEmpty() ? "" : " (" + catInfo + ")");
        } else if (bd.potentialPoints() > 0) {
            double rem = Math.max(0, bd.minBillAmount() - total);
            earnText = "Add " + FormatUtils.formatCurrency(rem) + " for +" + bd.potentialPoints() + " pts"
                    + (catInfo.isEmpty() ? "" : " (" + catInfo + ")");
        } else {
            earnText = "Bill: 0 pts" + (hasWholesaleLines() ? " (wholesale: no pts)" : "");
        }

        boolean savedCustomer = currentCustomer != null && !"WALK-IN".equalsIgnoreCase(currentCustomer.getCode());
        String text;
        if (savedCustomer) {
            int bal = LoyaltyService.getBalance(currentCustomer.getId());
            int nextBal = bal + bd.awardedPoints();
            text = "⭐ " + currentCustomer.getName() + " Prev: " + bal + " pts"
                    + (bd.awardedPoints() > 0 ? " + " + bd.awardedPoints() + " = " + nextBal + " pts (" + catInfo + ")" : "   |   " + earnText);
        } else if (txtCustomerMobile != null && com.cooldrinks.erp.utils.MobileUtils.isValid(txtCustomerMobile.getText())) {
            text = "⭐ New customer   |   " + earnText;
        } else {
            text = "⭐ Enter 10-digit mobile for points   |   " + earnText;
        }
        lblPointsLine.setText(text);
        lblPointsLine.setVisible(true);
        lblPointsLine.setManaged(true);
    }

    /**
     * Credit (customer pays later): confirm, show the new balance due, and warn when it goes over
     * the customer's credit limit. A new customer is created with the bill, so the mobile is needed.
     */
    private boolean confirmCredit(double credit, Customer customer) {
        String cleanMob = txtCustomerMobile != null ? com.cooldrinks.erp.utils.MobileUtils.clean(txtCustomerMobile.getText()) : "";
        boolean hasMobile = cleanMob.length() == 10 && !"9999999999".equals(cleanMob);
        String who = customer != null ? customer.getName()
                : (hasMobile ? "new customer " + cleanMob : null);
        if (who == null) {
            AlertUtils.showWarning("Credit Needs Mobile", "To give credit (pay later), enter the customer's 10-digit mobile number or select a saved customer so the balance can be tracked in Customers > Outstanding.");
            return false;
        }
        StringBuilder msg = new StringBuilder("Customer pays " + FormatUtils.formatCurrency(credit) + " later.\n"
                + "This amount will be added to " + who + "'s balance due.");
        if (customer != null) {
            double before = new com.cooldrinks.erp.repository.AccountsRepository().getCustomerOutstanding(customer.getId());
            if (isEditMode && editingSale != null && editingSale.getCustomerId() == customer.getId()) {
                before -= editingSale.getBalanceAmount(); // the old bill's due is replaced by this one
            }
            double after = Math.max(0, before) + credit;
            msg.append("\nBalance due after this bill: ").append(FormatUtils.formatCurrency(after));
            if (customer.getCreditLimit() > 0 && after > customer.getCreditLimit() + 0.005) {
                msg.append("\n\n⚠ This is MORE than the credit limit of ").append(FormatUtils.formatCurrency(customer.getCreditLimit())).append(".");
            }
        }
        msg.append("\n\nContinue?");
        return AlertUtils.showConfirmation("Credit Bill", msg.toString());
    }

    private void applyPriceMode(boolean wholesale) {
        if (this.isWholesaleMode == wholesale) return;
        this.isWholesaleMode = wholesale;
        int updated = 0;
        int missingWs = 0;
        for (SaleItem item : cartItems) {
            if ("BOX".equalsIgnoreCase(item.getUnit())) continue;
            Optional<Product> prodOpt = productRepository.findById(item.getProductId());
            if (prodOpt.isEmpty()) continue;
            Product prod = prodOpt.get();
            if (wholesale) {
                if (prod.getWholesaleRate() > 0) {
                    item.setUnit("WS");
                    item.setRate(prod.getWholesaleRate());
                    calculateItemRow(item);
                    updated++;
                } else {
                    missingWs++;
                }
            } else {
                if ("WS".equalsIgnoreCase(item.getUnit())) {
                    item.setUnit("PCS");
                    item.setRate(prod.getSellingRate());
                    calculateItemRow(item);
                    updated++;
                }
            }
        }
        if (listQuickProducts != null) listQuickProducts.refresh();
        if (tableCart != null) tableCart.refresh();
        recalculateTotals();
        if (wholesale) {
            String note = updated > 0 ? " (" + updated + " item(s) updated)" : "";
            if (missingWs > 0) note += "  |  " + missingWs + " item(s) have no wholesale rate (kept retail)";
            setStatus("🏷 WHOLESALE price mode ON" + note, true);
        } else {
            setStatus("🛒 RETAIL price mode ON", true);
        }
        if (txtBarcodeOrCode != null) txtBarcodeOrCode.requestFocus();
    }

    private void handleKeyboardShortcuts(KeyEvent event) {
        if (event.getCode() == KeyCode.F5) {
            openPaymentDialog();
            event.consume();
        } else if (event.getCode() == KeyCode.F4) {
            if (isWholesaleMode && btnRetailMode != null) {
                btnRetailMode.setSelected(true);
            } else if (!isWholesaleMode && btnWholesaleMode != null) {
                btnWholesaleMode.setSelected(true);
            }
            event.consume();
        } else if (event.getCode() == KeyCode.F9) {
            reprintLastBill();
            event.consume();
        } else if (event.getCode() == KeyCode.F2) {
            if (txtBarcodeOrCode != null) txtBarcodeOrCode.requestFocus();
            event.consume();
        } else if (event.getCode() == KeyCode.F1) {
            if (txtBarcodeOrCode != null) txtBarcodeOrCode.requestFocus();
            event.consume();
        }
    }
}
