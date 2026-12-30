package com.cooldrinks.erp.ui.views;

import com.cooldrinks.erp.model.*;
import com.cooldrinks.erp.repository.*;
import com.cooldrinks.erp.service.AuthenticationService;
import com.cooldrinks.erp.service.LoyaltyService;
import com.cooldrinks.erp.service.ReceiptPrinter;
import com.cooldrinks.erp.ui.IconFactory;
import com.cooldrinks.erp.ui.MainLayout;
import com.cooldrinks.erp.ui.SelectAllOnFocus;
import com.cooldrinks.erp.ui.components.*;
import com.cooldrinks.erp.ui.design.DesignTokens;
import com.cooldrinks.erp.utils.AlertUtils;
import com.cooldrinks.erp.utils.FormatUtils;
import com.cooldrinks.erp.utils.MobileUtils;
import javafx.application.Platform;
import javafx.beans.property.SimpleIntegerProperty;
import javafx.beans.property.SimpleStringProperty;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.*;
import javafx.scene.image.ImageView;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.layout.*;
import javafx.stage.Window;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.function.DoubleSupplier;
import java.util.stream.Collectors;

public class SalesBillingView {
    private static final int DEFAULT_RESULT_LIMIT = 48;

    private final MainLayout mainLayout;
    private final CustomerRepository customerRepository = new CustomerRepository();
    private final ProductRepository productRepository = new ProductRepository();
    private final CategoryRepository categoryRepository = new CategoryRepository();
    private final SalesRepository salesRepository = new SalesRepository();
    private final SettingsRepository settingsRepository = new SettingsRepository();
    private final AccountsRepository accountsRepository = new AccountsRepository();
    private final com.cooldrinks.erp.service.PrintService printService = new com.cooldrinks.erp.service.PrintService();

    private boolean isEditMode = false;
    private Sale editingSale = null;

    // Catalog Controls
    private TextField txtBarcodeOrCode;
    private HBox categoryPillsBar;
    private GridPane productGridPane;
    private Label lblCatalogMatchInfo;
    private Button btnShowAllMatches;
    private HBox matchBanner;
    private boolean showAllMatches = false;
    private List<Product> currentFilteredProducts = new ArrayList<>();
    private int totalMatchingCount = 0;
    private List<String> renderedCategoryList = new ArrayList<>();
    private String lastGridRenderSignature = "";

    // Cart & Summary Controls
    private TableView<SaleItem> tableCart;
    private final ObservableList<SaleItem> cartItems = FXCollections.observableArrayList();
    private Label lblItemCount;
    private Label lblSubtotal;
    private Label lblGstTotal;
    private Label lblGrandTotal;
    private Label lblFeedbackStatus;
    private Label lblPointsLine;

    // Customer / Header Controls
    private TextField txtInvoiceNo;
    private Customer currentCustomer;
    private TextField txtCustomerMobile;
    private TextField txtCustomerName;
    private Label lblPointsBadge;
    private CustomerSuggest mobileSuggest;
    private CustomerSuggest nameSuggest;
    private String autoFilledName;
    private String lastInvoiceNo;

    private String selectedCategory = "ALL";
    private boolean isWholesaleMode = false;
    private double pendingCashReceived = -1;
    private ToggleButton btnRetailMode;
    private ToggleButton btnWholesaleMode;

    private List<Product> productCache = new ArrayList<>();
    private final java.util.Map<Integer, Product> productByIdCache = new java.util.HashMap<>();
    private List<Customer> customerCache = new ArrayList<>();
    private List<String> categoryNamesCache = new ArrayList<>();
    private javafx.animation.PauseTransition searchDebounce;

    // Hold / Multi-tasking Billing State
    private record HeldBill(
            String label, String heldAt, List<SaleItem> items,
            Customer customer, String mobile, String name,
            boolean wholesale, double pendingCash, double grandTotal
    ) {}
    private final List<HeldBill> heldBills = new ArrayList<>();
    private String activeHoldLabel = null;
    private Button btnHeldBills;
    private FlowPane heldBillsStrip;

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
        root.setPadding(new Insets(12));
        root.setStyle("-fx-background-color: " + DesignTokens.BG_APP + ";");

        // 1. Unified Responsive Top Billing Header Bar + compact Held Bills quick-switch strip
        Pane topBar = createTopBar();
        heldBillsStrip = new FlowPane(6, 6);
        heldBillsStrip.setAlignment(Pos.CENTER_LEFT);
        heldBillsStrip.setVisible(false);
        heldBillsStrip.setManaged(false);
        VBox topStack = new VBox(6, topBar, heldBillsStrip);
        BorderPane.setMargin(topStack, new Insets(0, 0, 10, 0));
        root.setTop(topStack);

        // 2. Two-Pane Workspace: Left Catalog (~43%) | Right Billing Cart & Checkout (~57%)
        HBox centerBox = new HBox(12);
        HBox.setHgrow(centerBox, Priority.ALWAYS);

        VBox leftSection = createLeftScanSection();
        VBox rightSection = createRightCartSection();

        leftSection.prefWidthProperty().bind(centerBox.widthProperty().multiply(0.41));
        leftSection.setMinWidth(370);
        HBox.setHgrow(rightSection, Priority.ALWAYS);

        centerBox.getChildren().addAll(leftSection, rightSection);
        root.setCenter(centerBox);

        initDefaults();

        // Screen shortcuts (F1/F2/F3/F4/F5/F9)
        ScreenShortcuts.whileShowing(root, this::handleKeyboardShortcuts);

        // Route barcode scanner keystrokes cleanly when focus is not in a text input
        root.addEventFilter(KeyEvent.KEY_TYPED, event -> {
            if (txtBarcodeOrCode == null || event.isControlDown() || event.isAltDown() || event.isMetaDown()
                    || event.isShortcutDown()) {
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

        Platform.runLater(() -> {
            if (txtBarcodeOrCode != null) {
                txtBarcodeOrCode.requestFocus();
            }
        });

        return root;
    }

    private Pane createTopBar() {
        FlowPane bar = new FlowPane(8, 6);
        bar.setAlignment(Pos.CENTER_LEFT);
        bar.getStyleClass().add("billing-header-bar");

        Label lblInvTag = new Label("Bill #");
        lblInvTag.getStyleClass().add("text-field-label");
        lblInvTag.setMinWidth(Region.USE_PREF_SIZE);
        txtInvoiceNo = new TextField();
        txtInvoiceNo.setEditable(false);
        txtInvoiceNo.setPrefWidth(144);
        txtInvoiceNo.setMinWidth(124);
        txtInvoiceNo.setStyle("-fx-font-weight: 700; -fx-background-color: #F8FAFC; -fx-min-height: 32px; -fx-font-size: 11.5px;");

        Label lblMobTag = new Label("Mobile");
        lblMobTag.getStyleClass().add("text-field-label");
        lblMobTag.setMinWidth(Region.USE_PREF_SIZE);
        txtCustomerMobile = new TextField();
        txtCustomerMobile.setPromptText("10-digit mobile");
        txtCustomerMobile.setTextFormatter(
                new TextFormatter<>(change -> change.getControlNewText().matches("\\d{0,10}") ? change : null));
        txtCustomerMobile.setPrefWidth(126);
        txtCustomerMobile.setMinWidth(110);
        txtCustomerMobile.setStyle("-fx-min-height: 32px; -fx-font-size: 11.5px;");

        txtCustomerMobile.textProperty().addListener((obs, oldV, newV) -> {
            if (newV != null && newV.trim().length() == 10) {
                txtCustomerMobile.getStyleClass().remove("field-error");
                lookupCustomerByMobile(newV.trim());
            } else {
                clearLinkedCustomer();
                showPointsBadge(null);
            }
        });
        txtCustomerMobile.setOnKeyPressed(e -> {
            if (e.getCode() == KeyCode.ENTER) {
                lookupCustomerByMobile(txtCustomerMobile.getText().trim());
                if (txtBarcodeOrCode != null) txtBarcodeOrCode.requestFocus();
            }
        });

        Label lblCustTag = new Label("Name");
        lblCustTag.getStyleClass().add("text-field-label");
        lblCustTag.setMinWidth(Region.USE_PREF_SIZE);
        txtCustomerName = new TextField();
        txtCustomerName.setPromptText("Walk-in");
        txtCustomerName.setPrefWidth(108);
        txtCustomerName.setMinWidth(90);
        txtCustomerName.setStyle("-fx-min-height: 32px; -fx-font-size: 11.5px;");

        lblPointsBadge = new Label();
        lblPointsBadge.getStyleClass().add("points-badge");
        lblPointsBadge.setVisible(false);
        lblPointsBadge.setManaged(false);

        mobileSuggest = new CustomerSuggest(txtCustomerMobile, CustomerSuggest.Mode.MOBILE,
                this::getCachedCustomers, this::pickCustomer);
        nameSuggest = new CustomerSuggest(txtCustomerName, CustomerSuggest.Mode.NAME,
                this::getCachedCustomers, this::pickCustomer);
        txtCustomerMobile.setTooltip(new Tooltip("Type 10-digit mobile number to look up saved customer & points"));
        txtCustomerName.setTooltip(new Tooltip("Optional customer name"));

        // Retail / Wholesale Segmented Switch
        ToggleGroup priceModeGroup = new ToggleGroup();
        btnRetailMode = new ToggleButton("Retail");
        btnWholesaleMode = new ToggleButton("Wholesale");
        btnRetailMode.setToggleGroup(priceModeGroup);
        btnWholesaleMode.setToggleGroup(priceModeGroup);
        btnRetailMode.setSelected(true);
        btnRetailMode.setMinWidth(Region.USE_PREF_SIZE);
        btnWholesaleMode.setMinWidth(Region.USE_PREF_SIZE);
        btnRetailMode.setTooltip(new Tooltip("Retail price mode (F4)"));
        btnWholesaleMode.setTooltip(new Tooltip("Wholesale price mode (F4)"));

        Runnable syncModeStyles = () -> {
            btnRetailMode.getStyleClass().setAll("price-mode-btn");
            btnWholesaleMode.getStyleClass().setAll("price-mode-btn");
            if (btnRetailMode.isSelected()) btnRetailMode.getStyleClass().add("price-mode-btn-active");
            if (btnWholesaleMode.isSelected()) btnWholesaleMode.getStyleClass().add("price-mode-btn-active");
        };
        syncModeStyles.run();
        priceModeGroup.selectedToggleProperty().addListener((obs, oldT, newT) -> {
            if (newT == null) {
                if (oldT != null) oldT.setSelected(true);
                return;
            }
            syncModeStyles.run();
            applyPriceMode(newT == btnWholesaleMode);
        });
        HBox priceModeSwitch = new HBox(3, btnRetailMode, btnWholesaleMode);
        priceModeSwitch.setAlignment(Pos.CENTER);
        priceModeSwitch.getStyleClass().add("price-mode-switch");

        ToggleButton btnLogoToggle = new ToggleButton();
        CompanySettings curComp = settingsRepository.getCompanySettings();
        btnLogoToggle.setSelected(curComp.isPrintLogo());
        Runnable updateLogoBtn = () -> {
            boolean on = btnLogoToggle.isSelected();
            btnLogoToggle.setText(on ? "Logo: ON" : "Logo: OFF");
            btnLogoToggle.getStyleClass().setAll(on ? "btn-primary-outline" : "btn-subtle");
            btnLogoToggle.setStyle("-fx-min-height: 30px; -fx-padding: 3px 8px; -fx-font-size: 11.5px;");
        };
        updateLogoBtn.run();
        btnLogoToggle.setTooltip(new Tooltip("Print store logo on thermal bills"));
        btnLogoToggle.setOnAction(e -> {
            CompanySettings cs = settingsRepository.getCompanySettings();
            cs.setPrintLogo(btnLogoToggle.isSelected());
            settingsRepository.saveOrUpdate(cs);
            updateLogoBtn.run();
        });

        Button btnLastBill = new Button("Reprint");
        btnLastBill.setGraphic(IconFactory.createIcon("receipt", DesignTokens.TEXT_SECONDARY, 0.65));
        btnLastBill.getStyleClass().add("btn-subtle");
        btnLastBill.setStyle("-fx-min-height: 30px; -fx-padding: 3px 8px; -fx-font-size: 12px;");
        btnLastBill.setTooltip(new Tooltip("Reprint the last completed receipt (F9)"));
        btnLastBill.setOnAction(e -> reprintLastBill());

        Button btnBillPdf = new Button("PDF");
        btnBillPdf.setGraphic(IconFactory.createIcon("reports", DesignTokens.PRIMARY, 0.65));
        btnBillPdf.getStyleClass().add("btn-primary-outline");
        btnBillPdf.setStyle("-fx-min-height: 30px; -fx-padding: 3px 8px; -fx-font-size: 12px;");
        btnBillPdf.setTooltip(new Tooltip("Open last bill as PDF"));
        btnBillPdf.setOnAction(e -> openLastBillPdf());

        Button btnLastWhatsApp = new Button("WhatsApp");
        btnLastWhatsApp.getStyleClass().add("btn-success");
        btnLastWhatsApp.setStyle("-fx-min-height: 30px; -fx-padding: 3px 10px; -fx-font-size: 12px;");
        btnLastWhatsApp.setTooltip(new Tooltip("Send last completed bill on WhatsApp (no Meta API required)"));
        btnLastWhatsApp.setOnAction(e -> sendLastBillWhatsApp(null));

        Button btnSalesHistory = new Button("Sales History");
        btnSalesHistory.getStyleClass().add("btn-subtle");
        btnSalesHistory.setStyle("-fx-min-height: 30px; -fx-padding: 3px 8px; -fx-font-size: 12px;");
        btnSalesHistory.setTooltip(new Tooltip("Open completed sales bills & invoices"));
        btnSalesHistory.setOnAction(e -> mainLayout.loadSalesListView());

        Button btnHoldBill = new Button("Hold (F6)");
        btnHoldBill.setGraphic(IconFactory.createIcon("history", DesignTokens.WARNING, 0.65));
        btnHoldBill.getStyleClass().add("btn-subtle");
        btnHoldBill.setStyle("-fx-min-height: 30px; -fx-padding: 3px 8px; -fx-font-size: 12px;");
        btnHoldBill.setTooltip(new Tooltip("Hold current bill to serve another customer (F6)"));
        btnHoldBill.setOnAction(e -> holdCurrentBill());

        btnHeldBills = new Button("Held (0)");
        btnHeldBills.getStyleClass().add("btn-primary-outline");
        btnHeldBills.setStyle("-fx-min-height: 30px; -fx-padding: 3px 8px; -fx-font-size: 12px;");
        btnHeldBills.setTooltip(new Tooltip("View & switch held customer bills (F7)"));
        btnHeldBills.setOnAction(e -> showHeldBillsDialog());

        Button btnClearCart = new Button("Clear");
        btnClearCart.getStyleClass().add("btn-danger");
        btnClearCart.setStyle("-fx-min-height: 30px; -fx-padding: 3px 8px; -fx-font-size: 12px;");
        btnClearCart.setTooltip(new Tooltip("Clear all items from the current bill"));
        btnClearCart.setOnAction(e -> {
            if (!cartItems.isEmpty() && AlertUtils.showConfirmation("Clear Bill", "Remove all scanned items in this bill?")) {
                cartItems.clear();
                activeHoldLabel = null;
                recalculateTotals();
                txtBarcodeOrCode.requestFocus();
            }
        });

        HBox invGroup = new HBox(6, lblInvTag, txtInvoiceNo);
        invGroup.setAlignment(Pos.CENTER_LEFT);
        HBox mobGroup = new HBox(6, lblMobTag, txtCustomerMobile);
        mobGroup.setAlignment(Pos.CENTER_LEFT);
        HBox nameGroup = new HBox(6, lblCustTag, txtCustomerName);
        nameGroup.setAlignment(Pos.CENTER_LEFT);
        HBox utilGroup = new HBox(6, btnHoldBill, btnHeldBills, btnLogoToggle, btnLastBill, btnBillPdf, btnLastWhatsApp, btnSalesHistory, btnClearCart);
        utilGroup.setAlignment(Pos.CENTER_LEFT);

        bar.getChildren().addAll(
                invGroup, mobGroup, nameGroup, lblPointsBadge, priceModeSwitch, utilGroup
        );

        for (Node n : utilGroup.getChildren()) {
            if (n instanceof Labeled l) l.setMinWidth(Region.USE_PREF_SIZE);
        }
        return bar;
    }

    private void lookupCustomerByMobile(String mob) {
        if (mob == null || mob.trim().isEmpty()) return;
        List<Customer> match = customerRepository.search(mob);
        for (Customer c : match) {
            if (mob.equals(c.getMobile()) && !"WALK-IN".equalsIgnoreCase(c.getCode())) {
                this.currentCustomer = c;
                autoFilledName = c.getName();
                if (nameSuggest != null) nameSuggest.setTextQuietly(c.getName());
                else txtCustomerName.setText(c.getName());
                setStatus("Customer selected: " + c.getName() + " (" + c.getMobile() + ")", true);
                showPointsBadge(c);
                return;
            }
        }
        clearLinkedCustomer();
        if (MobileUtils.isValid(mob)) showNewCustomerBadge();
        else showPointsBadge(null);
    }

    private void pickCustomer(Customer c) {
        if (c == null) return;
        if (mobileSuggest != null) mobileSuggest.setTextQuietly(c.getMobile());
        else txtCustomerMobile.setText(c.getMobile());
        lookupCustomerByMobile(c.getMobile());
        if (txtBarcodeOrCode != null) Platform.runLater(txtBarcodeOrCode::requestFocus);
    }

    private void clearLinkedCustomer() {
        if (autoFilledName != null && txtCustomerName != null && autoFilledName.equals(txtCustomerName.getText())) {
            if (nameSuggest != null) nameSuggest.setTextQuietly("");
            else txtCustomerName.setText("");
        }
        autoFilledName = null;
        if (currentCustomer == null || !"WALK-IN".equalsIgnoreCase(currentCustomer.getCode())) {
            currentCustomer = customerRepository.getOrCreateWalkInCustomer();
        }
    }

    private void showPointsBadge(Customer c) {
        if (lblPointsBadge == null) return;
        LoyaltyService.Rules rules = LoyaltyService.loadRules();
        boolean show = c != null && rules.enabled && !"WALK-IN".equalsIgnoreCase(c.getCode());
        lblPointsBadge.getStyleClass().remove("badge-info");
        if (show) {
            int pts = LoyaltyService.getBalance(c.getId());
            lblPointsBadge.setText(pts + " pts");
            lblPointsBadge.setTooltip(new Tooltip("Worth " + FormatUtils.formatCurrency(pts * rules.pointValue)));
        }
        lblPointsBadge.setVisible(show);
        lblPointsBadge.setManaged(show);
        updatePointsLine();
    }

    private void showNewCustomerBadge() {
        if (lblPointsBadge == null) return;
        lblPointsBadge.setText("New Customer");
        if (!lblPointsBadge.getStyleClass().contains("badge-info")) {
            lblPointsBadge.getStyleClass().add("badge-info");
        }
        lblPointsBadge.setTooltip(new Tooltip("Will be saved when the bill completes."));
        lblPointsBadge.setVisible(true);
        lblPointsBadge.setManaged(true);
        updatePointsLine();
    }

    private VBox createLeftScanSection() {
        VBox box = new VBox(10);
        box.getStyleClass().add("billing-panel");

        // 1. Search & Barcode Bar
        HBox searchRow = new HBox(8);
        searchRow.setAlignment(Pos.CENTER_LEFT);
        searchRow.getStyleClass().add("search-input-box");
        searchRow.setStyle("-fx-min-height: 44px; -fx-padding: 4px 12px;");

        Node searchIcon = IconFactory.createIcon("search", DesignTokens.PRIMARY, 0.85);
        txtBarcodeOrCode = new TextField();
        txtBarcodeOrCode.setPromptText("Scan barcode, type code (101 / 101b), or search English/Tamil [F2]");
        txtBarcodeOrCode.getStyleClass().addAll("search-input-field", "tamil-text");
        txtBarcodeOrCode.setStyle("-fx-font-size: 14px; -fx-font-weight: 600;");
        HBox.setHgrow(txtBarcodeOrCode, Priority.ALWAYS);

        Button btnClearSearch = new Button();
        btnClearSearch.setGraphic(IconFactory.createIcon("close", DesignTokens.TEXT_MUTED, 0.65));
        btnClearSearch.getStyleClass().add("btn-action-icon");
        btnClearSearch.setVisible(false);
        btnClearSearch.setManaged(false);
        btnClearSearch.setOnAction(e -> {
            txtBarcodeOrCode.clear();
            txtBarcodeOrCode.requestFocus();
        });

        searchDebounce = new javafx.animation.PauseTransition(javafx.util.Duration.millis(180));
        searchDebounce.setOnFinished(e -> {
            showAllMatches = false;
            filterQuickProducts(txtBarcodeOrCode.getText());
        });

        txtBarcodeOrCode.textProperty().addListener((obs, oldV, newV) -> {
            boolean has = newV != null && !newV.isEmpty();
            btnClearSearch.setVisible(has);
            btnClearSearch.setManaged(has);
            if (!has) {
                searchDebounce.stop();
                showAllMatches = false;
                filterQuickProducts("");
            } else {
                searchDebounce.playFromStart();
            }
        });
        txtBarcodeOrCode.setOnKeyPressed(e -> {
            if (e.getCode() == KeyCode.ENTER) {
                if (searchDebounce != null) searchDebounce.stop();
                handleScanOrCodeInput();
            }
        });
        searchRow.getChildren().addAll(searchIcon, txtBarcodeOrCode, btnClearSearch);

        // 2. Category Pills Strip
        categoryPillsBar = new HBox(6);
        categoryPillsBar.setAlignment(Pos.CENTER_LEFT);
        categoryPillsBar.setPadding(new Insets(2));
        buildCategoryPills();

        ScrollPane catScroll = new ScrollPane(categoryPillsBar);
        catScroll.setFitToHeight(true);
        catScroll.setVbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
        catScroll.setHbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
        catScroll.setStyle("-fx-background-color: transparent; -fx-background: transparent; -fx-border-width: 0; -fx-padding: 0;");
        HBox.setHgrow(catScroll, Priority.ALWAYS);
        catScroll.setOnScroll(e -> {
            double delta = Math.abs(e.getDeltaX()) > Math.abs(e.getDeltaY()) ? e.getDeltaX() : e.getDeltaY();
            if (delta != 0) {
                double max = Math.max(1, categoryPillsBar.getWidth() - catScroll.getViewportBounds().getWidth());
                catScroll.setHvalue(Math.max(0.0, Math.min(1.0, catScroll.getHvalue() - delta / max)));
                e.consume();
            }
        });

        Button btnCatPrev = new Button();
        btnCatPrev.setGraphic(IconFactory.createIcon("chevron_left", DesignTokens.TEXT_SECONDARY, 0.65));
        btnCatPrev.getStyleClass().add("btn-subtle");
        btnCatPrev.setStyle("-fx-padding: 4px 8px; -fx-min-height: 30px;");
        btnCatPrev.setOnAction(e -> catScroll.setHvalue(Math.max(0.0, catScroll.getHvalue() - 0.25)));

        Button btnCatNext = new Button();
        btnCatNext.setGraphic(IconFactory.createIcon("chevron_right", DesignTokens.TEXT_SECONDARY, 0.65));
        btnCatNext.getStyleClass().add("btn-subtle");
        btnCatNext.setStyle("-fx-padding: 4px 8px; -fx-min-height: 30px;");
        btnCatNext.setOnAction(e -> catScroll.setHvalue(Math.min(1.0, catScroll.getHvalue() + 0.25)));

        HBox catBarWrapper = new HBox(6, btnCatPrev, catScroll, btnCatNext);
        catBarWrapper.setAlignment(Pos.CENTER_LEFT);

        // 3. Explicit Result Count & Limit Banner
        lblCatalogMatchInfo = new Label();
        lblCatalogMatchInfo.getStyleClass().add("text-caption");
        btnShowAllMatches = new Button("Show All");
        btnShowAllMatches.getStyleClass().add("btn-primary-outline");
        btnShowAllMatches.setStyle("-fx-padding: 2px 8px; -fx-font-size: 11px; -fx-min-height: 24px;");
        btnShowAllMatches.setVisible(false);
        btnShowAllMatches.setManaged(false);
        btnShowAllMatches.setOnAction(e -> {
            showAllMatches = true;
            filterQuickProducts(txtBarcodeOrCode.getText());
        });

        Region matchSp = new Region();
        HBox.setHgrow(matchSp, Priority.ALWAYS);
        matchBanner = new HBox(8, lblCatalogMatchInfo, matchSp, btnShowAllMatches);
        matchBanner.setAlignment(Pos.CENTER_LEFT);

        // 4. Responsive 2-Column Visual Product Grid (clean alignment & zero price truncation)
        productGridPane = new GridPane();
        productGridPane.setHgap(10);
        productGridPane.setVgap(10);
        productGridPane.setPadding(new Insets(4));
        for (int c = 0; c < 2; c++) {
            ColumnConstraints cc = new ColumnConstraints();
            cc.setPercentWidth(50.0);
            cc.setHgrow(Priority.ALWAYS);
            productGridPane.getColumnConstraints().add(cc);
        }

        ScrollPane gridScroll = new ScrollPane(productGridPane);
        gridScroll.setFitToWidth(true);
        gridScroll.setHbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
        gridScroll.setStyle("-fx-background-color: " + DesignTokens.BG_APP
                + "; -fx-background: " + DesignTokens.BG_APP
                + "; -fx-border-color: " + DesignTokens.BORDER
                + "; -fx-border-radius: 8px; -fx-background-radius: 8px;");
        gridScroll.setOnScroll(ev -> {
            if (ev.getDeltaY() != 0 && productGridPane.getHeight() > gridScroll.getViewportBounds().getHeight()) {
                double scrollableHeight = productGridPane.getHeight() - gridScroll.getViewportBounds().getHeight();
                if (scrollableHeight > 0) {
                    double delta = (ev.getDeltaY() * 2.2) / scrollableHeight;
                    gridScroll.setVvalue(Math.max(0.0, Math.min(1.0, gridScroll.getVvalue() - delta)));
                    ev.consume();
                }
            }
        });
        VBox.setVgrow(gridScroll, Priority.ALWAYS);

        // 5. Status Feedback Line
        lblFeedbackStatus = new Label("Ready — Click any product card, enter code (101), or scan barcode.");
        lblFeedbackStatus.getStyleClass().add("status-bar-muted");
        lblFeedbackStatus.setWrapText(true);
        lblFeedbackStatus.setMaxWidth(Double.MAX_VALUE);

        box.getChildren().addAll(searchRow, catBarWrapper, matchBanner, gridScroll, lblFeedbackStatus);
        return box;
    }

    private void buildCategoryPills() {
        List<String> categories = new ArrayList<>();
        categories.add("ALL");
        if (categoryNamesCache.isEmpty()) {
            categoryNamesCache = categoryRepository.findAllNames();
        }
        categories.addAll(categoryNamesCache);
        if (!"ALL".equals(selectedCategory)
                && categories.stream().noneMatch(c -> c.equalsIgnoreCase(selectedCategory))) {
            selectedCategory = "ALL";
        }

        if (categories.equals(renderedCategoryList) && categoryPillsBar.getChildren().size() == categories.size()) {
            updateCategoryPillActiveStyles(categories);
            return;
        }

        renderedCategoryList = new ArrayList<>(categories);
        categoryPillsBar.getChildren().clear();

        for (String cat : categories) {
            String label = "ALL".equals(cat) ? "All Items" : cat;
            Button btnPill = new Button(label);
            btnPill.setMinWidth(Region.USE_PREF_SIZE);
            btnPill.setUserData(cat);
            btnPill.getStyleClass().add("category-pill");
            if (cat.equals(selectedCategory)) {
                btnPill.getStyleClass().add("category-pill-active");
            }
            btnPill.setOnAction(e -> {
                selectedCategory = cat;
                showAllMatches = false;
                updateCategoryPillActiveStyles(renderedCategoryList);
                filterQuickProducts(txtBarcodeOrCode.getText());
                if (txtBarcodeOrCode != null) txtBarcodeOrCode.requestFocus();
            });
            categoryPillsBar.getChildren().add(btnPill);
        }
    }

    private void updateCategoryPillActiveStyles(List<String> categories) {
        for (Node node : categoryPillsBar.getChildren()) {
            if (node instanceof Button btn) {
                String cat = String.valueOf(btn.getUserData());
                boolean active = cat.equals(selectedCategory);
                if (active && !btn.getStyleClass().contains("category-pill-active")) {
                    btn.getStyleClass().add("category-pill-active");
                } else if (!active) {
                    btn.getStyleClass().remove("category-pill-active");
                }
            }
        }
    }

    private void renderProductGrid() {
        if (productGridPane == null) return;

        StringBuilder sig = new StringBuilder(currentFilteredProducts.size() * 16);
        sig.append(isWholesaleMode ? 'W' : 'R').append('|');
        for (Product p : currentFilteredProducts) {
            sig.append(p.getId()).append(':').append(p.getCurrentStock()).append(':')
               .append(p.getSellingRate()).append(':').append(p.getWholesaleRate()).append(';');
        }
        String newSig = sig.toString();
        if (newSig.equals(lastGridRenderSignature)) {
            return;
        }
        lastGridRenderSignature = newSig;

        productGridPane.getChildren().clear();

        if (currentFilteredProducts.isEmpty()) {
            EmptyState es = new EmptyState(
                    "search",
                    "No Matching Products",
                    "Try another keyword, product code, Tamil name, or switch category."
            );
            productGridPane.add(es, 0, 0, 2, 1);
            return;
        }

        int col = 0;
        int row = 0;
        for (Product item : currentFilteredProducts) {
            VBox tile = buildProductTile(item);
            productGridPane.add(tile, col, row);
            col++;
            if (col >= 2) {
                col = 0;
                row++;
            }
        }
    }

    private VBox buildProductTile(Product item) {
        VBox tile = new VBox(6);
        tile.setMinHeight(124);
        tile.setPrefHeight(Region.USE_COMPUTED_SIZE);
        tile.setMaxWidth(Double.MAX_VALUE);
        tile.setAlignment(Pos.TOP_LEFT);
        tile.getStyleClass().add("pos-tile");
        if (item.getCurrentStock() <= 0) {
            tile.getStyleClass().add("pos-tile-out");
        }

        // Top Row: Code badge + Stock count
        Label codeTag = new Label(item.getCode() != null ? item.getCode().trim() : "ITEM");
        codeTag.getStyleClass().add("product-cell-code");

        Region topSp = new Region();
        HBox.setHgrow(topSp, Priority.ALWAYS);

        Label lblStock = new Label("Stk: " + item.getCurrentStock());
        boolean low = item.getCurrentStock() <= Math.max(0, item.getMinStock());
        lblStock.setStyle("-fx-font-size: 11px; -fx-font-weight: 700; -fx-text-fill: "
                + (item.getCurrentStock() <= 0 ? DesignTokens.DANGER : (low ? DesignTokens.WARNING : DesignTokens.TEXT_MUTED)) + ";");

        HBox topRow = new HBox(4, codeTag, topSp, lblStock);
        topRow.setAlignment(Pos.CENTER_LEFT);

        // Middle: optional thumbnail + English & Tamil name
        HBox midRow = new HBox(8);
        midRow.setAlignment(Pos.CENTER_LEFT);
        VBox.setVgrow(midRow, Priority.ALWAYS);

        ImageView thumb = ProductCell.thumbnail(item, 40);
        if (thumb != null) {
            midRow.getChildren().add(thumb);
        }

        Label lblName = new Label(item.getName());
        lblName.getStyleClass().add("product-cell-name");
        lblName.setWrapText(true);
        lblName.setMaxHeight(36);

        VBox nameStack = new VBox(2, lblName);
        if (item.getNameTamil() != null && !item.getNameTamil().isBlank()) {
            Label lblTa = new Label(item.getNameTamil());
            lblTa.getStyleClass().add("product-cell-tamil");
            nameStack.getChildren().add(lblTa);
        }
        HBox.setHgrow(nameStack, Priority.ALWAYS);
        midRow.getChildren().add(nameStack);

        // Footer: Price + Box quick button (wraps cleanly on A++ without truncating price)
        double unitPrice = (isWholesaleMode && item.getWholesaleRate() > 0)
                ? item.getWholesaleRate()
                : item.getSellingRate();
        Label lblPrice = new Label(FormatUtils.formatCurrency(unitPrice));
        lblPrice.getStyleClass().add("product-cell-price");
        lblPrice.setMinWidth(Region.USE_PREF_SIZE);

        HBox footer = new HBox(6);
        footer.setAlignment(Pos.CENTER_LEFT);
        footer.getChildren().add(lblPrice);

        if (item.getPackSize() > 1 && item.getBoxSellingPrice() > 0) {
            Region footerSp = new Region();
            HBox.setHgrow(footerSp, Priority.ALWAYS);
            Button btnBox = new Button("+ Box (" + item.getPackSize() + ")");
            btnBox.getStyleClass().add("btn-tile-box");
            btnBox.setMinWidth(Region.USE_PREF_SIZE);
            btnBox.setOnAction(ev -> {
                ev.consume();
                addProductToCart(item, 1, true);
                txtBarcodeOrCode.clear();
                txtBarcodeOrCode.requestFocus();
            });
            footer.getChildren().addAll(footerSp, btnBox);
        }

        tile.getChildren().addAll(topRow, midRow, footer);

        tile.setOnMouseClicked(ev -> {
            addProductToCart(item, 1, false);
            txtBarcodeOrCode.clear();
            txtBarcodeOrCode.requestFocus();
        });
        return tile;
    }

    private VBox createRightCartSection() {
        VBox box = new VBox(10);
        box.getStyleClass().add("billing-panel");

        // 1. Cart Header Row
        FlowPane tblHeader = new FlowPane(8, 4);
        tblHeader.setAlignment(Pos.CENTER_LEFT);

        Label lblCartTitle = new Label("Billing Cart");
        lblCartTitle.getStyleClass().add("text-section-title");
        lblCartTitle.setMinWidth(Region.USE_PREF_SIZE);

        lblItemCount = new Label("(0 items)");
        lblItemCount.getStyleClass().add("text-caption");
        lblItemCount.setMinWidth(Region.USE_PREF_SIZE);

        Button btnWeightAdjust = new Button("Kg / Price (F3)");
        btnWeightAdjust.getStyleClass().add("btn-primary-outline");
        btnWeightAdjust.setStyle("-fx-min-height: 30px; -fx-padding: 4px 10px; -fx-font-size: 12px;");
        btnWeightAdjust.setMinWidth(Region.USE_PREF_SIZE);
        btnWeightAdjust.setTooltip(new Tooltip("Adjust weight (100g, 250g, 500g, 1kg) or rate for selected cart item (F3)"));
        btnWeightAdjust.setOnAction(e -> openWeightAdjustForActiveItem());

        Label lblShortcuts = new Label("F2 Search · F3 Kg · F4 Mode · F5 Pay");
        lblShortcuts.getStyleClass().add("text-caption");

        tblHeader.getChildren().addAll(lblCartTitle, lblItemCount, btnWeightAdjust, lblShortcuts);

        // 2. Direct Cart Row Actions (Always Visible 1-Click Bar)
        HBox cartActionRow = new HBox(6);
        cartActionRow.setAlignment(Pos.CENTER_LEFT);

        Button btnActAdd = new Button("+1 Qty");
        Button btnActRem = new Button("-1 Qty");
        Button btnActDis = new Button("Discount");
        Button btnActPrice = new Button("Price");
        Button btnActFree = new Button("Free");
        Button btnActDel = new Button("Remove");

        for (Button b : List.of(btnActAdd, btnActRem, btnActDis, btnActPrice, btnActFree)) {
            b.getStyleClass().add("btn-subtle");
            b.setStyle("-fx-min-height: 30px; -fx-padding: 4px 10px; -fx-font-size: 12px;");
            b.setMaxWidth(Double.MAX_VALUE);
            HBox.setHgrow(b, Priority.ALWAYS);
        }
        btnActDel.getStyleClass().add("btn-danger");
        btnActDel.setStyle("-fx-min-height: 30px; -fx-padding: 4px 10px; -fx-font-size: 12px;");
        btnActDel.setMaxWidth(Double.MAX_VALUE);
        HBox.setHgrow(btnActDel, Priority.ALWAYS);

        btnActAdd.setOnAction(e -> modifySelectedCartQty(1));
        btnActRem.setOnAction(e -> modifySelectedCartQty(-1));
        btnActDis.setOnAction(e -> editSelectedCartDiscount());
        btnActPrice.setOnAction(e -> editSelectedCartPrice());
        btnActFree.setOnAction(e -> markSelectedCartItemFree());
        btnActDel.setOnAction(e -> deleteSelectedCartRow());
        cartActionRow.getChildren().addAll(btnActAdd, btnActRem, btnActDis, btnActPrice, btnActFree, btnActDel);

        // 3. Enterprise Cart Table
        tableCart = new TableView<>(cartItems);
        tableCart.getStyleClass().add("enterprise-table");
        tableCart.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_ALL_COLUMNS);
        tableCart.setPlaceholder(new EmptyState("cart", "Cart is Empty", "Scan a barcode, type a code, or click a product card."));
        VBox.setVgrow(tableCart, Priority.ALWAYS);

        TableColumn<SaleItem, Number> colIndex = new TableColumn<>("#");
        colIndex.setCellValueFactory(cell -> new SimpleIntegerProperty(cartItems.indexOf(cell.getValue()) + 1));
        colIndex.setMinWidth(34);
        colIndex.setMaxWidth(42);
        colIndex.setStyle("-fx-alignment: CENTER;");

        TableColumn<SaleItem, String> colName = new TableColumn<>("Product");
        colName.setCellValueFactory(cell -> new SimpleStringProperty(cell.getValue().getProductName()));
        colName.setMinWidth(180);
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
                VBox v = new VBox(1, en);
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
        colUnit.setMinWidth(82);
        colUnit.setMaxWidth(96);
        colUnit.setStyle("-fx-alignment: CENTER;");
        colUnit.setCellFactory(param -> new TableCell<>() {
            private final Button btnToggle = new Button();
            {
                btnToggle.setStyle("-fx-font-size: 11px; -fx-font-weight: 700; -fx-padding: 3px 8px; -fx-cursor: hand; -fx-background-radius: 5px; -fx-min-height: 26px;");
                btnToggle.setOnAction(e -> {
                    SaleItem item = getTableRow() != null ? getTableRow().getItem() : null;
                    if (item == null) return;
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
                                setStatus("No wholesale or box rate set for " + prod.getName() + ".", false);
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
                SaleItem itm = getTableRow() != null ? getTableRow().getItem() : null;
                if (empty || itm == null) {
                    setGraphic(null);
                    return;
                }
                String u = itm.getUnit() != null ? itm.getUnit().toUpperCase() : "PCS";
                int pack = packSizeFor(itm.getProductId());
                btnToggle.setTooltip(new Tooltip("Click to toggle Pc / WS / Box (" + pack + " pcs)"));
                if ("BOX".equals(u)) {
                    btnToggle.setText(pack > 1 ? "Box(" + pack + ")" : "Box");
                    btnToggle.setStyle("-fx-background-color: #EFF6FF; -fx-text-fill: #2563EB; -fx-border-color: #BFDBFE; -fx-border-radius: 5px; -fx-font-size: 11px; -fx-font-weight: 700; -fx-min-height: 26px;");
                } else if ("WS".equals(u)) {
                    btnToggle.setText("WS");
                    btnToggle.setStyle("-fx-background-color: #FFFBEB; -fx-text-fill: #D97706; -fx-border-color: #FDE68A; -fx-border-radius: 5px; -fx-font-size: 11px; -fx-font-weight: 700; -fx-min-height: 26px;");
                } else if (!"PCS".equals(u) && !u.isEmpty()) {
                    btnToggle.setText(itm.getUnit());
                    btnToggle.setStyle("-fx-background-color: #EFF6FF; -fx-text-fill: #1D4ED8; -fx-border-color: #BFDBFE; -fx-border-radius: 5px; -fx-font-size: 11px; -fx-font-weight: 700; -fx-min-height: 26px;");
                } else {
                    btnToggle.setText("Pc");
                    btnToggle.setStyle("-fx-background-color: #F0FDF4; -fx-text-fill: #16A34A; -fx-border-color: #BBF7D0; -fx-border-radius: 5px; -fx-font-size: 11px; -fx-font-weight: 700; -fx-min-height: 26px;");
                }
                setGraphic(btnToggle);
            }
        });

        TableColumn<SaleItem, Void> colRate = new TableColumn<>("Rate (₹)");
        colRate.setMinWidth(88);
        colRate.setMaxWidth(108);
        colRate.setStyle("-fx-alignment: CENTER-RIGHT;");
        colRate.setCellFactory(param -> new TableCell<>() {
            private final Button btnRate = new Button();
            {
                btnRate.getStyleClass().add("btn-subtle");
                btnRate.setStyle("-fx-font-size: 12px; -fx-font-weight: 700; -fx-padding: 3px 8px; -fx-min-height: 26px; -fx-text-fill: " + DesignTokens.PRIMARY + ";");
                btnRate.setTooltip(new Tooltip("Edit price or weight (Kg / g)"));
                btnRate.setOnAction(e -> {
                    SaleItem item = getTableRow() != null ? getTableRow().getItem() : null;
                    if (item != null) openWeightAndRateDialog(item);
                });
            }

            @Override
            protected void updateItem(Void val, boolean empty) {
                super.updateItem(val, empty);
                SaleItem itm = getTableRow() != null ? getTableRow().getItem() : null;
                if (empty || itm == null) {
                    setGraphic(null);
                } else {
                    btnRate.setText(FormatUtils.formatTwoDecimals(itm.getRate()));
                    setGraphic(btnRate);
                }
            }
        });

        TableColumn<SaleItem, Void> colQty = new TableColumn<>("Qty");
        colQty.setMinWidth(104);
        colQty.setMaxWidth(118);
        colQty.setStyle("-fx-alignment: CENTER;");
        colQty.setCellFactory(param -> new TableCell<>() {
            private final Button btnMinus = new Button("-");
            private final Label lblQty = new Label();
            private final Button btnPlus = new Button("+");
            private final HBox container = new HBox(4, btnMinus, lblQty, btnPlus);
            {
                btnMinus.getStyleClass().add("btn-subtle");
                btnMinus.setStyle("-fx-padding: 2px 7px; -fx-min-height: 26px; -fx-font-weight: 800;");
                btnPlus.getStyleClass().add("btn-subtle");
                btnPlus.setStyle("-fx-padding: 2px 7px; -fx-min-height: 26px; -fx-font-weight: 800;");
                lblQty.setStyle("-fx-font-weight: 700; -fx-min-width: 24px; -fx-alignment: CENTER;");
                container.setAlignment(Pos.CENTER);

                btnMinus.setOnAction(e -> {
                    SaleItem item = getTableRow() != null ? getTableRow().getItem() : null;
                    if (item == null) return;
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
                    SaleItem item = getTableRow() != null ? getTableRow().getItem() : null;
                    if (item == null) return;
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
                SaleItem itm = getTableRow() != null ? getTableRow().getItem() : null;
                if (empty || itm == null) {
                    setGraphic(null);
                } else {
                    lblQty.setText(String.valueOf(itm.getQty()));
                    setGraphic(container);
                }
            }
        });

        TableColumn<SaleItem, String> colGst = new TableColumn<>("GST %");
        colGst.setCellValueFactory(cell -> new SimpleStringProperty(String.format("%.1f%%", cell.getValue().getGstPercent())));
        colGst.setMinWidth(66);
        colGst.setMaxWidth(76);
        colGst.setStyle("-fx-alignment: CENTER;");

        TableColumn<SaleItem, String> colTotal = new TableColumn<>("Total (₹)");
        colTotal.setCellValueFactory(cell -> new SimpleStringProperty(FormatUtils.formatTwoDecimals(cell.getValue().getTotal())));
        colTotal.setMinWidth(92);
        colTotal.setStyle("-fx-alignment: CENTER-RIGHT; -fx-font-weight: 800; -fx-text-fill: #0F172A;");

        TableColumn<SaleItem, Void> colAction = new TableColumn<>("");
        colAction.setMinWidth(38);
        colAction.setMaxWidth(44);
        colAction.setSortable(false);
        colAction.setCellFactory(param -> new TableCell<>() {
            private final Button btnDel = new Button();
            {
                btnDel.setGraphic(IconFactory.createIcon("delete", DesignTokens.DANGER, 0.62));
                btnDel.getStyleClass().add("btn-action-icon");
                btnDel.setTooltip(new Tooltip("Remove item"));
                btnDel.setOnAction(e -> {
                    SaleItem item = getTableRow() != null ? getTableRow().getItem() : null;
                    if (item != null) {
                        cartItems.remove(item);
                        recalculateTotals();
                        txtBarcodeOrCode.requestFocus();
                    }
                });
            }

            @Override
            protected void updateItem(Void val, boolean empty) {
                super.updateItem(val, empty);
                setGraphic(empty ? null : btnDel);
            }
        });

        tableCart.getColumns().addAll(List.of(colIndex, colName, colUnit, colRate, colQty, colGst, colTotal, colAction));
        tableCart.setRowFactory(tv -> {
            TableRow<SaleItem> row = new TableRow<>();
            row.setOnMouseClicked(e -> {
                if (e.getClickCount() == 2 && !row.isEmpty()) {
                    openWeightAndRateDialog(row.getItem());
                }
            });
            return row;
        });

        // 4. Checkout Summary & Payment Actions
        VBox checkoutFooter = new VBox(10);
        checkoutFooter.getStyleClass().add("checkout-summary-box");

        HBox totalRow = new HBox(12);
        totalRow.setAlignment(Pos.CENTER_LEFT);

        lblSubtotal = new Label("Taxable: ₹0.00");
        lblSubtotal.getStyleClass().add("text-caption");

        lblGstTotal = new Label("GST (Incl. in MRP): ₹0.00");
        lblGstTotal.getStyleClass().add("text-caption");

        lblPointsLine = new Label();
        lblPointsLine.getStyleClass().add("text-caption");
        lblPointsLine.setStyle("-fx-text-fill: " + DesignTokens.WARNING + "; -fx-font-weight: 700;");
        lblPointsLine.setWrapText(true);
        lblPointsLine.setMinWidth(0);

        VBox summaryBox = new VBox(3, new HBox(12, lblSubtotal, lblGstTotal), lblPointsLine);
        summaryBox.setMinWidth(0);
        HBox.setHgrow(summaryBox, Priority.SOMETIMES);

        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);

        Label lblPayTag = new Label("PAYABLE");
        lblPayTag.getStyleClass().add("text-caption");
        lblPayTag.setStyle("-fx-font-weight: 700; -fx-letter-spacing: 0.6px;");

        lblGrandTotal = new Label("₹0.00");
        lblGrandTotal.setStyle("-fx-font-size: 34px; -fx-font-weight: 900; -fx-text-fill: " + DesignTokens.PRIMARY + ";");
        lblGrandTotal.setMinWidth(Region.USE_PREF_SIZE);

        VBox payableCol = new VBox(0, lblPayTag, lblGrandTotal);
        payableCol.setAlignment(Pos.CENTER_RIGHT);

        totalRow.getChildren().addAll(summaryBox, spacer, payableCol);

        // Quick Pay Methods + Primary Pay CTA
        HBox quickMethods = new HBox(8);
        Button btnPayCash = new Button("Cash");
        Button btnPayUpi = new Button("UPI / QR");
        Button btnPayCard = new Button("Card");
        Button btnPayCredit = new Button("Credit Sale");
        Button btnPayLoyalty = new Button("Loyalty");

        for (Button b : List.of(btnPayCash, btnPayUpi, btnPayCard, btnPayCredit, btnPayLoyalty)) {
            b.getStyleClass().add("btn-subtle");
            b.setMaxWidth(Double.MAX_VALUE);
            HBox.setHgrow(b, Priority.ALWAYS);
        }

        btnPayCash.setOnAction(e -> openPaymentDialog("CASH", false, false));
        btnPayUpi.setOnAction(e -> openPaymentDialog("UPI", false, false));
        btnPayCard.setOnAction(e -> openPaymentDialog("CARD", false, false));
        btnPayCredit.setOnAction(e -> openPaymentDialog("CASH", true, false));
        btnPayLoyalty.setOnAction(e -> openPaymentDialog("CASH", false, true));
        quickMethods.getChildren().addAll(btnPayCash, btnPayUpi, btnPayCard, btnPayCredit, btnPayLoyalty);

        Button btnCheckout = new Button("Checkout & Pay (F5)");
        btnCheckout.setGraphic(IconFactory.createIcon("check", "#FFFFFF", 0.78));
        btnCheckout.getStyleClass().add("btn-primary");
        btnCheckout.setPrefHeight(42);
        btnCheckout.setMaxWidth(Double.MAX_VALUE);
        btnCheckout.setOnAction(e -> openPaymentDialog("CASH", false, false));

        checkoutFooter.getChildren().addAll(totalRow, quickMethods, btnCheckout);
        box.getChildren().addAll(tblHeader, cartActionRow, tableCart, checkoutFooter);
        return box;
    }

    private SaleItem getTargetCartItem() {
        if (cartItems.isEmpty()) return null;
        SaleItem sel = tableCart != null ? tableCart.getSelectionModel().getSelectedItem() : null;
        return sel != null ? sel : cartItems.get(cartItems.size() - 1);
    }

    private void modifySelectedCartQty(int delta) {
        SaleItem item = getTargetCartItem();
        if (item == null) return;
        int next = item.getQty() + delta;
        if (next <= 0) {
            cartItems.remove(item);
        } else {
            item.setQty(next);
            calculateItemRow(item);
        }
        if (tableCart != null) tableCart.refresh();
        recalculateTotals();
        if (txtBarcodeOrCode != null) txtBarcodeOrCode.requestFocus();
    }

    private void deleteSelectedCartRow() {
        SaleItem item = getTargetCartItem();
        if (item == null) return;
        cartItems.remove(item);
        if (tableCart != null) tableCart.refresh();
        recalculateTotals();
        if (txtBarcodeOrCode != null) txtBarcodeOrCode.requestFocus();
    }

    private void markSelectedCartItemFree() {
        SaleItem item = getTargetCartItem();
        if (item == null) return;
        item.setRate(0.0);
        item.setDiscount(0.0);
        calculateItemRow(item);
        if (tableCart != null) tableCart.refresh();
        recalculateTotals();
        setStatus("Marked " + item.getProductName() + " as FREE (₹0.00)", true);
        if (txtBarcodeOrCode != null) txtBarcodeOrCode.requestFocus();
    }

    private void editSelectedCartDiscount() {
        SaleItem item = getTargetCartItem();
        if (item == null) return;
        Window owner = tableCart != null && tableCart.getScene() != null ? tableCart.getScene().getWindow() : null;
        AppDialog modal = new AppDialog(owner, "Item Discount", item.getProductName(), AppDialog.Size.SMALL);
        TextField txtDisc = new TextField(String.format(Locale.ENGLISH, "%.2f", item.getDiscount()));
        SelectAllOnFocus.attach(txtDisc);
        FormField fDisc = new FormField("Discount Amount (₹)", true, txtDisc);
        modal.setContent(new VBox(fDisc));

        Runnable apply = () -> {
            fDisc.clearError();
            try {
                double d = Double.parseDouble(txtDisc.getText().trim().replace(",", ""));
                if (d < 0) {
                    fDisc.setError("Discount cannot be negative.");
                    return;
                }
                item.setDiscount(d);
                calculateItemRow(item);
                if (tableCart != null) tableCart.refresh();
                recalculateTotals();
                modal.closeForce();
                if (txtBarcodeOrCode != null) txtBarcodeOrCode.requestFocus();
            } catch (NumberFormatException ex) {
                fDisc.setError("Enter a valid discount amount.");
            }
        };
        txtDisc.setOnAction(e -> apply.run());
        modal.getFooter().addCancel("Cancel", modal::closeForce);
        modal.getFooter().addPrimary("Apply Discount", apply);
        Platform.runLater(txtDisc::requestFocus);
        modal.showAndWait();
    }

    private void editSelectedCartPrice() {
        SaleItem item = getTargetCartItem();
        if (item == null) return;
        Window owner = tableCart != null && tableCart.getScene() != null ? tableCart.getScene().getWindow() : null;
        AppDialog modal = new AppDialog(owner, "Override Unit Price", item.getProductName(), AppDialog.Size.SMALL);
        TextField txtRate = new TextField(String.format(Locale.ENGLISH, "%.2f", item.getRate()));
        SelectAllOnFocus.attach(txtRate);
        FormField fRate = new FormField("New Unit Price (₹)", true, txtRate);
        modal.setContent(new VBox(fRate));

        Runnable apply = () -> {
            fRate.clearError();
            try {
                double r = Double.parseDouble(txtRate.getText().trim().replace(",", ""));
                if (r < 0) {
                    fRate.setError("Price cannot be negative.");
                    return;
                }
                item.setRate(r);
                calculateItemRow(item);
                if (tableCart != null) tableCart.refresh();
                recalculateTotals();
                modal.closeForce();
                if (txtBarcodeOrCode != null) txtBarcodeOrCode.requestFocus();
            } catch (NumberFormatException ex) {
                fRate.setError("Enter a valid price.");
            }
        };
        txtRate.setOnAction(e -> apply.run());
        modal.getFooter().addCancel("Cancel", modal::closeForce);
        modal.getFooter().addPrimary("Update Price", apply);
        Platform.runLater(txtRate::requestFocus);
        modal.showAndWait();
    }

    private void initDefaults() {
        currentCustomer = customerRepository.getOrCreateWalkInCustomer();
        autoFilledName = null;
        if (txtCustomerName != null) {
            if (nameSuggest != null) nameSuggest.setTextQuietly("");
            else txtCustomerName.setText("");
        }
        if (txtCustomerMobile != null) {
            if (mobileSuggest != null) mobileSuggest.setTextQuietly("");
            else txtCustomerMobile.setText("");
        }
        showPointsBadge(null);

        txtInvoiceNo.setText(settingsRepository.generateNextInvoiceNumber());

        reloadProductCache();
        showAllMatches = false;
        filterQuickProducts("");

        isWholesaleMode = false;
        if (btnRetailMode != null) btnRetailMode.setSelected(true);
        renderProductGrid();

        if (isEditMode && editingSale != null) {
            txtInvoiceNo.setText(editingSale.getInvoiceNo());
            if (editingSale.getCustomerName() != null && txtCustomerName != null) {
                txtCustomerName.setText(editingSale.getCustomerName());
            }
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
                    renderProductGrid();
                }
                recalculateTotals();
            }
        }
    }

    private List<Customer> getCachedCustomers() {
        if (customerCache.isEmpty()) {
            customerCache = customerRepository.findAll();
        }
        return customerCache;
    }

    private void reloadProductCache() {
        List<Product> fresh = productRepository.findAll();
        applyProductCache(fresh);
        customerCache = customerRepository.findAll();
        categoryNamesCache = categoryRepository.findAllNames();
    }

    private void applyProductCache(List<Product> fresh) {
        productCache = fresh != null ? fresh : new ArrayList<>();
        productByIdCache.clear();
        for (Product p : productCache) {
            productByIdCache.put(p.getId(), p);
        }
    }

    /** Refreshes product list and categories off the UI thread without clearing the active cart or held bills. */
    public void refreshCatalog() {
        java.util.concurrent.CompletableFuture.supplyAsync(() -> {
            List<Product> freshProds = productRepository.findAll();
            List<Customer> freshCusts = customerRepository.findAll();
            List<String> freshCats = categoryRepository.findAllNames();
            return new Object[]{freshProds, freshCusts, freshCats};
        }).thenAccept(res -> Platform.runLater(() -> {
            @SuppressWarnings("unchecked")
            List<Product> freshProds = (List<Product>) res[0];
            @SuppressWarnings("unchecked")
            List<Customer> freshCusts = (List<Customer>) res[1];
            @SuppressWarnings("unchecked")
            List<String> freshCats = (List<String>) res[2];
            applyProductCache(freshProds);
            customerCache = freshCusts != null ? freshCusts : new ArrayList<>();
            categoryNamesCache = freshCats != null ? freshCats : new ArrayList<>();
            if (categoryPillsBar != null) {
                buildCategoryPills();
            }
            String query = txtBarcodeOrCode != null && txtBarcodeOrCode.getText() != null
                    ? txtBarcodeOrCode.getText() : "";
            filterQuickProducts(query);
        }));
    }

    private int packSizeFor(int productId) {
        Product cached = productByIdCache.get(productId);
        if (cached != null) {
            return cached.getPackSize() > 0 ? cached.getPackSize() : 1;
        }
        return productRepository.findById(productId)
                .map(p -> p.getPackSize() > 0 ? p.getPackSize() : 1)
                .orElse(1);
    }

    private void filterQuickProducts(String query) {
        if (productCache.isEmpty()) reloadProductCache();
        String q = query != null ? query.trim() : "";

        List<Product> inCategory = productCache.stream()
                .filter(p -> "ALL".equals(selectedCategory)
                        || (p.getCategoryName() != null && p.getCategoryName().equalsIgnoreCase(selectedCategory)))
                .collect(Collectors.toList());

        List<Product> allRanked = ProductRepository.rank(inCategory, q, Math.max(inCategory.size(), 1));
        totalMatchingCount = allRanked.size();

        int limit = showAllMatches ? totalMatchingCount : DEFAULT_RESULT_LIMIT;
        currentFilteredProducts = allRanked.size() > limit
                ? new ArrayList<>(allRanked.subList(0, limit))
                : allRanked;

        if (lblCatalogMatchInfo != null && btnShowAllMatches != null) {
            boolean limited = totalMatchingCount > currentFilteredProducts.size();
            lblCatalogMatchInfo.setText(limited
                    ? "Showing top " + currentFilteredProducts.size() + " of " + totalMatchingCount + " items"
                    : totalMatchingCount + " item" + (totalMatchingCount == 1 ? "" : "s") + " in view");
            btnShowAllMatches.setVisible(limited);
            btnShowAllMatches.setManaged(limited);
            btnShowAllMatches.setText("Show All (" + totalMatchingCount + ")");
        }

        renderProductGrid();
    }

    private void handleScanOrCodeInput() {
        String rawInput = txtBarcodeOrCode.getText().trim();
        if (rawInput.isEmpty()) return;

        boolean isBox = false;
        String input = rawInput;
        if (input.toLowerCase().endsWith("b") && input.length() > 1 && Character.isDigit(input.charAt(0))) {
            isBox = true;
            input = input.substring(0, input.length() - 1).trim();
        } else if (input.toLowerCase().endsWith("box") && input.length() > 3 && Character.isDigit(input.charAt(0))) {
            isBox = true;
            input = input.substring(0, input.length() - 3).trim();
        }

        Optional<Product> prodOpt = productRepository.findByBarcode(input);
        if (prodOpt.isEmpty()) {
            if (!currentFilteredProducts.isEmpty()) {
                prodOpt = Optional.of(currentFilteredProducts.get(0));
            } else {
                List<Product> matches = productRepository.search(input);
                if (!matches.isEmpty()) prodOpt = Optional.of(matches.get(0));
            }
        }

        if (prodOpt.isPresent()) {
            Product p = prodOpt.get();
            if (isBox && (p.getPackSize() <= 1 || p.getBoxSellingPrice() <= 0)) {
                addProductToCart(p, 1, true);
                txtBarcodeOrCode.clear();
                return;
            }
            addProductToCartInternal(p, 1, isBox);
            boolean useWs = !isBox && isWholesaleMode && p.getWholesaleRate() > 0;
            double rate = isBox ? p.getBoxSellingPrice() : (useWs ? p.getWholesaleRate() : p.getSellingRate());
            String unitLabel = isBox ? "Box" : (useWs ? "Wholesale" : "Piece");
            if (!warnIfOverStock(p)) {
                String note = (!isBox && isWholesaleMode && p.getWholesaleRate() <= 0)
                        ? " (No wholesale rate set - used retail)"
                        : "";
                setStatus("Added " + unitLabel + ": " + p.getName() + " · " + FormatUtils.formatCurrency(rate)
                        + " · Stock: " + p.getCurrentStock() + note, true);
            }
            txtBarcodeOrCode.clear();
        } else {
            setStatus("Product not found for: " + rawInput + " — try name, Tamil name, or code", false);
            txtBarcodeOrCode.selectAll();
        }
    }

    private void addProductToCart(Product p, int qty, boolean isBox) {
        addProductToCartInternal(p, qty, isBox);
        warnIfOverStock(p);
    }

    private int piecesInCart(Product p) {
        int pcs = 0;
        for (SaleItem it : cartItems) {
            if (it.getProductId() == p.getId()) {
                String u = it.getUnit() != null ? it.getUnit().trim().toUpperCase() : "PCS";
                if ("BOX".equals(u)) {
                    pcs += it.getQty() * Math.max(1, p.getPackSize());
                } else if (u.endsWith("KG")) {
                    try {
                        pcs += (int) Math.round(it.getQty() * Double.parseDouble(u.substring(0, u.length() - 2).trim()));
                    } catch (NumberFormatException ex) { pcs += it.getQty(); }
                } else if (u.endsWith("G")) {
                    try {
                        pcs += (int) Math.round(it.getQty() * (Double.parseDouble(u.substring(0, u.length() - 1).trim()) / 1000.0));
                    } catch (NumberFormatException ex) { pcs += it.getQty(); }
                } else {
                    pcs += it.getQty();
                }
            }
        }
        return pcs;
    }

    private void openWeightAdjustForActiveItem() {
        if (cartItems.isEmpty()) {
            setStatus("Add a product to cart first, then adjust Kg / Grams / Price (F3).", false);
            return;
        }
        SaleItem target = tableCart.getSelectionModel().getSelectedItem();
        if (target == null) target = cartItems.get(cartItems.size() - 1);
        openWeightAndRateDialog(target);
    }

    private void openWeightAndRateDialog(SaleItem item) {
        if (item == null) return;
        Product prod = productRepository.findById(item.getProductId()).orElse(null);
        double catalogRate = prod != null
                ? (isWholesaleMode && prod.getWholesaleRate() > 0 ? prod.getWholesaleRate() : prod.getSellingRate())
                : item.getRate();
        double catalogMrp = prod != null ? prod.getMrp() : item.getMrp();

        Window owner = txtBarcodeOrCode != null && txtBarcodeOrCode.getScene() != null
                ? txtBarcodeOrCode.getScene().getWindow() : null;
        AppDialog dialog = new AppDialog(
                owner,
                "Weight (Kg / g) & Price Adjuster",
                item.getProductName() + " · Base 1 Kg / 1 Pc Rate: " + FormatUtils.formatCurrency(catalogRate),
                AppDialog.Size.MEDIUM
        );

        VBox content = new VBox(14);

        TextField txtBaseRate = new TextField(FormatUtils.formatTwoDecimals(catalogRate).replace(",", ""));
        TextField txtGrams = new TextField();
        txtGrams.setPromptText("e.g. 100, 250, 500");
        TextField txtUnitLabel = new TextField(item.getUnit() != null ? item.getUnit() : "PCS");
        TextField txtQty = new TextField(String.valueOf(item.getQty()));
        TextField txtLineRate = new TextField(FormatUtils.formatTwoDecimals(item.getRate()).replace(",", ""));
        Label lblLineTotal = new Label("Line Total: " + FormatUtils.formatCurrency(item.getTotal()));
        lblLineTotal.setStyle("-fx-font-size: 16px; -fx-font-weight: 800; -fx-text-fill: " + DesignTokens.SUCCESS + ";");

        final double[] activeRatio = { 1.0 };
        String curUnitU = item.getUnit() != null ? item.getUnit().trim().toUpperCase() : "PCS";
        if (curUnitU.endsWith("KG")) {
            try { activeRatio[0] = Double.parseDouble(curUnitU.substring(0, curUnitU.length() - 2).trim()); }
            catch (NumberFormatException ignored) {}
        } else if (curUnitU.endsWith("G")) {
            try {
                double gm = Double.parseDouble(curUnitU.substring(0, curUnitU.length() - 1).trim());
                activeRatio[0] = gm / 1000.0;
                txtGrams.setText(gm == Math.floor(gm) ? String.valueOf((int) gm) : String.valueOf(gm));
            } catch (NumberFormatException ignored) {}
        }
        final boolean[] programmatic = { false };

        Runnable refreshLineTotal = () -> {
            try {
                double r = Double.parseDouble(txtLineRate.getText().trim().replace(",", ""));
                int q = Math.max(1, Integer.parseInt(txtQty.getText().trim()));
                lblLineTotal.setText("Line Total: " + FormatUtils.formatCurrency(r * q));
            } catch (Exception ignored) {
                lblLineTotal.setText("Line Total: ₹0.00");
            }
        };

        Runnable recalcFromRatio = () -> {
            programmatic[0] = true;
            try {
                double base = Double.parseDouble(txtBaseRate.getText().trim().replace(",", ""));
                double calc = Math.round(base * activeRatio[0] * 100.0) / 100.0;
                txtLineRate.setText(String.format(Locale.ENGLISH, "%.2f", calc));
                refreshLineTotal.run();
            } catch (Exception ignored) {
            } finally {
                programmatic[0] = false;
            }
        };

        FlowPane presetBar = new FlowPane(6, 6);
        Object[][] presets = {
                { "50 g", "50g", 0.05, "50" },
                { "100 g", "100g", 0.10, "100" },
                { "150 g", "150g", 0.15, "150" },
                { "200 g", "200g", 0.20, "200" },
                { "250 g (¼ Kg)", "250g", 0.25, "250" },
                { "500 g (½ Kg)", "500g", 0.50, "500" },
                { "750 g (¾ Kg)", "750g", 0.75, "750" },
                { "1 Kg", "1kg", 1.00, "1000" },
                { "1.5 Kg", "1.5kg", 1.50, "1500" },
                { "2 Kg", "2kg", 2.00, "2000" },
                { "5 Kg", "5kg", 5.00, "5000" },
                { "1 Pc (Reset)", "PCS", 1.00, "" }
        };
        for (Object[] pDef : presets) {
            Button btn = new Button((String) pDef[0]);
            String uLbl = (String) pDef[1];
            double ratio = (Double) pDef[2];
            String gmStr = (String) pDef[3];
            btn.getStyleClass().add("btn-primary-outline");
            btn.setStyle("-fx-padding: 4px 10px; -fx-font-size: 12px; -fx-min-height: 30px;");
            btn.setOnAction(ev -> {
                programmatic[0] = true;
                activeRatio[0] = ratio;
                txtUnitLabel.setText(uLbl);
                txtGrams.setText(gmStr);
                programmatic[0] = false;
                recalcFromRatio.run();
                txtLineRate.requestFocus();
                txtLineRate.selectAll();
            });
            presetBar.getChildren().add(btn);
        }

        txtBaseRate.textProperty().addListener((o, ov, nv) -> { if (!programmatic[0]) recalcFromRatio.run(); });
        txtGrams.textProperty().addListener((o, ov, nv) -> {
            if (programmatic[0] || nv == null || nv.isBlank()) return;
            try {
                double gm = Double.parseDouble(nv.trim());
                if (gm > 0) {
                    activeRatio[0] = gm / 1000.0;
                    programmatic[0] = true;
                    txtUnitLabel.setText(gm >= 1000 && gm % 1000 == 0
                            ? ((int) (gm / 1000)) + "kg"
                            : (gm == Math.floor(gm) ? ((int) gm) + "g" : gm + "g"));
                    programmatic[0] = false;
                    recalcFromRatio.run();
                }
            } catch (NumberFormatException ignored) {}
        });
        txtLineRate.textProperty().addListener((o, ov, nv) -> refreshLineTotal.run());
        txtQty.textProperty().addListener((o, ov, nv) -> refreshLineTotal.run());

        FormField fBase = new FormField("1 Kg / Base Rate (₹)", false, txtBaseRate);
        FormField fGrams = new FormField("Custom Grams (g)", false, txtGrams);
        FormField fUnit = new FormField("Unit / Weight Label", false, txtUnitLabel);
        FormField fQty = new FormField("Qty (Packs)", false, txtQty);
        FormField fPrice = new FormField("Final Unit Rate (₹)", true, txtLineRate);

        FormSection secWeights = new FormSection("Quick Weight Presets", null, 1);
        secWeights.add(presetBar, 0, 0);

        FormSection secCustom = new FormSection("Custom Weight & Rate", null, 2);
        secCustom.add(fBase, 0, 0)
                 .add(fGrams, 1, 0)
                 .add(fUnit, 0, 1)
                 .add(fQty, 1, 1)
                 .add(fPrice, 0, 2);

        content.getChildren().addAll(secWeights, secCustom);
        dialog.setContent(content);

        Runnable doApply = () -> {
            fPrice.clearError();
            try {
                double newRate = Double.parseDouble(txtLineRate.getText().trim().replace(",", ""));
                int newQty = Math.max(1, Integer.parseInt(txtQty.getText().trim()));
                if (newRate < 0) {
                    fPrice.setError("Price cannot be negative.");
                    return;
                }
                String newUnit = txtUnitLabel.getText().trim();
                if (newUnit.isEmpty()) newUnit = "PCS";

                item.setUnit(newUnit);
                item.setQty(newQty);
                item.setRate(newRate);
                if (catalogMrp > 0) {
                    double scaledMrp = Math.round(catalogMrp * activeRatio[0] * 100.0) / 100.0;
                    item.setMrp(Math.max(newRate, scaledMrp));
                } else {
                    item.setMrp(newRate);
                }
                calculateItemRow(item);
                tableCart.refresh();
                recalculateTotals();
                setStatus("Updated: " + item.getProductName() + " [" + newUnit + " × " + newQty + "] @ "
                        + FormatUtils.formatCurrency(newRate), true);
                dialog.closeForce();
                if (txtBarcodeOrCode != null) txtBarcodeOrCode.requestFocus();
            } catch (NumberFormatException ex) {
                fPrice.setError("Enter valid numbers for Price and Qty.");
            }
        };

        for (TextField tf : new TextField[] { txtBaseRate, txtGrams, txtUnitLabel, txtQty, txtLineRate }) {
            SelectAllOnFocus.attach(tf);
            tf.setOnAction(ev -> doApply.run());
        }

        dialog.getFooter().addLeft(lblLineTotal);
        dialog.getFooter().addCancel("Cancel", dialog::closeForce);
        dialog.getFooter().addPrimary("Apply to Bill", doApply);

        Platform.runLater(() -> {
            txtLineRate.requestFocus();
            txtLineRate.selectAll();
        });
        dialog.showAndWait();
    }

    private boolean warnIfOverStock(Product p) {
        int inCart = piecesInCart(p);
        if (inCart > p.getCurrentStock()) {
            setStatus("Warning: " + p.getName() + " has only " + Math.max(0, p.getCurrentStock())
                    + " in stock, bill has " + inCart + ".", false);
            return true;
        }
        return false;
    }

    private void addProductToCartInternal(Product p, int qty, boolean isBox) {
        if (isBox && (p.getPackSize() <= 1 || p.getBoxSellingPrice() <= 0)) {
            isBox = false;
            setStatus("No box rate set for " + p.getName() + " — added as piece.", false);
        }
        boolean useWholesale = !isBox && isWholesaleMode && p.getWholesaleRate() > 0;
        String targetUnit = isBox ? "BOX" : (useWholesale ? "WS" : "PCS");
        double targetRate = isBox ? p.getBoxSellingPrice() : (useWholesale ? p.getWholesaleRate() : p.getSellingRate());

        for (SaleItem item : cartItems) {
            if (item.getProductId() == p.getId() && targetUnit.equalsIgnoreCase(item.getUnit())) {
                item.setQty(item.getQty() + qty);
                calculateItemRow(item);
                tableCart.refresh();
                recalculateTotals();
                return;
            }
        }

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
        double rawTotal = 0.0;
        double taxable = 0.0;
        double tax = 0.0;
        int totalItems = 0;

        for (SaleItem item : cartItems) {
            rawTotal += item.getTotal();
            taxable += item.getTaxableAmount();
            tax += (item.getCgst() + item.getSgst());
            totalItems += item.getQty();
        }

        double grandTotal = roundOffAmount(rawTotal);
        double roundOff = Math.round((grandTotal - rawTotal) * 100.0) / 100.0;

        lblItemCount.setText("(" + totalItems + " items)");
        lblSubtotal.setText("Taxable: " + FormatUtils.formatCurrency(taxable));
        String gstText = "GST (Incl. in MRP): " + FormatUtils.formatCurrency(tax);
        if (Math.abs(roundOff) >= 0.005) {
            String sign = roundOff > 0 ? "+" : "-";
            gstText += "  ·  Round Off: " + sign + FormatUtils.formatCurrency(Math.abs(roundOff));
        }
        lblGstTotal.setText(gstText);
        lblGrandTotal.setText(FormatUtils.formatCurrency(grandTotal));
        updatePointsLine();
    }

    private double calculateRawTotalValue() {
        return cartItems.stream().mapToDouble(SaleItem::getTotal).sum();
    }

    private double calculateGrandTotalValue() {
        return roundOffAmount(calculateRawTotalValue());
    }

    /** Rounds bill total to whole rupees: <= 30 paise rounds down, > 30 paise rounds up. */
    public static double roundOffAmount(double rawTotal) {
        if (rawTotal <= 0.0) return 0.0;
        long totalPaise = Math.round(rawTotal * 100.0);
        long rupees = totalPaise / 100;
        long paise = totalPaise % 100;
        return paise > 30 ? (double) (rupees + 1) : (double) rupees;
    }

    // --------------------------------------------------------------------------
    // PAYMENT & CHECKOUT DIALOG (Single Shared Finalization Path)
    // --------------------------------------------------------------------------
    private void openPaymentDialog() {
        openPaymentDialog("CASH", false, false);
    }

    private void openPaymentDialog(String defaultMethod, boolean precheckCredit, boolean precheckLoyalty) {
        if (cartItems.isEmpty()) {
            AlertUtils.showWarning("Empty Cart", "Please scan or add products before checkout.");
            if (txtBarcodeOrCode != null) txtBarcodeOrCode.requestFocus();
            return;
        }
        if (!checkMobileForBill()) return;

        final double grandTotal = calculateGrandTotalValue();

        LoyaltyService.Rules rules = LoyaltyService.loadRules();
        Customer pointsCustomer = findPointsCustomer();
        int balance = pointsCustomer != null ? LoyaltyService.getBalance(pointsCustomer.getId()) : 0;
        if (isEditMode && editingSale != null && pointsCustomer != null
                && editingSale.getCustomerId() == pointsCustomer.getId()) {
            balance += editingSale.getPointsRedeemed() - editingSale.getPointsEarned();
        }
        final int availablePoints = Math.max(0, balance);
        final int maxUse = LoyaltyService.maxRedeemable(availablePoints, grandTotal, rules);
        final int[] pointsUsed = { 0 };

        Window owner = txtBarcodeOrCode != null && txtBarcodeOrCode.getScene() != null
                ? txtBarcodeOrCode.getScene().getWindow() : null;
        AppDialog dialog = new AppDialog(
                owner,
                "Complete Payment",
                "Invoice " + txtInvoiceNo.getText() + " · Verify payment method, loyalty points, and tender.",
                AppDialog.Size.MEDIUM
        );

        VBox content = new VBox(14);

        // Payable Summary Banner
        VBox totalCard = new VBox(4);
        totalCard.setAlignment(Pos.CENTER);
        totalCard.setStyle("-fx-background-color: " + DesignTokens.PRIMARY_LIGHT
                + "; -fx-border-color: " + DesignTokens.PRIMARY_BORDER
                + "; -fx-border-radius: 8px; -fx-background-radius: 8px; -fx-padding: 14px;");

        Label lblTag = new Label("AMOUNT PAYABLE");
        lblTag.setStyle("-fx-font-size: 11px; -fx-font-weight: 700; -fx-text-fill: " + DesignTokens.PRIMARY + ";");
        Label lblAmt = new Label(FormatUtils.formatCurrency(grandTotal));
        lblAmt.setStyle("-fx-font-size: 32px; -fx-font-weight: 900; -fx-text-fill: " + DesignTokens.TEXT_PRIMARY + ";");
        Label lblAmtNote = new Label("");
        lblAmtNote.getStyleClass().add("text-caption");
        totalCard.getChildren().addAll(lblTag, lblAmt, lblAmtNote);

        // Loyalty Points Section
        VBox pointsBox = new VBox(8);
        pointsBox.getStyleClass().add("form-section-box");
        ToggleButton btnUsePoints = new ToggleButton("Use Points");
        btnUsePoints.getStyleClass().add("btn-primary-outline");
        btnUsePoints.setMinWidth(Region.USE_PREF_SIZE);

        TextField txtPoints = new TextField(String.valueOf(maxUse));
        txtPoints.setPrefWidth(82);
        txtPoints.setAlignment(Pos.CENTER);
        // Prevent pressing Enter inside txtPoints from submitting payment accidentally
        txtPoints.setOnAction(javafx.event.Event::consume);

        Button btnMaxPoints = new Button("Max (" + maxUse + ")");
        btnMaxPoints.getStyleClass().add("btn-subtle");
        btnMaxPoints.setMinWidth(Region.USE_PREF_SIZE);
        btnMaxPoints.setOnAction(e -> {
            btnUsePoints.setSelected(true);
            txtPoints.setText(String.valueOf(maxUse));
        });

        Label lblPointsDiscount = new Label();
        lblPointsDiscount.setStyle("-fx-font-size: 12px; -fx-font-weight: 700; -fx-text-fill: " + DesignTokens.SUCCESS + ";");

        Label lblEarnPreview = new Label();
        lblEarnPreview.getStyleClass().add("text-caption");

        boolean wholesaleBill = isWholesaleMode || hasWholesaleLines();
        if (!wholesaleBill && rules.enabled && pointsCustomer != null) {
            Label lblBal = new Label(pointsCustomer.getName() + " has " + availablePoints + " pts (worth "
                    + FormatUtils.formatCurrency(availablePoints * rules.pointValue) + ")");
            lblBal.setStyle("-fx-font-weight: 700; -fx-font-size: 12.5px; -fx-text-fill: " + DesignTokens.TEXT_PRIMARY + ";");
            pointsBox.getChildren().add(lblBal);
            if (maxUse > 0) {
                HBox useRow = new HBox(8, btnUsePoints, txtPoints, btnMaxPoints, lblPointsDiscount);
                useRow.setAlignment(Pos.CENTER_LEFT);
                txtPoints.setDisable(true);
                pointsBox.getChildren().add(useRow);
            } else {
                btnUsePoints.setDisable(true);
                Label lblMin = new Label("No redeemable points available for this bill.");
                lblMin.getStyleClass().add("text-caption");
                pointsBox.getChildren().add(new HBox(8, btnUsePoints, lblMin));
            }
            pointsBox.getChildren().add(lblEarnPreview);
        } else if (!wholesaleBill && rules.enabled && MobileUtils.isValid(txtCustomerMobile.getText())) {
            LoyaltyService.BillPointsBreakdown bd = LoyaltyService.previewBreakdown(new ArrayList<>(cartItems),
                    grandTotal, grandTotal);
            String note = bd.thresholdMet()
                    ? "will be saved & earn +" + bd.awardedPoints() + " pts (" + bd.formatCategories() + ")."
                    : "will be saved. Spend " + FormatUtils.formatCurrency(Math.max(0, bd.minBillAmount() - grandTotal))
                            + " more for category pts.";
            Label lblNew = new Label("New customer: " + MobileUtils.clean(txtCustomerMobile.getText()) + " " + note);
            lblNew.setWrapText(true);
            lblNew.getStyleClass().add("text-caption");
            pointsBox.getChildren().add(lblNew);
        } else if (!wholesaleBill && rules.enabled) {
            Label lblHint = new Label("Enter a customer mobile number on the top bar to earn & redeem loyalty points.");
            lblHint.getStyleClass().add("text-caption");
            pointsBox.getChildren().add(lblHint);
        }

        // Payment Method Selector
        Label lblMethodTag = new Label("Payment Method");
        lblMethodTag.getStyleClass().add("text-field-label");

        ToggleGroup methodGroup = new ToggleGroup();
        ToggleButton btnCash = new ToggleButton("CASH");
        ToggleButton btnUpi = new ToggleButton("UPI / QR");
        ToggleButton btnCard = new ToggleButton("CARD");
        ToggleButton btnSplit = new ToggleButton("SPLIT");
        for (ToggleButton tb : List.of(btnCash, btnUpi, btnCard, btnSplit)) {
            tb.setToggleGroup(methodGroup);
            tb.setMaxWidth(Double.MAX_VALUE);
            HBox.setHgrow(tb, Priority.ALWAYS);
            tb.getStyleClass().add("pay-method-toggle");
        }
        if ("UPI".equalsIgnoreCase(defaultMethod)) btnUpi.setSelected(true);
        else if ("CARD".equalsIgnoreCase(defaultMethod)) btnCard.setSelected(true);
        else btnCash.setSelected(true);
        HBox methodBox = new HBox(8, btnCash, btnUpi, btnCard, btnSplit);

        // Live UPI QR Card
        CompanySettings upiCompany = new SettingsRepository().getCompanySettings();
        VBox upiQrCard = new VBox(6);
        upiQrCard.setAlignment(Pos.CENTER);
        upiQrCard.setStyle("-fx-background-color: " + DesignTokens.BG_APP
                + "; -fx-border-color: " + DesignTokens.PRIMARY_BORDER
                + "; -fx-border-radius: 8px; -fx-background-radius: 8px; -fx-padding: 10px;");
        Label lblUpiHead = new Label("Scan & Pay via UPI");
        lblUpiHead.setStyle("-fx-font-size: 12px; -fx-font-weight: 800; -fx-text-fill: " + DesignTokens.PRIMARY + ";");
        StackPane upiQrHolder = new StackPane();
        Label lblUpiId = new Label("UPI ID: " + ReceiptPrinter.resolveUpiId(upiCompany));
        lblUpiId.getStyleClass().add("text-caption");
        upiQrCard.getChildren().addAll(lblUpiHead, upiQrHolder, lblUpiId);
        boolean showUpiInitially = btnUpi.isSelected();
        upiQrCard.setVisible(showUpiInitially);
        upiQrCard.setManaged(showUpiInitially);

        // Amount Received & Balance Calculator
        TextField txtReceived = new TextField(String.format(Locale.ENGLISH, "%.2f", grandTotal));
        txtReceived.setStyle("-fx-font-size: 18px; -fx-font-weight: 800; -fx-min-height: 44px;");
        SelectAllOnFocus.attach(txtReceived);
        // Require explicit button click for payment confirmation (never accidental Enter submit)
        txtReceived.setOnAction(javafx.event.Event::consume);
        FormField fRec = new FormField("Amount Received (₹)", true, txtReceived);

        Label lblChange = new Label("₹0.00");
        lblChange.setStyle("-fx-font-size: 16px; -fx-font-weight: 800; -fx-text-fill: " + DesignTokens.SUCCESS + ";");
        FormField fChange = new FormField("Change / Credit Due", false, lblChange);

        FormSection calcSection = new FormSection("Tender & Balance", null, 2);
        calcSection.add(fRec, 0, 0).add(fChange, 1, 0);

        HBox quickNotesBox = new HBox(8);
        quickNotesBox.setAlignment(Pos.CENTER_LEFT);

        DoubleSupplier due = () -> Math.max(0, grandTotal - pointsUsed[0] * rules.pointValue);

        Runnable updateChange = () -> {
            fRec.clearError();
            try {
                double rec = Double.parseDouble(txtReceived.getText().trim());
                double change = rec - due.getAsDouble();
                if (change >= -0.005) {
                    lblChange.setText("Change: " + FormatUtils.formatCurrency(Math.max(0, change)));
                    lblChange.setStyle("-fx-font-size: 15px; -fx-font-weight: 800; -fx-text-fill: " + DesignTokens.SUCCESS + ";");
                } else {
                    lblChange.setText("Credit Due: " + FormatUtils.formatCurrency(Math.abs(change)));
                    lblChange.setStyle("-fx-font-size: 15px; -fx-font-weight: 800; -fx-text-fill: " + DesignTokens.DANGER + ";");
                }
            } catch (Exception ex) {
                lblChange.setText("₹0.00");
            }
        };
        txtReceived.textProperty().addListener((obs, oldV, newV) -> updateChange.run());

        Runnable refreshAmounts = () -> {
            double d = due.getAsDouble();
            lblAmt.setText(FormatUtils.formatCurrency(d));
            lblAmtNote.setText(pointsUsed[0] > 0
                    ? "Bill " + FormatUtils.formatCurrency(grandTotal) + " − " + pointsUsed[0] + " pts ("
                            + FormatUtils.formatCurrency(pointsUsed[0] * rules.pointValue) + ")"
                    : "");
            txtReceived.setText(String.format(Locale.ENGLISH, "%.2f", d));
            ImageView qrIv = ReceiptPrinter.generateQrView(ReceiptPrinter.buildUpiPayload(upiCompany, d), 116);
            if (qrIv != null) upiQrHolder.getChildren().setAll(qrIv);
            else upiQrHolder.getChildren().clear();

            quickNotesBox.getChildren().clear();
            LinkedHashSet<Integer> notes = new LinkedHashSet<>();
            for (double note : new double[] { d, Math.ceil(d / 50) * 50, Math.ceil(d / 100) * 100, 500, 1000, 2000 }) {
                if (note >= d && note > 0) notes.add((int) Math.ceil(note));
            }
            for (int note : notes) {
                Button btnNote = new Button("₹" + note);
                btnNote.getStyleClass().add("btn-subtle");
                btnNote.setOnAction(e -> txtReceived.setText(String.format(Locale.ENGLISH, "%.2f", (double) note)));
                quickNotesBox.getChildren().add(btnNote);
            }
            Button btnCreditDue = new Button("Credit / Due (₹0)");
            btnCreditDue.getStyleClass().add("btn-danger");
            btnCreditDue.setOnAction(e -> txtReceived.setText("0.00"));
            quickNotesBox.getChildren().add(btnCreditDue);

            if (pointsCustomer != null && rules.enabled) {
                LoyaltyService.BillPointsBreakdown bd = LoyaltyService.previewBreakdown(new ArrayList<>(cartItems), d, grandTotal);
                String catStr = bd.formatCategories();
                if (bd.thresholdMet()) {
                    int newTotal = Math.max(0, availablePoints - pointsUsed[0] + bd.awardedPoints());
                    lblEarnPreview.setText("Earns +" + bd.awardedPoints() + " pts (" + catStr + ") · New balance: " + newTotal + " pts");
                } else if (bd.potentialPoints() > 0) {
                    double rem = Math.max(0, bd.minBillAmount() - grandTotal);
                    lblEarnPreview.setText("Add " + FormatUtils.formatCurrency(rem) + " more to earn +" + bd.potentialPoints() + " pts");
                } else {
                    lblEarnPreview.setText(hasWholesaleLines() ? "Wholesale items do not earn loyalty points." : "");
                }
            }
            updateChange.run();
        };

        Runnable readPoints = () -> {
            int p = 0;
            if (btnUsePoints.isSelected()) {
                try { p = Integer.parseInt(txtPoints.getText().trim()); }
                catch (Exception ignored) {}
                p = Math.max(0, Math.min(p, maxUse));
            }
            pointsUsed[0] = p;
            if (btnUsePoints.isSelected() && p > 0) {
                btnUsePoints.setText("Using " + p + " pts");
                lblPointsDiscount.setText("-" + FormatUtils.formatCurrency(p * rules.pointValue));
            } else {
                btnUsePoints.setText("Use Points");
                lblPointsDiscount.setText("");
            }
            refreshAmounts.run();
        };
        btnUsePoints.selectedProperty().addListener((obs, o, n) -> {
            txtPoints.setDisable(!n);
            if (n && (txtPoints.getText().isBlank() || "0".equals(txtPoints.getText().trim()))) {
                txtPoints.setText(String.valueOf(maxUse));
            }
            readPoints.run();
        });
        txtPoints.textProperty().addListener((obs, o, n) -> readPoints.run());
        refreshAmounts.run();
        if (precheckLoyalty && maxUse > 0) btnUsePoints.setSelected(true);
        if (precheckCredit) txtReceived.setText("0.00");

        btnUpi.selectedProperty().addListener((obs, o, n) -> {
            upiQrCard.setVisible(n);
            upiQrCard.setManaged(n);
            dialog.getStage().sizeToScene();
        });

        content.getChildren().add(totalCard);
        if (!pointsBox.getChildren().isEmpty()) content.getChildren().add(pointsBox);
        content.getChildren().addAll(new VBox(6, lblMethodTag, methodBox), upiQrCard, calcSection, quickNotesBox);
        dialog.setContent(content);

        // Footer with Duplicate Submission Guard + Pay Without Print & Pay & Print
        final boolean[] submitting = { false };
        dialog.setBeforeCloseGuard(() -> !submitting[0]);

        dialog.getFooter().addCancel("Cancel", dialog::requestClose);
        CheckBox chkSendWhatsApp = new CheckBox("Send WhatsApp");
        chkSendWhatsApp.setStyle("-fx-font-weight: 600; -fx-text-fill: #15803D;");
        chkSendWhatsApp.setTooltip(new Tooltip("Open WhatsApp with formatted bill directly after saving (no Meta API)"));
        dialog.getFooter().addLeft(chkSendWhatsApp);
        Button btnPayNoPrint = dialog.getFooter().addSecondaryOutline("Pay Without Print", null);
        Button btnPayPrint = dialog.getFooter().addPrimary("Pay & Print", null);
        btnPayPrint.setGraphic(IconFactory.createIcon("receipt", "#FFFFFF", 0.72));

        java.util.function.Consumer<Boolean> submitPayment = (Boolean printRequested) -> {
            if (submitting[0]) return;
            fRec.clearError();
            double d = due.getAsDouble();
            double received;
            try {
                received = Double.parseDouble(txtReceived.getText().trim());
                if (Double.isNaN(received) || Double.isInfinite(received) || received < 0) {
                    fRec.setError("Enter a valid non-negative amount.");
                    txtReceived.requestFocus();
                    return;
                }
            } catch (NumberFormatException ex) {
                fRec.setError("Enter a valid number.");
                txtReceived.requestFocus();
                return;
            }

            String selectedMethod = "CASH";
            if (btnUpi.isSelected()) selectedMethod = "UPI";
            else if (btnCard.isSelected()) selectedMethod = "CARD";
            else if (btnSplit.isSelected()) selectedMethod = "SPLIT";

            double paidMoney = Math.min(Math.max(0, received), d);
            double credit = Math.round((d - paidMoney) * 100.0) / 100.0;
            Customer creditCustomer = pointsCustomer != null
                    ? pointsCustomer
                    : (currentCustomer != null && !"WALK-IN".equalsIgnoreCase(currentCustomer.getCode()) ? currentCustomer : null);

            if (credit > 0.005 && !confirmCredit(credit, creditCustomer)) {
                txtReceived.requestFocus();
                return;
            }

            submitting[0] = true;
            btnPayNoPrint.setDisable(true);
            btnPayPrint.setDisable(true);

            String waMobile = txtCustomerMobile != null ? txtCustomerMobile.getText().trim() : "";
            boolean sendWa = chkSendWhatsApp.isSelected();
            pendingCashReceived = Math.max(0, received);
            boolean success = executeFinalizeBill(
                    selectedMethod,
                    paidMoney,
                    grandTotal,
                    (isWholesaleMode || hasWholesaleLines()) ? 0 : pointsUsed[0],
                    printRequested
            );
            if (success) {
                String savedInv = lastInvoiceNo;
                submitting[0] = false;
                dialog.closeForce();
                cartItems.clear();
                activeHoldLabel = null;
                recalculateTotals();
                initDefaults();
                if (sendWa && savedInv != null) {
                    Platform.runLater(() -> sendBillWhatsAppByNo(savedInv, waMobile));
                }
                if (txtBarcodeOrCode != null) txtBarcodeOrCode.requestFocus();
            } else {
                submitting[0] = false;
                btnPayNoPrint.setDisable(false);
                btnPayPrint.setDisable(false);
            }
        };

        btnPayNoPrint.setOnAction(e -> submitPayment.accept(false));
        btnPayPrint.setOnAction(e -> submitPayment.accept(true));

        Platform.runLater(() -> {
            txtReceived.requestFocus();
            txtReceived.selectAll();
        });
        dialog.showAndWait();
    }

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
        if (MobileUtils.isValid(mob)) {
            txtCustomerMobile.getStyleClass().remove("field-error");
            return true;
        }
        setStatus(mob.isEmpty()
                ? "Enter customer's 10-digit mobile number to complete the bill"
                : "Mobile number " + mob + " must be 10 digits starting with 6–9", false);
        if (!txtCustomerMobile.getStyleClass().contains("field-error")) {
            txtCustomerMobile.getStyleClass().add("field-error");
        }
        txtCustomerMobile.requestFocus();
        txtCustomerMobile.selectAll();
        return false;
    }

    private Customer findPointsCustomer() {
        String mob = txtCustomerMobile != null ? txtCustomerMobile.getText().trim() : "";
        if (mob.isEmpty()) return null;
        for (Customer c : customerRepository.search(mob)) {
            if (mob.equals(c.getMobile()) && !"WALK-IN".equalsIgnoreCase(c.getCode())) return c;
        }
        return null;
    }

    /**
     * Single shared transaction path for both "Pay & Print" and "Pay Without Print".
     */
    private boolean executeFinalizeBill(String paymentType, double paidAmount, double grandTotal,
                                        int pointsRedeemed, boolean printRequested) {
        if (!checkMobileForBill()) return false;
        try {
            String cName = (txtCustomerName != null && !txtCustomerName.getText().trim().isEmpty())
                    ? txtCustomerName.getText().trim()
                    : "Walk-in Customer";
            String cMobile = (txtCustomerMobile != null) ? txtCustomerMobile.getText().trim() : "";

            Customer resolvedCustomer = customerRepository.findOrCreateByMobileAndName(cMobile, cName);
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

            double rawTotal = calculateRawTotalValue();
            double roundOff = Math.round((grandTotal - rawTotal) * 100.0) / 100.0;

            sale.setSubtotal(taxable);
            sale.setDiscount(0.0);
            sale.setCgst(cgst);
            sale.setSgst(sgst);
            sale.setIgst(0.0);
            sale.setRoundOff(roundOff);
            sale.setGrandTotal(grandTotal);
            sale.setPointsRedeemed(pointsRedeemed);
            sale.setPointsValue(pointsValue);
            sale.setPaidAmount(paidTotal);
            sale.setBalanceAmount(Math.max(0, grandTotal - paidTotal));
            sale.setStatus(sale.getBalanceAmount() <= 0.01 ? "PAID" : "PARTIAL");
            sale.setCreatedBy(AuthenticationService.getCurrentUser() != null
                    ? AuthenticationService.getCurrentUser().getUsername()
                    : "cashier");
            sale.setItems(new ArrayList<>(cartItems));

            boolean ok;
            if (isEditMode && editingSale != null) {
                sale.setId(editingSale.getId());
                ok = salesRepository.updateSaleInTransaction(sale);
            } else {
                ok = salesRepository.saveSaleInTransaction(sale);
            }

            if (ok) {
                afterBillSaved(sale, printRequested);
                return true;
            } else {
                AlertUtils.showError("Save Failed",
                        "Could not complete invoice: " + salesRepository.getLastErrorMessage());
                return false;
            }
        } catch (Exception ex) {
            AlertUtils.showError("Error", "Error finalizing bill: " + ex.getMessage());
            return false;
        }
    }

    private void afterBillSaved(Sale sale, boolean printRequested) {
        lastInvoiceNo = sale.getInvoiceNo();
        StringBuilder msg = new StringBuilder("Bill " + sale.getInvoiceNo() + " saved — "
                + FormatUtils.formatCurrency(sale.getGrandTotal()));
        if (sale.getPointsRedeemed() > 0) msg.append(" · Points used: ").append(sale.getPointsRedeemed());
        if (sale.getPointsEarned() > 0 || sale.getPointsRedeemed() > 0) {
            msg.append(" · Earned: ").append(sale.getPointsEarned())
               .append(" · Balance: ").append(sale.getPointsBalance());
        }

        if (printRequested) {
            ReceiptPrinter.Result r = printReceipt(lastInvoiceNo, false);
            if (r.ok()) {
                msg.append(" · Printed");
                setStatus(msg.toString(), true);
                Notification.success("Bill " + lastInvoiceNo + " saved & printed.");
            } else {
                msg.append(" · Print failed: ").append(r.message()).append(" (Press F9 to retry)");
                setStatus(msg.toString(), false);
                Notification.warning("Bill " + lastInvoiceNo + " saved, but printer failed (" + r.message() + "). Press F9 to reprint.");
            }
        } else {
            msg.append(" · Saved without print (F9 to print later)");
            setStatus(msg.toString(), true);
            Notification.success("Bill " + lastInvoiceNo + " saved without print.");
        }

        if (isEditMode) {
            isEditMode = false;
            editingSale = null;
            Platform.runLater(mainLayout::loadSalesListView);
        }
    }

    private ReceiptPrinter.Result printReceipt(String invoiceNo, boolean askPrinter) {
        if (invoiceNo == null) return new ReceiptPrinter.Result(false, "No bill yet.");
        Optional<Sale> saved = salesRepository.getSaleByInvoiceNo(invoiceNo);
        if (saved.isEmpty()) return new ReceiptPrinter.Result(false, "Bill " + invoiceNo + " not found.");
        Window owner = txtBarcodeOrCode != null && txtBarcodeOrCode.getScene() != null
                ? txtBarcodeOrCode.getScene().getWindow() : null;
        return ReceiptPrinter.print(saved.get(), owner, askPrinter);
    }

    private void reprintLastBill() {
        if (lastInvoiceNo == null) {
            setStatus("No bill completed yet on this screen. Older bills are in Sales History.", false);
            return;
        }
        ReceiptPrinter.Result r = printReceipt(lastInvoiceNo, false);
        setStatus((r.ok() ? "Reprinted: " : "Print failed: ") + lastInvoiceNo + " (" + r.message() + ")", r.ok());
    }

    private void openLastBillPdf() {
        if (lastInvoiceNo == null) {
            setStatus("No bill completed yet on this screen. Older bills are in Sales History.", false);
            return;
        }
        Optional<Sale> saved = salesRepository.getSaleByInvoiceNo(lastInvoiceNo);
        if (saved.isEmpty()) {
            setStatus("Bill " + lastInvoiceNo + " not found.", false);
            return;
        }
        Window owner = txtBarcodeOrCode != null && txtBarcodeOrCode.getScene() != null
                ? txtBarcodeOrCode.getScene().getWindow() : null;
        ReceiptPrinter.Result r = ReceiptPrinter.openPdf(saved.get(), owner);
        setStatus(r.message(), r.ok());
    }

    private void sendLastBillWhatsApp(String overrideMobile) {
        if (lastInvoiceNo == null) {
            setStatus("No bill completed yet on this screen. Older bills are in Sales History.", false);
            return;
        }
        sendBillWhatsAppByNo(lastInvoiceNo, overrideMobile);
    }

    private void sendBillWhatsAppByNo(String invoiceNo, String overrideMobile) {
        Optional<Sale> saved = salesRepository.getSaleByInvoiceNo(invoiceNo);
        if (saved.isEmpty()) {
            setStatus("Bill " + invoiceNo + " not found.", false);
            return;
        }
        printService.sendWhatsApp(saved.get(), overrideMobile);
        setStatus("Opened WhatsApp for bill " + invoiceNo, true);
    }

    private void setStatus(String text, boolean good) {
        if (lblFeedbackStatus == null) return;
        lblFeedbackStatus.setText(text);
        lblFeedbackStatus.getStyleClass().removeAll("status-bar-ok", "status-bar-bad", "status-bar-muted");
        lblFeedbackStatus.getStyleClass().add(good ? "status-bar-ok" : "status-bar-bad");
    }

    private boolean hasWholesaleLines() {
        return cartItems.stream().anyMatch(i -> "WS".equalsIgnoreCase(i.getUnit()));
    }

    private static double mrpFor(Product p, boolean isBox) {
        return isBox ? p.getMrp() * Math.max(1, p.getPackSize()) : p.getMrp();
    }

    private void updatePointsLine() {
        if (lblPointsLine == null) return;
        LoyaltyService.Rules rules = LoyaltyService.loadRules();
        if (!rules.enabled || isWholesaleMode || hasWholesaleLines()) {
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
            text = currentCustomer.getName() + " Prev: " + bal + " pts"
                    + (bd.awardedPoints() > 0 ? " + " + bd.awardedPoints() + " = " + nextBal + " pts (" + catInfo + ")"
                            : " · " + earnText);
        } else if (txtCustomerMobile != null && MobileUtils.isValid(txtCustomerMobile.getText())) {
            text = "New customer · " + earnText;
        } else {
            text = "Enter 10-digit mobile for points · " + earnText;
        }
        lblPointsLine.setText(text);
        lblPointsLine.setVisible(true);
        lblPointsLine.setManaged(true);
    }

    private boolean confirmCredit(double credit, Customer customer) {
        String cleanMob = txtCustomerMobile != null ? MobileUtils.clean(txtCustomerMobile.getText()) : "";
        boolean hasMobile = cleanMob.length() == 10 && !"9999999999".equals(cleanMob);
        String who = customer != null ? customer.getName()
                : (hasMobile ? "new customer " + cleanMob : null);
        if (who == null) {
            AlertUtils.showWarning("Credit Needs Mobile",
                    "To give credit (pay later), enter the customer's 10-digit mobile number or select a saved customer.");
            return false;
        }
        StringBuilder msg = new StringBuilder("Customer pays " + FormatUtils.formatCurrency(credit) + " later.\n"
                + "Added to " + who + "'s balance due.");
        if (customer != null) {
            double before = accountsRepository.getCustomerOutstanding(customer.getId());
            if (isEditMode && editingSale != null && editingSale.getCustomerId() == customer.getId()) {
                before -= editingSale.getBalanceAmount();
            }
            double after = Math.max(0, before) + credit;
            msg.append("\nBalance due after this bill: ").append(FormatUtils.formatCurrency(after));
            if (customer.getCreditLimit() > 0 && after > customer.getCreditLimit() + 0.005) {
                msg.append("\n\nWarning: Exceeds credit limit of ")
                   .append(FormatUtils.formatCurrency(customer.getCreditLimit())).append(".");
            }
        }
        msg.append("\n\nContinue?");
        return AlertUtils.showConfirmation("Credit Bill", msg.toString());
    }

    private void applyPriceMode(boolean wholesale) {
        if (this.isWholesaleMode == wholesale) return;
        this.isWholesaleMode = wholesale;
        updatePointsLine();
        int updated = 0;
        int missingWs = 0;
        for (SaleItem item : cartItems) {
            if ("BOX".equalsIgnoreCase(item.getUnit())) continue;
            Product prod = productByIdCache.get(item.getProductId());
            if (prod == null) prod = productRepository.findById(item.getProductId()).orElse(null);
            if (prod == null) continue;
            if (wholesale) {
                if (prod.getWholesaleRate() > 0) {
                    item.setUnit("WS");
                    item.setRate(prod.getWholesaleRate());
                    calculateItemRow(item);
                    updated++;
                } else {
                    missingWs++;
                }
            } else if ("WS".equalsIgnoreCase(item.getUnit())) {
                item.setUnit("PCS");
                item.setRate(prod.getSellingRate());
                calculateItemRow(item);
                updated++;
            }
        }
        renderProductGrid();
        if (tableCart != null) tableCart.refresh();
        recalculateTotals();
        if (wholesale) {
            String note = updated > 0 ? " (" + updated + " item(s) updated)" : "";
            if (missingWs > 0) note += " · " + missingWs + " item(s) kept retail";
            setStatus("Wholesale price mode ON" + note, true);
        } else {
            setStatus("Retail price mode ON", true);
        }
        if (txtBarcodeOrCode != null) txtBarcodeOrCode.requestFocus();
    }

    private void handleKeyboardShortcuts(KeyEvent event) {
        if (event.getCode() == KeyCode.F5) {
            openPaymentDialog();
            event.consume();
        } else if (event.getCode() == KeyCode.F6) {
            holdCurrentBill();
            event.consume();
        } else if (event.getCode() == KeyCode.F7) {
            showHeldBillsDialog();
            event.consume();
        } else if (event.getCode() == KeyCode.F4) {
            if (isWholesaleMode && btnRetailMode != null) btnRetailMode.setSelected(true);
            else if (!isWholesaleMode && btnWholesaleMode != null) btnWholesaleMode.setSelected(true);
            event.consume();
        } else if (event.getCode() == KeyCode.F9) {
            reprintLastBill();
            event.consume();
        } else if (event.getCode() == KeyCode.F3) {
            openWeightAdjustForActiveItem();
            event.consume();
        } else if (event.getCode() == KeyCode.F2 || event.getCode() == KeyCode.F1) {
            if (txtBarcodeOrCode != null) txtBarcodeOrCode.requestFocus();
            event.consume();
        }
    }

    // ------------------------------------------------------------------ Hold / Resume Multi-tasking Billing

    private void holdCurrentBill() {
        if (cartItems.isEmpty()) {
            setStatus("Add at least one item before holding a bill (F6).", false);
            return;
        }
        String label = parkCurrentCartInternal();
        Notification.info("Held " + label + " — counter ready for the next customer.");
        if (txtBarcodeOrCode != null) txtBarcodeOrCode.requestFocus();
    }

    private String nextAvailableHoldLabel() {
        if (activeHoldLabel != null && !activeHoldLabel.isBlank()) {
            boolean taken = false;
            for (HeldBill hb : heldBills) {
                if (activeHoldLabel.equals(hb.label())) { taken = true; break; }
            }
            if (!taken) return activeHoldLabel;
        }
        java.util.Set<String> used = new java.util.HashSet<>();
        for (HeldBill hb : heldBills) used.add(hb.label());
        int n = 1;
        while (used.contains("Hold #" + n)) n++;
        return "Hold #" + n;
    }

    private String parkCurrentCartInternal() {
        List<SaleItem> copy = new ArrayList<>(cartItems.size());
        double total = 0.0;
        for (SaleItem it : cartItems) {
            SaleItem clone = copySaleItem(it);
            copy.add(clone);
            total += clone.getTotal();
        }
        String mobile = txtCustomerMobile != null ? txtCustomerMobile.getText().trim() : "";
        String name = txtCustomerName != null ? txtCustomerName.getText().trim() : "";
        String label = nextAvailableHoldLabel();
        activeHoldLabel = null;
        String heldAt = java.time.LocalTime.now().format(DateTimeFormatter.ofPattern("hh:mm a"));
        heldBills.add(new HeldBill(label, heldAt, copy, currentCustomer, mobile, name, isWholesaleMode, pendingCashReceived, total));
        heldBills.sort(java.util.Comparator.comparingInt(hb -> {
            try { return Integer.parseInt(hb.label().replace("Hold #", "").trim()); }
            catch (NumberFormatException ex) { return Integer.MAX_VALUE; }
        }));

        cartItems.clear();
        pendingCashReceived = -1;
        isWholesaleMode = false;
        if (btnRetailMode != null) btnRetailMode.setSelected(true);
        currentCustomer = customerRepository.getOrCreateWalkInCustomer();
        autoFilledName = null;
        if (nameSuggest != null) nameSuggest.setTextQuietly("");
        else if (txtCustomerName != null) txtCustomerName.setText("");
        if (mobileSuggest != null) mobileSuggest.setTextQuietly("");
        else if (txtCustomerMobile != null) txtCustomerMobile.setText("");
        showPointsBadge(null);
        txtInvoiceNo.setText(settingsRepository.generateNextInvoiceNumber());
        recalculateTotals();
        refreshHeldBillsUI();
        return label;
    }

    private void resumeHeldBill(HeldBill hb) {
        if (hb == null) return;
        if (!cartItems.isEmpty()) {
            parkCurrentCartInternal();
        }
        heldBills.remove(hb);
        activeHoldLabel = hb.label();

        isWholesaleMode = hb.wholesale();
        if (btnWholesaleMode != null && btnRetailMode != null) {
            if (isWholesaleMode) btnWholesaleMode.setSelected(true);
            else btnRetailMode.setSelected(true);
        }
        pendingCashReceived = hb.pendingCash();
        currentCustomer = hb.customer() != null ? hb.customer() : customerRepository.getOrCreateWalkInCustomer();
        if (mobileSuggest != null) mobileSuggest.setTextQuietly(hb.mobile());
        else if (txtCustomerMobile != null) txtCustomerMobile.setText(hb.mobile());
        if (nameSuggest != null) nameSuggest.setTextQuietly(hb.name());
        else if (txtCustomerName != null) txtCustomerName.setText(hb.name());
        showPointsBadge(hb.customer() != null && !"WALK-IN".equalsIgnoreCase(hb.customer().getCode()) ? hb.customer() : null);

        cartItems.setAll(hb.items());
        if (tableCart != null) tableCart.refresh();
        recalculateTotals();
        refreshHeldBillsUI();
        setStatus("Resumed " + hb.label() + " (" + hb.items().size() + " item(s))", true);
        if (txtBarcodeOrCode != null) txtBarcodeOrCode.requestFocus();
    }

    private void refreshHeldBillsUI() {
        if (btnHeldBills != null) {
            btnHeldBills.setText("Held (" + heldBills.size() + ")");
            btnHeldBills.getStyleClass().setAll(heldBills.isEmpty() ? "btn-subtle" : "btn-primary-outline");
            btnHeldBills.setStyle("-fx-min-height: 30px; -fx-padding: 3px 8px; -fx-font-size: 12px;");
        }
        if (heldBillsStrip == null) return;
        heldBillsStrip.getChildren().clear();
        boolean show = !heldBills.isEmpty();
        heldBillsStrip.setVisible(show);
        heldBillsStrip.setManaged(show);
        if (!show) return;

        Label lblHead = new Label("Held Bills:");
        lblHead.setStyle("-fx-font-size: 11.5px; -fx-font-weight: 700; -fx-text-fill: " + DesignTokens.TEXT_SECONDARY + ";");
        heldBillsStrip.getChildren().add(lblHead);

        for (HeldBill hb : heldBills) {
            String who = !hb.name().isBlank() ? " · " + hb.name() : (!hb.mobile().isBlank() ? " · " + hb.mobile() : "");
            Button pill = new Button(hb.label() + who + " · " + hb.items().size() + " items · " + FormatUtils.formatCurrency(hb.grandTotal()));
            pill.getStyleClass().add("btn-primary-outline");
            pill.setStyle("-fx-min-height: 28px; -fx-padding: 2px 10px; -fx-font-size: 11.5px;");
            pill.setTooltip(new Tooltip("Click to resume " + hb.label() + " (held at " + hb.heldAt() + ")"));
            pill.setOnAction(e -> resumeHeldBill(hb));
            heldBillsStrip.getChildren().add(pill);
        }
    }

    private void showHeldBillsDialog() {
        Window owner = txtBarcodeOrCode != null && txtBarcodeOrCode.getScene() != null
                ? txtBarcodeOrCode.getScene().getWindow() : null;
        AppDialog dialog = new AppDialog(
                owner,
                "Held Bills (" + heldBills.size() + ")",
                "Switch smoothly between multiple customers. Active items are auto-held when resuming.",
                AppDialog.Size.MEDIUM
        );

        VBox listBox = new VBox(8);
        listBox.setPadding(new Insets(12));
        Runnable renderList = new Runnable() {
            @Override
            public void run() {
                listBox.getChildren().clear();
                if (heldBills.isEmpty()) {
                    listBox.getChildren().add(new EmptyState("history", "No Held Bills", "Press F6 or click Hold to park a customer's bill."));
                    return;
                }
                for (HeldBill hb : new ArrayList<>(heldBills)) {
                    String who = !hb.name().isBlank() ? hb.name() : "Walk-in Customer";
                    if (!hb.mobile().isBlank()) who += " (" + hb.mobile() + ")";
                    Label lTitle = new Label(hb.label() + " — " + who);
                    lTitle.setStyle("-fx-font-weight: 700; -fx-font-size: 13.5px;");
                    Label lMeta = new Label(hb.items().size() + " item(s) · " + FormatUtils.formatCurrency(hb.grandTotal()) + " · Held at " + hb.heldAt()
                            + (hb.wholesale() ? " · WHOLESALE" : ""));
                    lMeta.getStyleClass().add("text-caption");
                    VBox info = new VBox(2, lTitle, lMeta);
                    HBox.setHgrow(info, Priority.ALWAYS);

                    Button btnResume = new Button("Resume");
                    btnResume.getStyleClass().add("btn-primary");
                    btnResume.setOnAction(e -> {
                        dialog.closeForce();
                        resumeHeldBill(hb);
                    });

                    Button btnDel = new Button("Discard");
                    btnDel.getStyleClass().add("btn-danger");
                    btnDel.setOnAction(e -> {
                        if (AlertUtils.showConfirmation("Discard Held Bill", "Remove " + hb.label() + " (" + hb.items().size() + " items)?")) {
                            heldBills.remove(hb);
                            refreshHeldBillsUI();
                            run();
                        }
                    });

                    HBox row = new HBox(10, info, btnResume, btnDel);
                    row.setAlignment(Pos.CENTER_LEFT);
                    row.setPadding(new Insets(10, 12, 10, 12));
                    row.setStyle("-fx-background-color: #FFFFFF; -fx-border-color: #E2E8F0; -fx-border-radius: 8px; -fx-background-radius: 8px;");
                    listBox.getChildren().add(row);
                }
            }
        };
        renderList.run();

        Button btnHoldNow = new Button("Hold Current Bill");
        btnHoldNow.getStyleClass().add("btn-primary-outline");
        btnHoldNow.setDisable(cartItems.isEmpty());
        btnHoldNow.setOnAction(e -> {
            parkCurrentCartInternal();
            btnHoldNow.setDisable(true);
            renderList.run();
        });

        dialog.setContent(listBox);
        dialog.getFooter().addLeft(btnHoldNow);
        dialog.getFooter().addCancel("Close", dialog::closeForce);
        dialog.showAndWait();
    }

    private static SaleItem copySaleItem(SaleItem src) {
        SaleItem c = new SaleItem();
        c.setId(src.getId());
        c.setSaleId(src.getSaleId());
        c.setProductId(src.getProductId());
        c.setProductCode(src.getProductCode());
        c.setProductName(src.getProductName());
        c.setProductNameTamil(src.getProductNameTamil());
        c.setHsn(src.getHsn());
        c.setBatchNo(src.getBatchNo());
        c.setUnit(src.getUnit());
        c.setQty(src.getQty());
        c.setMrp(src.getMrp());
        c.setRate(src.getRate());
        c.setDiscount(src.getDiscount());
        c.setGstPercent(src.getGstPercent());
        c.setTaxableAmount(src.getTaxableAmount());
        c.setCgst(src.getCgst());
        c.setSgst(src.getSgst());
        c.setIgst(src.getIgst());
        c.setTotal(src.getTotal());
        return c;
    }
}
