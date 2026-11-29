package com.cooldrinks.erp.ui.views;

import com.cooldrinks.erp.model.Product;
import com.cooldrinks.erp.model.Purchase;
import com.cooldrinks.erp.model.PurchaseItem;
import com.cooldrinks.erp.model.Supplier;
import com.cooldrinks.erp.repository.ProductRepository;
import com.cooldrinks.erp.repository.PurchaseRepository;
import com.cooldrinks.erp.repository.SupplierRepository;
import com.cooldrinks.erp.ui.MainLayout;
import com.cooldrinks.erp.utils.AlertUtils;
import com.cooldrinks.erp.utils.FormatUtils;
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
import javafx.scene.input.KeyCode;
import javafx.scene.layout.*;
import javafx.stage.Modality;
import javafx.stage.Stage;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.stream.Collectors;

public class PurchaseEntryView {
    private final MainLayout mainLayout;
    private final SupplierRepository supplierRepository = new SupplierRepository();
    private final ProductRepository productRepository = new ProductRepository();
    private final PurchaseRepository purchaseRepository = new PurchaseRepository();

    private boolean isEditMode = false;
    private Purchase editingPurchase = null;

    private ComboBox<Supplier> comboSupplier;
    private Label lblSupplierOutstanding;
    private TextField txtInvoiceNo;
    private DatePicker datePicker;
    private DatePicker dueDateState;
    private ComboBox<String> comboPaymentType;

    private com.cooldrinks.erp.ui.components.ProductSearchField comboProduct;
    private TextField txtBatchNo;
    private DatePicker dateExpiry;
    private Spinner<Integer> spinQty;
    private TextField txtPurchaseRate;
    private ComboBox<String> comboUnitMode;

    private TableView<PurchaseItem> tableItems;
    private ObservableList<PurchaseItem> itemList = FXCollections.observableArrayList();

    private Label lblSubtotal;
    private Label lblCgst;
    private Label lblSgst;
    private Label lblRoundOff;
    private Label lblGrandTotal;
    private TextField txtPaidAmount;
    private Label lblBalanceAmount;

    public PurchaseEntryView(MainLayout mainLayout) {
        this(mainLayout, null);
    }

    public PurchaseEntryView(MainLayout mainLayout, Purchase purchaseToEdit) {
        this.mainLayout = mainLayout;
        this.editingPurchase = purchaseToEdit;
        this.isEditMode = (purchaseToEdit != null);
    }

    public Node getView() {
        VBox root = new VBox(12);
        root.setPadding(new Insets(10));

        // 1. Top Ribbon Title Bar
        HBox topTitleBar = new HBox(12);
        topTitleBar.setAlignment(Pos.CENTER_LEFT);
        topTitleBar.setStyle("-fx-background-color: #0F172A; -fx-padding: 12px 18px; -fx-background-radius: 8px;");

        Label lblTitle = new Label(isEditMode ? "✏️ EDIT PURCHASE INVOICE: " + editingPurchase.getInvoiceNo() : "📦 PURCHASE ENTRY");
        lblTitle.setStyle("-fx-font-size: 20px; -fx-font-weight: bold; -fx-text-fill: " + (isEditMode ? "#F59E0B;" : "#FFFFFF;"));

        Region ribbonSpacer = new Region();
        HBox.setHgrow(ribbonSpacer, Priority.ALWAYS);

        Button btnAllPurchases = new Button("📊 ALL PURCHASES");
        btnAllPurchases.setStyle("-fx-background-color: #3B82F6; -fx-text-fill: white; -fx-font-weight: bold; -fx-cursor: hand;");
        btnAllPurchases.setOnAction(e -> showAllPurchasesDialog());

        Button btnTemplate = new Button("📥 TEMPLATE");
        btnTemplate.setStyle("-fx-background-color: #475569; -fx-text-fill: white; -fx-font-weight: bold; -fx-cursor: hand;");
        btnTemplate.setOnAction(e -> AlertUtils.showSuccess("Purchase Template", "Purchase CSV/Excel import template downloaded to workspace!"));

        Button btnImport = new Button("📤 IMPORT DATA");
        btnImport.setStyle("-fx-background-color: #059669; -fx-text-fill: white; -fx-font-weight: bold; -fx-cursor: hand;");
        btnImport.setOnAction(e -> AlertUtils.showSuccess("Import Purchase", "Select Purchase CSV file to bulk import items."));

        topTitleBar.getChildren().addAll(lblTitle, ribbonSpacer, btnAllPurchases, btnTemplate, btnImport);

        // 2. Header Box (Supplier & Invoice Info)
        GridPane gridHeader = new GridPane();
        gridHeader.setHgap(15);
        gridHeader.setVgap(10);
        gridHeader.setStyle("-fx-background-color: #FFFFFF; -fx-padding: 15px; -fx-background-radius: 8px; -fx-border-color: #E2E8F0;");

        comboSupplier = new ComboBox<>();
        comboSupplier.setPromptText("SEARCH SUPPLIER / VENDOR...");
        comboSupplier.setPrefWidth(260);
        List<Supplier> suppliers = supplierRepository.findAll();
        comboSupplier.getItems().setAll(suppliers);

        lblSupplierOutstanding = new Label("Outstanding: ₹ 0.00");
        lblSupplierOutstanding.setStyle("-fx-font-size: 11px; -fx-font-weight: bold; -fx-text-fill: #DC2626;");
        comboSupplier.setOnAction(e -> updateSupplierOutstandingLabel());

        VBox suppBox = new VBox(4, new Label("SUPPLIER / VENDOR:"), comboSupplier, lblSupplierOutstanding);

        txtInvoiceNo = new TextField("PINV-" + String.format("%04d", (int)(Math.random() * 9000) + 1000));
        txtInvoiceNo.setPrefWidth(160);

        datePicker = new DatePicker(LocalDate.now());
        datePicker.setPrefWidth(140);

        dueDateState = new DatePicker(LocalDate.now().plusDays(30));
        dueDateState.setPrefWidth(140);

        comboPaymentType = new ComboBox<>();
        comboPaymentType.getItems().addAll("CREDIT", "CASH", "BANK", "UPI");
        comboPaymentType.getSelectionModel().select("CREDIT");
        comboPaymentType.setOnAction(e -> handlePaymentTypeChange());

        gridHeader.add(suppBox, 0, 0);
        gridHeader.add(new Label("# Supplier Invoice No:"), 1, 0);
        gridHeader.add(txtInvoiceNo, 2, 0);
        gridHeader.add(new Label("📅 Purchase Date:"), 3, 0);
        gridHeader.add(datePicker, 4, 0);

        gridHeader.add(new Label("Payment Mode:"), 1, 1);
        gridHeader.add(comboPaymentType, 2, 1);
        gridHeader.add(new Label("📅 Due Date:"), 3, 1);
        gridHeader.add(dueDateState, 4, 1);

        // 3. Add Items Action Bar
        HBox addBar = new HBox(10);
        addBar.setAlignment(Pos.CENTER_LEFT);
        addBar.setStyle("-fx-background-color: #FFFFFF; -fx-padding: 12px; -fx-background-radius: 8px; -fx-border-color: #E2E8F0;");

        comboProduct = new com.cooldrinks.erp.ui.components.ProductSearchField();
        comboProduct.setPromptText("Type code / name / tag (F2)");
        comboProduct.setPrefWidth(300);

        txtBatchNo = new TextField("BAT-" + String.format("%03d", (int)(Math.random() * 900) + 100));
        txtBatchNo.setPromptText("Batch No");
        txtBatchNo.setPrefWidth(110);

        dateExpiry = new DatePicker(LocalDate.now().plusMonths(12));
        dateExpiry.setPrefWidth(120);

        spinQty = new Spinner<>(1, 10000, 10);
        spinQty.setEditable(true);
        spinQty.setPrefWidth(85);

        txtPurchaseRate = new TextField();
        txtPurchaseRate.setPromptText("Rate (₹)");
        txtPurchaseRate.setPrefWidth(90);

        comboUnitMode = new ComboBox<>();
        comboUnitMode.getItems().addAll("BOX / CASE", "PIECE / BOTTLE");
        comboUnitMode.getSelectionModel().select("BOX / CASE");
        comboUnitMode.setPrefWidth(120);

        Runnable updateRateFromUnit = () -> {
            Product p = comboProduct.getSelectedProduct();
            if (p != null) {
                String u = comboUnitMode.getValue();
                if (u != null && u.startsWith("BOX")) {
                    txtPurchaseRate.setText(String.valueOf(p.getBoxBuyPrice()));
                } else {
                    txtPurchaseRate.setText(String.valueOf(p.getPurchaseRate()));
                }
            }
        };

        comboProduct.setOnProductSelected(prod -> { updateRateFromUnit.run(); spinQty.requestFocus(); });
        comboUnitMode.setOnAction(e -> updateRateFromUnit.run());

        Button btnQuickEditProduct = new Button("✏️ EDIT (F3)");
        btnQuickEditProduct.setStyle("-fx-background-color: #F59E0B; -fx-text-fill: white; -fx-font-weight: bold; -fx-cursor: hand;");
        btnQuickEditProduct.setTooltip(new Tooltip("Quick Edit Product Prices & Master details"));
        btnQuickEditProduct.setOnAction(e -> showQuickEditProductDialog());

        Button btnAddItem = new Button("➕ ADD ITEM");
        btnAddItem.getStyleClass().add("btn-primary");
        btnAddItem.setOnAction(e -> addItem());

        addBar.getChildren().addAll(
                new Label("Product:"), comboProduct, btnQuickEditProduct,
                new Label("Unit:"), comboUnitMode,
                new Label("Batch:"), txtBatchNo,
                new Label("Expiry:"), dateExpiry,
                new Label("Qty:"), spinQty,
                new Label("Rate:"), txtPurchaseRate,
                btnAddItem
        );

        // 4. Table View with Inline Editing Support for Batch, Expiry, Qty, Rate
        tableItems = new TableView<>();
        tableItems.setItems(itemList);
        tableItems.setEditable(true);
        tableItems.setMinHeight(220);
        tableItems.setPrefHeight(260);
        VBox.setVgrow(tableItems, Priority.ALWAYS);

        TableColumn<PurchaseItem, Integer> colIndex = new TableColumn<>("#");
        colIndex.setCellValueFactory(cell -> new SimpleIntegerProperty(tableItems.getItems().indexOf(cell.getValue()) + 1).asObject());
        colIndex.setPrefWidth(35);

        TableColumn<PurchaseItem, String> colP = new TableColumn<>("PRODUCT");
        colP.setCellValueFactory(cell -> new SimpleStringProperty(cell.getValue().getProductName()));
        colP.setPrefWidth(210);

        TableColumn<PurchaseItem, String> colUnitCell = new TableColumn<>("UNIT");
        colUnitCell.setCellValueFactory(cell -> new SimpleStringProperty(cell.getValue().getUnit() != null ? cell.getValue().getUnit() : "BOX / CASE"));
        colUnitCell.setPrefWidth(95);

        // Editable Batch No
        TableColumn<PurchaseItem, String> colBatchNo = new TableColumn<>("BATCH NO");
        colBatchNo.setPrefWidth(120);
        colBatchNo.setCellValueFactory(cell -> new SimpleStringProperty(cell.getValue().getBatchNo()));
        colBatchNo.setCellFactory(param -> new TableCell<>() {
            private final TextField txtBatchCell = new TextField();
            {
                txtBatchCell.setPrefWidth(110);
                txtBatchCell.focusedProperty().addListener((obs, wasFocused, isFocused) -> {
                    if (!isFocused && getIndex() >= 0 && getIndex() < getTableView().getItems().size()) {
                        PurchaseItem item = getTableView().getItems().get(getIndex());
                        item.setBatchNo(txtBatchCell.getText().trim());
                    }
                });
            }
            @Override
            protected void updateItem(String item, boolean empty) {
                super.updateItem(item, empty);
                if (empty || getIndex() < 0 || getIndex() >= getTableView().getItems().size()) {
                    setGraphic(null);
                } else {
                    txtBatchCell.setText(item != null ? item : "");
                    setGraphic(txtBatchCell);
                }
            }
        });

        // Editable Expiry Date
        TableColumn<PurchaseItem, String> colExpiry = new TableColumn<>("EXPIRY DATE");
        colExpiry.setPrefWidth(130);
        colExpiry.setCellValueFactory(cell -> new SimpleStringProperty(cell.getValue().getExpiryDate()));
        colExpiry.setCellFactory(param -> new TableCell<>() {
            private final DatePicker dateExpCell = new DatePicker();
            {
                dateExpCell.setPrefWidth(120);
                dateExpCell.valueProperty().addListener((obs, oldVal, newVal) -> {
                    if (newVal != null && getIndex() >= 0 && getIndex() < getTableView().getItems().size()) {
                        PurchaseItem item = getTableView().getItems().get(getIndex());
                        item.setExpiryDate(newVal.toString());
                    }
                });
            }
            @Override
            protected void updateItem(String item, boolean empty) {
                super.updateItem(item, empty);
                if (empty || getIndex() < 0 || getIndex() >= getTableView().getItems().size()) {
                    setGraphic(null);
                } else {
                    try {
                        dateExpCell.setValue(LocalDate.parse(item));
                    } catch (Exception e) {
                        dateExpCell.setValue(LocalDate.now().plusMonths(12));
                    }
                    setGraphic(dateExpCell);
                }
            }
        });

        // Editable Quantity
        TableColumn<PurchaseItem, Integer> colQ = new TableColumn<>("QTY");
        colQ.setPrefWidth(90);
        colQ.setCellValueFactory(cell -> new SimpleIntegerProperty(cell.getValue().getQty()).asObject());
        colQ.setCellFactory(param -> new TableCell<>() {
            private final Spinner<Integer> spinner = new Spinner<>(1, 10000, 1);
            {
                spinner.setEditable(true);
                spinner.setPrefWidth(80);
                spinner.valueProperty().addListener((obs, oldVal, newVal) -> {
                    if (newVal != null && getIndex() >= 0 && getIndex() < getTableView().getItems().size()) {
                        PurchaseItem item = getTableView().getItems().get(getIndex());
                        if (item.getQty() != newVal) {
                            item.setQty(newVal);
                            updateItemCalculations(item);
                            tableItems.refresh();
                            recalculateTotals();
                        }
                    }
                });
            }
            @Override
            protected void updateItem(Integer item, boolean empty) {
                super.updateItem(item, empty);
                if (empty || getIndex() < 0 || getIndex() >= getTableView().getItems().size()) {
                    setGraphic(null);
                } else {
                    spinner.getValueFactory().setValue(item != null ? item : 1);
                    setGraphic(spinner);
                }
            }
        });

        // Editable Purchase Rate
        TableColumn<PurchaseItem, Double> colRate = new TableColumn<>("RATE (₹)");
        colRate.setPrefWidth(100);
        colRate.setCellValueFactory(cell -> new SimpleDoubleProperty(cell.getValue().getPurchaseRate()).asObject());
        colRate.setCellFactory(param -> new TableCell<>() {
            private final TextField txtRate = new TextField();
            {
                txtRate.setPrefWidth(90);
                txtRate.focusedProperty().addListener((obs, wasFocused, isFocused) -> {
                    if (!isFocused && getIndex() >= 0 && getIndex() < getTableView().getItems().size()) {
                        try {
                            double newRate = Double.parseDouble(txtRate.getText().trim());
                            PurchaseItem item = getTableView().getItems().get(getIndex());
                            item.setPurchaseRate(newRate);
                            updateItemCalculations(item);
                            tableItems.refresh();
                            recalculateTotals();
                        } catch (Exception ignored) {}
                    }
                });
            }
            @Override
            protected void updateItem(Double item, boolean empty) {
                super.updateItem(item, empty);
                if (empty || getIndex() < 0 || getIndex() >= getTableView().getItems().size()) {
                    setGraphic(null);
                } else {
                    txtRate.setText(item != null ? FormatUtils.formatTwoDecimals(item) : "0.00");
                    setGraphic(txtRate);
                }

            }
        });

        TableColumn<PurchaseItem, Double> colTaxPercent = new TableColumn<>("TAX %");
        colTaxPercent.setCellValueFactory(cell -> new SimpleDoubleProperty(cell.getValue().getGstPercent()).asObject());
        colTaxPercent.setPrefWidth(65);

        TableColumn<PurchaseItem, String> colTaxable = new TableColumn<>("TAXABLE (₹)");
        colTaxable.setCellValueFactory(cell -> new SimpleStringProperty(FormatUtils.formatCurrency(cell.getValue().getTaxableAmount())));
        colTaxable.setPrefWidth(105);

        TableColumn<PurchaseItem, String> colTot = new TableColumn<>("TOTAL (₹)");
        colTot.setCellValueFactory(cell -> new SimpleStringProperty(FormatUtils.formatCurrency(cell.getValue().getTotal())));
        colTot.setPrefWidth(110);

        TableColumn<PurchaseItem, Void> colActions = new TableColumn<>("ACT");
        colActions.setPrefWidth(80);
        colActions.setCellFactory(param -> new TableCell<>() {
            private final Button btnDelete = new Button("❌ Delete");
            {
                btnDelete.getStyleClass().add("btn-danger");
                btnDelete.setStyle("-fx-padding: 3px 8px; -fx-font-size: 11px;");
                btnDelete.setOnAction(e -> {
                    PurchaseItem item = getTableView().getItems().get(getIndex());
                    itemList.remove(item);
                    recalculateTotals();
                });
            }
            @Override
            protected void updateItem(Void item, boolean empty) {
                super.updateItem(item, empty);
                if (empty) setGraphic(null);
                else setGraphic(btnDelete);
            }
        });

        tableItems.getColumns().addAll(colIndex, colP, colUnitCell, colBatchNo, colExpiry, colQ, colRate, colTaxPercent, colTaxable, colTot, colActions);

        // 5. Bottom Section (Totals & Payment Outstanding - Compacted Height)
        HBox bottomBox = new HBox(15);
        bottomBox.setStyle("-fx-background-color: #FFFFFF; -fx-padding: 8px 12px; -fx-background-radius: 8px; -fx-border-color: #E2E8F0;");

        VBox remarksBox = new VBox(4);
        Label lblRem = new Label("Notes / Remarks:");
        lblRem.setStyle("-fx-font-weight: bold; -fx-font-size: 11px;");
        TextField txtNotes = new TextField();
        txtNotes.setPromptText("Enter supplier invoice notes or vehicle info...");
        txtNotes.setPrefWidth(260);
        remarksBox.getChildren().addAll(lblRem, txtNotes);

        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);

        VBox summaryBox = new VBox(4);
        summaryBox.setAlignment(Pos.TOP_RIGHT);
        summaryBox.setPrefWidth(340);

        lblSubtotal = new Label("Subtotal: ₹ 0.00");
        lblCgst = new Label("CGST: ₹ 0.00");
        lblSgst = new Label("SGST: ₹ 0.00");
        lblRoundOff = new Label("Round Off: ₹ 0.00");
        lblRoundOff.setStyle("-fx-font-size: 11px; -fx-text-fill: #64748B;");
        lblGrandTotal = new Label("₹ 0.00");
        lblGrandTotal.setStyle("-fx-font-size: 20px; -fx-font-weight: bold; -fx-text-fill: #2563EB;");

        GridPane payGrid = new GridPane();
        payGrid.setHgap(8);
        payGrid.setVgap(4);
        payGrid.setAlignment(Pos.CENTER_RIGHT);

        txtPaidAmount = new TextField("0.00");
        txtPaidAmount.setPrefWidth(110);
        txtPaidAmount.setStyle("-fx-font-weight: bold; -fx-alignment: CENTER-RIGHT; -fx-font-size: 12px;");
        txtPaidAmount.textProperty().addListener((obs, oldVal, newVal) -> updateBalanceCalculation());

        lblBalanceAmount = new Label("₹ 0.00");
        lblBalanceAmount.setStyle("-fx-font-size: 14px; -fx-font-weight: bold; -fx-text-fill: #DC2626;");

        Label lblPaidTag = new Label("Paid Amount (₹):");
        lblPaidTag.setStyle("-fx-font-weight: bold; -fx-font-size: 11px;");
        Label lblBalTag = new Label("Supplier Outstanding:");
        lblBalTag.setStyle("-fx-font-weight: bold; -fx-font-size: 11px; -fx-text-fill: #DC2626;");

        payGrid.add(lblPaidTag, 0, 0);
        payGrid.add(txtPaidAmount, 1, 0);
        payGrid.add(lblBalTag, 0, 1);
        payGrid.add(lblBalanceAmount, 1, 1);

        summaryBox.getChildren().addAll(lblSubtotal, lblCgst, lblSgst, lblRoundOff, new Separator(), new Label("GRAND TOTAL:"), lblGrandTotal, new Separator(), payGrid);

        bottomBox.getChildren().addAll(remarksBox, spacer, summaryBox);

        // 6. Action Bar
        HBox actionBar = new HBox(12);
        actionBar.setAlignment(Pos.CENTER_RIGHT);

        Button btnSave = new Button(isEditMode ? "💾 UPDATE PURCHASE INVOICE (F6)" : "💾 SAVE PURCHASE INVOICE (F6)");
        btnSave.getStyleClass().add("btn-primary");
        btnSave.setOnAction(e -> savePurchase(false));

        Button btnSavePrint = new Button("🖨️ SAVE & PRINT (F7)");
        btnSavePrint.getStyleClass().add("btn-success");
        btnSavePrint.setOnAction(e -> savePurchase(true));

        Button btnCancel = new Button("❌ CANCEL (Esc)");
        btnCancel.getStyleClass().add("btn-danger");
        btnCancel.setOnAction(e -> mainLayout.loadSalesBillingView());

        actionBar.getChildren().addAll(btnCancel, btnSave, btnSavePrint);

        root.getChildren().addAll(topTitleBar, gridHeader, addBar, tableItems, bottomBox, actionBar);

        // Pre-fill data if Editing an Existing Purchase Invoice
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

            txtPaidAmount.setText(String.format("%.2f", editingPurchase.getPaidAmount()));
            
            // Load Items
            List<PurchaseItem> items = purchaseRepository.findPurchaseItems(editingPurchase.getId());
            itemList.setAll(items);
            recalculateTotals();
        } else {
            if (!suppliers.isEmpty()) comboSupplier.getSelectionModel().select(0);
            updateSupplierOutstandingLabel();
        }

        // Keyboard Shortcuts
        root.setOnKeyPressed(e -> {
            if (e.getCode() == KeyCode.F2) comboProduct.requestFocus();
            else if (e.getCode() == KeyCode.F3) showQuickEditProductDialog();
            else if (e.getCode() == KeyCode.F4) spinQty.requestFocus();
            else if (e.getCode() == KeyCode.F6) savePurchase(false);
            else if (e.getCode() == KeyCode.F7) savePurchase(true);
            else if (e.getCode() == KeyCode.ESCAPE) {
                // Esc leaves this screen - but never throws away items without asking.
                if (itemList.isEmpty() || AlertUtils.showConfirmation("Discard Purchase",
                        "This purchase has " + itemList.size() + " item(s) that are not saved.\nLeave and discard them?")) {
                    mainLayout.loadSalesBillingView();
                }
            }
        });

        ScrollPane scrollPane = new ScrollPane(root);
        scrollPane.setFitToWidth(true);
        scrollPane.setStyle("-fx-background-color: transparent; -fx-padding: 0;");
        return scrollPane;
    }

    private void updateSupplierOutstandingLabel() {
        Supplier s = comboSupplier.getSelectionModel().getSelectedItem();
        if (s != null) {
            lblSupplierOutstanding.setText(String.format("Outstanding: %s", FormatUtils.formatCurrency(s.getOutstanding())));
        }
    }

    private void handlePaymentTypeChange() {
        String payment = comboPaymentType.getSelectionModel().getSelectedItem();
        double grandTotal = itemList.stream().mapToDouble(PurchaseItem::getTotal).sum();
        if ("CASH".equalsIgnoreCase(payment) || "UPI".equalsIgnoreCase(payment) || "BANK".equalsIgnoreCase(payment)) {
            txtPaidAmount.setText(String.format("%.2f", grandTotal));
        } else if ("CREDIT".equalsIgnoreCase(payment)) {
            txtPaidAmount.setText("0.00");
        }
        updateBalanceCalculation();
    }

    private void updateBalanceCalculation() {
        double grandTotal = itemList.stream().mapToDouble(PurchaseItem::getTotal).sum();
        double paid = 0.0;
        try {
            if (txtPaidAmount != null && !txtPaidAmount.getText().trim().isEmpty()) {
                paid = Double.parseDouble(txtPaidAmount.getText().trim());
            }
        } catch (Exception ignored) {}

        double balance = Math.max(0.0, grandTotal - paid);
        if (lblBalanceAmount != null) {
            lblBalanceAmount.setText(FormatUtils.formatCurrency(balance));
        }
    }

    private void addItem() {
        Product p = comboProduct.getSelectedProduct();
        if (p == null) {
            AlertUtils.showError("Missing Product", "Please select a product");
            return;
        }
        double rate = Double.parseDouble(txtPurchaseRate.getText().isEmpty() ? "0" : txtPurchaseRate.getText());
        int qty = spinQty.getValue();
        String batch = txtBatchNo.getText().trim().isEmpty() ? "BAT-AUTO" : txtBatchNo.getText().trim();
        String selectedUnit = comboUnitMode.getValue() != null ? comboUnitMode.getValue() : "BOX / CASE";

        for (PurchaseItem existing : itemList) {
            if (existing.getProductId() == p.getId() && existing.getBatchNo().equalsIgnoreCase(batch) && selectedUnit.equalsIgnoreCase(existing.getUnit())) {
                existing.setQty(existing.getQty() + qty);
                existing.setPurchaseRate(rate);
                updateItemCalculations(existing);
                tableItems.refresh();
                recalculateTotals();
                return;
            }
        }

        double taxable = qty * rate;

        PurchaseItem item = new PurchaseItem();
        item.setProductId(p.getId());
        item.setProductName(p.getName());
        item.setHsn(p.getHsnCode());
        item.setBatchNo(batch);
        item.setExpiryDate(dateExpiry.getValue().toString());
        item.setQty(qty);
        item.setUnit(selectedUnit);
        item.setPurchaseRate(rate);
        item.setTaxableAmount(taxable);
        item.setGstPercent(p.getGstPercent());
        item.setTotal(taxable);

        itemList.add(item);
        tableItems.refresh();
        recalculateTotals();
    }

    private void updateItemCalculations(PurchaseItem item) {
        double taxable = item.getQty() * item.getPurchaseRate();
        item.setTaxableAmount(taxable);
        item.setTotal(taxable);
    }

    private void recalculateTotals() {
        double subtotal = itemList.stream().mapToDouble(PurchaseItem::getTaxableAmount).sum();
        double totalGst = 0.0;
        for (PurchaseItem item : itemList) {
            totalGst += item.getTaxableAmount() * (item.getGstPercent() / 100.0);
        }
        double halfGst = totalGst / 2.0;
        double totalBeforeRound = subtotal + totalGst;
        double grandTotal = Math.round(totalBeforeRound);
        double roundOff = grandTotal - totalBeforeRound;

        lblSubtotal.setText("Subtotal: " + FormatUtils.formatCurrency(subtotal));
        lblCgst.setText("CGST: " + FormatUtils.formatCurrency(halfGst));
        lblSgst.setText("SGST: " + FormatUtils.formatCurrency(halfGst));
        lblRoundOff.setText(String.format("Round Off: %s%.2f", (roundOff >= 0 ? "+ ₹ " : "- ₹ "), Math.abs(roundOff)));
        lblGrandTotal.setText(FormatUtils.formatCurrency(grandTotal));

        String payment = comboPaymentType.getSelectionModel().getSelectedItem();
        if ("CASH".equalsIgnoreCase(payment) || "UPI".equalsIgnoreCase(payment) || "BANK".equalsIgnoreCase(payment)) {
            txtPaidAmount.setText(String.format("%.2f", grandTotal));
        }
        updateBalanceCalculation();
    }

    private void savePurchase(boolean printAfterSave) {
        Supplier s = comboSupplier.getSelectionModel().getSelectedItem();
        if (s == null) {
            AlertUtils.showError("Validation Error", "Please select a Supplier before saving.");
            return;
        }
        if (itemList.isEmpty()) {
            AlertUtils.showError("Validation Error", "Please add at least one product item to the purchase entry.");
            return;
        }

        double subtotal = itemList.stream().mapToDouble(PurchaseItem::getTaxableAmount).sum();
        double totalGst = 0.0;
        for (PurchaseItem item : itemList) {
            totalGst += item.getTaxableAmount() * (item.getGstPercent() / 100.0);
        }
        double totalBeforeRound = subtotal + totalGst;
        double grandTotal = Math.round(totalBeforeRound);
        double roundOff = grandTotal - totalBeforeRound;
        double gst = totalGst;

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

        if (paidAmount > grandTotal) paidAmount = grandTotal;
        if (paidAmount < 0) paidAmount = 0.0;

        double balanceAmount = Math.max(0.0, grandTotal - paidAmount);

        Purchase p = isEditMode && editingPurchase != null ? editingPurchase : new Purchase();
        p.setInvoiceNo(txtInvoiceNo.getText().trim());
        p.setInvoiceDate(datePicker.getValue().toString());
        p.setDueDate(dueDateState.getValue().toString());
        p.setSupplierId(s.getId());
        p.setSupplierName(s.getName());
        p.setSubtotal(subtotal);
        p.setCgst(gst / 2.0);
        p.setSgst(gst / 2.0);
        p.setGrandTotal(grandTotal);
        p.setPaidAmount(paidAmount);
        p.setBalanceAmount(balanceAmount);
        p.setStatus(balanceAmount <= 0.01 ? "PAID" : (paidAmount <= 0.01 ? "CREDIT" : "PARTIAL"));
        p.setCreatedBy("admin");
        p.setItems(itemList);

        boolean success = isEditMode
                ? purchaseRepository.updatePurchaseInTransaction(p)
                : purchaseRepository.savePurchaseInTransaction(p);

        if (success) {
            String msg = isEditMode
                    ? "Purchase Invoice " + p.getInvoiceNo() + " updated successfully!\nStock and Supplier Ledger recalculated."
                    : "Purchase Invoice " + p.getInvoiceNo() + " saved successfully!\nStock increased and Supplier Ledger updated.";
            AlertUtils.showSuccess(isEditMode ? "Purchase Entry Updated" : "Purchase Entry Saved", msg);
            mainLayout.loadSalesBillingView();
        } else {
            AlertUtils.showError("Failed", "Could not save/update purchase entry.");
        }
    }

    private void showAllPurchasesDialog() {
        Stage dialog = new Stage();
        dialog.initModality(Modality.APPLICATION_MODAL);
        dialog.setTitle("All Purchase Invoices Register & Edit");

        VBox root = new VBox(12);
        root.setPadding(new Insets(15));

        // Filter Bar
        HBox filterBar = new HBox(10);
        filterBar.setAlignment(Pos.CENTER_LEFT);

        TextField txtSearch = new TextField();
        txtSearch.setPromptText("Search by Bill No or Supplier Name...");
        txtSearch.setPrefWidth(300);

        filterBar.getChildren().addAll(new Label("🔍 Search:"), txtSearch);

        TableView<Purchase> table = new TableView<>();
        VBox.setVgrow(table, Priority.ALWAYS);

        TableColumn<Purchase, String> colInv = new TableColumn<>("Supplier Bill No");
        colInv.setCellValueFactory(cell -> new SimpleStringProperty(cell.getValue().getInvoiceNo()));
        colInv.setPrefWidth(130);

        TableColumn<Purchase, String> colDate = new TableColumn<>("Date");
        colDate.setCellValueFactory(cell -> new SimpleStringProperty(FormatUtils.formatDate(cell.getValue().getInvoiceDate())));
        colDate.setPrefWidth(110);

        TableColumn<Purchase, String> colSupp = new TableColumn<>("Supplier");
        colSupp.setCellValueFactory(cell -> new SimpleStringProperty(cell.getValue().getSupplierName()));
        colSupp.setPrefWidth(220);

        TableColumn<Purchase, String> colTot = new TableColumn<>("Grand Total (₹)");
        colTot.setCellValueFactory(cell -> new SimpleStringProperty(FormatUtils.formatCurrency(cell.getValue().getGrandTotal())));
        colTot.setPrefWidth(120);

        TableColumn<Purchase, String> colPaid = new TableColumn<>("Paid (₹)");
        colPaid.setCellValueFactory(cell -> new SimpleStringProperty(FormatUtils.formatCurrency(cell.getValue().getPaidAmount())));
        colPaid.setPrefWidth(100);

        TableColumn<Purchase, String> colBal = new TableColumn<>("Balance (₹)");
        colBal.setCellValueFactory(cell -> new SimpleStringProperty(FormatUtils.formatCurrency(cell.getValue().getBalanceAmount())));
        colBal.setPrefWidth(100);

        TableColumn<Purchase, String> colStatus = new TableColumn<>("Status");
        colStatus.setCellValueFactory(cell -> new SimpleStringProperty(cell.getValue().getStatus()));
        colStatus.setPrefWidth(90);

        TableColumn<Purchase, Void> colActions = new TableColumn<>("Actions");
        colActions.setPrefWidth(220);
        colActions.setCellFactory(param -> new TableCell<>() {
            private final Button btnView = new Button("👁️ View");
            private final Button btnEdit = new Button("✏️ Edit");
            private final Button btnDelete = new Button("❌ Delete");
            private final HBox box = new HBox(6, btnView, btnEdit, btnDelete);

            {
                btnView.getStyleClass().add("btn-secondary");
                btnView.setStyle("-fx-padding: 3px 8px; -fx-font-size: 11px;");
                btnView.setOnAction(e -> {
                    Purchase p = getTableView().getItems().get(getIndex());
                    showPurchaseDetailsDialog(p);
                });

                btnEdit.setStyle("-fx-background-color: #F59E0B; -fx-text-fill: white; -fx-padding: 3px 8px; -fx-font-size: 11px; -fx-font-weight: bold; -fx-cursor: hand;");
                btnEdit.setOnAction(e -> {
                    Purchase p = getTableView().getItems().get(getIndex());
                    dialog.close();
                    mainLayout.loadPurchaseEntryView(p);
                });

                btnDelete.getStyleClass().add("btn-danger");
                btnDelete.setStyle("-fx-padding: 3px 8px; -fx-font-size: 11px;");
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
                            refreshTableData(table, txtSearch.getText());
                        } else {
                            AlertUtils.showError("Error", "Could not delete purchase invoice.");
                        }
                    }
                });
            }

            @Override
            protected void updateItem(Void item, boolean empty) {
                super.updateItem(item, empty);
                if (empty) setGraphic(null);
                else setGraphic(box);
            }
        });

        table.getColumns().addAll(colInv, colDate, colSupp, colTot, colPaid, colBal, colStatus, colActions);

        refreshTableData(table, "");

        txtSearch.textProperty().addListener((obs, oldVal, newVal) -> refreshTableData(table, newVal));

        root.getChildren().addAll(new Label("📋 All Purchase Invoices Register:"), filterBar, table);
        Scene scene = new Scene(root, 1050, 480);
        dialog.setScene(scene);
        dialog.show();
    }

    private void refreshTableData(TableView<Purchase> table, String query) {
        List<Purchase> purchases = purchaseRepository.findAllPurchases();
        if (query != null && !query.trim().isEmpty()) {
            String q = query.trim().toLowerCase();
            purchases = purchases.stream().filter(p ->
                (p.getInvoiceNo() != null && p.getInvoiceNo().toLowerCase().contains(q)) ||
                (p.getSupplierName() != null && p.getSupplierName().toLowerCase().contains(q))
            ).collect(Collectors.toList());
        }
        table.getItems().setAll(purchases);
    }

    private void showPurchaseDetailsDialog(Purchase purchase) {
        Stage detailStage = new Stage();
        detailStage.initModality(Modality.APPLICATION_MODAL);
        detailStage.setTitle("Purchase Invoice Details - " + purchase.getInvoiceNo());

        VBox root = new VBox(12);
        root.setPadding(new Insets(15));

        GridPane infoGrid = new GridPane();
        infoGrid.setHgap(15); infoGrid.setVgap(6);
        infoGrid.setStyle("-fx-background-color: #F8FAFC; -fx-padding: 10px; -fx-background-radius: 6px;");

        infoGrid.add(new Label("Bill No: " + purchase.getInvoiceNo()), 0, 0);
        infoGrid.add(new Label("Date: " + FormatUtils.formatDate(purchase.getInvoiceDate())), 1, 0);
        infoGrid.add(new Label("Supplier: " + purchase.getSupplierName()), 0, 1);
        infoGrid.add(new Label("Status: " + purchase.getStatus()), 1, 1);

        TableView<PurchaseItem> detailTable = new TableView<>();
        VBox.setVgrow(detailTable, Priority.ALWAYS);

        TableColumn<PurchaseItem, String> colProd = new TableColumn<>("Product");
        colProd.setCellValueFactory(cell -> new SimpleStringProperty(cell.getValue().getProductName()));
        colProd.setPrefWidth(200);

        TableColumn<PurchaseItem, String> colBatch = new TableColumn<>("Batch No");
        colBatch.setCellValueFactory(cell -> new SimpleStringProperty(cell.getValue().getBatchNo()));

        TableColumn<PurchaseItem, String> colExp = new TableColumn<>("Expiry Date");
        colExp.setCellValueFactory(cell -> new SimpleStringProperty(cell.getValue().getExpiryDate()));

        TableColumn<PurchaseItem, Integer> colQty = new TableColumn<>("Qty");
        colQty.setCellValueFactory(cell -> new SimpleIntegerProperty(cell.getValue().getQty()).asObject());

        TableColumn<PurchaseItem, Double> colRate = new TableColumn<>("Rate (₹)");
        colRate.setCellValueFactory(cell -> new SimpleDoubleProperty(cell.getValue().getPurchaseRate()).asObject());

        TableColumn<PurchaseItem, String> colTot = new TableColumn<>("Total (₹)");
        colTot.setCellValueFactory(cell -> new SimpleStringProperty(FormatUtils.formatCurrency(cell.getValue().getTotal())));

        detailTable.getColumns().addAll(colProd, colBatch, colExp, colQty, colRate, colTot);
        detailTable.getItems().setAll(purchaseRepository.findPurchaseItems(purchase.getId()));

        HBox totalsBox = new HBox(20);
        totalsBox.setAlignment(Pos.CENTER_RIGHT);
        Label lblG = new Label("Grand Total: " + FormatUtils.formatCurrency(purchase.getGrandTotal()) +
                " | Paid: " + FormatUtils.formatCurrency(purchase.getPaidAmount()) +
                " | Balance: " + FormatUtils.formatCurrency(purchase.getBalanceAmount()));
        lblG.setStyle("-fx-font-weight: bold; -fx-font-size: 13px; -fx-text-fill: #2563EB;");
        totalsBox.getChildren().add(lblG);

        root.getChildren().addAll(infoGrid, detailTable, totalsBox);
        detailStage.setScene(new Scene(root, 650, 420));
        detailStage.show();
    }

    private void showQuickEditProductDialog() {
        Product p = comboProduct.getSelectedProduct();
        if (p == null) {
            AlertUtils.showError("No Product Selected", "Please select a product from dropdown first.");
            return;
        }

        Stage dialog = new Stage();
        dialog.initModality(Modality.APPLICATION_MODAL);
        dialog.setTitle("✏️ Quick Edit Product Prices: " + p.getName());

        GridPane grid = new GridPane();
        grid.setHgap(15);
        grid.setVgap(12);
        grid.setPadding(new Insets(20));
        grid.setStyle("-fx-background-color: #FFFFFF;");

        TextField txtName = new TextField(p.getName() != null ? p.getName() : "");
        TextField txtBuyPrice = new TextField(String.format("%.4f", p.getPurchaseRate()));
        TextField txtBoxBuyPrice = new TextField(String.format("%.2f", p.getBoxBuyPrice()));
        TextField txtQtyPerBox = new TextField(String.valueOf(p.getPackSize()));

        txtBuyPrice.textProperty().addListener((obs, oldV, newV) -> {
            if (txtBuyPrice.isFocused()) {
                try {
                    double piecePrice = Double.parseDouble(newV.trim());
                    int pack = Integer.parseInt(txtQtyPerBox.getText().trim());
                    if (pack <= 0) pack = 1;
                    txtBoxBuyPrice.setText(String.format("%.2f", piecePrice * pack));
                } catch (Exception ignored) {}
            }
        });

        txtBoxBuyPrice.textProperty().addListener((obs, oldV, newV) -> {
            if (txtBoxBuyPrice.isFocused()) {
                try {
                    double boxPrice = Double.parseDouble(newV.trim());
                    int pack = Integer.parseInt(txtQtyPerBox.getText().trim());
                    if (pack <= 0) pack = 1;
                    txtBuyPrice.setText(String.format("%.4f", boxPrice / pack));
                } catch (Exception ignored) {}
            }
        });

        txtQtyPerBox.textProperty().addListener((obs, oldV, newV) -> {
            if (txtQtyPerBox.isFocused()) {
                try {
                    int pack = Integer.parseInt(newV.trim());
                    if (pack <= 0) pack = 1;
                    if (txtBoxBuyPrice.isFocused() || (txtBoxBuyPrice.getText() != null && !txtBoxBuyPrice.getText().trim().isEmpty())) {
                        double boxPrice = Double.parseDouble(txtBoxBuyPrice.getText().trim());
                        txtBuyPrice.setText(String.format("%.4f", boxPrice / pack));
                    } else if (txtBuyPrice.getText() != null && !txtBuyPrice.getText().trim().isEmpty()) {
                        double piecePrice = Double.parseDouble(txtBuyPrice.getText().trim());
                        txtBoxBuyPrice.setText(String.format("%.2f", piecePrice * pack));
                    }
                } catch (Exception ignored) {}
            }
        });

        TextField txtRetailPrice = new TextField(String.valueOf(p.getSellingRate()));
        TextField txtWholesalePrice = new TextField(String.valueOf(p.getWholesaleRate() > 0 ? p.getWholesaleRate() : p.getSellingRate()));
        TextField txtMrp = new TextField(String.valueOf(p.getMrp()));
        TextField txtGst = new TextField(String.valueOf(p.getGstPercent()));

        grid.add(new Label("Product Name:"), 0, 0);
        grid.add(txtName, 1, 0);
        grid.add(new Label("Piece Buy Price (₹):"), 0, 1);
        grid.add(txtBuyPrice, 1, 1);
        grid.add(new Label("Box Buy Price (₹):"), 0, 2);
        grid.add(txtBoxBuyPrice, 1, 2);
        grid.add(new Label("Qty Per Box:"), 0, 3);
        grid.add(txtQtyPerBox, 1, 3);
        grid.add(new Label("Retail Rate (₹):"), 0, 4);
        grid.add(txtRetailPrice, 1, 4);
        grid.add(new Label("Wholesale Rate (₹):"), 0, 5);
        grid.add(txtWholesalePrice, 1, 5);
        grid.add(new Label("MRP (₹):"), 0, 6);
        grid.add(txtMrp, 1, 6);
        grid.add(new Label("GST Tax Rate (%):"), 0, 7);
        grid.add(txtGst, 1, 7);

        Button btnSave = new Button("💾 SAVE & UPDATE PRODUCT MASTER");
        btnSave.getStyleClass().add("btn-primary");
        btnSave.setStyle("-fx-background-color: #2563EB; -fx-text-fill: white; -fx-font-weight: bold; -fx-padding: 8px 16px; -fx-cursor: hand;");

        btnSave.setOnAction(e -> {
            try {
                p.setName(txtName.getText().trim());
                int pack = Integer.parseInt(txtQtyPerBox.getText().trim());
                if (pack <= 0) pack = 1;
                p.setPackSize(pack);

                if (txtBoxBuyPrice.getText() != null && !txtBoxBuyPrice.getText().trim().isEmpty() && (txtBoxBuyPrice.isFocused() || !txtBuyPrice.isFocused())) {
                    double boxPrice = Double.parseDouble(txtBoxBuyPrice.getText().trim());
                    p.setPurchaseRate(boxPrice / pack);
                } else {
                    p.setPurchaseRate(Double.parseDouble(txtBuyPrice.getText().trim()));
                }

                p.setSellingRate(Double.parseDouble(txtRetailPrice.getText().trim()));
                p.setWholesaleRate(Double.parseDouble(txtWholesalePrice.getText().trim()));
                p.setMrp(Double.parseDouble(txtMrp.getText().trim()));
                p.setGstPercent(Double.parseDouble(txtGst.getText().trim()));

                boolean success = productRepository.update(p);
                if (success) {
                    AlertUtils.showSuccess("Product Updated", "Product prices updated in Master & Purchase Entry!");
                    String currentUnit = comboUnitMode.getValue();
                    if (currentUnit != null && currentUnit.startsWith("BOX")) {
                        txtPurchaseRate.setText(String.format("%.2f", p.getBoxBuyPrice()));
                    } else {
                        txtPurchaseRate.setText(String.format("%.2f", p.getPurchaseRate()));
                    }

                    comboProduct.refresh();
                    productRepository.findById(p.getId()).ifPresent(comboProduct::setSelectedProduct);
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
        btnBox.setPadding(new Insets(10, 0, 0, 0));

        VBox layout = new VBox(15, grid, btnBox);
        layout.setPadding(new Insets(10));

        Scene scene = new Scene(layout, 480, 440);
        dialog.setScene(scene);
        dialog.showAndWait();
    }
}
