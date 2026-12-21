package com.cooldrinks.erp.ui.views;

import com.cooldrinks.erp.model.Supplier;
import com.cooldrinks.erp.repository.SupplierFinanceRepository;
import com.cooldrinks.erp.repository.SupplierFinanceRepository.SupplierPeriodStats;
import com.cooldrinks.erp.repository.SupplierRepository;
import com.cooldrinks.erp.utils.AlertUtils;
import com.cooldrinks.erp.utils.ExcelSupplierImporter;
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
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

public class SupplierMasterView {
    private final SupplierRepository supplierRepository = new SupplierRepository();
    private final SupplierFinanceRepository financeRepository = new SupplierFinanceRepository();

    private TableView<Supplier> tableSuppliers;
    private final ObservableList<Supplier> supplierList = FXCollections.observableArrayList();
    private Map<Integer, SupplierPeriodStats> periodStatsMap = new HashMap<>();

    private TextField txtSearch;
    private Label lblCount;
    private String selectedPeriod = "ALL"; // ALL, DAY, WEEK, MONTH
    private boolean dueOnly = false;

    // Top KPI Labels
    private Label lblKpiSuppliers;
    private Label lblKpiOutstanding;
    private Label lblKpiPurchasedTitle;
    private Label lblKpiPurchased;
    private Label lblKpiPaidTitle;
    private Label lblKpiPaid;

    public Node getView() {
        VBox root = new VBox(12);
        root.setPadding(new Insets(10));

        // 1. Top Finance KPI Cards
        lblKpiSuppliers = new Label("0");
        lblKpiOutstanding = new Label("₹ 0.00");
        lblKpiPurchasedTitle = new Label("PURCHASED (ALL TIME)");
        lblKpiPurchased = new Label("₹ 0.00");
        lblKpiPaidTitle = new Label("PAID TO SUPPLIERS (ALL TIME)");
        lblKpiPaid = new Label("₹ 0.00");

        HBox kpiBar = new HBox(12,
                createKpiCard(new Label("TOTAL SUPPLIERS"), lblKpiSuppliers, "#EFF6FF", "#2563EB"),
                createKpiCard(new Label("TOTAL PAYABLE OUTSTANDING"), lblKpiOutstanding, "#FEF2F2", "#DC2626"),
                createKpiCard(lblKpiPurchasedTitle, lblKpiPurchased, "#EEF2FF", "#4F46E5"),
                createKpiCard(lblKpiPaidTitle, lblKpiPaid, "#ECFDF5", "#059669")
        );

        // 2. Search, Period Filter, Due Toggle & Catalog Actions Toolbar
        HBox toolbar = new HBox(10);
        toolbar.setAlignment(Pos.CENTER_LEFT);
        toolbar.setPadding(new Insets(10, 14, 10, 14));
        toolbar.setStyle("-fx-background-color: #FFFFFF; -fx-background-radius: 8px; -fx-border-color: #E2E8F0; -fx-border-radius: 8px;");

        txtSearch = new TextField();
        txtSearch.setPromptText("Search supplier, mobile, code, GSTIN...");
        txtSearch.setPrefWidth(220);
        txtSearch.textProperty().addListener((obs, oldV, newV) -> applyFilters());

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
            load();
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
            applyFilters();
        });

        lblCount = new Label();
        lblCount.setStyle("-fx-font-size: 12px; -fx-text-fill: #64748B; -fx-font-weight: 600;");
        lblCount.setMinWidth(Region.USE_PREF_SIZE);

        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);

        MenuButton btnExcelMenu = new MenuButton("Excel");
        btnExcelMenu.getStyleClass().add("btn-subtle");
        btnExcelMenu.setMinWidth(Region.USE_PREF_SIZE);
        MenuItem miExport = new MenuItem("Export Suppliers");
        miExport.setOnAction(e -> exportExcelSuppliers());
        MenuItem miImport = new MenuItem("Import Suppliers");
        miImport.setOnAction(e -> importExcelSuppliers());
        MenuItem miSample = new MenuItem("Sample Template");
        miSample.setOnAction(e -> downloadSampleExcelTemplate());
        btnExcelMenu.getItems().addAll(miExport, miImport, miSample);

        Button btnNew = new Button("+ NEW SUPPLIER");
        btnNew.getStyleClass().add("btn-primary");
        btnNew.setMinWidth(Region.USE_PREF_SIZE);
        btnNew.setOnAction(e -> showForm(null));

        toolbar.getChildren().addAll(txtSearch, periodBar, btnDueOnly, lblCount, spacer, btnExcelMenu, btnNew);

        // 3. Suppliers Finance Table
        tableSuppliers = new TableView<>(supplierList);
        tableSuppliers.setPlaceholder(new Label("No suppliers found. Click '+ NEW SUPPLIER' to add one."));
        VBox.setVgrow(tableSuppliers, Priority.ALWAYS);

        tableSuppliers.setRowFactory(tv -> {
            TableRow<Supplier> row = new TableRow<>();
            row.setOnMouseClicked(e -> {
                if (e.getClickCount() == 2 && !row.isEmpty()) {
                    openFinanceDialog(row.getItem());
                }
            });
            return row;
        });

        TableColumn<Supplier, String> colCode = new TableColumn<>("Code");
        colCode.setCellValueFactory(cell -> new SimpleStringProperty(cell.getValue().getCode()));
        colCode.setPrefWidth(85);
        colCode.setStyle("-fx-alignment: CENTER; -fx-font-weight: bold; -fx-text-fill: #2563EB;");

        TableColumn<Supplier, String> colName = new TableColumn<>("Supplier Name");
        colName.setCellValueFactory(cell -> new SimpleStringProperty(cell.getValue().getName()));
        colName.setPrefWidth(195);
        colName.setStyle("-fx-font-weight: 600;");

        TableColumn<Supplier, String> colMobile = new TableColumn<>("Mobile");
        colMobile.setCellValueFactory(cell -> new SimpleStringProperty(
                cell.getValue().getMobile() != null && !cell.getValue().getMobile().isBlank() ? cell.getValue().getMobile() : "-"));
        colMobile.setPrefWidth(115);
        colMobile.setStyle("-fx-alignment: CENTER;");

        TableColumn<Supplier, String> colGstin = new TableColumn<>("GSTIN");
        colGstin.setCellValueFactory(cell -> new SimpleStringProperty(
                cell.getValue().getGstin() != null && !cell.getValue().getGstin().isBlank() ? cell.getValue().getGstin() : "-"));
        colGstin.setPrefWidth(130);

        TableColumn<Supplier, Integer> colBills = new TableColumn<>("Bills");
        colBills.setCellValueFactory(cell -> {
            SupplierPeriodStats s = periodStatsMap.get(cell.getValue().getId());
            return new SimpleIntegerProperty(s != null ? s.getBillCount() : 0).asObject();
        });
        colBills.setPrefWidth(60);
        colBills.setStyle("-fx-alignment: CENTER;");

        TableColumn<Supplier, String> colPurchased = new TableColumn<>("Purchased (Rs.)");
        colPurchased.setCellValueFactory(cell -> {
            SupplierPeriodStats s = periodStatsMap.get(cell.getValue().getId());
            return new SimpleStringProperty(FormatUtils.formatTwoDecimals(s != null ? s.getTotalPurchased() : 0.0));
        });
        colPurchased.setPrefWidth(120);
        colPurchased.setStyle("-fx-alignment: CENTER-RIGHT; -fx-font-weight: 600;");

        TableColumn<Supplier, String> colPaid = new TableColumn<>("Paid (Rs.)");
        colPaid.setCellValueFactory(cell -> {
            SupplierPeriodStats s = periodStatsMap.get(cell.getValue().getId());
            return new SimpleStringProperty(FormatUtils.formatTwoDecimals(s != null ? s.getTotalPaid() : 0.0));
        });
        colPaid.setPrefWidth(110);
        colPaid.setStyle("-fx-alignment: CENTER-RIGHT; -fx-text-fill: #059669; -fx-font-weight: 600;");

        TableColumn<Supplier, Double> colOut = new TableColumn<>("Payable Due (Rs.)");
        colOut.setCellValueFactory(cell -> new SimpleDoubleProperty(cell.getValue().getOutstanding()).asObject());
        colOut.setPrefWidth(130);
        colOut.setCellFactory(param -> new TableCell<>() {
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

        TableColumn<Supplier, Void> colActions = new TableColumn<>("Actions");
        colActions.setPrefWidth(155);
        colActions.setStyle("-fx-alignment: CENTER;");
        colActions.setCellFactory(param -> new TableCell<>() {
            private final Button btnFinance = new Button();
            private final Button btnPay = new Button();
            private final Button btnEdit = new Button();
            private final Button btnDelete = new Button();
            private final HBox container = new HBox(5, btnFinance, btnPay, btnEdit, btnDelete);
            {
                container.setAlignment(Pos.CENTER);
                btnFinance.setGraphic(com.cooldrinks.erp.ui.IconFactory.createIcon("reports", "#2563EB", 0.62));
                btnFinance.getStyleClass().add("btn-action-icon");
                btnFinance.setTooltip(new Tooltip("Day / Week / Month purchases, bills & ledger"));
                btnFinance.setOnAction(e -> openFinanceDialog(getTableView().getItems().get(getIndex())));

                btnPay.setGraphic(com.cooldrinks.erp.ui.IconFactory.createIcon("sales_card", "#059669", 0.62));
                btnPay.getStyleClass().add("btn-action-icon");
                btnPay.setTooltip(new Tooltip("Pay outstanding amount to supplier"));
                btnPay.setOnAction(e -> {
                    Supplier s = getTableView().getItems().get(getIndex());
                    SupplierFinanceDialog.showMakePaymentDialog(tableSuppliers.getScene().getWindow(), s, SupplierMasterView.this::load);
                });

                btnEdit.setGraphic(com.cooldrinks.erp.ui.IconFactory.createIcon("edit", "#334155", 0.62));
                btnEdit.getStyleClass().add("btn-action-icon");
                btnEdit.setTooltip(new Tooltip("Edit supplier"));
                btnEdit.setOnAction(e -> showForm(getTableView().getItems().get(getIndex())));

                btnDelete.setGraphic(com.cooldrinks.erp.ui.IconFactory.createIcon("delete", "#DC2626", 0.62));
                btnDelete.getStyleClass().add("btn-action-icon");
                btnDelete.setTooltip(new Tooltip("Delete supplier"));
                btnDelete.setOnAction(e -> {
                    Supplier s = getTableView().getItems().get(getIndex());
                    boolean confirm = AlertUtils.showConfirmation("Delete Supplier",
                            "Are you sure you want to delete supplier '" + s.getName() + "' (" + s.getCode() + ")?\nThis action cannot be undone.");
                    if (confirm) {
                        if (supplierRepository.delete(s.getId())) {
                            AlertUtils.showSuccess("Deleted", "Supplier '" + s.getName() + "' deleted successfully.");
                            load();
                        } else {
                            AlertUtils.showError("Delete Failed", "Unable to delete supplier.");
                        }
                    }
                });
                container.setAlignment(Pos.CENTER);
            }

            @Override
            protected void updateItem(Void item, boolean empty) {
                super.updateItem(item, empty);
                setGraphic(empty ? null : container);
            }
        });

        tableSuppliers.getColumns().addAll(java.util.List.of(colCode, colName, colMobile, colGstin, colBills, colPurchased, colPaid, colOut, colActions));
        load();

        root.getChildren().addAll(kpiBar, toolbar, tableSuppliers);
        return root;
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

    private void openFinanceDialog(Supplier supplier) {
        if (supplier == null) return;
        new SupplierFinanceDialog(supplier, this::load).show(tableSuppliers.getScene().getWindow());
    }

    private void load() {
        LocalDate[] range = getSelectedDateRange();
        periodStatsMap = financeRepository.getDirectoryFinanceSummary(range[0], range[1]);

        List<Supplier> all = supplierRepository.findAll();
        double totalPayable = 0.0;
        double totalPurchased = 0.0;
        double totalPaid = 0.0;
        for (Supplier s : all) {
            totalPayable += Math.max(0, s.getOutstanding());
            SupplierPeriodStats st = periodStatsMap.get(s.getId());
            if (st != null) {
                totalPurchased += st.getTotalPurchased();
                totalPaid += st.getTotalPaid();
            }
        }

        lblKpiSuppliers.setText(String.valueOf(all.size()));
        lblKpiOutstanding.setText(FormatUtils.formatCurrency(totalPayable));
        String suffix = getPeriodSuffix();
        lblKpiPurchasedTitle.setText("PURCHASED " + suffix);
        lblKpiPurchased.setText(FormatUtils.formatCurrency(totalPurchased));
        lblKpiPaidTitle.setText("PAID TO SUPPLIERS " + suffix);
        lblKpiPaid.setText(FormatUtils.formatCurrency(totalPaid));

        applyFilters(all);
    }

    private void applyFilters() {
        applyFilters(supplierRepository.findAll());
    }

    private void applyFilters(List<Supplier> source) {
        String q = txtSearch.getText().toLowerCase().trim();
        List<Supplier> filtered = source.stream()
                .filter(s -> {
                    if (dueOnly && s.getOutstanding() <= 0.01) return false;
                    if (q.isEmpty()) return true;
                    String name = s.getName() != null ? s.getName().toLowerCase() : "";
                    String code = s.getCode() != null ? s.getCode().toLowerCase() : "";
                    String mobile = s.getMobile() != null ? s.getMobile().toLowerCase() : "";
                    String gst = s.getGstin() != null ? s.getGstin().toLowerCase() : "";
                    return name.contains(q) || code.contains(q) || mobile.contains(q) || gst.contains(q);
                })
                .collect(Collectors.toList());

        supplierList.setAll(filtered);
        lblCount.setText(filtered.size() + " Suppliers");
    }

    private void showForm(Supplier editSupp) {
        Stage dialog = new Stage();
        dialog.initModality(Modality.APPLICATION_MODAL);
        dialog.setTitle(editSupp == null ? "Add New Supplier" : "Edit Supplier - " + editSupp.getName());
        dialog.setResizable(false);

        VBox root = new VBox(14);
        root.setPadding(new Insets(20));
        root.setStyle("-fx-background-color: #FFFFFF;");

        Label lblTitle = new Label(editSupp == null ? "ADD NEW SUPPLIER" : "EDIT SUPPLIER DETAILS");
        lblTitle.setStyle("-fx-font-size: 15px; -fx-font-weight: 800; -fx-text-fill: #0F172A;");

        GridPane grid = new GridPane();
        grid.setHgap(14);
        grid.setVgap(10);

        String autoCode = editSupp != null ? editSupp.getCode() : "SUP-" + (System.currentTimeMillis() % 100000);
        TextField txtCode = new TextField(autoCode);
        TextField txtName = new TextField(editSupp != null ? editSupp.getName() : "");
        txtName.setPromptText("Supplier / Agency Name");
        TextField txtMobile = new TextField(editSupp != null && editSupp.getMobile() != null ? editSupp.getMobile() : "");
        txtMobile.setPromptText("10-digit mobile number");
        TextField txtGstin = new TextField(editSupp != null && editSupp.getGstin() != null ? editSupp.getGstin() : "");
        txtGstin.setPromptText("GSTIN (optional)");
        TextField txtAddress = new TextField(editSupp != null && editSupp.getAddress() != null ? editSupp.getAddress() : "");
        txtAddress.setPromptText("Address");
        TextField txtCreditDays = new TextField(editSupp != null && editSupp.getCreditDays() > 0 ? String.valueOf(editSupp.getCreditDays()) : "0");
        TextField txtOpeningPayable = new TextField(editSupp != null && editSupp.getOpeningBalance() > 0 ? String.valueOf(editSupp.getOpeningBalance()) : "0.00");
        if (editSupp != null) {
            txtOpeningPayable.setDisable(true);
            txtOpeningPayable.setTooltip(new Tooltip("Use 'Finance -> + Add Old Payable' to adjust existing supplier balance"));
        }

        grid.add(new Label("Supplier Code:"), 0, 0); grid.add(txtCode, 1, 0);
        grid.add(new Label("Supplier Name *:"), 0, 1); grid.add(txtName, 1, 1);
        grid.add(new Label("Mobile:"), 0, 2); grid.add(txtMobile, 1, 2);
        grid.add(new Label("GSTIN:"), 0, 3); grid.add(txtGstin, 1, 3);
        grid.add(new Label("Address:"), 0, 4); grid.add(txtAddress, 1, 4);
        grid.add(new Label("Credit Days:"), 0, 5); grid.add(txtCreditDays, 1, 5);
        grid.add(new Label("Opening Payable (Rs.):"), 0, 6); grid.add(txtOpeningPayable, 1, 6);

        HBox btnRow = new HBox(10);
        btnRow.setAlignment(Pos.CENTER_RIGHT);

        Button btnCancel = new Button("Cancel");
        btnCancel.getStyleClass().add("btn-subtle");
        btnCancel.setOnAction(e -> dialog.close());

        Button btnSave = new Button("Save Supplier");
        btnSave.getStyleClass().add("btn-primary");
        btnSave.setOnAction(e -> {
            String name = txtName.getText().trim();
            if (name.isEmpty()) {
                AlertUtils.showError("Required", "Supplier Name is required.");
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
                AlertUtils.showError("Invalid Number", "Please enter valid numbers for Credit Days and Opening Payable.");
                return;
            }

            Supplier s = editSupp != null ? editSupp : new Supplier();
            s.setCode(txtCode.getText().trim());
            s.setName(name);
            s.setMobile(txtMobile.getText().trim());
            s.setGstin(txtGstin.getText().trim());
            s.setAddress(txtAddress.getText().trim());
            s.setCreditDays(creditDays);
            if (editSupp == null) {
                s.setOpeningBalance(openingPayable);
            }
            s.setActive(true);

            boolean ok = editSupp == null ? supplierRepository.save(s) : supplierRepository.update(s);
            if (ok) {
                AlertUtils.showSuccess("Saved", "Supplier saved successfully!");
                dialog.close();
                load();
            } else {
                AlertUtils.showError("Save Error", "Unable to save supplier. Check if Code already exists.");
            }
        });

        btnRow.getChildren().addAll(btnCancel, btnSave);

        root.getChildren().addAll(lblTitle, grid, btnRow);
        Scene scene = new Scene(root, 460, 430);
        try {
            scene.getStylesheets().add(getClass().getResource("/css/styles.css").toExternalForm());
        } catch (Exception ignored) {}
        dialog.setScene(scene);
        Platform.runLater(txtName::requestFocus);
        dialog.showAndWait();
    }

    private void exportExcelSuppliers() {
        FileChooser chooser = new FileChooser();
        chooser.setTitle("Save Suppliers Excel");
        chooser.setInitialFileName("suppliers_master_" + System.currentTimeMillis() + ".xlsx");
        chooser.getExtensionFilters().add(new FileChooser.ExtensionFilter("Excel Files", "*.xlsx"));
        File file = chooser.showSaveDialog(tableSuppliers.getScene().getWindow());

        if (file != null) {
            boolean ok = ExcelSupplierImporter.exportSuppliersToExcel(file, supplierRepository);
            if (ok) {
                AlertUtils.showSuccess("Exported", "Suppliers master exported to Excel successfully.");
            } else {
                AlertUtils.showError("Export Failed", "Could not export suppliers to Excel.");
            }
        }
    }

    private void importExcelSuppliers() {
        FileChooser chooser = new FileChooser();
        chooser.setTitle("Select Suppliers Excel File (.xlsx)");
        chooser.getExtensionFilters().add(new FileChooser.ExtensionFilter("Excel Files", "*.xlsx", "*.xls"));
        File file = chooser.showOpenDialog(tableSuppliers.getScene().getWindow());

        if (file != null) {
            ExcelSupplierImporter.ImportResult result = ExcelSupplierImporter.importSuppliersFromExcel(file, supplierRepository);
            if (result.getSuccessCount() > 0) {
                String msg = String.format("Added: %d  |  Updated: %d  |  Failed: %d",
                        result.getInsertedCount(), result.getUpdatedCount(), result.getFailedCount());
                if (!result.getErrors().isEmpty()) {
                    msg += "\n\nNotes:\n" + result.getErrors().stream().limit(5).collect(Collectors.joining("\n"));
                }
                AlertUtils.showSuccess("Import Successful", msg);
                load();
            } else {
                AlertUtils.showError("Import Failed", "No suppliers were imported. Errors: " + String.join("\n", result.getErrors()));
            }
        }
    }

    private void downloadSampleExcelTemplate() {
        FileChooser chooser = new FileChooser();
        chooser.setTitle("Save Sample Suppliers Import Excel Template");
        chooser.setInitialFileName("Sample_Suppliers_Import_Template.xlsx");
        chooser.getExtensionFilters().add(new FileChooser.ExtensionFilter("Excel Files", "*.xlsx"));
        File file = chooser.showSaveDialog(tableSuppliers.getScene().getWindow());

        if (file != null) {
            boolean ok = ExcelSupplierImporter.generateSampleTemplate(file);
            if (ok) {
                AlertUtils.showSuccess("Template Saved", "Sample Excel import template saved to " + file.getName());
            } else {
                AlertUtils.showError("Save Failed", "Could not generate sample template.");
            }
        }
    }
}
