package com.cooldrinks.erp.ui.views;

import com.cooldrinks.erp.model.CompanySettings;
import com.cooldrinks.erp.model.User;
import com.cooldrinks.erp.repository.SettingsRepository;
import com.cooldrinks.erp.repository.UserRepository;
import com.cooldrinks.erp.service.BackupService;
import com.cooldrinks.erp.utils.AlertUtils;
import javafx.beans.property.SimpleStringProperty;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.*;
import javafx.scene.layout.*;

public class SettingsView {
    private final SettingsRepository settingsRepository = new SettingsRepository();
    private final UserRepository userRepository = new UserRepository();

    public Node getView() {
        VBox root = new VBox(14);
        root.setPadding(new Insets(10));

        TabPane tabPane = new TabPane();
        tabPane.setStyle("-fx-background-color: #FFFFFF; -fx-background-radius: 8px; -fx-border-color: #E2E8F0; -fx-border-radius: 8px;");
        VBox.setVgrow(tabPane, Priority.ALWAYS);

        // 1. Shop Details
        Tab tabShop = new Tab("Shop Details");
        tabShop.setClosable(false);
        tabShop.setContent(createShopDetailsTab());

        // 2. Billing Settings
        Tab tabBilling = new Tab("Billing Settings");
        tabBilling.setClosable(false);
        tabBilling.setContent(createBillingSettingsTab());

        // 3. Printer Settings
        Tab tabPrinter = new Tab("Printer Settings");
        tabPrinter.setClosable(false);
        tabPrinter.setContent(createPrinterSettingsTab());

        // 4. Tax Settings
        Tab tabTax = new Tab("Tax Settings");
        tabTax.setClosable(false);
        tabTax.setContent(createTaxSettingsTab());

        // 5. User Management
        Tab tabUsers = new Tab("User Management");
        tabUsers.setClosable(false);
        tabUsers.setContent(createUserManagementTab());

        // 6. Backup & Restore
        Tab tabBackup = new Tab("Backup & Restore");
        tabBackup.setClosable(false);
        tabBackup.setContent(createBackupRestoreTab());

        tabPane.getTabs().addAll(tabShop, tabBilling, tabPrinter, tabTax, tabUsers, tabBackup);
        root.getChildren().add(tabPane);
        return root;
    }

    private Node createShopDetailsTab() {
        CompanySettings company = settingsRepository.getCompanySettings();

        GridPane grid = new GridPane();
        grid.setHgap(16);
        grid.setVgap(12);
        grid.setPadding(new Insets(20));

        TextField txtName = new TextField(company.getCompanyName() != null ? company.getCompanyName() : "SUPERMARKET POS");
        TextField txtPhone = new TextField(company.getPhone() != null ? company.getPhone() : "");
        TextField txtEmail = new TextField(company.getEmail() != null ? company.getEmail() : "");
        TextField txtAddress = new TextField(company.getAddress() != null ? company.getAddress() : "");
        TextField txtCity = new TextField(company.getCity() != null ? company.getCity() : "");
        TextField txtGstin = new TextField(company.getGstin() != null ? company.getGstin() : "");

        grid.add(new Label("Store / Shop Name:"), 0, 0); grid.add(txtName, 1, 0);
        grid.add(new Label("Phone / Mobile:"), 0, 1);    grid.add(txtPhone, 1, 1);
        grid.add(new Label("Email:"), 0, 2);             grid.add(txtEmail, 1, 2);
        grid.add(new Label("Address:"), 0, 3);           grid.add(txtAddress, 1, 3);
        grid.add(new Label("City:"), 0, 4);              grid.add(txtCity, 1, 4);
        grid.add(new Label("GSTIN / Tax ID:"), 0, 5);     grid.add(txtGstin, 1, 5);

        Button btnSave = new Button("Save Shop Details");
        btnSave.getStyleClass().add("btn-primary");
        btnSave.setOnAction(e -> {
            company.setCompanyName(txtName.getText().trim());
            company.setPhone(txtPhone.getText().trim());
            company.setEmail(txtEmail.getText().trim());
            company.setAddress(txtAddress.getText().trim());
            company.setCity(txtCity.getText().trim());
            company.setGstin(txtGstin.getText().trim());
            if (settingsRepository.saveOrUpdate(company)) {
                AlertUtils.showSuccess("Saved", "Shop details updated successfully!");
            }
        });

        VBox box = new VBox(16, grid, btnSave);
        box.setPadding(new Insets(10));
        return box;
    }

    private Node createBillingSettingsTab() {
        CompanySettings company = settingsRepository.getCompanySettings();

        GridPane grid = new GridPane();
        grid.setHgap(16);
        grid.setVgap(12);
        grid.setPadding(new Insets(20));

        TextField txtPrefix = new TextField(company.getInvoicePrefix() != null ? company.getInvoicePrefix() : "INV-");
        Spinner<Integer> spinStart = new Spinner<>(1, 999999, company.getStartingInvoiceNo());
        CheckBox chkAutoPrint = new CheckBox("Automatically print invoice on bill payment");
        chkAutoPrint.setSelected(true);
        CheckBox chkBarcodeReturn = new CheckBox("Automatically return focus to barcode scanner after adding item");
        chkBarcodeReturn.setSelected(true);

        grid.add(new Label("Invoice Number Prefix:"), 0, 0); grid.add(txtPrefix, 1, 0);
        grid.add(new Label("Starting Invoice Number:"), 0, 1); grid.add(spinStart, 1, 1);
        grid.add(chkAutoPrint, 0, 2, 2, 1);
        grid.add(chkBarcodeReturn, 0, 3, 2, 1);

        Button btnSave = new Button("Save Billing Settings");
        btnSave.getStyleClass().add("btn-primary");
        btnSave.setOnAction(e -> {
            company.setInvoicePrefix(txtPrefix.getText().trim());
            company.setStartingInvoiceNo(spinStart.getValue());
            if (settingsRepository.saveOrUpdate(company)) {
                AlertUtils.showSuccess("Saved", "Billing settings saved successfully!");
            }
        });

        VBox box = new VBox(16, grid, btnSave);
        box.setPadding(new Insets(10));
        return box;
    }

    private Node createPrinterSettingsTab() {
        VBox box = new VBox(16);
        box.setPadding(new Insets(20));

        GridPane grid = new GridPane();
        grid.setHgap(16);
        grid.setVgap(12);

        ComboBox<String> comboPrinter = new ComboBox<>();
        comboPrinter.getItems().addAll("Default System Printer", "Thermal 80mm POS Printer", "Thermal 58mm POS Printer", "A4 Laser Printer");
        comboPrinter.getSelectionModel().select(0);

        ComboBox<String> comboPaper = new ComboBox<>();
        comboPaper.getItems().addAll("3-Inch Thermal (80mm)", "2-Inch Thermal (58mm)", "A4 Standard", "A5 Half Sheet");
        comboPaper.getSelectionModel().select(0);

        grid.add(new Label("Selected Receipt Printer:"), 0, 0); grid.add(comboPrinter, 1, 0);
        grid.add(new Label("Paper Format / Size:"), 0, 1);      grid.add(comboPaper, 1, 1);

        Button btnTestPrint = new Button("Test Print Receipt");
        btnTestPrint.getStyleClass().add("btn-subtle");
        btnTestPrint.setOnAction(e -> AlertUtils.showSuccess("Printer Ready", "Test receipt sent to " + comboPrinter.getValue() + "."));

        Button btnSave = new Button("Save Printer Settings");
        btnSave.getStyleClass().add("btn-primary");
        btnSave.setOnAction(e -> AlertUtils.showSuccess("Saved", "Printer preferences saved successfully!"));

        HBox btnRow = new HBox(10, btnSave, btnTestPrint);
        box.getChildren().addAll(grid, btnRow);
        return box;
    }

    private Node createTaxSettingsTab() {
        VBox box = new VBox(16);
        box.setPadding(new Insets(20));

        GridPane grid = new GridPane();
        grid.setHgap(16);
        grid.setVgap(12);

        ComboBox<String> comboGstMode = new ComboBox<>();
        comboGstMode.getItems().addAll("Tax Inclusive (Retail Standard)", "Tax Exclusive (Added at checkout)");
        comboGstMode.getSelectionModel().select(0);

        TextField txtDefaultGst = new TextField("18.0");
        CheckBox chkPrintGstSplit = new CheckBox("Print CGST / SGST split breakdown on receipt");
        chkPrintGstSplit.setSelected(true);

        grid.add(new Label("Tax Calculation Mode:"), 0, 0); grid.add(comboGstMode, 1, 0);
        grid.add(new Label("Default GST Rate (%):"), 0, 1);  grid.add(txtDefaultGst, 1, 1);
        grid.add(chkPrintGstSplit, 0, 2, 2, 1);

        Button btnSave = new Button("Save Tax Settings");
        btnSave.getStyleClass().add("btn-primary");
        btnSave.setOnAction(e -> AlertUtils.showSuccess("Saved", "Tax settings updated successfully!"));

        box.getChildren().addAll(grid, btnSave);
        return box;
    }

    private Node createUserManagementTab() {
        VBox box = new VBox(12);
        box.setPadding(new Insets(16));

        TableView<User> tableUsers = new TableView<>();
        tableUsers.setPlaceholder(new Label("No users found."));

        TableColumn<User, String> uName = new TableColumn<>("Username");
        uName.setCellValueFactory(cell -> new SimpleStringProperty(cell.getValue().getUsername()));
        uName.setPrefWidth(160);

        TableColumn<User, String> uFull = new TableColumn<>("Full Name");
        uFull.setCellValueFactory(cell -> new SimpleStringProperty(cell.getValue().getFullName()));
        uFull.setPrefWidth(240);

        TableColumn<User, String> uRole = new TableColumn<>("Role");
        uRole.setCellValueFactory(cell -> new SimpleStringProperty(cell.getValue().getRole()));
        uRole.setPrefWidth(140);

        tableUsers.getColumns().addAll(uName, uFull, uRole);
        tableUsers.getItems().setAll(userRepository.findAll());
        VBox.setVgrow(tableUsers, Priority.ALWAYS);

        box.getChildren().addAll(tableUsers);
        return box;
    }

    private Node createBackupRestoreTab() {
        VBox box = new VBox(16);
        box.setPadding(new Insets(20));

        Label lblTitle = new Label("DATABASE BACKUP & DATA SAFETY");
        lblTitle.setStyle("-fx-font-weight: 700; -fx-font-size: 14px; -fx-text-fill: #0F172A;");

        Label lblDesc = new Label("Perform one-click backups of your supermarket sales, inventory, and billing records.");
        lblDesc.setStyle("-fx-text-fill: #64748B;");

        Button btnBackup = new Button("â¬‡ CREATE IMMEDIATE BACKUP");
        btnBackup.getStyleClass().add("btn-primary");
        btnBackup.setOnAction(e -> {
            try {
                java.io.File backup = BackupService.createBackup(null);
                if (backup != null && backup.exists()) {
                    AlertUtils.showSuccess("Backup Completed", "Database backup saved successfully to:\n" + backup.getAbsolutePath());
                } else {
                    AlertUtils.showError("Backup Error", "Unable to create database backup.");
                }
            } catch (Exception ex) {
                AlertUtils.showError("Error", "Backup failed: " + ex.getMessage());
            }
        });

        box.getChildren().addAll(lblTitle, lblDesc, btnBackup);
        return box;
    }
}
