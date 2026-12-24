package com.cooldrinks.erp.ui;

import com.cooldrinks.erp.config.AppConfig;
import com.cooldrinks.erp.model.Purchase;
import com.cooldrinks.erp.model.Sale;
import com.cooldrinks.erp.service.AppUpdateService;
import com.cooldrinks.erp.service.AuthenticationService;
import com.cooldrinks.erp.ui.components.AppSidebar;
import com.cooldrinks.erp.ui.components.AppTopBar;
import com.cooldrinks.erp.ui.components.Notification;
import com.cooldrinks.erp.ui.design.ThemeManager;
import com.cooldrinks.erp.ui.views.*;
import com.cooldrinks.erp.utils.AlertUtils;
import javafx.application.Platform;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.StackPane;
import javafx.stage.Stage;

/**
 * Global Enterprise Blue Application Shell:
 * - Persistent dark-navy collapsible AppSidebar
 * - Clean white AppTopBar with breadcrumb, title, i18n, TextSize, updates & user menu
 * - Workspace StackPane with toast Notification overlay
 */
public class MainLayout {
    private final Stage stage;
    private final BorderPane mainPane = new BorderPane();
    private final StackPane contentArea = new StackPane();
    private final StackPane workspaceHost = new StackPane(contentArea);

    private AppSidebar sidebar;
    private AppTopBar topBar;
    private SalesBillingView cachedBillingController;
    private Node cachedBillingView;

    public MainLayout(Stage stage) {
        this.stage = stage;
    }

    public Stage getStage() {
        return stage;
    }

    public void show() {
        sidebar = buildSidebar();
        topBar = new AppTopBar(stage, () -> sidebar.setCollapsed(!sidebar.isCollapsed()));

        mainPane.setLeft(sidebar);
        mainPane.setTop(topBar);
        contentArea.getStyleClass().add("app-workspace");
        contentArea.setStyle("-fx-padding: 16px;");
        mainPane.setCenter(workspaceHost);
        Notification.attachHost(workspaceHost);

        loadSalesBillingView();

        Scene scene = new Scene(mainPane, 1366, 768);
        ThemeManager.applyWithLegacyFallback(scene);

        scene.widthProperty().addListener((obs, oldW, newW) -> {
            double w = newW.doubleValue();
            if (w < 1180 && !sidebar.isCollapsed()) {
                sidebar.setCollapsed(true);
            } else if (w >= 1240 && sidebar.isCollapsed()) {
                sidebar.setCollapsed(false);
            }
        });

        stage.setTitle(AppConfig.APP_NAME + " - " + AppConfig.APP_SUBTITLE);
        stage.setScene(scene);
        stage.setMinWidth(1100);
        stage.setMinHeight(680);
        stage.setMaximized(true);
        stage.show();

        startBackgroundUpdateCheck();
    }

    private AppSidebar buildSidebar() {
        AppSidebar sb = new AppSidebar(this::logout);

        sb.addSection("OVERVIEW");
        sb.addItem("Dashboard", "Dashboard", "dashboard", this::loadDashboardView);

        sb.addSection("SALES");
        sb.addItem("Billing", "Billing Counter", "billing", this::loadSalesBillingView);
        sb.addItem("Sales History", "Sales History", "history", this::loadSalesListView);

        sb.addSection("INVENTORY");
        sb.addItem("Products", "Products", "products", this::loadProductsView);
        sb.addItem("Inventory", "Stock Management", "inventory", this::loadStockOverviewView);
        sb.addItem("Purchases", "Purchases", "purchases", this::loadPurchaseEntryView);

        sb.addSection("BUSINESS");
        sb.addItem("Customers", "Customers", "customers", this::loadCustomersView);
        sb.addItem("Suppliers", "Suppliers", "suppliers", this::loadSuppliersView);
        sb.addItem("Expenses", "Expenses", "receipt", this::loadExpensesView);
        sb.addItem("Electricity", "Electricity", "electricity", this::loadElectricityView);

        sb.addSection("FINANCE");
        sb.addItem("GST & Tax", "GST & Tax", "file", this::loadGstView);
        sb.addItem("Reports", "Reports", "reports", this::loadReportsView);

        sb.addSection("SYSTEM");
        sb.addItem("Settings", "Settings", "settings", this::loadSettingsView);

        return sb;
    }

    private void startBackgroundUpdateCheck() {
        Button btnUpdate = topBar.getUpdateButton();
        Thread t = new Thread(() -> {
            AppUpdateService.CheckResult res = AppUpdateService.checkForUpdate();
            if (res.updateAvailable() && res.info() != null) {
                Platform.runLater(() -> {
                    btnUpdate.setText("Update v" + res.info().version());
                    btnUpdate.setVisible(true);
                    btnUpdate.setManaged(true);
                    btnUpdate.setOnAction(ev -> {
                        if (AlertUtils.showConfirmation("Update Available (v" + res.info().version() + ")",
                                "A new version of Annachi Supermarket POS is ready.\n"
                                + "Your database will be backed up automatically and preserved.\n\n"
                                + "Download & restart now?")) {
                            btnUpdate.setDisable(true);
                            btnUpdate.setText("Updating...");
                            new Thread(() -> {
                                try {
                                    var staged = AppUpdateService.downloadAndStageUpdate(res.info(), null);
                                    if (!AppUpdateService.applyAndRestart(staged)) {
                                        Platform.runLater(() -> {
                                            btnUpdate.setDisable(false);
                                            btnUpdate.setText("Update v" + res.info().version());
                                            AlertUtils.showSuccess("Update Downloaded", "Saved to: " + staged.getAbsolutePath());
                                        });
                                    }
                                } catch (Exception ex) {
                                    Platform.runLater(() -> {
                                        btnUpdate.setDisable(false);
                                        btnUpdate.setText("Update v" + res.info().version());
                                        AlertUtils.showError("Update Failed", ex.getMessage());
                                    });
                                }
                            }, "pos-topbar-update").start();
                        }
                    });
                });
            }
        }, "pos-startup-update-check");
        t.setDaemon(true);
        t.start();
    }

    public void setView(String title, Node node) {
        setView("", title, node);
    }

    public void setView(String moduleGroup, String title, Node node) {
        if (topBar != null) {
            topBar.setContext(moduleGroup, title);
        }
        contentArea.getChildren().setAll(node);
        TextSize.applyNow(node);
    }

    // View Loading Handlers
    public void loadDashboardView() {
        sidebar.setActive("Dashboard");
        setView("OVERVIEW", "Dashboard Overview", new DashboardView(this).getView());
    }

    public void loadSalesBillingView() {
        sidebar.setActive("Billing");
        if (cachedBillingView == null) {
            cachedBillingController = new SalesBillingView(this);
            cachedBillingView = cachedBillingController.getView();
        } else if (cachedBillingController != null) {
            cachedBillingController.refreshCatalog();
        }
        setView("SALES", "Billing Counter", cachedBillingView);
    }

    public void loadSalesBillingView(Sale saleToEdit) {
        sidebar.setActive("Billing");
        String title = "Edit Bill - " + (saleToEdit != null ? saleToEdit.getInvoiceNo() : "");
        setView("SALES", title, new SalesBillingView(this, saleToEdit).getView());
    }

    public void loadProductsView() {
        sidebar.setActive("Products");
        setView("INVENTORY", "Products Catalog", new ProductMasterView().getView());
    }

    public void loadStockOverviewView() {
        sidebar.setActive("Inventory");
        setView("INVENTORY", "Stock Management", new StockOverviewView().getView());
    }

    public void loadPurchaseEntryView() {
        sidebar.setActive("Purchases");
        setView("INVENTORY", "Purchase Entry", new PurchaseEntryView(this).getView());
    }

    public void loadPurchaseEntryView(Purchase purchaseToEdit) {
        sidebar.setActive("Purchases");
        setView("INVENTORY", "Edit Purchase: " + purchaseToEdit.getInvoiceNo(), new PurchaseEntryView(this, purchaseToEdit).getView());
    }

    public void loadCustomersView() {
        sidebar.setActive("Customers");
        setView("BUSINESS", "Customers Directory", new CustomerMasterView().getView());
    }

    public void loadSuppliersView() {
        sidebar.setActive("Suppliers");
        setView("BUSINESS", "Suppliers Directory", new SupplierMasterView().getView());
    }

    public void loadExpensesView() {
        sidebar.setActive("Expenses");
        setView("BUSINESS", "Shop Expenses", new ExpensesView().getView());
    }

    public void loadElectricityView() {
        sidebar.setActive("Electricity");
        setView("BUSINESS", "Electricity Meter & EB Billing", new ElectricityView().getView());
    }

    public void loadSalesListView() {
        sidebar.setActive("Sales History");
        setView("SALES", "Sales History", new SalesListView(this).getView());
    }

    public void loadReportsView() {
        sidebar.setActive("Reports");
        setView("FINANCE", "Reports & Analytics", new FinancialReportsView().getView());
    }

    public void loadSettingsView() {
        sidebar.setActive("Settings");
        setView("SYSTEM", "Settings", new SettingsView().getView());
    }

    public void loadGstView() {
        sidebar.setActive("GST & Tax");
        setView("FINANCE", "GST & Tax Compliance", new GSTComplianceView().getView());
    }

    public void loadBackupView() {
        setView("SYSTEM", "Backup & Restore", new BackupRestoreView().getView());
    }

    public void loadDailyVanLoadView() {
        setView("BUSINESS", "Dispatch & Shipment", new DailyVanLoadView(this).getView());
    }

    public void loadEstimateBillsView() {
        setView("SALES", "Quotations & Estimates", new EstimateBillsView(this).getView());
    }

    public void loadAccountsView() {
        setView("FINANCE", "Finance & Accounts", new LedgerView().getView());
    }

    public void loadMobilePosView() {
        loadSalesBillingView();
    }

    private void logout() {
        new AuthenticationService().logout();
        new LoginView(stage).show();
    }
}
