package com.cooldrinks.erp.ui.views;

import com.cooldrinks.erp.model.Customer;
import com.cooldrinks.erp.repository.CustomerFinanceRepository;
import com.cooldrinks.erp.repository.CustomerFinanceRepository.CustomerPeriodStats;
import com.cooldrinks.erp.repository.CustomerRepository;
import com.cooldrinks.erp.ui.IconFactory;
import com.cooldrinks.erp.ui.components.*;
import com.cooldrinks.erp.ui.design.DesignTokens;
import com.cooldrinks.erp.utils.AlertUtils;
import com.cooldrinks.erp.utils.ExcelCustomerImporter;
import com.cooldrinks.erp.utils.FormatUtils;
import javafx.application.Platform;
import javafx.beans.property.SimpleDoubleProperty;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.*;
import javafx.scene.layout.*;
import javafx.stage.FileChooser;
import javafx.stage.Window;

import java.io.File;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.stream.Collectors;

public class CustomerMasterView {
    private final CustomerRepository customerRepository = new CustomerRepository();
    private final CustomerFinanceRepository financeRepository = new CustomerFinanceRepository();

    private DataTable<Customer> dtAll;
    private DataTable<Customer> dtOutstanding;
    private Map<Integer, CustomerPeriodStats> periodStatsMap = new HashMap<>();
    private List<Customer> allCustomersCache = new ArrayList<>();

    private TabPane customerTabs;
    private Tab tabAllCustomers;
    private Tab tabOutstanding;

    private SearchInput searchAll;
    private SearchInput searchOut;
    private String selectedPeriod = "ALL";
    private boolean dueOnly = false;

    private MetricCard cardTotalCustomers;
    private MetricCard cardOutstanding;
    private MetricCard cardBilled;
    private MetricCard cardPaid;

    public Node getView() {
        VBox root = new VBox(16);
        root.getStyleClass().add("page-container");

        MenuButton btnExcelMenu = new MenuButton("Excel");
        btnExcelMenu.setGraphic(IconFactory.createIcon("download", DesignTokens.TEXT_SECONDARY, 0.68));
        btnExcelMenu.getStyleClass().add("btn-subtle");
        btnExcelMenu.setMinWidth(Region.USE_PREF_SIZE);
        MenuItem miExport = new MenuItem("Export Customers (.xlsx)");
        miExport.setOnAction(e -> exportExcelCustomers());
        MenuItem miImport = new MenuItem("Import Customers (.xlsx)");
        miImport.setOnAction(e -> importExcelCustomers());
        MenuItem miSample = new MenuItem("Sample Template");
        miSample.setOnAction(e -> downloadSampleExcelTemplate());
        btnExcelMenu.getItems().addAll(miExport, miImport, miSample);

        Button btnNewCustomer = new Button("Add Customer");
        btnNewCustomer.setGraphic(IconFactory.createIcon("plus", "#FFFFFF", 0.72));
        btnNewCustomer.getStyleClass().add("btn-primary");
        btnNewCustomer.setMinWidth(Region.USE_PREF_SIZE);
        btnNewCustomer.setOnAction(e -> showCustomerFormDialog(null));

        PageHeader header = new PageHeader(
                "Customers",
                "Manage retail & wholesale customers, credit accounts, loyalty points, and receipts.",
                btnExcelMenu, btnNewCustomer
        );

        cardTotalCustomers = new MetricCard("Total Customers", "0", "Registered directory", DesignTokens.PRIMARY);
        cardOutstanding = new MetricCard("Outstanding Due", "₹0.00", "Click to view pending dues", DesignTokens.DANGER);
        cardOutstanding.makeClickable(() -> {
            if (customerTabs != null && tabOutstanding != null) customerTabs.getSelectionModel().select(tabOutstanding);
        });
        cardBilled = new MetricCard("Billed (All Time)", "₹0.00", "Total invoiced", DesignTokens.SUCCESS);
        cardPaid = new MetricCard("Paid / Collected (All Time)", "₹0.00", "Receipts recorded", DesignTokens.INFO);

        HBox kpiBar = new HBox(14, cardTotalCustomers, cardOutstanding, cardBilled, cardPaid);
        for (Node n : kpiBar.getChildren()) HBox.setHgrow(n, Priority.ALWAYS);

        tabAllCustomers = new Tab("All Customers", buildAllCustomersTab());
        tabOutstanding = new Tab("Outstanding (0)", buildOutstandingTab());

        customerTabs = new TabPane(tabAllCustomers, tabOutstanding);
        customerTabs.setTabClosingPolicy(TabPane.TabClosingPolicy.UNAVAILABLE);
        VBox.setVgrow(customerTabs, Priority.ALWAYS);

        root.getChildren().addAll(header, kpiBar, customerTabs);
        refreshData();
        return root;
    }

    private VBox buildAllCustomersTab() {
        TableToolbar toolbar = new TableToolbar();
        searchAll = new SearchInput("Search customers by name, mobile, or code...", q -> applyFilters());
        HBox.setHgrow(searchAll, Priority.ALWAYS);

        ToggleGroup periodGroup = new ToggleGroup();
        ToggleButton btnAll = new ToggleButton("All");
        ToggleButton btnDay = new ToggleButton("Today");
        ToggleButton btnWeek = new ToggleButton("Week");
        ToggleButton btnMonth = new ToggleButton("Month");
        for (ToggleButton tb : List.of(btnAll, btnDay, btnWeek, btnMonth)) {
            tb.setToggleGroup(periodGroup);
            tb.setMinWidth(Region.USE_PREF_SIZE);
        }
        btnAll.setSelected(true);
        Runnable syncPeriodBtns = () -> {
            for (ToggleButton tb : List.of(btnAll, btnDay, btnWeek, btnMonth)) {
                tb.getStyleClass().setAll("price-mode-btn");
                if (tb.isSelected()) tb.getStyleClass().add("price-mode-btn-active");
            }
        };
        syncPeriodBtns.run();
        periodGroup.selectedToggleProperty().addListener((obs, oldT, newT) -> {
            if (newT == null) { if (oldT != null) oldT.setSelected(true); return; }
            if (newT == btnDay) selectedPeriod = "DAY";
            else if (newT == btnWeek) selectedPeriod = "WEEK";
            else if (newT == btnMonth) selectedPeriod = "MONTH";
            else selectedPeriod = "ALL";
            syncPeriodBtns.run();
            refreshData();
        });
        HBox periodBar = new HBox(3, btnAll, btnDay, btnWeek, btnMonth);
        periodBar.getStyleClass().add("price-mode-switch");
        periodBar.setMinWidth(Region.USE_PREF_SIZE);

        ToggleButton btnDueOnly = new ToggleButton("Due Only");
        btnDueOnly.getStyleClass().add("btn-subtle");
        btnDueOnly.setMinWidth(Region.USE_PREF_SIZE);
        btnDueOnly.setOnAction(e -> {
            dueOnly = btnDueOnly.isSelected();
            btnDueOnly.getStyleClass().setAll(dueOnly ? "btn-danger-solid" : "btn-subtle");
            applyFilters();
        });

        dtAll = createCustomersTable(false);
        VBox.setVgrow(dtAll, Priority.ALWAYS);

        toolbar.addLeft(searchAll);
        toolbar.addRight(periodBar, btnDueOnly);
        toolbar.addColumnsButton(dtAll);
        toolbar.addRefreshButton(this::refreshData);

        VBox card = new VBox(12, toolbar, dtAll);
        card.getStyleClass().add("table-card");
        VBox.setMargin(card, new Insets(10, 0, 0, 0));
        return card;
    }

    private VBox buildOutstandingTab() {
        TableToolbar toolbar = new TableToolbar();
        searchOut = new SearchInput("Search outstanding customers...", q -> applyFilters());
        HBox.setHgrow(searchOut, Priority.ALWAYS);

        dtOutstanding = createCustomersTable(true);
        VBox.setVgrow(dtOutstanding, Priority.ALWAYS);

        toolbar.addLeft(searchOut);
        toolbar.addColumnsButton(dtOutstanding);
        toolbar.addRefreshButton(this::refreshData);

        VBox card = new VBox(12, toolbar, dtOutstanding);
        card.getStyleClass().add("table-card");
        VBox.setMargin(card, new Insets(10, 0, 0, 0));
        return card;
    }

    private DataTable<Customer> createCustomersTable(boolean outstandingOnly) {
        DataTable<Customer> dt = new DataTable<Customer>().setEntityName(outstandingOnly ? "dues" : "customers");
        dt.setPaginationEnabled(true);

        TableColumn<Customer, String> colCust = DataTable.twoLineColumn(
                "Customer",
                230,
                "user",
                Customer::getName,
                c -> {
                    StringBuilder sb = new StringBuilder();
                    if (c.getCode() != null && !c.getCode().isBlank()) sb.append(c.getCode());
                    if (c.getMobile() != null && !c.getMobile().isBlank()) {
                        if (!sb.isEmpty()) sb.append(" · ");
                        sb.append(c.getMobile());
                    }
                    return sb.toString();
                },
                null
        );
        TableColumn<Customer, String> colType = DataTable.badgeColumn(
                "Type",
                100,
                c -> c.getCustomerType() != null && !c.getCustomerType().isBlank() ? c.getCustomerType() : "RETAIL",
                c -> "WHOLESALE".equalsIgnoreCase(c.getCustomerType()) ? StatusBadge.Tone.INFO : StatusBadge.Tone.NEUTRAL
        );
        TableColumn<Customer, Number> colBills = DataTable.intColumn("Bills", 64, c -> {
            CustomerPeriodStats s = periodStatsMap.get(c.getId());
            return s != null ? s.getBillCount() : 0;
        });
        TableColumn<Customer, Number> colBilled = DataTable.currencyColumn("Purchases", 105, c -> {
            CustomerPeriodStats s = periodStatsMap.get(c.getId());
            return s != null ? s.getTotalBilled() : 0.0;
        });
        TableColumn<Customer, Number> colPaid = DataTable.currencyColumn("Paid", 95, c -> {
            CustomerPeriodStats s = periodStatsMap.get(c.getId());
            return s != null ? s.getTotalPaid() : 0.0;
        });

        TableColumn<Customer, Number> colOutstanding = new TableColumn<>(outstandingOnly ? "Balance Due" : "Outstanding");
        colOutstanding.setMinWidth(115);
        colOutstanding.setCellValueFactory(c -> new SimpleDoubleProperty(c.getValue().getOutstanding()));
        colOutstanding.setCellFactory(tc -> new TableCell<>() {
            @Override
            protected void updateItem(Number item, boolean empty) {
                super.updateItem(item, empty);
                if (empty || item == null) {
                    setGraphic(null);
                } else {
                    double v = item.doubleValue();
                    setGraphic(StatusBadge.of(
                            FormatUtils.formatCurrency(v),
                            v > 0.01 ? StatusBadge.Tone.DANGER : StatusBadge.Tone.SUCCESS
                    ));
                }
            }
        });

        TableColumn<Customer, String> colPoints = DataTable.textColumn("Points", 74, c ->
                "WALK-IN".equalsIgnoreCase(c.getCode()) ? "-" : c.getLoyaltyPoints() + " pts");

        TableColumn<Customer, Void> colAction = DataTable.actionsMenuColumn(c -> {
            MenuItem miFinance = new MenuItem("Finance, Bills & Ledger", IconFactory.createIcon("reports", DesignTokens.PRIMARY, 0.65));
            miFinance.setOnAction(e -> openFinanceDialog(c));

            MenuItem miPay = new MenuItem("Receive Payment", IconFactory.createIcon("sales_card", DesignTokens.SUCCESS, 0.65));
            miPay.setOnAction(e -> CustomerFinanceDialog.showReceivePaymentDialog(getOwner(), c, this::refreshData));

            MenuItem miPoints = new MenuItem("Loyalty Points", IconFactory.createIcon("check", DesignTokens.WARNING, 0.65));
            miPoints.setOnAction(e -> {
                if ("WALK-IN".equalsIgnoreCase(c.getCode())) {
                    AlertUtils.showWarning("No Points", "Walk-in customers do not collect points.");
                } else {
                    CustomerPointsDialog.show(c, this::refreshData);
                }
            });

            if (outstandingOnly) return List.of(miPay, miFinance, miPoints);

            MenuItem miEdit = new MenuItem("Edit Customer", IconFactory.createIcon("edit", DesignTokens.TEXT_SECONDARY, 0.65));
            miEdit.setOnAction(e -> showCustomerFormDialog(c));

            MenuItem miDel = new MenuItem("Delete Customer", IconFactory.createIcon("delete", DesignTokens.DANGER, 0.65));
            miDel.setStyle("-fx-text-fill: " + DesignTokens.DANGER + ";");
            miDel.setOnAction(e -> {
                if ("Walk-in Customer".equalsIgnoreCase(c.getName()) || "WALK-IN".equalsIgnoreCase(c.getCode())) {
                    AlertUtils.showError("Not Allowed", "Default Walk-in Customer cannot be deleted.");
                    return;
                }
                if (AlertUtils.showConfirmation("Delete Customer", "Delete '" + c.getName() + "'?")) {
                    if (customerRepository.delete(c.getId())) {
                        Notification.success("Customer '" + c.getName() + "' deleted.");
                        refreshData();
                    } else {
                        AlertUtils.showError("Failed", "Unable to delete customer.");
                    }
                }
            });
            return List.of(miFinance, miPay, miPoints, miEdit, miDel);
        });

        dt.getTable().getColumns().addAll(List.of(colCust, colType, colBills, colBilled, colPaid, colOutstanding, colPoints, colAction));
        dt.getTable().setRowFactory(tv -> {
            TableRow<Customer> row = new TableRow<>();
            row.setOnMouseClicked(e -> {
                if (e.getClickCount() == 2 && !row.isEmpty()) openFinanceDialog(row.getItem());
            });
            return row;
        });
        return dt;
    }

    private Window getOwner() {
        return dtAll.getScene() != null ? dtAll.getScene().getWindow() : null;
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

    private String getPeriodTitleSuffix() {
        return switch (selectedPeriod) {
            case "DAY" -> "(Today)";
            case "WEEK" -> "(This Week)";
            case "MONTH" -> "(This Month)";
            default -> "(All Time)";
        };
    }

    private void openFinanceDialog(Customer customer) {
        if (customer == null) return;
        new CustomerFinanceDialog(customer, this::refreshData).show(getOwner());
    }

    private void refreshData() {
        dtAll.setLoading("Loading customers...");
        LocalDate[] range = getSelectedDateRange();
        CompletableFuture.supplyAsync(() -> {
            Map<Integer, CustomerPeriodStats> stats = financeRepository.getDirectoryFinanceSummary(range[0], range[1]);
            List<Customer> list = customerRepository.findAll();
            return new Object[]{stats, list};
        }).thenAccept(res -> Platform.runLater(() -> {
            @SuppressWarnings("unchecked")
            Map<Integer, CustomerPeriodStats> stats = (Map<Integer, CustomerPeriodStats>) res[0];
            @SuppressWarnings("unchecked")
            List<Customer> list = (List<Customer>) res[1];
            periodStatsMap = stats;
            allCustomersCache = list;

            double totalOut = 0.0, totalBilled = 0.0, totalPaid = 0.0;
            int outCount = 0;
            for (Customer c : list) {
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

            cardTotalCustomers.setValue(String.valueOf(list.size()));
            cardOutstanding.setValue(FormatUtils.formatCurrency(totalOut));
            cardOutstanding.setSubtitle(outCount + " customer(s) with balance due");
            if (tabOutstanding != null) tabOutstanding.setText("Outstanding (" + outCount + ")");

            String suffix = getPeriodTitleSuffix();
            cardBilled.setTitle("Billed " + suffix);
            cardBilled.setValue(FormatUtils.formatCurrency(totalBilled));
            cardPaid.setTitle("Paid " + suffix);
            cardPaid.setValue(FormatUtils.formatCurrency(totalPaid));

            dtAll.setItems(list);
            List<Customer> dueList = list.stream()
                    .filter(c -> c.getOutstanding() > 0.01)
                    .sorted((a, b) -> Double.compare(b.getOutstanding(), a.getOutstanding()))
                    .collect(Collectors.toList());
            dtOutstanding.setItems(dueList);
            applyFilters();
        }));
    }

    private void applyFilters() {
        String q = searchAll != null ? searchAll.getText().toLowerCase() : "";
        dtAll.setPredicate(c -> (!dueOnly || c.getOutstanding() > 0.01) && matchesSearch(c, q));
        if (dtAll.getFilteredCount() == 0) {
            dtAll.setEmpty("user", "No Matching Customers", "Add a new customer or clear your filters.");
        }

        String oq = searchOut != null ? searchOut.getText().toLowerCase() : "";
        dtOutstanding.setPredicate(c -> matchesSearch(c, oq));
        if (dtOutstanding.getFilteredCount() == 0) {
            dtOutstanding.setEmpty("check", "No Outstanding Dues", "All customer credit accounts are settled.");
        }
    }

    private static boolean matchesSearch(Customer c, String q) {
        if (q == null || q.isEmpty()) return true;
        return (c.getName() != null && c.getName().toLowerCase().contains(q))
                || (c.getMobile() != null && c.getMobile().toLowerCase().contains(q))
                || (c.getCode() != null && c.getCode().toLowerCase().contains(q));
    }

    private void showCustomerFormDialog(Customer editCust) {
        AppDialog dialog = new AppDialog(
                getOwner(),
                editCust == null ? "Add New Customer" : "Edit Customer",
                editCust == null ? "Create a customer profile for billing, credit limits, and loyalty points." : "Update customer details for " + editCust.getName(),
                AppDialog.Size.MEDIUM
        );

        String autoCode = editCust != null ? editCust.getCode() : "CUST-" + (System.currentTimeMillis() % 100000);
        TextField txtCode = new TextField(autoCode);
        TextField txtName = new TextField(editCust != null ? editCust.getName() : "");
        txtName.setPromptText("Customer Full Name");
        FormField fName = new FormField("Customer Name", true, txtName);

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
        FormField fCredit = new FormField("Credit Limit (₹)", false, txtCreditLimit);

        TextField txtOpeningDue = new TextField(editCust != null && editCust.getOpeningBalance() > 0 ? String.valueOf(editCust.getOpeningBalance()) : "0.00");
        if (editCust != null) {
            txtOpeningDue.setDisable(true);
        }
        FormField fOpening = new FormField("Opening Due (₹)", false,
                editCust != null ? "Use Finance -> Add Old Due to adjust balance" : null, txtOpeningDue);

        FormSection secBasic = new FormSection("Customer Details", null, 2);
        secBasic.add(new FormField("Customer Code", false, txtCode), 0, 0)
                .add(fName, 1, 0)
                .add(new FormField("Mobile Number", false, txtMobile), 0, 1)
                .add(new FormField("Customer Type", false, comboType), 1, 1)
                .add(new FormField("City / Area", false, txtCity), 0, 2)
                .add(new FormField("Address", false, txtAddress), 1, 2);

        FormSection secFinance = new FormSection("Account & Credit Limits", null, 2);
        secFinance.add(fCredit, 0, 0).add(fOpening, 1, 0);

        dialog.setContent(new VBox(14, secBasic, secFinance));
        dialog.getFooter().addCancel("Cancel", dialog::closeForce);
        dialog.getFooter().addPrimary(editCust == null ? "Save Customer" : "Save Changes", () -> {
            fName.clearError();
            fCredit.clearError();
            fOpening.clearError();
            String name = txtName.getText().trim();
            if (name.isEmpty()) {
                fName.setError("Customer name is required.");
                txtName.requestFocus();
                return;
            }
            double creditLimit = 0.0, openingDue = 0.0;
            try {
                String cl = txtCreditLimit.getText().trim().replaceAll("(?i)(rs\\.?|₹|,|\\s+)", "");
                if (!cl.isEmpty()) creditLimit = Double.parseDouble(cl);
                String od = txtOpeningDue.getText().trim().replaceAll("(?i)(rs\\.?|₹|,|\\s+)", "");
                if (!od.isEmpty()) openingDue = Double.parseDouble(od);
            } catch (NumberFormatException ex) {
                fCredit.setError("Enter valid numbers.");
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
                dialog.closeForce();
                Notification.success("Customer '" + name + "' saved.");
                refreshData();
            } else {
                AlertUtils.showError("Save Error", "Unable to save customer.");
            }
        });

        Platform.runLater(txtName::requestFocus);
        dialog.showAndWait();
    }

    private void exportExcelCustomers() {
        FileChooser chooser = new FileChooser();
        chooser.setTitle("Save Customers Excel");
        chooser.setInitialFileName("customers_master_" + System.currentTimeMillis() + ".xlsx");
        chooser.getExtensionFilters().add(new FileChooser.ExtensionFilter("Excel Files", "*.xlsx"));
        File file = chooser.showSaveDialog(getOwner());
        if (file != null) {
            if (ExcelCustomerImporter.exportCustomersToExcel(file, customerRepository)) {
                Notification.success("Exported customers to " + file.getName());
            } else {
                AlertUtils.showError("Export Failed", "Could not export customers to Excel.");
            }
        }
    }

    private void importExcelCustomers() {
        FileChooser chooser = new FileChooser();
        chooser.setTitle("Select Customers Excel File (.xlsx / .xls)");
        chooser.getExtensionFilters().add(new FileChooser.ExtensionFilter("Excel Files", "*.xlsx", "*.xls"));
        File file = chooser.showOpenDialog(getOwner());
        if (file != null) {
            ExcelCustomerImporter.ImportResult result = ExcelCustomerImporter.importCustomersFromExcel(file, customerRepository);
            if (result.getSuccessCount() > 0) {
                String msg = String.format("Added: %d  |  Updated: %d  |  Failed: %d",
                        result.getInsertedCount(), result.getUpdatedCount(), result.getFailedCount());
                AlertUtils.showSuccess("Customers Imported", msg);
                refreshData();
            } else {
                AlertUtils.showError("Import Failed", "No customers were imported.");
            }
        }
    }

    private void downloadSampleExcelTemplate() {
        FileChooser chooser = new FileChooser();
        chooser.setTitle("Save Sample Customers Import Excel Template");
        chooser.setInitialFileName("Sample_Customers_Import_Template.xlsx");
        chooser.getExtensionFilters().add(new FileChooser.ExtensionFilter("Excel Files", "*.xlsx"));
        File file = chooser.showSaveDialog(getOwner());
        if (file != null) {
            if (ExcelCustomerImporter.generateSampleTemplate(file)) {
                Notification.success("Saved template: " + file.getName());
            } else {
                AlertUtils.showError("Save Failed", "Could not generate sample template.");
            }
        }
    }
}
