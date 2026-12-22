package com.cooldrinks.erp.ui;

import com.cooldrinks.erp.config.AppConfig;
import com.cooldrinks.erp.model.User;
import com.cooldrinks.erp.service.AuthenticationService;
import com.cooldrinks.erp.ui.views.*;
import javafx.animation.Animation;
import javafx.animation.KeyFrame;
import javafx.animation.Timeline;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.*;
import javafx.scene.layout.*;
import javafx.stage.Stage;
import javafx.util.Duration;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.HashMap;
import java.util.Map;

public class MainLayout {
    private final Stage stage;
    private final BorderPane mainPane = new BorderPane();
    private final StackPane contentArea = new StackPane();
    private Label lblPageTitle;
    private Button selectedNavButton;
    private VBox sidebar;
    private boolean isSidebarCollapsed = false;
    private final Map<String, Button> navButtons = new HashMap<>();
    private final java.util.List<Label> sectionLabels = new java.util.ArrayList<>();
    private Node cachedBillingView;

    public MainLayout(Stage stage) {
        this.stage = stage;
    }

    public void show() {
        // Build Left Sidebar Navigation
        sidebar = buildSidebar();
        mainPane.setLeft(sidebar);

        // Build Header Bar
        Node header = buildHeaderBar();
        mainPane.setTop(header);

        // Content Viewport
        contentArea.setStyle("-fx-background-color: #F8FAFC; -fx-padding: 16px;");
        mainPane.setCenter(contentArea);

        // Load Default View: Billing (or Dashboard)
        loadSalesBillingView();

        Scene scene = new Scene(mainPane, 1366, 768);
        try {
            scene.getStylesheets().add(getClass().getResource("/css/styles.css").toExternalForm());
        } catch (Exception ignored) {}

        // Auto-shrink sidebar on narrower windows / smaller screens for more workspace
        scene.widthProperty().addListener((obs, oldW, newW) -> {
            double w = newW.doubleValue();
            if (w < 1180 && !isSidebarCollapsed) {
                setSidebarCollapsed(true);
            } else if (w >= 1240 && isSidebarCollapsed) {
                setSidebarCollapsed(false);
            }
        });

        stage.setTitle(AppConfig.APP_NAME + " - " + AppConfig.APP_SUBTITLE);
        stage.setScene(scene);
        stage.setMinWidth(1100);
        stage.setMinHeight(680);
        stage.setMaximized(true);
        stage.show();
    }

    private VBox buildSidebar() {
        VBox side = new VBox();
        side.getStyleClass().add("sidebar");
        side.getStyleClass().add(TextSize.SKIP_CLASS);

        // Header branding
        javafx.scene.image.ImageView sideLogo = com.cooldrinks.erp.config.AppConfig.createLogoView(null, 28, 28);

        Label brandTitle = new Label("ANNACHI SUPERMARKET");
        brandTitle.getStyleClass().add("sidebar-brand-title");
        brandTitle.setStyle("-fx-font-size: 11px;");
        brandTitle.setMinWidth(Region.USE_PREF_SIZE);

        Label brandBadge = new Label("POS");
        brandBadge.getStyleClass().add("sidebar-brand-badge");
        brandBadge.setMinWidth(Region.USE_PREF_SIZE);

        HBox brandRow = new HBox(5);
        if (sideLogo != null) brandRow.getChildren().add(sideLogo);
        brandRow.getChildren().addAll(brandTitle, brandBadge);
        brandRow.setAlignment(Pos.CENTER_LEFT);

        HBox brandBox = new HBox(brandRow);
        brandBox.getStyleClass().add("sidebar-brand-box");
        brandBox.setStyle("-fx-padding: 14px 10px;");

        // Navigation Menu (The 10 core modules per requirements)
        VBox menuBox = new VBox(2);
        menuBox.setPadding(new Insets(10, 8, 10, 8));

        Button btnDashboard = createNavItem("Dashboard", "dashboard", e -> loadDashboardView());
        Button btnBilling = createNavItem("Billing", "billing", e -> loadSalesBillingView());
        Button btnProducts = createNavItem("Products", "products", e -> loadProductsView());
        Button btnInventory = createNavItem("Inventory", "inventory", e -> loadStockOverviewView());
        Button btnPurchases = createNavItem("Purchases", "purchases", e -> loadPurchaseEntryView());
        Button btnCustomers = createNavItem("Customers", "customers", e -> loadCustomersView());
        Button btnSuppliers = createNavItem("Suppliers", "suppliers", e -> loadSuppliersView());
        Button btnExpenses = createNavItem("Expenses", "receipt", e -> loadExpensesView());
        navButtons.put("Expenses", btnExpenses);
        Button btnElectricity = createNavItem("Electricity", "electricity", e -> loadElectricityView());
        navButtons.put("Electricity", btnElectricity);
        Button btnSalesHistory = createNavItem("Sales History", "history", e -> loadSalesListView());
        Button btnGst = createNavItem("GST & Tax", "file", e -> loadGstView());
        navButtons.put("GST & Tax", btnGst);
        Button btnReports = createNavItem("Reports", "reports", e -> loadReportsView());
        Button btnSettings = createNavItem("Settings", "settings", e -> loadSettingsView());

        navButtons.put("Dashboard", btnDashboard);
        navButtons.put("Billing", btnBilling);
        navButtons.put("Products", btnProducts);
        navButtons.put("Inventory", btnInventory);
        navButtons.put("Purchases", btnPurchases);
        navButtons.put("Customers", btnCustomers);
        navButtons.put("Suppliers", btnSuppliers);
        navButtons.put("Sales History", btnSalesHistory);
        navButtons.put("Reports", btnReports);
        navButtons.put("Settings", btnSettings);

        menuBox.getChildren().addAll(
                btnDashboard,
                btnBilling,
                createSectionHeader("Inventory"),
                btnProducts,
                btnInventory,
                btnPurchases,
                createSectionHeader("Records"),
                btnCustomers,
                btnSuppliers,
                btnExpenses,
                btnElectricity,
                btnSalesHistory,
                createSectionHeader("Intelligence"),
                btnGst,
                btnReports,
                btnSettings
        );

        ScrollPane scroll = new ScrollPane(menuBox);
        scroll.setFitToWidth(true);
        scroll.getStyleClass().add("sidebar-nav-scroll");
        VBox.setVgrow(scroll, Priority.ALWAYS);

        // Footer Update Badge (shown only if online & newer version found) + Sign out button
        Button btnUpdate = new Button("Update Available");
        btnUpdate.setMaxWidth(Double.MAX_VALUE);
        btnUpdate.getStyleClass().addAll("button", "btn-success");
        btnUpdate.setStyle("-fx-font-size: 11px; -fx-font-weight: 700;");
        btnUpdate.setVisible(false);
        btnUpdate.setManaged(false);

        Button btnLogout = new Button("Sign Out");
        btnLogout.setMaxWidth(Double.MAX_VALUE);
        btnLogout.getStyleClass().addAll("button", "btn-subtle");
        btnLogout.setStyle("-fx-margin: 8px; -fx-alignment: CENTER;");
        btnLogout.setOnAction(e -> logout());

        VBox footerBox = new VBox(6, btnUpdate, btnLogout);
        footerBox.setPadding(new Insets(10));
        footerBox.setStyle("-fx-border-color: #E2E8F0 transparent transparent transparent; -fx-border-width: 1px 0 0 0;");

        side.getChildren().addAll(brandBox, scroll, footerBox);

        // Silent background update check (never blocks or errors when store PC is offline)
        Thread updateThread = new Thread(() -> {
            com.cooldrinks.erp.service.AppUpdateService.CheckResult res =
                    com.cooldrinks.erp.service.AppUpdateService.checkForUpdate();
            if (res.updateAvailable() && res.info() != null) {
                javafx.application.Platform.runLater(() -> {
                    btnUpdate.setText("Update v" + res.info().version() + " Ready");
                    btnUpdate.setVisible(true);
                    btnUpdate.setManaged(true);
                    btnUpdate.setOnAction(ev -> {
                        if (com.cooldrinks.erp.utils.AlertUtils.showConfirmation("Update Available (v" + res.info().version() + ")",
                                "A new version of Annachi Supermarket POS is ready.\n"
                                + "Your database will be backed up automatically and preserved.\n\n"
                                + "Download & restart now?")) {
                            btnUpdate.setDisable(true);
                            btnUpdate.setText("Updating...");
                            new Thread(() -> {
                                try {
                                    java.io.File staged = com.cooldrinks.erp.service.AppUpdateService
                                            .downloadAndStageUpdate(res.info(), null);
                                    if (!com.cooldrinks.erp.service.AppUpdateService.applyAndRestart(staged)) {
                                        javafx.application.Platform.runLater(() -> {
                                            btnUpdate.setDisable(false);
                                            btnUpdate.setText("Update v" + res.info().version() + " Ready");
                                            com.cooldrinks.erp.utils.AlertUtils.showSuccess("Update Downloaded",
                                                    "Saved to: " + staged.getAbsolutePath());
                                        });
                                    }
                                } catch (Exception ex) {
                                    javafx.application.Platform.runLater(() -> {
                                        btnUpdate.setDisable(false);
                                        btnUpdate.setText("Update v" + res.info().version() + " Ready");
                                        com.cooldrinks.erp.utils.AlertUtils.showError("Update Failed", ex.getMessage());
                                    });
                                }
                            }, "pos-sidebar-update").start();
                        }
                    });
                });
            }
        }, "pos-startup-update-check");
        updateThread.setDaemon(true);
        updateThread.start();

        return side;
    }

    private Label createSectionHeader(String title) {
        Label lbl = new Label(title);
        lbl.getStyleClass().add("sidebar-section-label");
        sectionLabels.add(lbl);
        return lbl;
    }

    private Button createNavItem(String text, String iconName, javafx.event.EventHandler<javafx.event.ActionEvent> handler) {
        Button btn = new Button(text);
        btn.setGraphic(IconFactory.createSidebarIcon(iconName, "#475569"));
        btn.setMaxWidth(Double.MAX_VALUE);
        btn.getStyleClass().add("sidebar-nav-item");
        btn.setUserData(text);
        btn.getProperties().put("iconName", iconName);
        btn.setOnAction(e -> {
            setActiveButton(btn);
            handler.handle(e);
        });
        return btn;
    }

    private void setActiveButton(Button btn) {
        if (selectedNavButton != null) {
            selectedNavButton.getStyleClass().remove("active");
            String prevIcon = (String) selectedNavButton.getProperties().get("iconName");
            if (prevIcon != null) {
                selectedNavButton.setGraphic(IconFactory.createSidebarIcon(prevIcon, "#475569"));
            }
        }
        btn.getStyleClass().add("active");
        String activeIcon = (String) btn.getProperties().get("iconName");
        if (activeIcon != null) {
            btn.setGraphic(IconFactory.createSidebarIcon(activeIcon, "#2563EB"));
        }
        selectedNavButton = btn;
    }

    private void setActiveByName(String name) {
        Button b = navButtons.get(name);
        if (b != null) {
            setActiveButton(b);
        }
    }

    private Node buildHeaderBar() {
        HBox header = new HBox(10);
        header.setAlignment(Pos.CENTER_LEFT);
        header.getStyleClass().add("header-bar");
        header.setPadding(new Insets(10, 18, 10, 18));

        Button btnToggle = new Button();
        btnToggle.setGraphic(IconFactory.createSidebarIcon("menu", "#334155"));
        btnToggle.getStyleClass().add("btn-action-icon");
        btnToggle.setTooltip(new Tooltip("Toggle Sidebar"));
        btnToggle.setMinWidth(Region.USE_PREF_SIZE);
        btnToggle.setOnAction(e -> toggleSidebar());

        lblPageTitle = new Label("BILLING COUNTER");
        lblPageTitle.getStyleClass().add("page-title");
        lblPageTitle.setMinWidth(0);

        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);

        User cur = AuthenticationService.getCurrentUser();
        String userRole = cur != null ? cur.getRole() : "CASHIER";
        String userName = cur != null ? cur.getFullName() : "Cashier";

        Label userBadge = new Label(userName);
        userBadge.setGraphic(IconFactory.createIcon("user", "#2563EB", 0.65));
        userBadge.setGraphicTextGap(6);
        userBadge.getStyleClass().add("header-user-badge");
        userBadge.setMinWidth(Region.USE_PREF_SIZE);

        Label timeLabel = new Label();
        timeLabel.getStyleClass().add("header-clock-label");
        timeLabel.setMinWidth(Region.USE_PREF_SIZE);
        DateTimeFormatter dtf = DateTimeFormatter.ofPattern("dd MMM yyyy • hh:mm a");
        timeLabel.setText(LocalDateTime.now().format(dtf));

        Timeline clock = new Timeline(new KeyFrame(Duration.seconds(10), e -> {
            timeLabel.setText(LocalDateTime.now().format(dtf));
        }));
        clock.setCycleCount(Animation.INDEFINITE);
        clock.play();

        timeLabel.getStyleClass().add("no-translate");
        userBadge.getStyleClass().add("no-translate");
        userBadge.setStyle("-fx-cursor: hand;");
        userBadge.setTooltip(new Tooltip(userName + " (" + userRole + ") — Click to change password"));
        ContextMenu userMenu = new ContextMenu();
        MenuItem miPassword = new MenuItem("Change Password", IconFactory.createSidebarIcon("settings", "#475569"));
        miPassword.setOnAction(e -> {
            if (com.cooldrinks.erp.ui.views.ChangePasswordDialog.change(stage)) {
                com.cooldrinks.erp.utils.AlertUtils.showSuccess("Password Changed", "Your new password is saved. Use it next time you sign in.");
            }
        });
        userMenu.getItems().add(miPassword);
        userBadge.setOnMouseClicked(e -> userMenu.show(userBadge, javafx.geometry.Side.BOTTOM, 0, 4));
        header.getChildren().addAll(btnToggle, lblPageTitle, spacer, timeLabel, com.cooldrinks.erp.ui.components.TextSizeButton.create(), com.cooldrinks.erp.ui.components.LanguageButton.create(), userBadge);
        return header;
    }

    private void toggleSidebar() {
        setSidebarCollapsed(!isSidebarCollapsed);
    }

    private void setSidebarCollapsed(boolean collapse) {
        isSidebarCollapsed = collapse;
        if (isSidebarCollapsed) {
            sidebar.getStyleClass().add("sidebar-collapsed");
            sidebar.setPrefWidth(68);
            sidebar.setMinWidth(68);
            for (Label sl : sectionLabels) {
                sl.setVisible(false);
                sl.setManaged(false);
            }
            for (Button b : navButtons.values()) {
                String title = (String) b.getUserData();
                b.setText("");
                b.setTooltip(new Tooltip(title));
                b.setAlignment(Pos.CENTER);
            }
        } else {
            sidebar.getStyleClass().remove("sidebar-collapsed");
            sidebar.setPrefWidth(230);
            sidebar.setMinWidth(230);
            for (Label sl : sectionLabels) {
                sl.setVisible(true);
                sl.setManaged(true);
            }
            for (Button b : navButtons.values()) {
                String title = (String) b.getUserData();
                b.setText(title);
                b.setTooltip(null);
                b.setAlignment(Pos.CENTER_LEFT);
            }
        }
    }

    public void setView(String title, Node node) {
        lblPageTitle.setText(title);
        contentArea.getChildren().setAll(node);
    }

    // View Loading Handlers
    public void loadDashboardView() {
        setActiveByName("Dashboard");
        setView("DASHBOARD OVERVIEW", new DashboardView(this).getView());
    }

    public void loadSalesBillingView() {
        setActiveByName("Billing");
        if (cachedBillingView == null) {
            cachedBillingView = new SalesBillingView(this).getView();
        }
        setView("BILLING COUNTER", cachedBillingView);
    }

    public void loadSalesBillingView(com.cooldrinks.erp.model.Sale saleToEdit) {
        setActiveByName("Billing");
        setView("EDIT BILL - " + (saleToEdit != null ? saleToEdit.getInvoiceNo() : ""), new SalesBillingView(this, saleToEdit).getView());
    }

    public void loadProductsView() {
        setActiveByName("Products");
        setView("PRODUCTS MANAGEMENT", new ProductMasterView().getView());
    }

    public void loadStockOverviewView() {
        setActiveByName("Inventory");
        setView("INVENTORY & STOCK", new StockOverviewView().getView());
    }

    public void loadPurchaseEntryView() {
        setActiveByName("Purchases");
        setView("PURCHASE ENTRY", new PurchaseEntryView(this).getView());
    }

    public void loadPurchaseEntryView(com.cooldrinks.erp.model.Purchase purchaseToEdit) {
        setActiveByName("Purchases");
        setView("EDIT PURCHASE INVOICE: " + purchaseToEdit.getInvoiceNo(), new PurchaseEntryView(this, purchaseToEdit).getView());
    }

    public void loadCustomersView() {
        setActiveByName("Customers");
        setView("CUSTOMERS DIRECTORY", new CustomerMasterView().getView());
    }

    public void loadSuppliersView() {
        setActiveByName("Suppliers");
        setView("SUPPLIERS DIRECTORY", new SupplierMasterView().getView());
    }

    public void loadExpensesView() {
        setActiveByName("Expenses");
        setView("SHOP EXPENSES", new com.cooldrinks.erp.ui.views.ExpensesView().getView());
    }

    public void loadElectricityView() {
        setActiveByName("Electricity");
        setView("ELECTRICITY METER & EB BILLING", new com.cooldrinks.erp.ui.views.ElectricityView().getView());
    }

    public void loadSalesListView() {
        setActiveByName("Sales History");
        setView("SALES INVOICES HISTORY", new SalesListView(this).getView());
    }

    public void loadReportsView() {
        setActiveByName("Reports");
        setView("REPORTS & ANALYTICS", new FinancialReportsView().getView());
    }

    public void loadSettingsView() {
        setActiveByName("Settings");
        setView("SYSTEM & STORE SETTINGS", new SettingsView().getView());
    }

    public void loadGstView() {
        setActiveByName("GST & Tax");
        setView("TAX & GST COMPLIANCE", new GSTComplianceView().getView());
    }

    public void loadBackupView() {
        setView("BACKUP & RESTORE", new BackupRestoreView().getView());
    }

    public void loadDailyVanLoadView() {
        setView("DISPATCH & SHIPMENT", new DailyVanLoadView(this).getView());
    }

    public void loadEstimateBillsView() {
        setView("QUOTATIONS & ESTIMATES", new EstimateBillsView(this).getView());
    }

    public void loadAccountsView() {
        setView("FINANCE & ACCOUNTS", new LedgerView().getView());
    }

    public void loadMobilePosView() {
        loadSalesBillingView();
    }

    private void logout() {
        new AuthenticationService().logout();
        new LoginView(stage).show();
    }
}
