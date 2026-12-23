package com.cooldrinks.erp.ui.views;

import com.cooldrinks.erp.model.*;
import com.cooldrinks.erp.repository.*;
import com.cooldrinks.erp.service.AuthenticationService;
import com.cooldrinks.erp.ui.MainLayout;
import com.cooldrinks.erp.ui.components.AppDialog;
import com.cooldrinks.erp.utils.AlertUtils;
import com.cooldrinks.erp.utils.FormatUtils;
import javafx.beans.property.SimpleIntegerProperty;
import javafx.beans.property.SimpleObjectProperty;
import javafx.beans.property.SimpleStringProperty;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.geometry.Side;
import javafx.scene.Node;
import javafx.scene.control.*;
import javafx.scene.layout.*;
import javafx.util.StringConverter;


import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

public class DailyVanLoadView {
    private final ContextMenu autoCompletePopup = new ContextMenu();
    @SuppressWarnings("unused")
    private final MainLayout mainLayout;
    private final VanLoadRepository vanLoadRepository = new VanLoadRepository();
    private final ProductRepository productRepository = new ProductRepository();
    private final RouteRepository routeRepository = new RouteRepository();

    // Tab 1: Load Controls
    private DatePicker loadDatePicker;
    private TextField txtVehicleNo;
    private ComboBox<Route> comboRoute;
    private ComboBox<Salesman> comboSalesman;
    private TextField txtProductSearch;
    private Spinner<Integer> spinLoadQty;
    private TableView<VanLoadItem> tableLoadItems;
    private ObservableList<VanLoadItem> loadItemList = FXCollections.observableArrayList();

    // Tab 2: Settlement Controls
    private ComboBox<VanLoad> comboActiveTrips;
    private TableView<VanLoadItem> tableSettlementItems;
    private ObservableList<VanLoadItem> settlementItemList = FXCollections.observableArrayList();
    private Label lblTripSummary;

    // Tab 3: History Controls
    private TableView<VanLoad> tableHistory;

    public DailyVanLoadView(MainLayout mainLayout) {
        this.mainLayout = mainLayout;
    }

    public Node getView() {
        TabPane tabPane = new TabPane();
        tabPane.setStyle("-fx-background-color: #F8FAFC;");

        Tab tab1 = new Tab("1. Load Truck (சரக்கு ஏற்றல்)", buildLoadSheetTab());
        tab1.setClosable(false);

        Tab tab2 = new Tab("2. Trip Settlement & Stock Unload (அன்லோடு & ரிட்டர்ன் ஸ்டாக்)", buildSettlementTab());
        tab2.setClosable(false);

        Tab tab3 = new Tab("3. Van Trips Register (ட்ரிப் வரலாறு)", buildHistoryTab());
        tab3.setClosable(false);

        tabPane.getTabs().addAll(tab1, tab2, tab3);
        return tabPane;
    }

    // ==========================================
    // TAB 1: LOAD TRUCK
    // ==========================================
    private Node buildLoadSheetTab() {
        VBox root = new VBox(14);
        root.setPadding(new Insets(16));

        Label lblTitle = new Label("DAILY TRUCK LOADING SHEET (சரக்கு லோடு ஏற்றல்)");
        lblTitle.setGraphic(com.cooldrinks.erp.ui.IconFactory.createCardIcon("truck", "#2563EB"));
        lblTitle.setStyle("-fx-font-size: 18px; -fx-font-weight: 900; -fx-text-fill: #0F172A;");

        // Header Grid
        GridPane headerGrid = new GridPane();
        headerGrid.setHgap(15);
        headerGrid.setVgap(10);
        headerGrid.setStyle("-fx-background-color: #FFFFFF; -fx-padding: 15px; -fx-background-radius: 8px; -fx-border-color: #E2E8F0;");

        loadDatePicker = new DatePicker(LocalDate.now());
        txtVehicleNo = new TextField("TN-67-AB-1234");
        txtVehicleNo.setPromptText("Vehicle Number");

        comboRoute = new ComboBox<>();
        comboRoute.setEditable(true);
        comboRoute.setPromptText("Select or Type Route");
        comboRoute.getItems().setAll(routeRepository.findAllRoutes());
        comboRoute.setConverter(new StringConverter<Route>() {
            @Override
            public String toString(Route route) {
                return route != null ? route.getName() : "";
            }

            @Override
            public Route fromString(String string) {
                if (string == null || string.trim().isEmpty()) return null;
                String trimmed = string.trim();
                for (Route r : comboRoute.getItems()) {
                    if (r != null && r.getName() != null && r.getName().equalsIgnoreCase(trimmed)) {
                        return r;
                    }
                }
                Route r = routeRepository.getOrCreateRoute(trimmed);
                if (r != null && !comboRoute.getItems().contains(r)) {
                    comboRoute.getItems().add(r);
                }
                return r;
            }
        });
        comboRoute.getSelectionModel().clearSelection();

        Button btnAddRoute = new Button("+");
        btnAddRoute.setTooltip(new Tooltip("Add New Route"));
        btnAddRoute.setStyle("-fx-background-color: #3B82F6; -fx-text-fill: white; -fx-font-weight: bold; -fx-cursor: hand;");
        btnAddRoute.setOnAction(e -> showAddRouteQuickDialog(comboRoute));

        HBox boxRoute = new HBox(4, comboRoute, btnAddRoute);
        HBox.setHgrow(comboRoute, Priority.ALWAYS);

        comboSalesman = new ComboBox<>();
        comboSalesman.setEditable(true);
        comboSalesman.setPromptText("Select or Type Salesman");
        comboSalesman.getItems().setAll(routeRepository.findAllSalesmen());
        comboSalesman.setConverter(new StringConverter<Salesman>() {
            @Override
            public String toString(Salesman salesman) {
                return salesman != null ? salesman.getName() : "";
            }

            @Override
            public Salesman fromString(String string) {
                if (string == null || string.trim().isEmpty()) return null;
                String trimmed = string.trim();
                for (Salesman s : comboSalesman.getItems()) {
                    if (s != null && s.getName() != null && s.getName().equalsIgnoreCase(trimmed)) {
                        return s;
                    }
                }
                Salesman sm = routeRepository.getOrCreateSalesman(trimmed);
                if (sm != null && !comboSalesman.getItems().contains(sm)) {
                    comboSalesman.getItems().add(sm);
                }
                return sm;
            }
        });
        comboSalesman.getSelectionModel().clearSelection();


        Button btnAddSalesman = new Button("+");
        btnAddSalesman.setTooltip(new Tooltip("Add New Salesman"));
        btnAddSalesman.setStyle("-fx-background-color: #3B82F6; -fx-text-fill: white; -fx-font-weight: bold; -fx-cursor: hand;");
        btnAddSalesman.setOnAction(e -> showAddSalesmanQuickDialog(comboSalesman));

        HBox boxSalesman = new HBox(4, comboSalesman, btnAddSalesman);
        HBox.setHgrow(comboSalesman, Priority.ALWAYS);

        headerGrid.add(new Label("Load Date:"), 0, 0);
        headerGrid.add(loadDatePicker, 1, 0);
        headerGrid.add(new Label("Vehicle No:"), 2, 0);
        headerGrid.add(txtVehicleNo, 3, 0);

        headerGrid.add(new Label("Route:"), 0, 1);
        headerGrid.add(boxRoute, 1, 1);
        headerGrid.add(new Label("Salesman / Driver:"), 2, 1);
        headerGrid.add(boxSalesman, 3, 1);


        // Product Quick Add Bar
        HBox addBar = new HBox(10);
        addBar.setAlignment(Pos.CENTER_LEFT);
        addBar.setStyle("-fx-background-color: #FFFFFF; -fx-padding: 12px; -fx-background-radius: 8px; -fx-border-color: #E2E8F0;");

        txtProductSearch = new TextField();
        txtProductSearch.setPromptText("Type Product Name or Barcode to search & load...");
        HBox.setHgrow(txtProductSearch, Priority.ALWAYS);

        spinLoadQty = new Spinner<>(1, 5000, 1);
        spinLoadQty.setEditable(true);
        spinLoadQty.setPrefWidth(90);

        Button btnBrowseCatalog = new Button("CATALOG (F3)");
        btnBrowseCatalog.setStyle("-fx-background-color: #4F46E5; -fx-text-fill: white; -fx-font-weight: bold; -fx-cursor: hand;");
        btnBrowseCatalog.setOnAction(e -> showProductSearchDialog());

        Button btnAddProduct = new Button("ADD LOAD");
        btnAddProduct.setGraphic(com.cooldrinks.erp.ui.IconFactory.createSidebarIcon("add", "#FFFFFF"));
        btnAddProduct.setStyle("-fx-background-color: #2563EB; -fx-text-fill: white; -fx-font-weight: bold; -fx-cursor: hand;");
        btnAddProduct.setOnAction(e -> searchAndAddProduct());

        // Live Instant Autocomplete Popup
        txtProductSearch.textProperty().addListener((obs, oldVal, newVal) -> {
            if (newVal == null || newVal.trim().isEmpty()) {
                autoCompletePopup.hide();
                return;
            }
            String query = newVal.trim();
            List<Product> matches = productRepository.search(query);
            if (matches.isEmpty()) {
                autoCompletePopup.hide();
                return;
            }

            autoCompletePopup.getItems().clear();
            int count = 0;
            for (Product p : matches) {
                if (count++ >= 10) break;

                Label lblName = new Label(p.getName());
                lblName.setStyle("-fx-font-weight: bold; -fx-text-fill: #111827; -fx-font-size: 13px;");

                Label lblMeta = new Label(String.format("Code: %s | Unit: %s | Godown Stock: %d",
                        p.getCode(),
                        p.getUnitName() != null ? p.getUnitName() : "BOTTLE",
                        p.getCurrentStock()));
                lblMeta.setStyle("-fx-font-size: 11px; -fx-text-fill: #64748B;");

                VBox itemBox = new VBox(2, lblName, lblMeta);
                itemBox.setPadding(new Insets(6, 12, 6, 12));

                CustomMenuItem menuItem = new CustomMenuItem(itemBox, true);
                menuItem.setOnAction(ev -> {
                    addProductToLoadTable(p, spinLoadQty.getValue());
                    txtProductSearch.clear();
                    autoCompletePopup.hide();
                });
                autoCompletePopup.getItems().add(menuItem);
            }

            if (!autoCompletePopup.isShowing() && txtProductSearch.getScene() != null && txtProductSearch.getScene().getWindow() != null) {
                autoCompletePopup.show(txtProductSearch, Side.BOTTOM, 0, 0);
            }
        });

        txtProductSearch.setOnAction(e -> searchAndAddProduct());

        addBar.getChildren().addAll(new Label("Product:"), txtProductSearch, btnBrowseCatalog, new Label("Qty:"), spinLoadQty, btnAddProduct);

        // Items Table
        tableLoadItems = new TableView<>();
        tableLoadItems.getStyleClass().add("enterprise-table");
        tableLoadItems.setItems(loadItemList);
        tableLoadItems.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_ALL_COLUMNS);

        TableColumn<VanLoadItem, Integer> colSNo = new TableColumn<>("#");
        colSNo.setCellValueFactory(cell -> new SimpleIntegerProperty(tableLoadItems.getItems().indexOf(cell.getValue()) + 1).asObject());
        colSNo.setPrefWidth(40);

        TableColumn<VanLoadItem, String> colProduct = new TableColumn<>("PRODUCT DESCRIPTION");
        colProduct.setCellValueFactory(cell -> new SimpleStringProperty(cell.getValue().getProductName()));
        colProduct.setPrefWidth(300);

        TableColumn<VanLoadItem, String> colUnit = new TableColumn<>("UNIT");
        colUnit.setCellValueFactory(cell -> new SimpleStringProperty(cell.getValue().getUnit()));

        TableColumn<VanLoadItem, VanLoadItem> colLoaded = new TableColumn<>("LOADING QTY");
        colLoaded.setCellValueFactory(cell -> new SimpleObjectProperty<>(cell.getValue()));
        colLoaded.setCellFactory(param -> new TableCell<>() {
            private final Spinner<Integer> spinner = new Spinner<>(1, 10000, 1);
            {
                spinner.setEditable(true);
                spinner.setPrefWidth(100);
                spinner.setStyle("-fx-font-weight: bold;");
                spinner.valueProperty().addListener((obs, oldVal, newVal) -> {
                    if (newVal != null && getTableView() != null && getIndex() >= 0 && getIndex() < getTableView().getItems().size()) {
                        VanLoadItem item = getTableView().getItems().get(getIndex());
                        item.setLoadedQty(newVal);
                    }
                });
            }
            @Override
            protected void updateItem(VanLoadItem item, boolean empty) {
                super.updateItem(item, empty);
                if (empty || item == null) {
                    setGraphic(null);
                } else {
                    spinner.getValueFactory().setValue(item.getLoadedQty());
                    setGraphic(spinner);
                }
            }
        });

        TableColumn<VanLoadItem, Void> colAction = new TableColumn<>("ACTION");
        colAction.setCellFactory(param -> new TableCell<>() {
            private final Button btnDel = new Button("Remove");
            {
                btnDel.setStyle("-fx-background-color: #FEE2E2; -fx-text-fill: #DC2626; -fx-font-size: 11px; -fx-font-weight: bold; -fx-cursor: hand;");
                btnDel.setOnAction(e -> {
                    VanLoadItem item = getTableView().getItems().get(getIndex());
                    loadItemList.remove(item);
                });
            }
            @Override
            protected void updateItem(Void item, boolean empty) {
                super.updateItem(item, empty);
                if (empty) setGraphic(null);
                else setGraphic(btnDel);
            }
        });

        tableLoadItems.getColumns().addAll(java.util.List.of(colSNo, colProduct, colUnit, colLoaded, colAction));

        // Save Bar
        HBox saveBar = new HBox(15);
        saveBar.setAlignment(Pos.CENTER_RIGHT);

        Button btnSaveLoad = new Button("SAVE & DEDUCT STOCK FROM GODOWN");
        btnSaveLoad.setGraphic(com.cooldrinks.erp.ui.IconFactory.createSidebarIcon("truck", "#FFFFFF"));
        btnSaveLoad.setStyle("-fx-background-color: #059669; -fx-text-fill: white; -fx-font-weight: bold; -fx-font-size: 13px; -fx-padding: 10px 20px; -fx-cursor: hand;");
        btnSaveLoad.setOnAction(e -> processSaveLoadSheet());

        saveBar.getChildren().add(btnSaveLoad);

        root.getChildren().addAll(lblTitle, headerGrid, addBar, tableLoadItems, saveBar);
        return root;
    }

    private void searchAndAddProduct() {
        String query = txtProductSearch.getText().trim();
        if (query.isEmpty()) {
            showProductSearchDialog();
            return;
        }
        List<Product> matches = productRepository.search(query);
        if (matches.isEmpty()) {
            AlertUtils.showError("Product Not Found", "No product matching '" + query + "'");
            return;
        }

        Product p = matches.get(0);
        addProductToLoadTable(p, spinLoadQty.getValue());
        txtProductSearch.clear();
        autoCompletePopup.hide();
    }

    private void addProductToLoadTable(Product p, int qty) {
        for (VanLoadItem existing : loadItemList) {
            if (existing.getProductId() == p.getId()) {
                existing.setLoadedQty(existing.getLoadedQty() + qty);
                tableLoadItems.refresh();
                return;
            }
        }
        VanLoadItem item = new VanLoadItem(p.getId(), p.getName(), p.getUnitName() != null ? p.getUnitName() : "BOTTLE", qty);
        loadItemList.add(item);
    }

    private void showProductSearchDialog() {
        AppDialog dialog = new AppDialog(
                txtProductSearch != null && txtProductSearch.getScene() != null ? txtProductSearch.getScene().getWindow() : null,
                "Select Product to Load",
                "Choose a product from godown inventory to add to the van load",
                AppDialog.Size.MEDIUM);

        VBox box = new VBox(12);
        box.setPadding(new Insets(16));

        TextField txtSearch = new TextField();
        txtSearch.setPromptText("Type product name or code to filter...");

        TableView<Product> table = new TableView<>();
        table.getStyleClass().add("enterprise-table");
        VBox.setVgrow(table, Priority.ALWAYS);
        TableColumn<Product, String> cCode = new TableColumn<>("Code");
        cCode.setCellValueFactory(cell -> new SimpleStringProperty(cell.getValue().getCode()));

        TableColumn<Product, String> cName = new TableColumn<>("Product Description");
        cName.setCellValueFactory(cell -> new SimpleStringProperty(cell.getValue().getName()));
        cName.setPrefWidth(240);

        TableColumn<Product, String> cUnit = new TableColumn<>("Unit");
        cUnit.setCellValueFactory(cell -> new SimpleStringProperty(cell.getValue().getUnitName() != null ? cell.getValue().getUnitName() : "BOTTLE"));

        TableColumn<Product, Integer> cStock = new TableColumn<>("Godown Stock");
        cStock.setCellValueFactory(cell -> new SimpleIntegerProperty(cell.getValue().getCurrentStock()).asObject());
        cStock.setStyle("-fx-alignment: CENTER-RIGHT; -fx-font-weight: bold;");

        table.getColumns().addAll(java.util.List.of(cCode, cName, cUnit, cStock));
        table.getItems().setAll(productRepository.findAll());

        txtSearch.textProperty().addListener((obs, oldVal, newVal) -> {
            table.getItems().setAll(productRepository.search(newVal));
        });

        table.setOnMouseClicked(e -> {
            if (e.getClickCount() == 2 && table.getSelectionModel().getSelectedItem() != null) {
                Product p = table.getSelectionModel().getSelectedItem();
                addProductToLoadTable(p, spinLoadQty.getValue());
                dialog.closeForce();
            }
        });

        box.getChildren().addAll(txtSearch, table);
        dialog.setContent(box);
        dialog.getFooter().addCancel("Cancel", dialog::closeForce);
        dialog.getFooter().addPrimary("Add Selected Product", () -> {
            Product p = table.getSelectionModel().getSelectedItem();
            if (p != null) {
                addProductToLoadTable(p, spinLoadQty.getValue());
                dialog.closeForce();
            }
        });
        dialog.showAndWait();
    }

    private void processSaveLoadSheet() {
        if (loadItemList.isEmpty()) {
            AlertUtils.showError("Empty Load", "Please add at least one product to load onto the vehicle.");
            return;
        }

        Route r = comboRoute.getValue();
        if (r == null && comboRoute.getEditor() != null && !comboRoute.getEditor().getText().trim().isEmpty()) {
            r = routeRepository.getOrCreateRoute(comboRoute.getEditor().getText().trim());
        }

        Salesman sm = comboSalesman.getValue();
        if (sm == null && comboSalesman.getEditor() != null && !comboSalesman.getEditor().getText().trim().isEmpty()) {
            sm = routeRepository.getOrCreateSalesman(comboSalesman.getEditor().getText().trim());
        }

        VanLoad load = new VanLoad();
        load.setLoadNo(vanLoadRepository.generateNextLoadNo());
        load.setLoadDate(loadDatePicker.getValue().toString());
        load.setVehicleNo(txtVehicleNo.getText().trim());
        if (r != null) { load.setRouteId(r.getId()); load.setRouteName(r.getName()); }
        if (sm != null) { load.setSalesmanId(sm.getId()); load.setSalesmanName(sm.getName()); }


        int totalLoaded = loadItemList.stream().mapToInt(VanLoadItem::getLoadedQty).sum();
        load.setTotalLoadedQty(totalLoaded);
        load.setCreatedBy(AuthenticationService.getCurrentUser() != null ? AuthenticationService.getCurrentUser().getUsername() : "admin");
        load.setItems(new ArrayList<>(loadItemList));

        boolean ok = vanLoadRepository.saveVanLoadInTransaction(load);
        if (ok) {
            AlertUtils.showSuccess("Van Load Saved", "Truck Load Sheet '" + load.getLoadNo() + "' saved successfully!\nLoaded stock (" + totalLoaded + " items) deducted from Main Godown.");
            loadItemList.clear();
            refreshActiveTrips();
        } else {
            AlertUtils.showError("Save Failed", "Unable to save truck load sheet.");
        }
    }

    // ==========================================
    // TAB 2: TRIP SETTLEMENT & STOCK UNLOAD
    // ==========================================
    private Node buildSettlementTab() {
        VBox root = new VBox(14);
        root.setPadding(new Insets(16));

        Label lblTitle = new Label("TRIP SETTLEMENT & UNLOAD STOCK RETURN (ட்ரிப் க்ளோசிங் & அன்லோடு)");
        lblTitle.setStyle("-fx-font-size: 18px; -fx-font-weight: 900; -fx-text-fill: #0F172A;");

        // Active Trip Picker
        HBox pickerBox = new HBox(12);
        pickerBox.setAlignment(Pos.CENTER_LEFT);
        pickerBox.setStyle("-fx-background-color: #FFFFFF; -fx-padding: 12px 15px; -fx-background-radius: 8px; -fx-border-color: #E2E8F0;");

        comboActiveTrips = new ComboBox<>();
        comboActiveTrips.setPromptText("Select Active Van Load Sheet (ON_ROUTE)...");
        comboActiveTrips.setPrefWidth(350);
        refreshActiveTrips();

        comboActiveTrips.setOnAction(e -> loadActiveTripForSettlement());

        Button btnRefreshActive = new Button("REFRESH TRIPS");
        btnRefreshActive.setGraphic(com.cooldrinks.erp.ui.IconFactory.createSidebarIcon("refresh", "#334155"));
        btnRefreshActive.setStyle("-fx-background-color: #4F46E5; -fx-text-fill: white; -fx-font-weight: bold; -fx-cursor: hand;");
        btnRefreshActive.setOnAction(e -> refreshActiveTrips());

        pickerBox.getChildren().addAll(new Label("Active Trip:"), comboActiveTrips, btnRefreshActive);

        // Trip Summary Banner
        lblTripSummary = new Label("Select an active trip to perform evening unload & stock return.");
        lblTripSummary.setStyle("-fx-font-size: 13px; -fx-font-weight: bold; -fx-text-fill: #1E293B;");
        VBox summaryContainer = new VBox(lblTripSummary);
        summaryContainer.setPadding(new Insets(10, 15, 10, 15));
        summaryContainer.setStyle("-fx-background-color: #EFF6FF; -fx-border-color: #3B82F6; -fx-background-radius: 6px;");

        // Settlement Table
        tableSettlementItems = new TableView<>();
        tableSettlementItems.getStyleClass().add("enterprise-table");
        tableSettlementItems.setItems(settlementItemList);
        tableSettlementItems.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_ALL_COLUMNS);

        TableColumn<VanLoadItem, String> colProduct = new TableColumn<>("PRODUCT DESCRIPTION");
        colProduct.setCellValueFactory(cell -> new SimpleStringProperty(cell.getValue().getProductName()));
        colProduct.setPrefWidth(260);

        TableColumn<VanLoadItem, Integer> colLoaded = new TableColumn<>("LOADED QTY");
        colLoaded.setCellValueFactory(cell -> new SimpleIntegerProperty(cell.getValue().getLoadedQty()).asObject());
        colLoaded.setStyle("-fx-alignment: CENTER-RIGHT; -fx-font-weight: bold;");

        // Editable Sold Qty Column
        TableColumn<VanLoadItem, VanLoadItem> colSold = new TableColumn<>("SOLD QTY");
        colSold.setCellValueFactory(cell -> new SimpleObjectProperty<>(cell.getValue()));
        colSold.setCellFactory(param -> new TableCell<>() {
            private final Spinner<Integer> spinner = new Spinner<>(0, 10000, 0);
            {
                spinner.setEditable(true);
                spinner.setPrefWidth(110);
                spinner.setStyle("-fx-font-weight: bold;");
                spinner.valueProperty().addListener((obs, oldVal, newVal) -> {
                    if (newVal != null && getTableView() != null && getIndex() >= 0 && getIndex() < getTableView().getItems().size()) {
                        VanLoadItem item = getTableView().getItems().get(getIndex());
                        item.setSoldQty(newVal);
                    }
                });
            }
            @Override
            protected void updateItem(VanLoadItem item, boolean empty) {
                super.updateItem(item, empty);
                if (empty || item == null) {
                    setGraphic(null);
                } else {
                    spinner.getValueFactory().setValue(item.getSoldQty());
                    setGraphic(spinner);
                }
            }
        });

        // Editable Returned Qty Column (Stock re-added to godown)
        TableColumn<VanLoadItem, VanLoadItem> colReturned = new TableColumn<>("UNLOADED / RETURNED QTY (RE-ADD TO GODOWN)");
        colReturned.setCellValueFactory(cell -> new SimpleObjectProperty<>(cell.getValue()));
        colReturned.setCellFactory(param -> new TableCell<>() {
            private final Spinner<Integer> spinner = new Spinner<>(0, 10000, 0);
            {
                spinner.setEditable(true);
                spinner.setPrefWidth(120);
                spinner.setStyle("-fx-font-weight: bold;");
                spinner.valueProperty().addListener((obs, oldVal, newVal) -> {
                    if (newVal != null && getTableView() != null && getIndex() >= 0 && getIndex() < getTableView().getItems().size()) {
                        VanLoadItem item = getTableView().getItems().get(getIndex());
                        item.setReturnedQty(newVal);
                    }
                });
            }
            @Override
            protected void updateItem(VanLoadItem item, boolean empty) {
                super.updateItem(item, empty);
                if (empty || item == null) {
                    setGraphic(null);
                } else {
                    spinner.getValueFactory().setValue(item.getReturnedQty());
                    setGraphic(spinner);
                }
            }
        });

        // Editable Damaged Qty Column
        TableColumn<VanLoadItem, VanLoadItem> colDamaged = new TableColumn<>("DAMAGED / BREAKAGE QTY");
        colDamaged.setCellValueFactory(cell -> new SimpleObjectProperty<>(cell.getValue()));
        colDamaged.setCellFactory(param -> new TableCell<>() {
            private final Spinner<Integer> spinner = new Spinner<>(0, 1000, 0);
            {
                spinner.setEditable(true);
                spinner.setPrefWidth(100);
                spinner.valueProperty().addListener((obs, oldVal, newVal) -> {
                    if (newVal != null && getTableView() != null && getIndex() >= 0 && getIndex() < getTableView().getItems().size()) {
                        VanLoadItem item = getTableView().getItems().get(getIndex());
                        item.setDamagedQty(newVal);
                    }
                });
            }
            @Override
            protected void updateItem(VanLoadItem item, boolean empty) {
                super.updateItem(item, empty);
                if (empty || item == null) {
                    setGraphic(null);
                } else {
                    spinner.getValueFactory().setValue(item.getDamagedQty());
                    setGraphic(spinner);
                }
            }
        });

        tableSettlementItems.getColumns().addAll(java.util.List.of(colProduct, colLoaded, colSold, colReturned, colDamaged));

        // Action Settle Button
        HBox settleBar = new HBox(15);
        settleBar.setAlignment(Pos.CENTER_RIGHT);

        Button btnConfirmSettle = new Button("CONFIRM SETTLEMENT & RE-ADD UNLOADED STOCK TO MAIN GODOWN");
        btnConfirmSettle.setGraphic(com.cooldrinks.erp.ui.IconFactory.createSidebarIcon("check", "#FFFFFF"));
        btnConfirmSettle.setStyle("-fx-background-color: #059669; -fx-text-fill: white; -fx-font-weight: bold; -fx-font-size: 13px; -fx-padding: 10px 20px; -fx-cursor: hand;");
        btnConfirmSettle.setOnAction(e -> processSettleTrip());

        settleBar.getChildren().add(btnConfirmSettle);

        root.getChildren().addAll(lblTitle, pickerBox, summaryContainer, tableSettlementItems, settleBar);
        return root;
    }

    private void refreshActiveTrips() {
        List<VanLoad> active = vanLoadRepository.findActiveLoads();
        comboActiveTrips.getItems().setAll(active);
        comboActiveTrips.setCellFactory(param -> new ListCell<>() {
            @Override
            protected void updateItem(VanLoad item, boolean empty) {
                super.updateItem(item, empty);
                if (empty || item == null) setText(null);
                else setText(item.getLoadNo() + " | Date: " + item.getLoadDate() + " | Vehicle: " + item.getVehicleNo() + " | Route: " + item.getRouteName());
            }
        });
        comboActiveTrips.setButtonCell(comboActiveTrips.getCellFactory().call(null));
    }

    private void loadActiveTripForSettlement() {
        VanLoad selected = comboActiveTrips.getSelectionModel().getSelectedItem();
        if (selected == null) {
            settlementItemList.clear();
            lblTripSummary.setText("Select an active trip to perform evening unload & stock return.");
            return;
        }

        lblTripSummary.setText(String.format("TRIP: %s | Vehicle: %s | Route: %s | Salesman: %s | Date: %s",
                selected.getLoadNo(), selected.getVehicleNo(), selected.getRouteName(), selected.getSalesmanName(), selected.getLoadDate()));

        // Calculate sold qty from sales table
        Map<Integer, Integer> soldMap = vanLoadRepository.calculateSoldQtyByProduct(selected.getRouteId(), selected.getLoadDate());

        List<VanLoadItem> items = vanLoadRepository.findItemsForVanLoad(selected.getId());
        for (VanLoadItem item : items) {
            int sold = soldMap.getOrDefault(item.getProductId(), 0);
            item.setSoldQty(sold);
            int unsold = Math.max(0, item.getLoadedQty() - sold);
            item.setReturnedQty(unsold); // Default returned qty to unsold balance
        }

        settlementItemList.setAll(items);
    }

    private void processSettleTrip() {
        VanLoad selected = comboActiveTrips.getSelectionModel().getSelectedItem();
        if (selected == null) {
            AlertUtils.showError("No Trip Selected", "Please select an active trip to settle.");
            return;
        }

        selected.setItems(new ArrayList<>(settlementItemList));
        int totalSold = settlementItemList.stream().mapToInt(VanLoadItem::getSoldQty).sum();
        int totalReturned = settlementItemList.stream().mapToInt(VanLoadItem::getReturnedQty).sum();
        int totalDamaged = settlementItemList.stream().mapToInt(VanLoadItem::getDamagedQty).sum();

        selected.setTotalSoldQty(totalSold);
        selected.setTotalReturnedQty(totalReturned);
        selected.setTotalDamagedQty(totalDamaged);

        boolean ok = vanLoadRepository.settleVanLoadInTransaction(selected);
        if (ok) {
            AlertUtils.showSuccess("Trip Settled", "Trip " + selected.getLoadNo() + " settled successfully!\nReturned Stock (" + totalReturned + " items) re-added to Main Godown.");
            refreshActiveTrips();
            settlementItemList.clear();
            if (tableHistory != null) tableHistory.getItems().setAll(vanLoadRepository.findAll());
        } else {
            AlertUtils.showError("Settlement Failed", "Unable to settle trip.");
        }
    }

    // ==========================================
    // TAB 3: TRIPS REGISTER HISTORY
    // ==========================================
    private Node buildHistoryTab() {
        VBox root = new VBox(14);
        root.setPadding(new Insets(16));

        Label lblTitle = new Label("DAILY VAN TRIPS REGISTER (ட்ரிப் வரலாறு)");
        lblTitle.setStyle("-fx-font-size: 18px; -fx-font-weight: 900; -fx-text-fill: #0F172A;");

        tableHistory = new TableView<>();
        tableHistory.getStyleClass().add("enterprise-table");
        tableHistory.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_ALL_COLUMNS);

        TableColumn<VanLoad, String> colNo = new TableColumn<>("LOAD NO");
        colNo.setCellValueFactory(cell -> new SimpleStringProperty(cell.getValue().getLoadNo()));

        TableColumn<VanLoad, String> colDate = new TableColumn<>("DATE");
        colDate.setCellValueFactory(cell -> new SimpleStringProperty(FormatUtils.formatDate(cell.getValue().getLoadDate())));

        TableColumn<VanLoad, String> colVehicle = new TableColumn<>("VEHICLE NO");
        colVehicle.setCellValueFactory(cell -> new SimpleStringProperty(cell.getValue().getVehicleNo()));

        TableColumn<VanLoad, String> colRoute = new TableColumn<>("ROUTE");
        colRoute.setCellValueFactory(cell -> new SimpleStringProperty(cell.getValue().getRouteName()));

        TableColumn<VanLoad, Integer> colLoaded = new TableColumn<>("LOADED QTY");
        colLoaded.setCellValueFactory(cell -> new SimpleIntegerProperty(cell.getValue().getTotalLoadedQty()).asObject());

        TableColumn<VanLoad, Integer> colSold = new TableColumn<>("SOLD QTY");
        colSold.setCellValueFactory(cell -> new SimpleIntegerProperty(cell.getValue().getTotalSoldQty()).asObject());

        TableColumn<VanLoad, Integer> colReturned = new TableColumn<>("RETURNED QTY");
        colReturned.setCellValueFactory(cell -> new SimpleIntegerProperty(cell.getValue().getTotalReturnedQty()).asObject());

        TableColumn<VanLoad, String> colStatus = new TableColumn<>("STATUS");
        colStatus.setCellValueFactory(cell -> new SimpleStringProperty(cell.getValue().getStatus()));

        tableHistory.getColumns().addAll(java.util.List.of(colNo, colDate, colVehicle, colRoute, colLoaded, colSold, colReturned, colStatus));
        tableHistory.getItems().setAll(vanLoadRepository.findAll());

        root.getChildren().addAll(lblTitle, tableHistory);
        return root;
    }

    private void showAddSalesmanQuickDialog(ComboBox<Salesman> combo) {
        TextInputDialog dialog = new TextInputDialog();
        dialog.setTitle("Add Salesman");
        dialog.setHeaderText("Enter New Salesman / Driver Name:");
        dialog.setContentText("Salesman Name:");
        dialog.showAndWait().ifPresent(name -> {
            if (!name.trim().isEmpty()) {
                Salesman sm = routeRepository.getOrCreateSalesman(name.trim());
                if (sm != null) {
                    combo.getItems().setAll(routeRepository.findAllSalesmen());
                    for (Salesman item : combo.getItems()) {
                        if (item.getId() == sm.getId()) {
                            combo.getSelectionModel().select(item);
                            break;
                        }
                    }
                }
            }
        });
    }

    private void showAddRouteQuickDialog(ComboBox<Route> combo) {
        TextInputDialog dialog = new TextInputDialog();
        dialog.setTitle("Add Route");
        dialog.setHeaderText("Enter New Route Name:");
        dialog.setContentText("Route Name:");
        dialog.showAndWait().ifPresent(name -> {
            if (!name.trim().isEmpty()) {
                Route r = routeRepository.getOrCreateRoute(name.trim());
                if (r != null) {
                    combo.getItems().setAll(routeRepository.findAllRoutes());
                    for (Route item : combo.getItems()) {
                        if (item.getId() == r.getId()) {
                            combo.getSelectionModel().select(item);
                            break;
                        }
                    }
                }
            }
        });
    }
}

