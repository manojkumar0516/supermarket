package com.cooldrinks.erp.ui.views;

import com.cooldrinks.erp.config.AppConfig;
import com.cooldrinks.erp.model.*;
import com.cooldrinks.erp.repository.*;
import com.cooldrinks.erp.ui.MainLayout;
import com.cooldrinks.erp.utils.AlertUtils;
import com.cooldrinks.erp.utils.FormatUtils;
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
import javafx.scene.layout.*;
import javafx.stage.Modality;
import javafx.stage.Stage;
import javafx.util.StringConverter;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;

public class MobilePosView {
    private final MainLayout mainLayout;
    private final ProductRepository productRepository = new ProductRepository();
    private final CustomerRepository customerRepository = new CustomerRepository();
    private final SalesRepository salesRepository = new SalesRepository();
    private final RouteRepository routeRepository = new RouteRepository();


    private ComboBox<String> comboCategory;
    private ComboBox<String> comboArea;
    private TextField txtSearch;
    private FlowPane gridFlow;

    private final ObservableList<CartItem> cartList = FXCollections.observableArrayList();
    private Label lblStickyCartInfo;
    private Label lblStickyTotal;

    public MobilePosView(MainLayout mainLayout) {
        this.mainLayout = mainLayout;
    }

    public Node getView() {
        BorderPane root = new BorderPane();
        root.setPadding(new Insets(10));

        // 1. Top Header & Filters Bar
        VBox topBox = new VBox(10);

        HBox headerBar = new HBox(15);
        headerBar.setAlignment(Pos.CENTER_LEFT);
        headerBar.setStyle("-fx-background-color: #FFFFFF; -fx-padding: 12px 18px; -fx-background-radius: 10px; -fx-border-color: #E2E8F0; -fx-border-radius: 10px;");

        Label lblTitle = new Label("MOBILE POS / COUNTER BILLING");
        lblTitle.setGraphic(com.cooldrinks.erp.ui.IconFactory.createCardIcon("billing", "#2563EB"));
        lblTitle.setGraphicTextGap(8);
        lblTitle.setStyle("-fx-font-size: 17px; -fx-font-weight: 800; -fx-text-fill: #0F172A;");

        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);

        Button btnStandardBilling = new Button("Standard Invoice View");
        btnStandardBilling.setStyle("-fx-background-color: #3B82F6; -fx-text-fill: white; -fx-font-weight: bold; -fx-cursor: hand;");
        btnStandardBilling.setOnAction(e -> mainLayout.loadSalesBillingView());

        headerBar.getChildren().addAll(lblTitle, spacer, btnStandardBilling);

        HBox filterBar = new HBox(12);
        filterBar.setAlignment(Pos.CENTER_LEFT);
        filterBar.setStyle("-fx-background-color: #FFFFFF; -fx-padding: 10px 15px; -fx-background-radius: 8px; -fx-border-color: #E2E8F0;");

        comboCategory = new ComboBox<>();
        comboCategory.getItems().add("ALL CATEGORIES");
        List<Product> allProds = productRepository.findAll();
        List<String> categories = allProds.stream()
                .map(Product::getCategoryName)
                .filter(c -> c != null && !c.isEmpty())
                .distinct()
                .collect(Collectors.toList());
        comboCategory.getItems().addAll(categories);
        comboCategory.getSelectionModel().select(0);
        comboCategory.setOnAction(e -> refreshProductGrid());

        comboArea = new ComboBox<>();
        comboArea.getItems().addAll("All Areas", "Route 1 - Rajapalayam", "Route 2 - Srivilliputhur", "Route 3 - Sivakasi");
        comboArea.getSelectionModel().select(0);

        txtSearch = new TextField();
        txtSearch.setPromptText("Search Product by name, code or scan barcode (F2)...");
        txtSearch.setPrefWidth(300);
        txtSearch.textProperty().addListener((obs, oldVal, newVal) -> refreshProductGrid());

        filterBar.getChildren().addAll(
                new Label("CATEGORY:"), comboCategory,
                new Label("AREA / BEAT:"), comboArea,
                txtSearch
        );

        topBox.getChildren().addAll(headerBar, filterBar);
        root.setTop(topBox);

        // 2. Product Grid
        gridFlow = new FlowPane();
        gridFlow.setHgap(15);
        gridFlow.setVgap(15);
        gridFlow.setPadding(new Insets(10, 0, 10, 0));

        ScrollPane scrollGrid = new ScrollPane(gridFlow);
        scrollGrid.setFitToWidth(true);
        scrollGrid.setStyle("-fx-background: transparent; -fx-background-color: transparent;");
        root.setCenter(scrollGrid);

        // 3. Bottom Sticky Cart Bar
        HBox stickyBar = new HBox(20);
        stickyBar.setAlignment(Pos.CENTER_LEFT);
        stickyBar.setStyle("-fx-background-color: #6D28D9; -fx-padding: 12px 20px; -fx-background-radius: 8px;");

        lblStickyCartInfo = new Label("CART: 0 Items");
        lblStickyCartInfo.setStyle("-fx-font-size: 16px; -fx-font-weight: bold; -fx-text-fill: #FFFFFF;");

        Region stickySpacer = new Region();
        HBox.setHgrow(stickySpacer, Priority.ALWAYS);

        lblStickyTotal = new Label("₹ 0.00");
        lblStickyTotal.setStyle("-fx-font-size: 22px; -fx-font-weight: bold; -fx-text-fill: #FDE047;");

        Button btnCheckout = new Button("VIEW CART & CHECKOUT (F6)");
        btnCheckout.setGraphic(com.cooldrinks.erp.ui.IconFactory.createSidebarIcon("cart", "#FFFFFF"));
        btnCheckout.setStyle("-fx-background-color: #10B981; -fx-text-fill: white; -fx-font-size: 14px; -fx-font-weight: bold; -fx-cursor: hand; -fx-padding: 8px 16px;");
        btnCheckout.setOnAction(e -> showCartCheckoutDialog());

        stickyBar.getChildren().addAll(lblStickyCartInfo, stickySpacer, new Label("TOTAL:"), lblStickyTotal, btnCheckout);
        root.setBottom(stickyBar);

        // Load initial grid
        refreshProductGrid();

        // Keyboard Shortcuts
        root.setOnKeyPressed(e -> {
            if (e.getCode() == KeyCode.F2) txtSearch.requestFocus();
            else if (e.getCode() == KeyCode.F6) showCartCheckoutDialog();
        });

        return root;
    }

    private void refreshProductGrid() {
        gridFlow.getChildren().clear();

        String selectedCat = comboCategory.getValue();
        String query = txtSearch.getText() != null ? txtSearch.getText().trim().toLowerCase() : "";

        List<Product> products = productRepository.findAll();
        List<Product> filtered = new ArrayList<>();
        for (Product p : products) {
            if (selectedCat != null && !"ALL CATEGORIES".equalsIgnoreCase(selectedCat)) {
                if (p.getCategoryName() == null || !p.getCategoryName().equalsIgnoreCase(selectedCat)) {
                    continue;
                }
            }

            if (!query.isEmpty()) {
                boolean matchName = p.getName() != null && p.getName().toLowerCase().contains(query);
                boolean matchCode = p.getCode() != null && p.getCode().toLowerCase().contains(query);
                boolean matchBarcode = p.getBarcode() != null && p.getBarcode().toLowerCase().contains(query);
                if (!matchName && !matchCode && !matchBarcode) {
                    continue;
                }
            }

            filtered.add(p);
        }

        if (!query.isEmpty()) {
            ProductRepository.sortByRelevance(filtered, query);
        }

        for (Product p : filtered) {
            Node card = createProductCard(p);
            gridFlow.getChildren().add(card);
        }
    }

    private Node createProductCard(Product p) {
        VBox card = new VBox(8);
        card.setPrefWidth(320);
        card.setStyle("-fx-background-color: #FFFFFF; -fx-padding: 14px; -fx-background-radius: 10px; -fx-border-color: #E2E8F0; -fx-border-radius: 10px; -fx-effect: dropshadow(three-pass-box, rgba(0,0,0,0.04), 5, 0, 0, 2);");

        // Top Row: Code Badge & Name
        Label lblCode = new Label(p.getCode() != null ? p.getCode() : "CD");
        lblCode.setStyle("-fx-background-color: #DBEAFE; -fx-text-fill: #1E40AF; -fx-font-size: 10px; -fx-font-weight: bold; -fx-padding: 2px 6px; -fx-background-radius: 4px;");

        Label lblName = new Label(p.getName());
        lblName.setStyle("-fx-font-size: 15px; -fx-font-weight: bold; -fx-text-fill: #0F172A;");
        lblName.setWrapText(true);

        HBox nameHeader = new HBox(8, lblName, new Region(), lblCode);
        HBox.setHgrow(nameHeader.getChildren().get(1), Priority.ALWAYS);

        // Price & Stock Stats Row
        double rate = p.getSellingRate();
        double mrp = p.getMrp() > 0 ? p.getMrp() : rate;
        double margin = mrp > 0 ? ((mrp - rate) / mrp) * 100.0 : 0.0;
        int stock = p.getCurrentStock();

        Label lblMrp = new Label(String.format("MRP: ₹%.2f", mrp));
        lblMrp.setStyle("-fx-font-size: 11px; -fx-text-fill: #64748B;");

        Label lblRate = new Label(String.format("RATE: ₹%.2f", rate));
        lblRate.setStyle("-fx-font-size: 13px; -fx-font-weight: bold; -fx-text-fill: #2563EB;");

        Label lblMargin = new Label(String.format("MGN: %.1f%%", margin));
        lblMargin.setStyle("-fx-font-size: 11px; -fx-font-weight: bold; -fx-text-fill: #059669; -fx-background-color: #D1FAE5; -fx-padding: 2px 6px; -fx-background-radius: 4px;");

        Label lblStock = new Label(stock > 0 ? ("STK: " + stock) : "OUT OF STOCK");
        lblStock.setStyle(stock > 0
                ? "-fx-font-size: 11px; -fx-font-weight: bold; -fx-text-fill: #475569;"
                : "-fx-font-size: 11px; -fx-font-weight: bold; -fx-text-fill: #DC2626; -fx-background-color: #FEE2E2; -fx-padding: 2px 6px; -fx-background-radius: 4px;");

        GridPane statsGrid = new GridPane();
        statsGrid.setHgap(10);
        statsGrid.setVgap(4);
        statsGrid.add(lblMrp, 0, 0);
        statsGrid.add(lblRate, 1, 0);
        statsGrid.add(lblMargin, 2, 0);
        statsGrid.add(lblStock, 0, 1, 3, 1);

        // Dual Qty Controls: BOXES & UNITS
        int packSize = p.getPackSize() > 0 ? p.getPackSize() : 1;

        Spinner<Integer> spinBoxes = new Spinner<>(0, 500, 0);
        spinBoxes.setPrefWidth(70);
        spinBoxes.setEditable(true);

        Spinner<Integer> spinUnits = new Spinner<>(0, 1000, 0);
        spinUnits.setPrefWidth(70);
        spinUnits.setEditable(true);

        GridPane qtyGrid = new GridPane();
        qtyGrid.setHgap(10);
        qtyGrid.setVgap(4);
        qtyGrid.add(new Label("BOXES (" + packSize + "):"), 0, 0);
        qtyGrid.add(spinBoxes, 1, 0);
        qtyGrid.add(new Label("UNITS:"), 2, 0);
        qtyGrid.add(spinUnits, 3, 0);

        // Add to Cart Button
        Button btnAdd = new Button(stock > 0 ? "ADD TO CART" : "OUT OF STOCK");
        btnAdd.setMaxWidth(Double.MAX_VALUE);
        if (stock > 0) {
            btnAdd.setStyle("-fx-background-color: #2563EB; -fx-text-fill: white; -fx-font-weight: bold; -fx-cursor: hand; -fx-padding: 6px 12px;");
            btnAdd.setOnAction(e -> {
                int boxes = spinBoxes.getValue();
                int units = spinUnits.getValue();
                int totalUnits = (boxes * packSize) + units;
                if (totalUnits <= 0) totalUnits = 1;

                addToCart(p, totalUnits, boxes);
                spinBoxes.getValueFactory().setValue(0);
                spinUnits.getValueFactory().setValue(0);
            });
        } else {
            btnAdd.setDisable(true);
            btnAdd.setStyle("-fx-background-color: #CBD5E1; -fx-text-fill: #64748B; -fx-font-weight: bold;");
        }

        card.getChildren().addAll(nameHeader, new Separator(), statsGrid, new Separator(), qtyGrid, btnAdd);
        return card;
    }

    private void addToCart(Product p, int totalUnits, int boxes) {
        for (CartItem item : cartList) {
            if (item.getProduct().getId() == p.getId()) {
                item.setQty(item.getQty() + totalUnits);
                updateStickyCartBar();
                return;
            }
        }

        CartItem item = new CartItem(p, totalUnits, boxes);
        cartList.add(item);
        updateStickyCartBar();
    }

    private void updateStickyCartBar() {
        int totalItems = cartList.size();
        int totalUnits = cartList.stream().mapToInt(CartItem::getQty).sum();
        double grandTotal = cartList.stream().mapToDouble(CartItem::getTotal).sum();

        lblStickyCartInfo.setText(String.format("CART: %d Items (%d units)", totalItems, totalUnits));
        lblStickyTotal.setText(FormatUtils.formatCurrency(grandTotal));
    }

    private void showCartCheckoutDialog() {
        if (cartList.isEmpty()) {
            AlertUtils.showError("Cart Empty", "Your POS cart is empty. Add products first!");
            return;
        }

        Stage dialog = new Stage();
        dialog.initModality(Modality.APPLICATION_MODAL);
        AppConfig.applyAppIcons(dialog);
        dialog.setTitle("POS Checkout & Instant Billing");

        VBox root = new VBox(12);
        root.setPadding(new Insets(15));

        // Customer & Payment Header
        GridPane gridHeader = new GridPane();
        gridHeader.setHgap(12);
        gridHeader.setVgap(8);

        ComboBox<Customer> comboCust = new ComboBox<>();
        comboCust.getItems().setAll(customerRepository.findAll());
        if (!comboCust.getItems().isEmpty()) comboCust.getSelectionModel().select(0);

        ComboBox<String> comboPay = new ComboBox<>();
        comboPay.getItems().addAll("CASH", "UPI", "CREDIT", "CARD");
        comboPay.getSelectionModel().select("CASH");

        ComboBox<Salesman> comboSalesman = new ComboBox<>();
        comboSalesman.setEditable(true);
        comboSalesman.setPromptText("Select or Type Salesman");
        comboSalesman.getItems().setAll(routeRepository.findAllSalesmen());
        comboSalesman.setConverter(new StringConverter<Salesman>() {
            @Override
            public String toString(Salesman s) { return s != null ? s.getName() : ""; }
            @Override
            public Salesman fromString(String str) {
                if (str == null || str.trim().isEmpty()) return null;
                String trimmed = str.trim();
                for (Salesman s : comboSalesman.getItems()) {
                    if (s != null && s.getName() != null && s.getName().equalsIgnoreCase(trimmed)) return s;
                }
                Salesman sm = routeRepository.getOrCreateSalesman(trimmed);
                if (sm != null && !comboSalesman.getItems().contains(sm)) comboSalesman.getItems().add(sm);
                return sm;
            }
        });
        comboSalesman.getSelectionModel().clearSelection();

        ComboBox<Route> comboRoute = new ComboBox<>();
        comboRoute.setEditable(true);
        comboRoute.setPromptText("Select or Type Route");
        comboRoute.getItems().setAll(routeRepository.findAllRoutes());
        comboRoute.setConverter(new StringConverter<Route>() {
            @Override
            public String toString(Route r) { return r != null ? r.getName() : ""; }
            @Override
            public Route fromString(String str) {
                if (str == null || str.trim().isEmpty()) return null;
                String trimmed = str.trim();
                for (Route r : comboRoute.getItems()) {
                    if (r != null && r.getName() != null && r.getName().equalsIgnoreCase(trimmed)) return r;
                }
                Route r = routeRepository.getOrCreateRoute(trimmed);
                if (r != null && !comboRoute.getItems().contains(r)) comboRoute.getItems().add(r);
                return r;
            }
        });
        comboRoute.getSelectionModel().clearSelection();


        gridHeader.add(new Label("Customer:"), 0, 0);
        gridHeader.add(comboCust, 1, 0);
        gridHeader.add(new Label("Payment Mode:"), 2, 0);
        gridHeader.add(comboPay, 3, 0);
        gridHeader.add(new Label("Salesman:"), 0, 1);
        gridHeader.add(comboSalesman, 1, 1);
        gridHeader.add(new Label("Route:"), 2, 1);
        gridHeader.add(comboRoute, 3, 1);


        // Cart Table
        TableView<CartItem> table = new TableView<>();
        table.setItems(cartList);

        TableColumn<CartItem, Integer> colIndex = new TableColumn<>("#");
        colIndex.setCellValueFactory(cell -> new SimpleIntegerProperty(table.getItems().indexOf(cell.getValue()) + 1).asObject());
        colIndex.setPrefWidth(35);

        TableColumn<CartItem, String> colProd = new TableColumn<>("Product");
        colProd.setCellValueFactory(cell -> new SimpleStringProperty(cell.getValue().getProduct().getName()));
        colProd.setPrefWidth(220);

        TableColumn<CartItem, Integer> colQty = new TableColumn<>("Total Qty");
        colQty.setCellValueFactory(cell -> new SimpleIntegerProperty(cell.getValue().getQty()).asObject());

        TableColumn<CartItem, String> colRate = new TableColumn<>("Rate (₹)");
        colRate.setCellValueFactory(cell -> new SimpleStringProperty(FormatUtils.formatCurrency(cell.getValue().getProduct().getSellingRate())));

        TableColumn<CartItem, String> colTot = new TableColumn<>("Total (₹)");
        colTot.setCellValueFactory(cell -> new SimpleStringProperty(FormatUtils.formatCurrency(cell.getValue().getTotal())));

        TableColumn<CartItem, Void> colAct = new TableColumn<>("Action");
        colAct.setCellFactory(param -> new TableCell<>() {
            private final Button btnDel = new Button("Remove");
            {
                btnDel.getStyleClass().add("btn-danger");
                btnDel.setStyle("-fx-padding: 2px 6px; -fx-font-size: 11px;");
                btnDel.setOnAction(e -> {
                    CartItem item = getTableView().getItems().get(getIndex());
                    cartList.remove(item);
                    updateStickyCartBar();
                });
            }
            @Override
            protected void updateItem(Void item, boolean empty) {
                super.updateItem(item, empty);
                if (empty) setGraphic(null);
                else setGraphic(btnDel);
            }
        });

        table.getColumns().addAll(java.util.List.of(colIndex, colProd, colQty, colRate, colTot, colAct));

        // Payment Totals Box
        double totalAmt = cartList.stream().mapToDouble(CartItem::getTotal).sum();

        TextField txtPaid = new TextField(String.format("%.2f", totalAmt));
        txtPaid.setStyle("-fx-font-weight: bold; -fx-alignment: CENTER-RIGHT; -fx-font-size: 14px;");

        Label lblBal = new Label("₹ 0.00");
        lblBal.setStyle("-fx-font-size: 16px; -fx-font-weight: bold; -fx-text-fill: #DC2626;");

        txtPaid.textProperty().addListener((obs, oldVal, newVal) -> {
            try {
                double paid = Double.parseDouble(newVal.trim());
                double bal = Math.max(0.0, totalAmt - paid);
                lblBal.setText(FormatUtils.formatCurrency(bal));
            } catch (Exception ignored) {}
        });

        comboPay.setOnAction(e -> {
            if ("CREDIT".equalsIgnoreCase(comboPay.getValue())) {
                txtPaid.setText("0.00");
            } else {
                txtPaid.setText(String.format("%.2f", totalAmt));
            }
        });

        GridPane payGrid = new GridPane();
        payGrid.setHgap(10);
        payGrid.setVgap(6);
        payGrid.setAlignment(Pos.CENTER_RIGHT);
        payGrid.add(new Label("Grand Total:"), 0, 0);
        payGrid.add(new Label(FormatUtils.formatCurrency(totalAmt)), 1, 0);
        payGrid.add(new Label("Paid Amount (₹):"), 0, 1);
        payGrid.add(txtPaid, 1, 1);
        payGrid.add(new Label("Balance (Outstanding):"), 0, 2);
        payGrid.add(lblBal, 1, 2);

        // Bottom Actions
        Button btnSaveInvoice = new Button("SAVE & PROCESS INVOICE (F6)");
        btnSaveInvoice.setGraphic(com.cooldrinks.erp.ui.IconFactory.createSidebarIcon("check", "#FFFFFF"));
        btnSaveInvoice.getStyleClass().add("btn-primary");
        btnSaveInvoice.setOnAction(e -> {
            Salesman sm = comboSalesman.getValue();
            if (sm == null && comboSalesman.getEditor() != null && !comboSalesman.getEditor().getText().trim().isEmpty()) {
                sm = routeRepository.getOrCreateSalesman(comboSalesman.getEditor().getText().trim());
            }

            Route r = comboRoute.getValue();
            if (r == null && comboRoute.getEditor() != null && !comboRoute.getEditor().getText().trim().isEmpty()) {
                r = routeRepository.getOrCreateRoute(comboRoute.getEditor().getText().trim());
            }

            if (processCheckout(comboCust.getValue(), sm, r, comboPay.getValue(), txtPaid.getText())) {
                dialog.close();
            }
        });

        Button btnCancel = new Button("Close");
        btnCancel.getStyleClass().add("btn-secondary");
        btnCancel.setOnAction(e -> dialog.close());

        HBox actions = new HBox(10, btnCancel, btnSaveInvoice);
        actions.setAlignment(Pos.CENTER_RIGHT);

        root.getChildren().addAll(gridHeader, table, payGrid, actions);
        Scene scene = new Scene(root, 750, 520);
        dialog.setScene(scene);
        dialog.show();
    }

    private boolean processCheckout(Customer customer, Salesman salesman, Route route, String paymentType, String paidStr) {
        if (customer == null) {
            AlertUtils.showError("Customer Required", "Please select a customer.");
            return false;
        }

        double grandTotal = cartList.stream().mapToDouble(CartItem::getTotal).sum();
        double paid = 0.0;
        try {
            paid = Double.parseDouble(paidStr.trim());
        } catch (Exception e) {
            paid = "CREDIT".equalsIgnoreCase(paymentType) ? 0.0 : grandTotal;
        }

        if (paid > grandTotal) paid = grandTotal;
        if (paid < 0) paid = 0.0;
        double balance = Math.max(0.0, grandTotal - paid);

        Sale sale = new Sale();
        sale.setInvoiceNo("POS/" + LocalDate.now().getYear() + "/" + String.format("%05d", (int)(Math.random() * 90000) + 10000));
        sale.setInvoiceDate(LocalDate.now().toString());
        sale.setCustomerId(customer.getId());
        sale.setCustomerName(customer.getName());
        sale.setCustomerGstin(customer.getGstin());
        if (salesman != null) {
            sale.setSalesmanId(salesman.getId());
            sale.setSalesmanName(salesman.getName());
        }
        if (route != null) {
            sale.setRouteId(route.getId());
            sale.setRouteName(route.getName());
        }
        sale.setPaymentType(paymentType);


        double subtotal = 0.0;
        double cgst = 0.0;
        double sgst = 0.0;
        List<SaleItem> saleItems = new ArrayList<>();

        for (CartItem cartItem : cartList) {
            Product p = cartItem.getProduct();
            int qty = cartItem.getQty();
            double rate = p.getSellingRate();
            double taxable = qty * rate;
            double gstAmt = taxable * (p.getGstPercent() / 100.0);

            subtotal += taxable;
            cgst += gstAmt / 2.0;
            sgst += gstAmt / 2.0;

            SaleItem item = new SaleItem();
            item.setProductId(p.getId());
            item.setProductName(p.getName());
            item.setProductCode(p.getCode());
            item.setHsn(p.getHsnCode());
            item.setBatchNo("BAT-POS-001");
            item.setQty(qty);
            item.setUnit(p.getUnitName() != null ? p.getUnitName() : "BOTTLE");
            item.setRate(rate);
            item.setTaxableAmount(taxable);
            item.setGstPercent(p.getGstPercent());
            item.setCgst(gstAmt / 2.0);
            item.setSgst(gstAmt / 2.0);
            item.setTotal(taxable + gstAmt);
            saleItems.add(item);
        }

        sale.setSubtotal(subtotal);
        sale.setCgst(cgst);
        sale.setSgst(sgst);
        sale.setGrandTotal(grandTotal);
        sale.setPaidAmount(paid);
        sale.setBalanceAmount(balance);
        sale.setStatus(balance <= 0.01 ? "PAID" : (paid <= 0.01 ? "CREDIT" : "PARTIAL"));
        sale.setCreatedBy("admin");
        sale.setItems(saleItems);

        if (salesRepository.saveSaleInTransaction(sale)) {
            AlertUtils.showSuccess("POS Billing Success", "Invoice " + sale.getInvoiceNo() + " processed successfully!");
            cartList.clear();
            updateStickyCartBar();
            refreshProductGrid();
            return true;
        } else {
            AlertUtils.showError("Billing Failed", "Unable to save POS sale invoice.");
            return false;
        }
    }

    public static class CartItem {
        private final Product product;
        private int qty;
        private int boxes;

        public CartItem(Product product, int qty, int boxes) {
            this.product = product;
            this.qty = qty;
            this.boxes = boxes;
        }

        public Product getProduct() { return product; }
        public int getQty() { return qty; }
        public void setQty(int qty) { this.qty = qty; }
        public int getBoxes() { return boxes; }
        public double getTotal() {
            double rate = product.getSellingRate();
            double taxable = qty * rate;
            double gst = taxable * (product.getGstPercent() / 100.0);
            return taxable + gst;
        }
    }
}
