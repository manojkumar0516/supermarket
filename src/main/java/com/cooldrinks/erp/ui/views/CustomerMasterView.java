package com.cooldrinks.erp.ui.views;

import com.cooldrinks.erp.model.Customer;
import com.cooldrinks.erp.repository.CustomerFinanceRepository;
import com.cooldrinks.erp.repository.CustomerFinanceRepository.CustomerPeriodStats;
import com.cooldrinks.erp.repository.CustomerRepository;
import com.cooldrinks.erp.utils.AlertUtils;
import com.cooldrinks.erp.utils.ExcelCustomerImporter;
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
import javafx.scene.layout.*;
import javafx.stage.FileChooser;
import javafx.stage.Modality;
import javafx.stage.Stage;

import java.io.File;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

public class CustomerMasterView {
    private final CustomerRepository customerRepository = new CustomerRepository();
    private final CustomerFinanceRepository financeRepository = new CustomerFinanceRepository();

    private TableView<Customer> tableCustomers;
    private final ObservableList<Customer> customerList = FXCollections.observableArrayList();
    private TableView<Customer> tableOutstanding;
    private final ObservableList<Customer> outstandingList = FXCollections.observableArrayList();
    private Map<Integer, CustomerPeriodStats> periodStatsMap = new HashMap<>();
    private List<Customer> allCustomersCache = new ArrayList<>();

    private TabPane customerTabs;
    private Tab tabAllCustomers;
    private Tab tabOutstanding;

    private TextField txtSearch;
    private TextField txtOutSearch;
    private Label lblCount;
    private Label lblOutSummary;
    private String selectedPeriod = "ALL"; // ALL, DAY, WEEK, MONTH
    private boolean dueOnly = false;

    // Top KPI labels
    private Label lblKpiCustomers;
    private Label lblKpiOutstanding;
    private Label lblKpiOutCount;
    private Label lblKpiBilledTitle;
    private Label lblKpiBilled;
    private Label lblKpiPaidTitle;
    private Label lblKpiPaid;

    public Node getView() {
        VBox root = new VBox(12);
        root.setPadding(new Insets(10));

        // 1. Top Finance KPI Summary Bar
        lblKpiCustomers = new Label("0");
        lblKpiOutstanding = new Label("₹ 0.00");
        lblKpiOutCount = new Label("OUTSTANDING DUE (0)");
        lblKpiBilledTitle = new Label("BILLED (ALL TIME)");
        lblKpiBilled = new Label("₹ 0.00");
        lblKpiPaidTitle = new Label("PAID / COLLECTED (ALL TIME)");
        lblKpiPaid = new Label("₹ 0.00");

        VBox outKpiCard = createKpiCard(lblKpiOutCount, lblKpiOutstanding, "#FEF2F2", "#DC2626");
        outKpiCard.setStyle(outKpiCard.getStyle() + " -fx-cursor: hand;");
        outKpiCard.setOnMouseClicked(e -> {
            if (customerTabs != null && tabOutstanding != null) {
                customerTabs.getSelectionModel().select(tabOutstanding);
            }
        });

        HBox kpiBar = new HBox(12,
                createKpiCard(new Label("TOTAL CUSTOMERS"), lblKpiCustomers, "#EFF6FF", "#2563EB"),
                outKpiCard,
                createKpiCard(lblKpiBilledTitle, lblKpiBilled, "#ECFDF5", "#059669"),
                createKpiCard(lblKpiPaidTitle, lblKpiPaid, "#EEF2FF", "#4F46E5")
        );

        // 2. All Customers Tab Content
        VBox allTabBox = buildAllCustomersTab();

        // 3. Dedicated Outstanding Customers Tab Content
        VBox outstandingTabBox = buildOutstandingTab();

        tabAllCustomers = new Tab("All Customers", allTabBox);
        tabOutstanding = new Tab("Outstanding (0)", outstandingTabBox);

        customerTabs = new TabPane(tabAllCustomers, tabOutstanding);
        customerTabs.setTabClosingPolicy(TabPane.TabClosingPolicy.UNAVAILABLE);
        VBox.setVgrow(customerTabs, Priority.ALWAYS);

        root.getChildren().addAll(kpiBar, customerTabs);

        refreshData();
        return root;
    }

    private VBox buildAllCustomersTab() {
        VBox box = new VBox(10);
        box.setPadding(new Insets(10, 0, 0, 0));

        HBox toolbar = new HBox(10);
        toolbar.setAlignment(Pos.CENTER_LEFT);
        toolbar.setPadding(new Insets(10, 14, 10, 14));
        toolbar.setStyle("-fx-background-color: #FFFFFF; -fx-background-radius: 8px; -fx-border-color: #E2E8F0; -fx-border-radius: 8px;");

        txtSearch = new TextField();
        txtSearch.setPromptText("Search by name, mobile, or code...");
        txtSearch.setPrefWidth(250);
        txtSearch.textProperty().addListener((obs, oldV, newV) -> applyFilters(allCustomersCache));

        ToggleGroup periodGroup = new ToggleGroup();
        ToggleButton btnAll = new ToggleButton("All");
        ToggleButton btnDay = new ToggleButton("Day (Today)");
        ToggleButton btnWeek = new ToggleButton("Week");
        ToggleButton btnMonth = new ToggleButton("Month");
        for (ToggleButton tb : List.of(btnAll, btnDay, btnWeek, btnMonth)) {
            tb.setToggleGroup(periodGroup);
            tb.setMinWidth(Region.USE_PREF_SIZE);
        }
        btnAll.setSelected(true);
        stylePeriodButtons(btnAll, btnDay, btnWeek, btnMonth);

        periodGroup.selectedToggleProperty().addListener((obs, oldT, newT) -> {
            if (newT == null) {
                if (oldT != null) oldT.setSelected(true);
                return;
            }
            if (newT == btnDay) selectedPeriod = "DAY";
            else if (newT == btnWeek) selectedPeriod = "WEEK";
            else if (newT == btnMonth) selectedPeriod = "MONTH";
            else selectedPeriod = "ALL";
            stylePeriodButtons(btnAll, btnDay, btnWeek, btnMonth);
            refreshData();
        });

        HBox periodBar = new HBox(4, btnAll, btnDay, btnWeek, btnMonth);
        periodBar.setAlignment(Pos.CENTER_LEFT);

        ToggleButton btnDueOnly = new ToggleButton("Due Only");
        btnDueOnly.setMinWidth(Region.USE_PREF_SIZE);
        btnDueOnly.setStyle("-fx-background-color: #F1F5F9; -fx-text-fill: #334155; -fx-padding: 6px 12px; -fx-font-weight: 700; -fx-background-radius: 6px; -fx-cursor: hand;");
        btnDueOnly.setOnAction(e -> {
            dueOnly = btnDueOnly.isSelected();
            btnDueOnly.setStyle(dueOnly
                    ? "-fx-background-color: #DC2626; -fx-text-fill: #FFFFFF; -fx-padding: 6px 12px; -fx-font-weight: 700; -fx-background-radius: 6px; -fx-cursor: hand;"
                    : "-fx-background-color: #F1F5F9; -fx-text-fill: #334155; -fx-padding: 6px 12px; -fx-font-weight: 700; -fx-background-radius: 6px; -fx-cursor: hand;");
            applyFilters(allCustomersCache);
        });

        lblCount = new Label();
        lblCount.setStyle("-fx-font-size: 12px; -fx-text-fill: #64748B; -fx-font-weight: 600;");
        lblCount.setMinWidth(Region.USE_PREF_SIZE);

        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);

        MenuButton btnExcelMenu = new MenuButton("Excel");
        btnExcelMenu.getStyleClass().add("btn-subtle");
        btnExcelMenu.setMinWidth(Region.USE_PREF_SIZE);
        MenuItem miExport = new MenuItem("Export Customers (.xlsx)");
        miExport.setOnAction(e -> exportExcelCustomers());
        MenuItem miImport = new MenuItem("Import Customers (.xlsx)");
        miImport.setOnAction(e -> importExcelCustomers());
        MenuItem miSample = new MenuItem("Sample Template");
        miSample.setOnAction(e -> downloadSampleExcelTemplate());
        btnExcelMenu.getItems().addAll(miExport, miImport, miSample);

        Button btnNewCustomer = new Button("+ ADD CUSTOMER");
        btnNewCustomer.getStyleClass().add("btn-primary");
        btnNewCustomer.setMinWidth(Region.USE_PREF_SIZE);
        btnNewCustomer.setOnAction(e -> showCustomerFormDialog(null));

        toolbar.getChildren().addAll(txtSearch, periodBar, btnDueOnly, lblCount, spacer, btnExcelMenu, btnNewCustomer);

        tableCustomers = createCustomersTable(false);
        VBox.setVgrow(tableCustomers, Priority.ALWAYS);

        box.getChildren().addAll(toolbar, tableCustomers);
        return box;
    }

    private VBox buildOutstandingTab() {
        VBox box = new VBox(10);
        box.setPadding(new Insets(10, 0, 0, 0));

        HBox toolbar = new HBox(12);
        toolbar.setAlignment(Pos.CENTER_LEFT);
        toolbar.setPadding(new Insets(10, 14, 10, 14));
        toolbar.setStyle("-fx-background-color: #FEF2F2; -fx-background-radius: 8px; -fx-border-color: #FECACA; -fx-border-radius: 8px;");

        txtOutSearch = new TextField();
        txtOutSearch.setPromptText("Search outstanding customers by name, mobile, or code...");
        txtOutSearch.setPrefWidth(280);
        txtOutSearch.textProperty().addListener((obs, oldV, newV) -> applyFilters(allCustomersCache));

        lblOutSummary = new Label("0 customers with balance due  |  Total: ₹ 0.00");
        lblOutSummary.setStyle("-fx-font-size: 13px; -fx-font-weight: 800; -fx-text-fill: #DC2626;");
        lblOutSummary.setMinWidth(Region.USE_PREF_SIZE);

        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);

        Button btnRefresh = new Button("Refresh");
        btnRefresh.getStyleClass().add("btn-subtle");
        btnRefresh.setMinWidth(Region.USE_PREF_SIZE);
        btnRefresh.setOnAction(e -> refreshData());

        toolbar.getChildren().addAll(txtOutSearch, lblOutSummary, spacer, btnRefresh);

        tableOutstanding = createCustomersTable(true);
        tableOutstanding.setPlaceholder(new Label("No customers have pending balance due.\nCustomers with Credit / Partial bill balances automatically appear here."));
        VBox.setVgrow(tableOutstanding, Priority.ALWAYS);

        box.getChildren().addAll(toolbar, tableOutstanding);
        return box;
    }

    private TableView<Customer> createCustomersTable(boolean outstandingOnly) {
        TableView<Customer> table = new TableView<>(outstandingOnly ? outstandingList : customerList);
        if (!outstandingOnly) {
            table.setPlaceholder(new Label("No customers found. Click '+ ADD CUSTOMER' to create one."));
        }

        table.setRowFactory(tv -> {
            TableRow<Customer> row = new TableRow<>();
            row.setOnMouseClicked(e -> {
                if (e.getClickCount() == 2 && !row.isEmpty()) {
                    openFinanceDialog(row.getItem());
                }
            });
            return row;
        });

        TableColumn<Customer, String> colCode = new TableColumn<>("Code");
        colCode.setCellValueFactory(cell -> new SimpleStringProperty(cell.getValue().getCode()));
        colCode.setPrefWidth(95);
        colCode.setStyle("-fx-alignment: CENTER; -fx-font-weight: bold; -fx-text-fill: #2563EB;");

        TableColumn<Customer, String> colName = new TableColumn<>("Customer Name");
        colName.setCellValueFactory(cell -> new SimpleStringProperty(cell.getValue().getName()));
        colName.setPrefWidth(185);
        colName.setStyle("-fx-font-weight: 600;");

        TableColumn<Customer, String> colMobile = new TableColumn<>("Mobile");
        colMobile.setCellValueFactory(cell -> new SimpleStringProperty(cell.getValue().getMobile() != null && !cell.getValue().getMobile().isBlank() ? cell.getValue().getMobile() : "-"));
        colMobile.setPrefWidth(115);
        colMobile.setStyle("-fx-alignment: CENTER;");

        TableColumn<Customer, Integer> colBills = new TableColumn<>("Bills");
        colBills.setCellValueFactory(cell -> {
            CustomerPeriodStats s = periodStatsMap.get(cell.getValue().getId());
            return new SimpleIntegerProperty(s != null ? s.getBillCount() : 0).asObject();
        });
        colBills.setPrefWidth(55);
        colBills.setStyle("-fx-alignment: CENTER;");

        TableColumn<Customer, String> colBilled = new TableColumn<>("Purchases (₹)");
        colBilled.setCellValueFactory(cell -> {
            CustomerPeriodStats s = periodStatsMap.get(cell.getValue().getId());
            return new SimpleStringProperty(FormatUtils.formatTwoDecimals(s != null ? s.getTotalBilled() : 0.0));
        });
        colBilled.setPrefWidth(110);
        colBilled.setStyle("-fx-alignment: CENTER-RIGHT; -fx-font-weight: 600;");

        TableColumn<Customer, String> colPaid = new TableColumn<>("Paid (₹)");
        colPaid.setCellValueFactory(cell -> {
            CustomerPeriodStats s = periodStatsMap.get(cell.getValue().getId());
            return new SimpleStringProperty(FormatUtils.formatTwoDecimals(s != null ? s.getTotalPaid() : 0.0));
        });
        colPaid.setPrefWidth(100);
        colPaid.setStyle("-fx-alignment: CENTER-RIGHT; -fx-text-fill: #059669; -fx-font-weight: 600;");

        TableColumn<Customer, Double> colOutstanding = new TableColumn<>(outstandingOnly ? "Balance Due (₹)" : "Outstanding (₹)");
        colOutstanding.setCellValueFactory(cell -> new SimpleDoubleProperty(cell.getValue().getOutstanding()).asObject());
        colOutstanding.setPrefWidth(130);
        colOutstanding.setCellFactory(param -> new TableCell<>() {
            @Override
            protected void updateItem(Double item, boolean empty) {
                super.updateItem(item, empty);
                if (empty || item == null) {
                    setText(null);
                    setStyle("");
                } else {
                    setText(FormatUtils.formatTwoDecimals(item));
                    if (item > 0.01) {
                        setStyle("-fx-text-fill: #DC2626; -fx-font-weight: 800; -fx-alignment: CENTER-RIGHT;");
                    } else {
                        setStyle("-fx-text-fill: #059669; -fx-font-weight: 700; -fx-alignment: CENTER-RIGHT;");
                    }
                }
            }
        });

        TableColumn<Customer, String> colPoints = new TableColumn<>("Points");
        colPoints.setCellValueFactory(cell -> new SimpleStringProperty(
                "WALK-IN".equalsIgnoreCase(cell.getValue().getCode()) ? "-" : "⭐ " + cell.getValue().getLoyaltyPoints()));
        colPoints.setPrefWidth(72);
        colPoints.setStyle("-fx-alignment: CENTER; -fx-font-weight: bold; -fx-text-fill: #92400E;");

        TableColumn<Customer, Void> colAction = new TableColumn<>("Actions");
        colAction.setPrefWidth(outstandingOnly ? 120 : 185);
        colAction.setStyle("-fx-alignment: CENTER;");
        colAction.setCellFactory(param -> new TableCell<>() {
            private final Button btnFinance = new Button();
            private final Button btnPay = new Button();
            private final Button btnEdit = new Button();
            private final Button btnPoints = new Button();
            private final Button btnDelete = new Button();
            private final HBox container = outstandingOnly
                    ? new HBox(5, btnPay, btnFinance, btnPoints)
                    : new HBox(5, btnFinance, btnPay, btnEdit, btnPoints, btnDelete);
            {
                btnFinance.setGraphic(com.cooldrinks.erp.ui.IconFactory.createIcon("reports", "#2563EB", 0.62));
                btnFinance.getStyleClass().add("btn-action-icon");
                btnFinance.setTooltip(new Tooltip("Finance, bills, and ledger"));

                btnPay.setGraphic(com.cooldrinks.erp.ui.IconFactory.createIcon("sales_card", "#059669", 0.62));
                btnPay.getStyleClass().add("btn-action-icon");
                btnPay.setTooltip(new Tooltip("Receive payment"));

                btnEdit.setGraphic(com.cooldrinks.erp.ui.IconFactory.createIcon("edit", "#334155", 0.62));
                btnEdit.getStyleClass().add("btn-action-icon");
                btnEdit.setTooltip(new Tooltip("Edit customer"));

                btnPoints.setGraphic(com.cooldrinks.erp.ui.IconFactory.createIcon("check", "#D97706", 0.62));
                btnPoints.getStyleClass().add("btn-action-icon");
                btnPoints.setTooltip(new Tooltip("Loyalty points"));

                btnDelete.setGraphic(com.cooldrinks.erp.ui.IconFactory.createIcon("delete", "#DC2626", 0.62));
                btnDelete.getStyleClass().add("btn-action-icon");
                btnDelete.setTooltip(new Tooltip("Delete customer"));
                container.setAlignment(Pos.CENTER);

                btnFinance.setOnAction(e -> openFinanceDialog(getTableView().getItems().get(getIndex())));
                btnPay.setOnAction(e -> CustomerFinanceDialog.showReceivePaymentDialog(
                        table.getScene().getWindow(), getTableView().getItems().get(getIndex()), CustomerMasterView.this::refreshData));
                btnPoints.setOnAction(e -> {
                    Customer c = getTableView().getItems().get(getIndex());
                    if ("WALK-IN".equalsIgnoreCase(c.getCode())) {
                        AlertUtils.showWarning("No Points", "Walk-in customers do not collect points. Save the customer with a mobile number.");
                        return;
                    }
                    CustomerPointsDialog.show(c, CustomerMasterView.this::refreshData);
                });
                btnEdit.setOnAction(e -> showCustomerFormDialog(getTableView().getItems().get(getIndex())));
                btnDelete.setOnAction(e -> {
                    Customer c = getTableView().getItems().get(getIndex());
                    if ("Walk-in Customer".equalsIgnoreCase(c.getName()) || "WALK-IN".equalsIgnoreCase(c.getCode())) {
                        AlertUtils.showError("Not Allowed", "Default Walk-in Customer cannot be deleted.");
                        return;
                    }
                    if (AlertUtils.showConfirmation("Delete Customer", "Are you sure you want to delete '" + c.getName() + "'?")) {
                        if (customerRepository.delete(c.getId())) {
                            AlertUtils.showSuccess("Deleted", "Customer deleted successfully!");
                            refreshData();
                        } else {
                            AlertUtils.showError("Failed", "Unable to delete customer.");
                        }
                    }
                });
            }

            @Override
            protected void updateItem(Void val, boolean empty) {
                super.updateItem(val, empty);
                setGraphic(empty ? null : container);
            }
        });

        table.getColumns().addAll(java.util.List.of(colCode, colName, colMobile, colBills, colBilled, colPaid, colOutstanding, colPoints, colAction));
        return table;
    }

    private VBox createKpiCard(Label titleLbl, Label valueLbl, String bgHex, String accentHex) {
        VBox card = new VBox(4);
        card.setPadding(new Insets(10, 14, 10, 14));
        card.setStyle("-fx-background-color: " + bgHex + "; -fx-background-radius: 10px; -fx-border-color: " + accentHex + "33; -fx-border-radius: 10px;");
        HBox.setHgrow(card, Priority.ALWAYS);

        titleLbl.setStyle("-fx-font-size: 11px; -fx-font-weight: 800; -fx-text-fill: " + accentHex + ";");
        valueLbl.setStyle("-fx-font-size: 19px; -fx-font-weight: 900; -fx-text-fill: #0F172A;");
        card.getChildren().addAll(titleLbl, valueLbl);
        return card;
    }

    private void stylePeriodButtons(ToggleButton... buttons) {
        for (ToggleButton tb : buttons) {
            if (tb.isSelected()) {
                tb.setStyle("-fx-background-color: #2563EB; -fx-text-fill: #FFFFFF; -fx-padding: 6px 12px; -fx-font-weight: 700; -fx-background-radius: 6px; -fx-cursor: hand;");
            } else {
                tb.setStyle("-fx-background-color: #F1F5F9; -fx-text-fill: #334155; -fx-padding: 6px 12px; -fx-font-weight: 600; -fx-background-radius: 6px; -fx-cursor: hand;");
            }
        }
    }

    private LocalDate[] getSelectedDateRange() {
        LocalDate today = LocalDate.now();
        return switch (selectedPeriod) {
            case "DAY" -> new LocalDate[]{today, today};
            case "WEEK" -> new LocalDate[]{today.with(DayOfWeek.MONDAY), today};
            case "MONTH" -> new LocalDate[]{today.withDayOfMonth(1), today};
            default -> new LocalDate[]{null, null};
        };
    }

    private String getPeriodSuffix() {
        return switch (selectedPeriod) {
            case "DAY" -> "(TODAY)";
            case "WEEK" -> "(THIS WEEK)";
            case "MONTH" -> "(THIS MONTH)";
            default -> "(ALL TIME)";
        };
    }

    private void openFinanceDialog(Customer customer) {
        if (customer == null) return;
        new CustomerFinanceDialog(customer, this::refreshData).show(tableCustomers.getScene().getWindow());
    }

    private void refreshData() {
        LocalDate[] range = getSelectedDateRange();
        periodStatsMap = financeRepository.getDirectoryFinanceSummary(range[0], range[1]);

        allCustomersCache = customerRepository.findAll();
        double totalOut = 0.0;
        int outCount = 0;
        double totalBilled = 0.0;
        double totalPaid = 0.0;
        for (Customer c : allCustomersCache) {
            if (c.getOutstanding() > 0.01) {
                totalOut += c.getOutstanding();
                outCount++;
            }
            CustomerPeriodStats s = periodStatsMap.get(c.getId());
            if (s != null) {
                totalBilled += s.getTotalBilled();
                totalPaid += s.getTotalPaid();
            }
        }

        lblKpiCustomers.setText(String.valueOf(allCustomersCache.size()));
        lblKpiOutCount.setText("OUTSTANDING DUE (" + outCount + ")");
        lblKpiOutstanding.setText(FormatUtils.formatCurrency(totalOut));
        if (tabOutstanding != null) {
            tabOutstanding.setText("Outstanding (" + outCount + ")");
        }
        String suffix = getPeriodSuffix();
        lblKpiBilledTitle.setText("BILLED " + suffix);
        lblKpiBilled.setText(FormatUtils.formatCurrency(totalBilled));
        lblKpiPaidTitle.setText("PAID / COLLECTED " + suffix);
        lblKpiPaid.setText(FormatUtils.formatCurrency(totalPaid));

        applyFilters(allCustomersCache);
    }

    private void applyFilters(List<Customer> source) {
        String q = txtSearch != null ? txtSearch.getText().toLowerCase().trim() : "";
        List<Customer> filtered = source.stream()
                .filter(c -> {
                    if (dueOnly && c.getOutstanding() <= 0.01) return false;
                    return matchesSearch(c, q);
                })
                .collect(Collectors.toList());

        customerList.setAll(filtered);
        lblCount.setText(filtered.size() + " Customers");

        String oq = txtOutSearch != null ? txtOutSearch.getText().toLowerCase().trim() : "";
        List<Customer> dueCustomers = source.stream()
                .filter(c -> c.getOutstanding() > 0.01 && matchesSearch(c, oq))
                .sorted((a, b) -> Double.compare(b.getOutstanding(), a.getOutstanding()))
                .collect(Collectors.toList());
        outstandingList.setAll(dueCustomers);
        if (lblOutSummary != null) {
            double dueSum = dueCustomers.stream().mapToDouble(Customer::getOutstanding).sum();
            lblOutSummary.setText(dueCustomers.size() + " customer(s) with balance due  |  Total: " + FormatUtils.formatCurrency(dueSum));
        }
    }

    private static boolean matchesSearch(Customer c, String q) {
        if (q == null || q.isEmpty()) return true;
        String name = c.getName() != null ? c.getName().toLowerCase() : "";
        String mobile = c.getMobile() != null ? c.getMobile().toLowerCase() : "";
        String code = c.getCode() != null ? c.getCode().toLowerCase() : "";
        return name.contains(q) || mobile.contains(q) || code.contains(q);
    }

    private void showCustomerFormDialog(Customer editCust) {
        Stage dialog = new Stage();
        dialog.initModality(Modality.APPLICATION_MODAL);
        dialog.setTitle(editCust == null ? "Add New Customer" : "Edit Customer - " + editCust.getName());
        dialog.setResizable(false);

        VBox root = new VBox(14);
        root.setPadding(new Insets(20));
        root.setStyle("-fx-background-color: #FFFFFF;");

        Label lblTitle = new Label(editCust == null ? "ADD NEW CUSTOMER" : "EDIT CUSTOMER DETAILS");
        lblTitle.setStyle("-fx-font-size: 15px; -fx-font-weight: 800; -fx-text-fill: #0F172A;");

        GridPane grid = new GridPane();
        grid.setHgap(14);
        grid.setVgap(10);

        String autoCode = editCust != null ? editCust.getCode() : "CUST-" + (System.currentTimeMillis() % 100000);
        TextField txtCode = new TextField(autoCode);
        TextField txtName = new TextField(editCust != null ? editCust.getName() : "");
        txtName.setPromptText("Customer Full Name");

        TextField txtMobile = new TextField(editCust != null && editCust.getMobile() != null ? editCust.getMobile() : "");
        txtMobile.setPromptText("10-digit mobile number");

        ComboBox<String> comboType = new ComboBox<>();
        comboType.getItems().addAll("RETAIL", "WHOLESALE", "HOTEL / CANTEEN", "OTHER");
        comboType.setValue(editCust != null && editCust.getCustomerType() != null && !editCust.getCustomerType().isBlank() ? editCust.getCustomerType() : "RETAIL");
        comboType.setMaxWidth(Double.MAX_VALUE);

        TextField txtCity = new TextField(editCust != null && editCust.getCity() != null ? editCust.getCity() : "");
        txtCity.setPromptText("City / Area");

        TextField txtAddress = new TextField(editCust != null && editCust.getAddress() != null ? editCust.getAddress() : "");
        txtAddress.setPromptText("Address");

        TextField txtCreditLimit = new TextField(editCust != null && editCust.getCreditLimit() > 0 ? String.valueOf(editCust.getCreditLimit()) : "0.00");
        TextField txtOpeningDue = new TextField(editCust != null && editCust.getOpeningBalance() > 0 ? String.valueOf(editCust.getOpeningBalance()) : "0.00");
        if (editCust != null) {
            txtOpeningDue.setDisable(true);
            txtOpeningDue.setTooltip(new Tooltip("Use 'Finance -> + Add Old Due' to adjust existing customer balance"));
        }

        grid.add(new Label("Customer Code:"), 0, 0); grid.add(txtCode, 1, 0);
        grid.add(new Label("Customer Name *:"), 0, 1); grid.add(txtName, 1, 1);
        grid.add(new Label("Mobile Number:"), 0, 2); grid.add(txtMobile, 1, 2);
        grid.add(new Label("Customer Type:"), 0, 3); grid.add(comboType, 1, 3);
        grid.add(new Label("City / Area:"), 0, 4); grid.add(txtCity, 1, 4);
        grid.add(new Label("Address:"), 0, 5); grid.add(txtAddress, 1, 5);
        grid.add(new Label("Credit Limit (Rs.):"), 0, 6); grid.add(txtCreditLimit, 1, 6);
        grid.add(new Label("Opening Due (Rs.):"), 0, 7); grid.add(txtOpeningDue, 1, 7);

        HBox btnRow = new HBox(10);
        btnRow.setAlignment(Pos.CENTER_RIGHT);

        Button btnCancel = new Button("Cancel");
        btnCancel.getStyleClass().add("btn-subtle");
        btnCancel.setOnAction(e -> dialog.close());

        Button btnSave = new Button("Save Customer");
        btnSave.getStyleClass().add("btn-primary");
        btnSave.setOnAction(e -> {
            String name = txtName.getText().trim();
            if (name.isEmpty()) {
                AlertUtils.showError("Required", "Customer Name is required.");
                txtName.requestFocus();
                return;
            }
            double creditLimit = 0.0;
            double openingDue = 0.0;
            try {
                String cl = txtCreditLimit.getText().trim().replaceAll("(?i)(rs\\.?|₹|,|\\s+)", "");
                if (!cl.isEmpty()) creditLimit = Double.parseDouble(cl);
                String od = txtOpeningDue.getText().trim().replaceAll("(?i)(rs\\.?|₹|,|\\s+)", "");
                if (!od.isEmpty()) openingDue = Double.parseDouble(od);
            } catch (NumberFormatException ex) {
                AlertUtils.showError("Invalid Number", "Please enter valid numbers for Credit Limit and Opening Due.");
                return;
            }

            Customer c = editCust != null ? editCust : new Customer();
            c.setCode(txtCode.getText().trim());
            c.setName(name);
            c.setMobile(txtMobile.getText().trim());
            c.setCustomerType(comboType.getValue() != null ? comboType.getValue() : "RETAIL");
            c.setCity(txtCity.getText().trim());
            c.setAddress(txtAddress.getText().trim());
            c.setCreditLimit(creditLimit);
            if (editCust == null) {
                c.setOpeningBalance(openingDue);
                c.setOpeningBalanceType("DEBIT");
            }
            c.setActive(true);

            boolean ok = editCust == null ? customerRepository.save(c) : customerRepository.update(c);
            if (ok) {
                AlertUtils.showSuccess("Saved", "Customer saved successfully!");
                dialog.close();
                refreshData();
            } else {
                AlertUtils.showError("Save Error", "Unable to save customer.");
            }
        });

        btnRow.getChildren().addAll(btnCancel, btnSave);

        root.getChildren().addAll(lblTitle, grid, btnRow);

        Scene scene = new Scene(root, 460, 470);
        try {
            scene.getStylesheets().add(getClass().getResource("/css/styles.css").toExternalForm());
        } catch (Exception ignored) {}

        dialog.setScene(scene);
        Platform.runLater(txtName::requestFocus);
        dialog.showAndWait();
    }

    private void exportExcelCustomers() {
        FileChooser chooser = new FileChooser();
        chooser.setTitle("Save Customers Excel");
        chooser.setInitialFileName("customers_master_" + System.currentTimeMillis() + ".xlsx");
        chooser.getExtensionFilters().add(new FileChooser.ExtensionFilter("Excel Files", "*.xlsx"));
        File file = chooser.showSaveDialog(tableCustomers.getScene().getWindow());

        if (file != null) {
            boolean ok = ExcelCustomerImporter.exportCustomersToExcel(file, customerRepository);
            if (ok) {
                AlertUtils.showSuccess("Exported", "Customers master exported to " + file.getName() + " successfully.");
            } else {
                AlertUtils.showError("Export Failed", "Could not export customers to Excel.");
            }
        }
    }

    private void importExcelCustomers() {
        FileChooser chooser = new FileChooser();
        chooser.setTitle("Select Customers Excel File (.xlsx / .xls)");
        chooser.getExtensionFilters().add(new FileChooser.ExtensionFilter("Excel Files", "*.xlsx", "*.xls"));
        File file = chooser.showOpenDialog(tableCustomers.getScene().getWindow());

        if (file != null) {
            ExcelCustomerImporter.ImportResult result = ExcelCustomerImporter.importCustomersFromExcel(file, customerRepository);
            if (result.getSuccessCount() > 0) {
                String msg = String.format("Added: %d  |  Updated: %d  |  Failed: %d",
                        result.getInsertedCount(), result.getUpdatedCount(), result.getFailedCount());
                if (!result.getErrors().isEmpty()) {
                    msg += "\n\nNotes:\n" + result.getErrors().stream().limit(5).collect(Collectors.joining("\n"));
                }
                AlertUtils.showSuccess("Customers Imported", msg);
                refreshData();
            } else {
                AlertUtils.showError("Import Failed", "No customers were imported.\n" + String.join("\n", result.getErrors().stream().limit(8).toList()));
            }
        }
    }

    private void downloadSampleExcelTemplate() {
        FileChooser chooser = new FileChooser();
        chooser.setTitle("Save Sample Customers Import Excel Template");
        chooser.setInitialFileName("Sample_Customers_Import_Template.xlsx");
        chooser.getExtensionFilters().add(new FileChooser.ExtensionFilter("Excel Files", "*.xlsx"));
        File file = chooser.showSaveDialog(tableCustomers.getScene().getWindow());

        if (file != null) {
            boolean ok = ExcelCustomerImporter.generateSampleTemplate(file);
            if (ok) {
                AlertUtils.showSuccess("Template Saved", "Sample customer import template saved to " + file.getName());
            } else {
                AlertUtils.showError("Save Failed", "Could not generate sample template.");
            }
        }
    }
}
