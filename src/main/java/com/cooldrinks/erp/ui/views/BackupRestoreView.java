package com.cooldrinks.erp.ui.views;

import com.cooldrinks.erp.config.AppConfig;
import com.cooldrinks.erp.repository.CustomerRepository;
import com.cooldrinks.erp.repository.ProductRepository;
import com.cooldrinks.erp.repository.SupplierRepository;
import com.cooldrinks.erp.service.BackupService;
import com.cooldrinks.erp.ui.IconFactory;
import com.cooldrinks.erp.ui.components.PageHeader;
import com.cooldrinks.erp.utils.AlertUtils;
import com.cooldrinks.erp.utils.ExcelCustomerImporter;
import com.cooldrinks.erp.utils.ExcelProductImporter;
import com.cooldrinks.erp.utils.ExcelSupplierImporter;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.*;
import javafx.scene.layout.*;
import javafx.stage.FileChooser;

import java.io.File;

public class BackupRestoreView {

    private final ProductRepository productRepository = new ProductRepository();
    private final CustomerRepository customerRepository = new CustomerRepository();
    private final SupplierRepository supplierRepository = new SupplierRepository();

    public Node getView() {
        VBox root = new VBox(18);
        root.getStyleClass().add("page-container");

        PageHeader header = new PageHeader(
                "Data Management & Backups",
                "Export/import master Excel sheets and create encrypted store backups (.apos / .zip / .db)");

        ScrollPane scrollPane = new ScrollPane();
        scrollPane.setFitToWidth(true);
        scrollPane.getStyleClass().add("hidden-scroll");
        scrollPane.setStyle("-fx-background-color: transparent; -fx-background: transparent;");

        VBox contentBox = new VBox(18);

        // Grid for 3 Master Cards (Products, Customers, Suppliers)
        GridPane masterGrid = new GridPane();
        masterGrid.setHgap(20);
        masterGrid.setVgap(20);

        ColumnConstraints col1 = new ColumnConstraints();
        col1.setPercentWidth(33.33);
        ColumnConstraints col2 = new ColumnConstraints();
        col2.setPercentWidth(33.33);
        ColumnConstraints col3 = new ColumnConstraints();
        col3.setPercentWidth(33.33);
        masterGrid.getColumnConstraints().addAll(col1, col2, col3);

        // Card 1: Products Excel
        VBox cardProducts = createCard("Products Master Data",
            "Export products catalog to Excel, edit items/prices/stocks offline, and import back.",
            "#2563EB",
            "Export Products Excel", e -> exportProducts(root),
            "Import Products Excel", e -> importProducts(root),
            "Sample Products Template", e -> sampleProducts(root)
        );

        // Card 2: Customers Excel
        VBox cardCustomers = createCard("Customers Master Data",
            "Export customers catalog to Excel, modify balances/credit limits, and import back.",
            "#059669",
            "Export Customers Excel", e -> exportCustomers(root),
            "Import Customers Excel", e -> importCustomers(root),
            "Sample Customers Template", e -> sampleCustomers(root)
        );

        // Card 3: Suppliers Excel
        VBox cardSuppliers = createCard("Suppliers Master Data",
            "Export supplier list to Excel, update GSTIN/mobiles, and import new suppliers.",
            "#D97706",
            "Export Suppliers Excel", e -> exportSuppliers(root),
            "Import Suppliers Excel", e -> importSuppliers(root),
            "Sample Suppliers Template", e -> sampleSuppliers(root)
        );

        masterGrid.add(cardProducts, 0, 0);
        masterGrid.add(cardCustomers, 1, 0);
        masterGrid.add(cardSuppliers, 2, 0);

        // Card 4: SQLite System Backup & Restore
        VBox cardBackupRestore = new VBox(14);
        cardBackupRestore.getStyleClass().add("surface-card");
        cardBackupRestore.setPadding(new Insets(18));

        Label lblSysHead = new Label("System Database Backup & Restore (.db)");
        lblSysHead.setGraphic(IconFactory.createCardIcon("database", "#2563EB"));
        lblSysHead.getStyleClass().add("section-title");

        Label lblSysDesc = new Label("Perform complete binary backup of the SQLite database containing all bills, ledgers, routes, settings, and transactions. Restore anytime from a backup file.");
        lblSysDesc.setWrapText(true);
        lblSysDesc.getStyleClass().add("supporting-text");

        Label lblPath = new Label("Default Backup Directory: " + AppConfig.getBackupDirectory());
        lblPath.getStyleClass().add("form-label");

        HBox sysButtons = new HBox(15);
        Button btnDoBackup = new Button("BACKUP DATABASE NOW (.db)");
        btnDoBackup.setGraphic(com.cooldrinks.erp.ui.IconFactory.createSidebarIcon("database", "#FFFFFF"));
        btnDoBackup.getStyleClass().add("btn-primary");
        btnDoBackup.setStyle("-fx-padding: 10px 18px; -fx-font-weight: bold;");
        btnDoBackup.setOnAction(e -> {
            try {
                File backupFile = BackupService.createBackup(AppConfig.getBackupDirectory());
                AlertUtils.showSuccess("Backup Created", "Successfully created database backup file:\n\n" + backupFile.getAbsolutePath());
            } catch (Exception ex) {
                AlertUtils.showError("Backup Error", "Failed to create database backup: " + ex.getMessage());
            }
        });

        Button btnDoRestore = new Button("RESTORE DATABASE FROM FILE (.db)");
        btnDoRestore.setGraphic(com.cooldrinks.erp.ui.IconFactory.createSidebarIcon("refresh", "#FFFFFF"));
        btnDoRestore.getStyleClass().add("btn-danger");
        btnDoRestore.setStyle("-fx-padding: 10px 18px; -fx-font-weight: bold;");
        btnDoRestore.setOnAction(e -> {
            FileChooser chooser = new FileChooser();
            chooser.setTitle("Select SQLite Backup File (.db)");
            chooser.getExtensionFilters().add(new FileChooser.ExtensionFilter("Database Backup Files", "*.db"));
            File selectedFile = chooser.showOpenDialog(root.getScene().getWindow());
            if (selectedFile != null) {
                boolean confirm = AlertUtils.showConfirmation("Confirm Restore", "Are you sure you want to restore database from:\n\n" + selectedFile.getName() + "\n\nCurrent data will be overwritten.");
                if (confirm) {
                    if (BackupService.restoreBackup(selectedFile)) {
                        AlertUtils.showSuccess("Restore Successful", "Database restored successfully! Please restart application if needed.");
                    } else {
                        AlertUtils.showError("Restore Failed", "Unable to restore database from selected file.");
                    }
                }
            }
        });

        Button btnResetData = new Button("CLEAR ALL DUMMY DATA (FRESH START)");
        btnResetData.setGraphic(com.cooldrinks.erp.ui.IconFactory.createSidebarIcon("delete", "#FFFFFF"));
        btnResetData.setStyle("-fx-background-color: #DC2626; -fx-text-fill: white; -fx-padding: 10px 18px; -fx-font-weight: bold; -fx-cursor: hand;");
        btnResetData.setOnAction(e -> {
            boolean confirm = AlertUtils.showConfirmation("Clear All Dummy Data",
                "Are you sure you want to clear ALL dummy products, customers, suppliers, sales, purchases, and ledgers?\n\nThis will reset the database to a completely fresh state for real client data entry.");
            if (confirm) {
                if (com.cooldrinks.erp.database.DatabaseInitializer.resetDatabaseToFreshState()) {
                    AlertUtils.showSuccess("Database Reset", "All dummy data cleared successfully! Database is now fresh and ready for client data entry.");
                } else {
                    AlertUtils.showError("Reset Failed", "Could not reset database.");
                }
            }
        });

        sysButtons.getChildren().addAll(btnDoBackup, btnDoRestore, btnResetData);
        cardBackupRestore.getChildren().addAll(lblSysHead, lblSysDesc, lblPath, sysButtons);

        // Card 5: One-Click Secure Encrypted Database Export / Import (Any Computer)
        VBox cardPortable = new VBox(12);
        cardPortable.getStyleClass().add("surface-card");
        cardPortable.setPadding(new Insets(18));

        Label lblPortHead = new Label("One-Click Secure Database Export & Import (Any Computer)");
        lblPortHead.getStyleClass().add("section-title");
        lblPortHead.setStyle("-fx-text-fill: #1D4ED8;");

        Label lblPortDesc = new Label("Export an AES-256 encrypted, SHA-256 verified store backup (.apos) containing all bills, products, stock, customers, suppliers, electricity logs, photos & logo. Import with one click on any Windows or Mac computer.");
        lblPortDesc.setWrapText(true);
        lblPortDesc.getStyleClass().add("supporting-text");

        PasswordField txtBackupPass = new PasswordField();
        txtBackupPass.setPromptText("Optional lock password (leave blank for instant 1-Click Auto-Secure)");
        txtBackupPass.setPrefWidth(360);

        Button btnOneClickExport = new Button("1-Click Secure Export (.apos)");
        btnOneClickExport.getStyleClass().add("btn-primary");
        btnOneClickExport.setStyle("-fx-padding: 10px 18px; -fx-font-weight: bold;");
        btnOneClickExport.setOnAction(e -> {
            FileChooser chooser = new FileChooser();
            chooser.setTitle("Save Secure Store Backup (.apos)");
            chooser.setInitialFileName("Annachi_POS_Secure_" + java.time.LocalDate.now() + ".apos");
            chooser.getExtensionFilters().add(new FileChooser.ExtensionFilter("Annachi Secure Backup (*.apos)", "*.apos"));
            File dest = chooser.showSaveDialog(root.getScene().getWindow());
            if (dest != null) {
                if (!dest.getName().toLowerCase().endsWith(".apos")) {
                    dest = new File(dest.getParentFile(), dest.getName() + ".apos");
                }
                try {
                    String pass = txtBackupPass.getText();
                    BackupService.exportSecureBundle(dest, pass);
                    AlertUtils.showSuccess("Secure Export Complete",
                            "AES-256 encrypted store backup saved to:\n\n" + dest.getAbsolutePath()
                                    + "\n\nCopy this .apos file to any computer and click '1-Click Secure Import'.");
                } catch (Exception ex) {
                    AlertUtils.showError("Export Error", "Failed to export secure backup: " + ex.getMessage());
                }
            }
        });

        Button btnOneClickImport = new Button("1-Click Secure Import (.apos / .zip / .db)");
        btnOneClickImport.getStyleClass().add("btn-success");
        btnOneClickImport.setStyle("-fx-padding: 10px 18px; -fx-font-weight: bold;");
        btnOneClickImport.setOnAction(e -> {
            FileChooser chooser = new FileChooser();
            chooser.setTitle("Select Store Backup (.apos / .zip / .db)");
            chooser.getExtensionFilters().addAll(
                    new FileChooser.ExtensionFilter("All POS Backups (*.apos, *.zip, *.db)", "*.apos", "*.zip", "*.db"),
                    new FileChooser.ExtensionFilter("Secure Backup (*.apos)", "*.apos"),
                    new FileChooser.ExtensionFilter("Portable Backup (*.zip)", "*.zip"));
            File src = chooser.showOpenDialog(root.getScene().getWindow());
            if (src != null) {
                boolean confirm = AlertUtils.showConfirmation("One-Click Secure Import",
                        "Verify & import all store data, photos, and settings from:\n\n" + src.getName()
                                + "\n\nA safety snapshot of this PC's current database is saved automatically first. Continue?");
                if (confirm) {
                    String pass = txtBackupPass.getText();
                    if (BackupService.requiresCustomPassword(src) && (pass == null || pass.isBlank())) {
                        TextInputDialog dlg = new TextInputDialog();
                        dlg.setTitle("Backup Password Required");
                        dlg.setHeaderText("This secure backup is locked with a custom password.");
                        dlg.setContentText("Enter backup password:");
                        pass = dlg.showAndWait().orElse("");
                    }
                    BackupService.ImportResult res = BackupService.importAnyBackup(src, pass);
                    if (res.ok()) {
                        AlertUtils.showSuccess("Import Successful",
                                res.message() + "\n\nPlease restart the app to reload all screens with the imported data.");
                    } else {
                        AlertUtils.showError("Import Failed", res.message());
                    }
                }
            }
        });

        HBox portButtons = new HBox(12, btnOneClickExport, btnOneClickImport);
        HBox passRow = new HBox(10, new Label("Security Key:"), txtBackupPass);
        passRow.setAlignment(Pos.CENTER_LEFT);
        cardPortable.getChildren().addAll(lblPortHead, lblPortDesc, passRow, portButtons);

        contentBox.getChildren().addAll(cardPortable, masterGrid, cardBackupRestore);
        scrollPane.setContent(contentBox);

        root.getChildren().addAll(header, scrollPane);
        VBox.setVgrow(scrollPane, Priority.ALWAYS);

        return root;
    }

    private VBox createCard(String title, String desc, String colorHex,
                           String btn1Text, javafx.event.EventHandler<javafx.event.ActionEvent> btn1Action,
                           String btn2Text, javafx.event.EventHandler<javafx.event.ActionEvent> btn2Action,
                           String btn3Text, javafx.event.EventHandler<javafx.event.ActionEvent> btn3Action) {
        VBox card = new VBox(12);
        card.getStyleClass().add("surface-card");
        card.setPadding(new Insets(18));

        Label lblHead = new Label(title);
        lblHead.getStyleClass().add("section-title");
        lblHead.setStyle("-fx-text-fill: " + colorHex + ";");

        Label lblDesc = new Label(desc);
        lblDesc.setWrapText(true);
        lblDesc.setMinHeight(40);
        lblDesc.setStyle("-fx-text-fill: #64748B; -fx-font-size: 12px;");

        Button b1 = new Button(btn1Text);
        b1.setMaxWidth(Double.MAX_VALUE);
        b1.getStyleClass().add("btn-primary");
        b1.setOnAction(btn1Action);

        Button b2 = new Button(btn2Text);
        b2.setMaxWidth(Double.MAX_VALUE);
        b2.getStyleClass().add("btn-success");
        b2.setOnAction(btn2Action);

        Button b3 = new Button(btn3Text);
        b3.setMaxWidth(Double.MAX_VALUE);
        b3.getStyleClass().add("btn-subtle");
        b3.setOnAction(btn3Action);

        card.getChildren().addAll(lblHead, lblDesc, b1, b2, b3);
        return card;
    }

    private void exportProducts(Node parent) {
        FileChooser chooser = new FileChooser();
        chooser.setTitle("Export Products Excel");
        chooser.setInitialFileName("products_export_" + System.currentTimeMillis() + ".xlsx");
        chooser.getExtensionFilters().add(new FileChooser.ExtensionFilter("Excel Files", "*.xlsx"));
        File file = chooser.showSaveDialog(parent.getScene().getWindow());
        if (file != null) {
            boolean ok = ExcelProductImporter.exportProductsToExcel(file, productRepository);
            if (ok) AlertUtils.showSuccess("Exported", "Products exported to Excel successfully.");
            else AlertUtils.showError("Export Failed", "Unable to export products.");
        }
    }

    private void importProducts(Node parent) {
        FileChooser chooser = new FileChooser();
        chooser.setTitle("Import Products Excel");
        chooser.getExtensionFilters().add(new FileChooser.ExtensionFilter("Excel Files", "*.xlsx", "*.xls"));
        File file = chooser.showOpenDialog(parent.getScene().getWindow());
        if (file != null) {
            ExcelProductImporter.ImportResult res = ExcelProductImporter.importProductsFromExcel(file, productRepository);
            if (res.getSuccessCount() > 0) {
                AlertUtils.showSuccess("Import Success", String.format("Imported %d products successfully! (Failed: %d)", res.getSuccessCount(), res.getFailedCount()));
            } else {
                AlertUtils.showError("Import Failed", "No products imported. Errors: " + String.join("\n", res.getErrors()));
            }
        }
    }

    private void sampleProducts(Node parent) {
        FileChooser chooser = new FileChooser();
        chooser.setTitle("Save Products Sample Template");
        chooser.setInitialFileName("Sample_Products_Template.xlsx");
        chooser.getExtensionFilters().add(new FileChooser.ExtensionFilter("Excel Files", "*.xlsx"));
        File file = chooser.showSaveDialog(parent.getScene().getWindow());
        if (file != null) {
            boolean ok = ExcelProductImporter.generateSampleTemplate(file);
            if (ok) AlertUtils.showSuccess("Saved", "Products sample template saved to " + file.getName());
            else AlertUtils.showError("Save Failed", "Could not generate sample template.");
        }
    }

    private void exportCustomers(Node parent) {
        FileChooser chooser = new FileChooser();
        chooser.setTitle("Export Customers Excel");
        chooser.setInitialFileName("customers_export_" + System.currentTimeMillis() + ".xlsx");
        chooser.getExtensionFilters().add(new FileChooser.ExtensionFilter("Excel Files", "*.xlsx"));
        File file = chooser.showSaveDialog(parent.getScene().getWindow());
        if (file != null) {
            boolean ok = ExcelCustomerImporter.exportCustomersToExcel(file, customerRepository);
            if (ok) AlertUtils.showSuccess("Exported", "Customers exported to Excel successfully.");
            else AlertUtils.showError("Export Failed", "Unable to export customers.");
        }
    }

    private void importCustomers(Node parent) {
        FileChooser chooser = new FileChooser();
        chooser.setTitle("Import Customers Excel");
        chooser.getExtensionFilters().add(new FileChooser.ExtensionFilter("Excel Files", "*.xlsx", "*.xls"));
        File file = chooser.showOpenDialog(parent.getScene().getWindow());
        if (file != null) {
            ExcelCustomerImporter.ImportResult res = ExcelCustomerImporter.importCustomersFromExcel(file, customerRepository);
            if (res.getSuccessCount() > 0) {
                AlertUtils.showSuccess("Import Success", String.format("Imported %d customers successfully! (Failed: %d)", res.getSuccessCount(), res.getFailedCount()));
            } else {
                AlertUtils.showError("Import Failed", "No customers imported. Errors: " + String.join("\n", res.getErrors()));
            }
        }
    }

    private void sampleCustomers(Node parent) {
        FileChooser chooser = new FileChooser();
        chooser.setTitle("Save Customers Sample Template");
        chooser.setInitialFileName("Sample_Customers_Template.xlsx");
        chooser.getExtensionFilters().add(new FileChooser.ExtensionFilter("Excel Files", "*.xlsx"));
        File file = chooser.showSaveDialog(parent.getScene().getWindow());
        if (file != null) {
            boolean ok = ExcelCustomerImporter.generateSampleTemplate(file);
            if (ok) AlertUtils.showSuccess("Saved", "Customers sample template saved to " + file.getName());
            else AlertUtils.showError("Save Failed", "Could not generate sample template.");
        }
    }

    private void exportSuppliers(Node parent) {
        FileChooser chooser = new FileChooser();
        chooser.setTitle("Export Suppliers Excel");
        chooser.setInitialFileName("suppliers_export_" + System.currentTimeMillis() + ".xlsx");
        chooser.getExtensionFilters().add(new FileChooser.ExtensionFilter("Excel Files", "*.xlsx"));
        File file = chooser.showSaveDialog(parent.getScene().getWindow());
        if (file != null) {
            boolean ok = ExcelSupplierImporter.exportSuppliersToExcel(file, supplierRepository);
            if (ok) AlertUtils.showSuccess("Exported", "Suppliers exported to Excel successfully.");
            else AlertUtils.showError("Export Failed", "Unable to export suppliers.");
        }
    }

    private void importSuppliers(Node parent) {
        FileChooser chooser = new FileChooser();
        chooser.setTitle("Import Suppliers Excel");
        chooser.getExtensionFilters().add(new FileChooser.ExtensionFilter("Excel Files", "*.xlsx", "*.xls"));
        File file = chooser.showOpenDialog(parent.getScene().getWindow());
        if (file != null) {
            ExcelSupplierImporter.ImportResult res = ExcelSupplierImporter.importSuppliersFromExcel(file, supplierRepository);
            if (res.getSuccessCount() > 0) {
                AlertUtils.showSuccess("Import Success", String.format("Imported %d suppliers successfully! (Failed: %d)", res.getSuccessCount(), res.getFailedCount()));
            } else {
                AlertUtils.showError("Import Failed", "No suppliers imported. Errors: " + String.join("\n", res.getErrors()));
            }
        }
    }

    private void sampleSuppliers(Node parent) {
        FileChooser chooser = new FileChooser();
        chooser.setTitle("Save Suppliers Sample Template");
        chooser.setInitialFileName("Sample_Suppliers_Template.xlsx");
        chooser.getExtensionFilters().add(new FileChooser.ExtensionFilter("Excel Files", "*.xlsx"));
        File file = chooser.showSaveDialog(parent.getScene().getWindow());
        if (file != null) {
            boolean ok = ExcelSupplierImporter.generateSampleTemplate(file);
            if (ok) AlertUtils.showSuccess("Saved", "Suppliers sample template saved to " + file.getName());
            else AlertUtils.showError("Save Failed", "Could not generate sample template.");
        }
    }
}
