package com.cooldrinks.erp.ui.views;

import com.cooldrinks.erp.model.Supplier;
import com.cooldrinks.erp.repository.SupplierRepository;
import com.cooldrinks.erp.utils.AlertUtils;
import com.cooldrinks.erp.utils.ExcelSupplierImporter;
import com.cooldrinks.erp.utils.FormatUtils;
import javafx.beans.property.SimpleStringProperty;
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

public class SupplierMasterView {
    private final SupplierRepository supplierRepository = new SupplierRepository();
    private TableView<Supplier> tableSuppliers;

    public Node getView() {
        VBox root = new VBox(15);
        root.setPadding(new Insets(10));

        HBox toolbar = new HBox(12);
        toolbar.setAlignment(Pos.CENTER_LEFT);
        toolbar.setStyle("-fx-background-color: #FFFFFF; -fx-padding: 12px; -fx-background-radius: 8px; -fx-border-color: #E2E8F0;");

        Button btnExport = new Button("📤 EXPORT EXCEL");
        btnExport.setStyle("-fx-background-color: #2563EB; -fx-text-fill: white; -fx-font-weight: bold; -fx-cursor: hand;");
        btnExport.setOnAction(e -> exportExcelSuppliers());

        Button btnImport = new Button("📥 IMPORT EXCEL");
        btnImport.setStyle("-fx-background-color: #059669; -fx-text-fill: white; -fx-font-weight: bold; -fx-cursor: hand;");
        btnImport.setOnAction(e -> importExcelSuppliers());

        Button btnSample = new Button("📑 SAMPLE TEMPLATE");
        btnSample.setStyle("-fx-background-color: #64748B; -fx-text-fill: white; -fx-font-weight: bold; -fx-cursor: hand;");
        btnSample.setOnAction(e -> downloadSampleExcelTemplate());

        Button btnNew = new Button("➕ NEW SUPPLIER");
        btnNew.getStyleClass().add("btn-primary");
        btnNew.setOnAction(e -> showForm(null));

        toolbar.getChildren().addAll(new Label("Supplier Catalog:"), btnExport, btnImport, btnSample, btnNew);

        tableSuppliers = new TableView<>();
        VBox.setVgrow(tableSuppliers, Priority.ALWAYS);

        TableColumn<Supplier, String> colCode = new TableColumn<>("Code");
        colCode.setCellValueFactory(cell -> new SimpleStringProperty(cell.getValue().getCode()));

        TableColumn<Supplier, String> colName = new TableColumn<>("Supplier Name");
        colName.setCellValueFactory(cell -> new SimpleStringProperty(cell.getValue().getName()));
        colName.setPrefWidth(260);

        TableColumn<Supplier, String> colMobile = new TableColumn<>("Mobile");
        colMobile.setCellValueFactory(cell -> new SimpleStringProperty(cell.getValue().getMobile()));

        TableColumn<Supplier, String> colGstin = new TableColumn<>("GSTIN");
        colGstin.setCellValueFactory(cell -> new SimpleStringProperty(cell.getValue().getGstin()));

        TableColumn<Supplier, String> colOut = new TableColumn<>("Payable Outstanding (₹)");
        colOut.setCellValueFactory(cell -> new SimpleStringProperty(FormatUtils.formatCurrency(cell.getValue().getOutstanding())));

        TableColumn<Supplier, Void> colActions = new TableColumn<>("Actions");
        colActions.setPrefWidth(150);
        colActions.setCellFactory(param -> new TableCell<>() {
            private final Button btnEdit = new Button("✏️ Edit");
            private final Button btnDelete = new Button("🗑️ Delete");
            private final HBox container = new HBox(6, btnEdit, btnDelete);
            {
                btnEdit.getStyleClass().add("btn-secondary");
                btnEdit.setStyle("-fx-padding: 4px 8px; -fx-font-size: 11px;");
                btnEdit.setOnAction(e -> {
                    Supplier s = getTableView().getItems().get(getIndex());
                    showForm(s);
                });

                btnDelete.getStyleClass().add("btn-danger");
                btnDelete.setStyle("-fx-padding: 4px 8px; -fx-font-size: 11px;");
                btnDelete.setOnAction(e -> {
                    Supplier s = getTableView().getItems().get(getIndex());
                    boolean confirm = AlertUtils.showConfirmation("Delete Supplier",
                            "Are you sure you want to delete supplier '" + s.getName() + "' (" + s.getCode() + ")?\nThis action cannot be undone.");
                    if (confirm) {
                        boolean ok = supplierRepository.delete(s.getId());
                        if (ok) {
                            AlertUtils.showSuccess("Deleted", "Supplier '" + s.getName() + "' deleted successfully.");
                            load();
                        } else {
                            AlertUtils.showError("Delete Failed", "Unable to delete supplier.");
                        }
                    }
                });
            }

            @Override
            protected void updateItem(Void item, boolean empty) {
                super.updateItem(item, empty);
                if (empty) setGraphic(null);
                else setGraphic(container);
            }
        });

        tableSuppliers.getColumns().addAll(colCode, colName, colMobile, colGstin, colOut, colActions);
        load();

        root.getChildren().addAll(toolbar, tableSuppliers);
        return root;
    }

    private void load() {
        tableSuppliers.getItems().setAll(supplierRepository.findAll());
    }

    private void showForm(Supplier editSupp) {
        Stage dialog = new Stage();
        dialog.initModality(Modality.APPLICATION_MODAL);
        dialog.setTitle("Supplier Master Entry");

        GridPane grid = new GridPane();
        grid.setHgap(15); grid.setVgap(10); grid.setPadding(new Insets(20));

        TextField txtCode = new TextField(editSupp != null ? editSupp.getCode() : "SUP-00" + (tableSuppliers.getItems().size() + 1));
        TextField txtName = new TextField(editSupp != null ? editSupp.getName() : "");
        TextField txtMobile = new TextField(editSupp != null ? editSupp.getMobile() : "");
        TextField txtGstin = new TextField(editSupp != null ? editSupp.getGstin() : "");
        TextField txtAddress = new TextField(editSupp != null ? editSupp.getAddress() : "");

        grid.add(new Label("Code:"), 0, 0); grid.add(txtCode, 1, 0);
        grid.add(new Label("Supplier Name:"), 0, 1); grid.add(txtName, 1, 1);
        grid.add(new Label("Mobile:"), 0, 2); grid.add(txtMobile, 1, 2);
        grid.add(new Label("GSTIN:"), 0, 3); grid.add(txtGstin, 1, 3);
        grid.add(new Label("Address:"), 0, 4); grid.add(txtAddress, 1, 4);

        Button btnSave = new Button("💾 SAVE SUPPLIER");
        btnSave.getStyleClass().add("btn-primary");
        btnSave.setOnAction(e -> {
            Supplier s = editSupp != null ? editSupp : new Supplier();
            s.setCode(txtCode.getText());
            s.setName(txtName.getText().trim());
            s.setMobile(txtMobile.getText().trim());
            s.setGstin(txtGstin.getText().trim());
            s.setAddress(txtAddress.getText().trim());

            if (supplierRepository.save(s)) {
                AlertUtils.showSuccess("Saved", "Supplier saved!");
                dialog.close();
                load();
            }
        });

        VBox root = new VBox(15, grid, btnSave);
        root.setAlignment(Pos.CENTER);
        dialog.setScene(new Scene(root, 440, 350));
        dialog.show();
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
                AlertUtils.showSuccess("Import Successful", String.format("Successfully imported %d suppliers!\nFailed: %d", result.getSuccessCount(), result.getFailedCount()));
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
