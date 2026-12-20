package com.cooldrinks.erp.ui.views;

import com.cooldrinks.erp.config.AppConfig;
import com.cooldrinks.erp.repository.CustomerRepository;
import com.cooldrinks.erp.repository.ProductRepository;
import com.cooldrinks.erp.repository.SupplierRepository;
import com.cooldrinks.erp.service.BackupService;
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
        VBox root = new VBox(20);
        root.setPadding(new Insets(20));

        Label lblTitle = new Label("DATA MANAGEMENT CENTER (IMPORT / EXPORT / BACKUP)");
        lblTitle.setStyle("-fx-font-size: 20px; -fx-font-weight: bold; -fx-text-fill: #0F172A;");

        ScrollPane scrollPane = new ScrollPane();
        scrollPane.setFitToWidth(true);
        scrollPane.setStyle("-fx-background-color: transparent; -fx-background: transparent;");

        VBox contentBox = new VBox(20);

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
        VBox cardBackupRestore = new VBox(15);
        cardBackupRestore.setStyle("-fx-background-color: #FFFFFF; -fx-padding: 20px; -fx-background-radius: 12px; -fx-border-color: #E2E8F0; -fx-effect: dropshadow(three-pass-box, rgba(0,0,0,0.03), 5, 0, 0, 2);");

        Label lblSysHead = new Label("System Database Backup & Restore (.db)");
        lblSysHead.setGraphic(com.cooldrinks.erp.ui.IconFactory.createCardIcon("database", "#2563EB"));
        lblSysHead.setStyle("-fx-font-size: 16px; -fx-font-weight: bold; -fx-text-fill: #1E293B;");

        Label lblSysDesc = new Label("Perform complete binary backup of the SQLite database containing all bills, ledgers, routes, settings, and transactions. Restore anytime from a backup file.");
        lblSysDesc.setWrapText(true);
        lblSysDesc.setStyle("-fx-text-fill: #64748B; -fx-font-size: 13px;");

        Label lblPath = new Label("Default Backup Directory: " + AppConfig.getBackupDirectory());
        lblPath.setStyle("-fx-font-size: 11px; -fx-font-weight: bold; -fx-text-fill: #475569;");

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

        // Card 5: Portable Computer-to-Computer Transfer (.zip with DB + Photos + Logo)
        VBox cardPortable = new VBox(12);
        cardPortable.setStyle("-fx-background-color: #FFFFFF; -fx-padding: 20px; -fx-background-radius: 12px; -fx-border-color: #BFDBFE; -fx-border-width: 1.5px; -fx-border-radius: 12px;");

        Label lblPortHead = new Label("Portable Data Transfer (Move to Another Computer)");
        lblPortHead.setStyle("-fx-font-size: 16px; -fx-font-weight: 800; -fx-text-fill: #1D4ED8;");

        Label lblPortDesc = new Label("Export everything (database, bills, stock, customers, suppliers, product photos & shop logo) into one .zip file, then import that .zip on your other Windows or Mac computer.");
        lblPortDesc.setWrapText(true);
        lblPortDesc.setStyle("-fx-text-fill: #475569; -fx-font-size: 13px;");

        Button btnExportZip = new Button("Export Portable Data (.zip)");
        btnExportZip.getStyleClass().add("btn-primary");
        btnExportZip.setStyle("-fx-padding: 10px 18px; -fx-font-weight: bold;");
        btnExportZip.setOnAction(e -> {
            FileChooser chooser = new FileChooser();
            chooser.setTitle("Save Portable Data Bundle (.zip)");
            chooser.setInitialFileName("Annachi_POS_Data_" + java.time.LocalDate.now() + ".zip");
            chooser.getExtensionFilters().add(new FileChooser.ExtensionFilter("Portable Backup (*.zip)", "*.zip"));
            File dest = chooser.showSaveDialog(root.getScene().getWindow());
            if (dest != null) {
                if (!dest.getName().toLowerCase().endsWith(".zip")) {
                    dest = new File(dest.getParentFile(), dest.getName() + ".zip");
                }
                try {
                    BackupService.exportPortableBundle(dest);
                    AlertUtils.showSuccess("Portable Export Complete",
                            "All store data & photos exported to:\n\n" + dest.getAbsolutePath()
                                    + "\n\nCopy this .zip file to your other computer and click 'Import Portable Data (.zip)'.");
                } catch (Exception ex) {
                    AlertUtils.showError("Export Error", "Failed to export portable data: " + ex.getMessage());
                }
            }
        });

        Button btnImportZip = new Button("Import Portable Data (.zip)");
        btnImportZip.getStyleClass().add("btn-success");
        btnImportZip.setStyle("-fx-padding: 10px 18px; -fx-font-weight: bold;");
        btnImportZip.setOnAction(e -> {
            FileChooser chooser = new FileChooser();
            chooser.setTitle("Select Portable Data Bundle (.zip)");
            chooser.getExtensionFilters().add(new FileChooser.ExtensionFilter("Portable Backup (*.zip)", "*.zip"));
            File src = chooser.showOpenDialog(root.getScene().getWindow());
            if (src != null) {
                boolean confirm = AlertUtils.showConfirmation("Import Portable Data",
                        "Import all data, product photos, and settings from:\n\n" + src.getName()
                                + "\n\nExisting data on this computer will be replaced (a safety backup is saved first). Continue?");
                if (confirm) {
                    if (BackupService.importPortableBundle(src)) {
                        AlertUtils.showSuccess("Import Successful",
                                "All data and photos imported successfully!\nPlease restart the app to reload all screens with the imported data.");
                    } else {
                        AlertUtils.showError("Import Failed", "Could not import from the selected .zip file. Make sure it was exported from this app.");
                    }
                }
            }
        });

        HBox portButtons = new HBox(12, btnExportZip, btnImportZip);
        cardPortable.getChildren().addAll(lblPortHead, lblPortDesc, portButtons);

        contentBox.getChildren().addAll(cardPortable, masterGrid, cardBackupRestore);
        scrollPane.setContent(contentBox);

        root.getChildren().addAll(lblTitle, scrollPane);
        VBox.setVgrow(scrollPane, Priority.ALWAYS);

        return root;
    }

    private VBox createCard(String title, String desc, String colorHex,
                           String btn1Text, javafx.event.EventHandler<javafx.event.ActionEvent> btn1Action,
                           String btn2Text, javafx.event.EventHandler<javafx.event.ActionEvent> btn2Action,
                           String btn3Text, javafx.event.EventHandler<javafx.event.ActionEvent> btn3Action) {
        VBox card = new VBox(12);
        card.setStyle("-fx-background-color: #FFFFFF; -fx-padding: 18px; -fx-background-radius: 12px; -fx-border-color: #E2E8F0; -fx-effect: dropshadow(three-pass-box, rgba(0,0,0,0.03), 5, 0, 0, 2);");

        Label lblHead = new Label(title);
        lblHead.setStyle("-fx-font-size: 15px; -fx-font-weight: bold; -fx-text-fill: " + colorHex + ";");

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
