package com.cooldrinks.erp.ui.views;

import com.cooldrinks.erp.model.Supplier;
import com.cooldrinks.erp.repository.SupplierFinanceRepository;
import com.cooldrinks.erp.repository.SupplierFinanceRepository.SupplierPeriodStats;
import com.cooldrinks.erp.repository.SupplierRepository;
import com.cooldrinks.erp.ui.IconFactory;
import com.cooldrinks.erp.ui.components.*;
import com.cooldrinks.erp.ui.design.DesignTokens;
import com.cooldrinks.erp.utils.AlertUtils;
import com.cooldrinks.erp.utils.ExcelSupplierImporter;
import com.cooldrinks.erp.utils.FormatUtils;
import javafx.application.Platform;
import javafx.beans.property.SimpleDoubleProperty;
import javafx.geometry.Insets;
import javafx.scene.Node;
import javafx.scene.control.*;
import javafx.scene.layout.*;
import javafx.stage.FileChooser;
import javafx.stage.Window;

import java.io.File;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.stream.Collectors;

public class SupplierMasterView {
    private final SupplierRepository supplierRepository = new SupplierRepository();
    private final SupplierFinanceRepository financeRepository = new SupplierFinanceRepository();

    private DataTable<Supplier> dataTable;
    private Map<Integer, SupplierPeriodStats> periodStatsMap = new HashMap<>();

    private SearchInput searchInput;
    private String selectedPeriod = "ALL";
    private boolean dueOnly = false;

    private MetricCard cardSuppliers;
    private MetricCard cardOutstanding;
    private MetricCard cardPurchased;
    private MetricCard cardPaid;

    public Node getView() {
        VBox root = new VBox(16);
        root.getStyleClass().add("page-container");

        MenuButton btnExcelMenu = new MenuButton("Excel");
        btnExcelMenu.setGraphic(IconFactory.createIcon("download", DesignTokens.TEXT_SECONDARY, 0.68));
        btnExcelMenu.getStyleClass().add("btn-subtle");
        btnExcelMenu.setMinWidth(Region.USE_PREF_SIZE);
        MenuItem miExport = new MenuItem("Export Suppliers");
        miExport.setOnAction(e -> exportExcelSuppliers());
        MenuItem miImport = new MenuItem("Import Suppliers");
        miImport.setOnAction(e -> importExcelSuppliers());
        MenuItem miSample = new MenuItem("Sample Template");
        miSample.setOnAction(e -> downloadSampleExcelTemplate());
        btnExcelMenu.getItems().addAll(miExport, miImport, miSample);

        Button btnNew = new Button("Add Supplier");
        btnNew.setGraphic(IconFactory.createIcon("plus", "#FFFFFF", 0.72));
        btnNew.getStyleClass().add("btn-primary");
        btnNew.setMinWidth(Region.USE_PREF_SIZE);
        btnNew.setOnAction(e -> showForm(null));

        PageHeader header = new PageHeader(
                "Suppliers",
                "Manage distributors & wholesalers, GSTIN details, purchase ledgers, and payable balances.",
                btnExcelMenu, btnNew
        );

        cardSuppliers = new MetricCard("Total Suppliers", "0", "Active vendors", DesignTokens.PRIMARY);
        cardOutstanding = new MetricCard("Payable Due", "₹0.00", "Total supplier balance", DesignTokens.DANGER);
        cardPurchased = new MetricCard("Purchased (All Time)", "₹0.00", "Purchase bills total", DesignTokens.INFO);
        cardPaid = new MetricCard("Paid to Suppliers (All Time)", "₹0.00", "Payments recorded", DesignTokens.SUCCESS);

        HBox kpiBar = new HBox(14, cardSuppliers, cardOutstanding, cardPurchased, cardPaid);
        for (Node n : kpiBar.getChildren()) HBox.setHgrow(n, Priority.ALWAYS);

        TableToolbar toolbar = new TableToolbar();
        searchInput = new SearchInput("Search supplier, mobile, code, or GSTIN...", q -> applyFilters());
        HBox.setHgrow(searchInput, Priority.ALWAYS);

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
            load();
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

        dataTable = new DataTable<Supplier>().setEntityName("suppliers");
        dataTable.setPaginationEnabled(true);
        VBox.setVgrow(dataTable, Priority.ALWAYS);

        toolbar.addLeft(searchInput);
        toolbar.addRight(periodBar, btnDueOnly);
        toolbar.addColumnsButton(dataTable);
        toolbar.addRefreshButton(this::load);

        TableColumn<Supplier, String> colSupp = DataTable.twoLineColumn(
                "Supplier",
                240,
                "truck",
                Supplier::getName,
                s -> {
                    StringBuilder sb = new StringBuilder();
                    if (s.getCode() != null && !s.getCode().isBlank()) sb.append(s.getCode());
                    if (s.getMobile() != null && !s.getMobile().isBlank()) {
                        if (!sb.isEmpty()) sb.append(" · ");
                        sb.append(s.getMobile());
                    }
                    if (s.getGstin() != null && !s.getGstin().isBlank()) {
                        if (!sb.isEmpty()) sb.append(" · GST: ");
                        sb.append(s.getGstin());
                    }
                    return sb.toString();
                },
                null
        );
        TableColumn<Supplier, Number> colBills = DataTable.intColumn("Bills", 68, s -> {
            SupplierPeriodStats st = periodStatsMap.get(s.getId());
            return st != null ? st.getBillCount() : 0;
        });
        TableColumn<Supplier, Number> colPurchased = DataTable.currencyColumn("Purchased", 115, s -> {
            SupplierPeriodStats st = periodStatsMap.get(s.getId());
            return st != null ? st.getTotalPurchased() : 0.0;
        });
        TableColumn<Supplier, Number> colPaid = DataTable.currencyColumn("Paid", 105, s -> {
            SupplierPeriodStats st = periodStatsMap.get(s.getId());
            return st != null ? st.getTotalPaid() : 0.0;
        });

        TableColumn<Supplier, Number> colOut = new TableColumn<>("Payable Due");
        colOut.setMinWidth(120);
        colOut.setCellValueFactory(c -> new SimpleDoubleProperty(c.getValue().getOutstanding()));
        colOut.setCellFactory(tc -> new TableCell<>() {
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

        TableColumn<Supplier, Void> colActions = DataTable.actionsMenuColumn(s -> {
            MenuItem miFinance = new MenuItem("Purchase Bills & Ledger", IconFactory.createIcon("reports", DesignTokens.PRIMARY, 0.65));
            miFinance.setOnAction(e -> openFinanceDialog(s));

            MenuItem miPay = new MenuItem("Make Payment", IconFactory.createIcon("sales_card", DesignTokens.SUCCESS, 0.65));
            miPay.setOnAction(e -> SupplierFinanceDialog.showMakePaymentDialog(getOwner(), s, this::load));

            MenuItem miEdit = new MenuItem("Edit Supplier", IconFactory.createIcon("edit", DesignTokens.TEXT_SECONDARY, 0.65));
            miEdit.setOnAction(e -> showForm(s));

            MenuItem miDel = new MenuItem("Delete Supplier", IconFactory.createIcon("delete", DesignTokens.DANGER, 0.65));
            miDel.setStyle("-fx-text-fill: " + DesignTokens.DANGER + ";");
            miDel.setOnAction(e -> {
                if (AlertUtils.showConfirmation("Delete Supplier",
                        "Delete supplier '" + s.getName() + "' (" + s.getCode() + ")?")) {
                    if (supplierRepository.delete(s.getId())) {
                        Notification.success("Supplier '" + s.getName() + "' deleted.");
                        load();
                    } else {
                        AlertUtils.showError("Delete Failed", "Unable to delete supplier.");
                    }
                }
            });
            return List.of(miFinance, miPay, miEdit, miDel);
        });

        dataTable.getTable().getColumns().addAll(List.of(colSupp, colBills, colPurchased, colPaid, colOut, colActions));
        dataTable.getTable().setRowFactory(tv -> {
            TableRow<Supplier> row = new TableRow<>();
            row.setOnMouseClicked(e -> {
                if (e.getClickCount() == 2 && !row.isEmpty()) openFinanceDialog(row.getItem());
            });
            return row;
        });

        VBox tableCard = new VBox(12, toolbar, dataTable);
        tableCard.getStyleClass().add("table-card");
        VBox.setVgrow(tableCard, Priority.ALWAYS);

        root.getChildren().addAll(header, kpiBar, tableCard);
        load();
        return root;
    }

    private Window getOwner() {
        return dataTable.getScene() != null ? dataTable.getScene().getWindow() : null;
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

    private void openFinanceDialog(Supplier supplier) {
        if (supplier == null) return;
        new SupplierFinanceDialog(supplier, this::load).show(getOwner());
    }

    private void load() {
        dataTable.setLoading("Loading suppliers...");
        LocalDate[] range = getSelectedDateRange();
        CompletableFuture.supplyAsync(() -> {
            Map<Integer, SupplierPeriodStats> stats = financeRepository.getDirectoryFinanceSummary(range[0], range[1]);
            List<Supplier> all = supplierRepository.findAll();
            return new Object[]{stats, all};
        }).thenAccept(res -> Platform.runLater(() -> {
            @SuppressWarnings("unchecked")
            Map<Integer, SupplierPeriodStats> stats = (Map<Integer, SupplierPeriodStats>) res[0];
            @SuppressWarnings("unchecked")
            List<Supplier> all = (List<Supplier>) res[1];
            periodStatsMap = stats;

            double totalPayable = 0.0, totalPurchased = 0.0, totalPaid = 0.0;
            for (Supplier s : all) {
                totalPayable += Math.max(0, s.getOutstanding());
                SupplierPeriodStats st = periodStatsMap.get(s.getId());
                if (st != null) {
                    totalPurchased += st.getTotalPurchased();
                    totalPaid += st.getTotalPaid();
                }
            }

            cardSuppliers.setValue(String.valueOf(all.size()));
            cardOutstanding.setValue(FormatUtils.formatCurrency(totalPayable));
            String suffix = getPeriodTitleSuffix();
            cardPurchased.setTitle("Purchased " + suffix);
            cardPurchased.setValue(FormatUtils.formatCurrency(totalPurchased));
            cardPaid.setTitle("Paid to Suppliers " + suffix);
            cardPaid.setValue(FormatUtils.formatCurrency(totalPaid));

            dataTable.setItems(all);
            applyFilters();
        }));
    }

    private void applyFilters() {
        String q = searchInput != null ? searchInput.getText().toLowerCase() : "";
        dataTable.setPredicate(s -> {
            if (dueOnly && s.getOutstanding() <= 0.01) return false;
            if (q.isEmpty()) return true;
            return (s.getName() != null && s.getName().toLowerCase().contains(q))
                    || (s.getCode() != null && s.getCode().toLowerCase().contains(q))
                    || (s.getMobile() != null && s.getMobile().toLowerCase().contains(q))
                    || (s.getGstin() != null && s.getGstin().toLowerCase().contains(q));
        });
        if (dataTable.getFilteredCount() == 0) {
            dataTable.setEmpty("truck", "No Matching Suppliers", "Click 'Add Supplier' to add a vendor.");
        }
    }

    private void showForm(Supplier editSupp) {
        AppDialog dialog = new AppDialog(
                getOwner(),
                editSupp == null ? "Add New Supplier" : "Edit Supplier",
                editSupp == null ? "Create a vendor record for purchase entries and GST tracking." : "Update supplier " + editSupp.getName(),
                AppDialog.Size.MEDIUM
        );

        String autoCode = editSupp != null ? editSupp.getCode() : "SUP-" + (System.currentTimeMillis() % 100000);
        TextField txtCode = new TextField(autoCode);
        TextField txtName = new TextField(editSupp != null ? editSupp.getName() : "");
        txtName.setPromptText("Supplier / Agency Name");
        FormField fName = new FormField("Supplier Name", true, txtName);

        TextField txtMobile = new TextField(editSupp != null && editSupp.getMobile() != null ? editSupp.getMobile() : "");
        txtMobile.setPromptText("10-digit mobile number");
        TextField txtGstin = new TextField(editSupp != null && editSupp.getGstin() != null ? editSupp.getGstin() : "");
        txtGstin.setPromptText("GSTIN (optional)");
        TextField txtAddress = new TextField(editSupp != null && editSupp.getAddress() != null ? editSupp.getAddress() : "");
        txtAddress.setPromptText("Address");
        TextField txtCreditDays = new TextField(editSupp != null && editSupp.getCreditDays() > 0 ? String.valueOf(editSupp.getCreditDays()) : "0");
        FormField fCreditDays = new FormField("Credit Days", false, txtCreditDays);

        TextField txtOpeningPayable = new TextField(editSupp != null && editSupp.getOpeningBalance() > 0 ? String.valueOf(editSupp.getOpeningBalance()) : "0.00");
        if (editSupp != null) txtOpeningPayable.setDisable(true);
        FormField fOpening = new FormField("Opening Payable (₹)", false,
                editSupp != null ? "Use Finance -> Add Old Payable to adjust" : null, txtOpeningPayable);

        FormSection secBasic = new FormSection("Vendor Details", null, 2);
        secBasic.add(new FormField("Supplier Code", false, txtCode), 0, 0)
                .add(fName, 1, 0)
                .add(new FormField("Mobile", false, txtMobile), 0, 1)
                .add(new FormField("GSTIN", false, txtGstin), 1, 1)
                .add(new FormField("Address", false, txtAddress), 0, 2, 2, 1);

        FormSection secCredit = new FormSection("Credit Terms", null, 2);
        secCredit.add(fCreditDays, 0, 0).add(fOpening, 1, 0);

        dialog.setContent(new VBox(14, secBasic, secCredit));
        dialog.getFooter().addCancel("Cancel", dialog::closeForce);
        dialog.getFooter().addPrimary(editSupp == null ? "Save Supplier" : "Save Changes", () -> {
            fName.clearError();
            fCreditDays.clearError();
            String name = txtName.getText().trim();
            if (name.isEmpty()) {
                fName.setError("Supplier name is required.");
                txtName.requestFocus();
                return;
            }
            int creditDays = 0;
            double openingPayable = 0.0;
            try {
                String cd = txtCreditDays.getText().trim();
                if (!cd.isEmpty()) creditDays = Integer.parseInt(cd);
                String op = txtOpeningPayable.getText().trim().replaceAll("(?i)(rs\\.?|₹|,|\\s+)", "");
                if (!op.isEmpty()) openingPayable = Double.parseDouble(op);
            } catch (NumberFormatException ex) {
                fCreditDays.setError("Enter valid numbers.");
                return;
            }

            Supplier s = editSupp != null ? editSupp : new Supplier();
            s.setCode(txtCode.getText().trim());
            s.setName(name);
            s.setMobile(txtMobile.getText().trim());
            s.setGstin(txtGstin.getText().trim());
            s.setAddress(txtAddress.getText().trim());
            s.setCreditDays(creditDays);
            if (editSupp == null) s.setOpeningBalance(openingPayable);
            s.setActive(true);

            boolean ok = editSupp == null ? supplierRepository.save(s) : supplierRepository.update(s);
            if (ok) {
                dialog.closeForce();
                Notification.success("Supplier '" + name + "' saved.");
                load();
            } else {
                AlertUtils.showError("Save Error", "Unable to save supplier. Check if Code already exists.");
            }
        });

        Platform.runLater(txtName::requestFocus);
        dialog.showAndWait();
    }

    private void exportExcelSuppliers() {
        FileChooser chooser = new FileChooser();
        chooser.setTitle("Save Suppliers Excel");
        chooser.setInitialFileName("suppliers_master_" + System.currentTimeMillis() + ".xlsx");
        chooser.getExtensionFilters().add(new FileChooser.ExtensionFilter("Excel Files", "*.xlsx"));
        File file = chooser.showSaveDialog(getOwner());
        if (file != null) {
            if (ExcelSupplierImporter.exportSuppliersToExcel(file, supplierRepository)) {
                Notification.success("Exported suppliers to " + file.getName());
            } else {
                AlertUtils.showError("Export Failed", "Could not export suppliers to Excel.");
            }
        }
    }

    private void importExcelSuppliers() {
        FileChooser chooser = new FileChooser();
        chooser.setTitle("Select Suppliers Excel File (.xlsx)");
        chooser.getExtensionFilters().add(new FileChooser.ExtensionFilter("Excel Files", "*.xlsx", "*.xls"));
        File file = chooser.showOpenDialog(getOwner());
        if (file != null) {
            ExcelSupplierImporter.ImportResult result = ExcelSupplierImporter.importSuppliersFromExcel(file, supplierRepository);
            if (result.getSuccessCount() > 0) {
                String msg = String.format("Added: %d  |  Updated: %d  |  Failed: %d",
                        result.getInsertedCount(), result.getUpdatedCount(), result.getFailedCount());
                AlertUtils.showSuccess("Import Successful", msg);
                load();
            } else {
                AlertUtils.showError("Import Failed", "No suppliers were imported.");
            }
        }
    }

    private void downloadSampleExcelTemplate() {
        FileChooser chooser = new FileChooser();
        chooser.setTitle("Save Sample Suppliers Import Excel Template");
        chooser.setInitialFileName("Sample_Suppliers_Import_Template.xlsx");
        chooser.getExtensionFilters().add(new FileChooser.ExtensionFilter("Excel Files", "*.xlsx"));
        File file = chooser.showSaveDialog(getOwner());
        if (file != null) {
            if (ExcelSupplierImporter.generateSampleTemplate(file)) {
                Notification.success("Saved template: " + file.getName());
            } else {
                AlertUtils.showError("Save Failed", "Could not generate sample template.");
            }
        }
    }
}
