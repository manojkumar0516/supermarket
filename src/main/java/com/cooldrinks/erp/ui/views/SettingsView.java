package com.cooldrinks.erp.ui.views;

import com.cooldrinks.erp.config.AppConfig;
import com.cooldrinks.erp.database.DatabaseInitializer;
import com.cooldrinks.erp.model.Category;
import com.cooldrinks.erp.model.CompanySettings;
import com.cooldrinks.erp.model.User;
import com.cooldrinks.erp.repository.CategoryRepository;
import com.cooldrinks.erp.repository.SettingsRepository;
import com.cooldrinks.erp.repository.UserRepository;
import com.cooldrinks.erp.service.AppUpdateService;
import com.cooldrinks.erp.service.BackupService;
import com.cooldrinks.erp.service.CatalogSyncService;
import com.cooldrinks.erp.service.ReceiptPrinter;
import com.cooldrinks.erp.ui.IconFactory;
import com.cooldrinks.erp.ui.components.DataTable;
import com.cooldrinks.erp.ui.components.FormField;
import com.cooldrinks.erp.ui.components.FormSection;
import com.cooldrinks.erp.ui.components.Notification;
import com.cooldrinks.erp.ui.components.PageHeader;
import com.cooldrinks.erp.ui.components.StatusBadge;
import com.cooldrinks.erp.utils.AlertUtils;
import com.cooldrinks.erp.utils.FormatUtils;
import javafx.application.Platform;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.*;
import javafx.scene.image.ImageView;
import javafx.scene.layout.*;
import javafx.stage.FileChooser;

import java.io.File;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.util.List;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.Supplier;

public class SettingsView {
    private final SettingsRepository settingsRepository = new SettingsRepository();
    private final UserRepository userRepository = new UserRepository();

    public Node getView() {
        VBox root = new VBox(16);
        root.getStyleClass().add("page-container");

        PageHeader header = new PageHeader(
                "Settings",
                "Configure store identity, billing rules, loyalty, thermal printers, users, backups, and software updates");

        TabPane tabPane = new TabPane();
        tabPane.setTabClosingPolicy(TabPane.TabClosingPolicy.UNAVAILABLE);
        tabPane.getStyleClass().add("surface-card");
        VBox.setVgrow(tabPane, Priority.ALWAYS);

        Tab tabShop = new Tab("Shop Details", createShopDetailsTab());
        Tab tabBilling = new Tab("Billing Settings", createBillingSettingsTab());
        Tab tabLoyalty = new Tab("Loyalty Points", createLoyaltySettingsTab());
        Tab tabPrinter = new Tab("Printer Settings", createPrinterSettingsTab());
        Tab tabTax = new Tab("GST Info", createTaxSettingsTab());
        Tab tabUsers = new Tab("User Management", createUserManagementTab());
        Tab tabBackup = new Tab("Backup & Restore", createBackupRestoreTab());
        Tab tabUpdates = new Tab("App Updates", createUpdatesTab());

        tabPane.getTabs().addAll(tabShop, tabBilling, tabLoyalty, tabPrinter, tabTax, tabUsers, tabBackup, tabUpdates);
        root.getChildren().addAll(header, tabPane);
        return root;
    }

    private ScrollPane wrapTabScroll(Node content) {
        ScrollPane scroll = new ScrollPane(content);
        scroll.setFitToWidth(true);
        scroll.getStyleClass().add("hidden-scroll");
        scroll.setStyle("-fx-background-color: transparent; -fx-background: transparent;");
        return scroll;
    }

    private Node createShopDetailsTab() {
        CompanySettings company = settingsRepository.getCompanySettings();

        TextField txtName = new TextField(company.getCompanyName() != null ? company.getCompanyName() : "ANNACHI SUPERMARKET");
        TextField txtPhone = new TextField(company.getPhone() != null && !company.getPhone().isBlank() ? company.getPhone() : "+91 9585150200");
        TextField txtEmail = new TextField(company.getEmail() != null ? company.getEmail() : "");
        TextField txtAddress = new TextField(company.getAddress() != null ? company.getAddress() : "");
        TextField txtCity = new TextField(company.getCity() != null ? company.getCity() : "");
        TextField txtGstin = new TextField(company.getGstin() != null ? company.getGstin() : "");
        TextField txtUpiId = new TextField(company.getUpiId() != null && !company.getUpiId().isBlank()
                ? company.getUpiId() : ReceiptPrinter.DEFAULT_UPI_ID);

        FormSection detailsSection = new FormSection(
                "Store & Tax Identity",
                "Printed on thermal receipts, A4 invoices, and UPI payment QR codes",
                2);
        detailsSection.add(new FormField("Store / Shop Name", true, txtName), 0, 0);
        detailsSection.add(new FormField("WhatsApp / Phone", false, txtPhone), 1, 0);
        detailsSection.add(new FormField("Email Address", false, txtEmail), 0, 1);
        detailsSection.add(new FormField("GSTIN / Tax ID", false, txtGstin), 1, 1);
        detailsSection.add(new FormField("Shop Address", false, txtAddress), 0, 2);
        detailsSection.add(new FormField("City / Town", false, txtCity), 1, 2);
        detailsSection.add(new FormField("UPI ID (QR Pay)", false, "Used for dynamic QR codes on bills", txtUpiId), 0, 3, 2, 1);
        HBox.setHgrow(detailsSection, Priority.ALWAYS);

        VBox logoCard = new VBox(12);
        logoCard.setAlignment(Pos.TOP_CENTER);
        logoCard.setPrefWidth(220);
        logoCard.setMinWidth(220);
        logoCard.getStyleClass().add("form-section");

        Label lblLogoTitle = new Label("Receipt Logo");
        lblLogoTitle.getStyleClass().add("form-section-title");

        ImageView imgLogo = new ImageView();
        imgLogo.setFitWidth(120);
        imgLogo.setFitHeight(120);
        imgLogo.setPreserveRatio(true);

        Label lblNoLogo = new Label("No Logo Set\n(Shown on Bills)");
        lblNoLogo.getStyleClass().add("supporting-text");
        lblNoLogo.setStyle("-fx-text-alignment: center;");

        StackPane logoPreviewBox = new StackPane(lblNoLogo, imgLogo);
        logoPreviewBox.setPrefSize(140, 140);
        logoPreviewBox.getStyleClass().add("image-upload-preview");

        final String[] currentLogoPath = new String[]{company.getLogoPath()};
        Runnable refreshLogo = () -> {
            javafx.scene.image.Image fallbackOrCustom = AppConfig.loadLogoImage(currentLogoPath[0]);
            if (fallbackOrCustom != null) {
                imgLogo.setImage(fallbackOrCustom);
                lblNoLogo.setVisible(false);
                return;
            }
            imgLogo.setImage(null);
            lblNoLogo.setVisible(true);
        };
        refreshLogo.run();

        Button btnUploadLogo = new Button("Upload Logo");
        btnUploadLogo.setGraphic(IconFactory.createSidebarIcon("upload", "#334155"));
        btnUploadLogo.getStyleClass().add("btn-subtle");
        btnUploadLogo.setMaxWidth(Double.MAX_VALUE);
        btnUploadLogo.setOnAction(e -> {
            FileChooser fc = new FileChooser();
            fc.setTitle("Select Shop Logo Image");
            fc.getExtensionFilters().add(new FileChooser.ExtensionFilter("Images (*.png, *.jpg, *.jpeg)", "*.png", "*.jpg", "*.jpeg"));
            File sel = fc.showOpenDialog(logoCard.getScene().getWindow());
            if (sel != null) {
                try {
                    String ext = "";
                    int dot = sel.getName().lastIndexOf('.');
                    if (dot > 0) ext = sel.getName().substring(dot);
                    File dest = new File(AppConfig.getImagesDirectory(), "shop_logo_" + System.currentTimeMillis() + ext);
                    Files.copy(sel.toPath(), dest.toPath(), StandardCopyOption.REPLACE_EXISTING);
                    currentLogoPath[0] = dest.getAbsolutePath();
                    refreshLogo.run();
                } catch (Exception ex) {
                    AlertUtils.showError("Logo Error", "Failed to save logo: " + ex.getMessage());
                }
            }
        });

        Button btnRemoveLogo = new Button("Remove Logo");
        btnRemoveLogo.getStyleClass().add("btn-link");
        btnRemoveLogo.setStyle("-fx-text-fill: #DC2626;");
        btnRemoveLogo.setOnAction(e -> {
            currentLogoPath[0] = null;
            refreshLogo.run();
        });

        logoCard.getChildren().addAll(lblLogoTitle, logoPreviewBox, btnUploadLogo, btnRemoveLogo);

        HBox contentRow = new HBox(20, detailsSection, logoCard);
        contentRow.setAlignment(Pos.TOP_LEFT);

        Button btnSave = new Button("Save Shop Details");
        btnSave.getStyleClass().add("btn-primary");
        btnSave.setOnAction(e -> {
            CompanySettings fresh = settingsRepository.getCompanySettings();
            fresh.setCompanyName(txtName.getText().trim());
            fresh.setPhone(txtPhone.getText().trim());
            fresh.setEmail(txtEmail.getText().trim());
            fresh.setAddress(txtAddress.getText().trim());
            fresh.setCity(txtCity.getText().trim());
            fresh.setGstin(txtGstin.getText().trim());
            fresh.setUpiId(txtUpiId.getText().trim());
            fresh.setLogoPath(currentLogoPath[0]);
            if (settingsRepository.saveOrUpdate(fresh)) {
                Notification.success("Shop details and receipt logo updated.");
            } else {
                AlertUtils.showError("Save Failed", "Could not save shop details.");
            }
        });

        VBox box = new VBox(16, contentRow, btnSave);
        box.setPadding(new Insets(20));
        return wrapTabScroll(box);
    }

    private Node createBillingSettingsTab() {
        CompanySettings company = settingsRepository.getCompanySettings();

        TextField txtPrefix = new TextField(company.getInvoicePrefix() != null ? company.getInvoicePrefix() : "INV-");
        Spinner<Integer> spinStart = new Spinner<>(1, 999999, company.getStartingInvoiceNo());
        spinStart.setEditable(true);
        spinStart.setMaxWidth(Double.MAX_VALUE);

        CheckBox chkMobileRequired = new CheckBox("Customer mobile number required for every bill (all customers earn loyalty points)");
        chkMobileRequired.setSelected(company.isMobileRequired());

        FormSection section = new FormSection(
                "Invoice Numbering & Billing Counter",
                "Controls generated invoice numbers and mandatory customer capture",
                2);
        section.add(new FormField("Invoice Number Prefix", false, txtPrefix), 0, 0);
        section.add(new FormField("Starting Invoice Number", false, spinStart), 1, 0);
        section.add(chkMobileRequired, 0, 1, 2, 1);

        Button btnSave = new Button("Save Billing Settings");
        btnSave.getStyleClass().add("btn-primary");
        btnSave.setOnAction(e -> {
            CompanySettings fresh = settingsRepository.getCompanySettings();
            fresh.setInvoicePrefix(txtPrefix.getText().trim());
            fresh.setStartingInvoiceNo(spinStart.getValue());
            fresh.setMobileRequired(chkMobileRequired.isSelected());
            if (settingsRepository.saveOrUpdate(fresh)) {
                Notification.success("Billing settings saved.");
            } else {
                AlertUtils.showError("Save Failed", "Could not save billing settings.");
            }
        });

        VBox box = new VBox(16, section, btnSave);
        box.setPadding(new Insets(20));
        return wrapTabScroll(box);
    }

    private Node createLoyaltySettingsTab() {
        CompanySettings company = settingsRepository.getCompanySettings();

        CheckBox chkEnabled = new CheckBox("Give loyalty points to customers (needs customer mobile number on the bill)");
        chkEnabled.setSelected(company.isLoyaltyEnabled());
        TextField txtSpend = new TextField(FormatUtils.formatTwoDecimals(company.getLoyaltySpendPerPoint()));
        TextField txtValue = new TextField(FormatUtils.formatTwoDecimals(company.getLoyaltyPointValue()));
        TextField txtMin = new TextField(String.valueOf(company.getLoyaltyMinRedeem()));

        Label lblExample = new Label();
        lblExample.getStyleClass().add("points-hint");
        lblExample.setWrapText(true);
        Runnable example = () -> {
            try {
                double spend = Double.parseDouble(txtSpend.getText().trim());
                double value = Double.parseDouble(txtValue.getText().trim());
                int min = Integer.parseInt(txtMin.getText().trim());
                lblExample.setText("Example: When a bill reaches " + FormatUtils.formatCurrency(spend)
                        + "+, each category awards its configured points. "
                        + min + " points = " + FormatUtils.formatCurrency(min * value) + " off a later bill.");
            } catch (Exception ex) {
                lblExample.setText("Enter valid numbers only.");
            }
        };
        txtSpend.textProperty().addListener((o, a, b) -> example.run());
        txtValue.textProperty().addListener((o, a, b) -> example.run());
        txtMin.textProperty().addListener((o, a, b) -> example.run());
        example.run();

        FormSection generalSection = new FormSection(
                "General Loyalty Rules",
                "Default point earning and redemption rules when no category rate is set",
                3);
        generalSection.add(chkEnabled, 0, 0, 3, 1);
        generalSection.add(new FormField("Spend per 1 Point (Rs.)", true, txtSpend), 0, 1);
        generalSection.add(new FormField("Value per Point Redeemed (Rs.)", true, txtValue), 1, 1);
        generalSection.add(new FormField("Minimum Redeemable Points", true, txtMin), 2, 1);
        generalSection.add(lblExample, 0, 2, 3, 1);

        FormSection catSection = new FormSection(
                "Points by Category (Per Rs. 100 Spent)",
                "Example: Groceries = 1, Plastics = 2. Leave empty to use the general rate. Wholesale-price items earn no points.",
                3);
        Map<Category, TextField> rateFields = new LinkedHashMap<>();
        CategoryRepository catRepo = new CategoryRepository();
        int r = 0;
        for (Category c : catRepo.findAll()) {
            TextField tf = new TextField(c.getPointsPer100() == null ? "" : trimNumber(c.getPointsPer100()));
            tf.setPromptText("General rate");
            tf.setId("rate-" + c.getId());
            rateFields.put(c, tf);
            catSection.add(new FormField(c.getName(), false, tf), r % 3, r / 3);
            r++;
        }

        Button btnSave = new Button("Save Loyalty Settings");
        btnSave.getStyleClass().add("btn-primary");
        btnSave.setOnAction(e -> {
            try {
                double spend = Double.parseDouble(txtSpend.getText().trim());
                double value = Double.parseDouble(txtValue.getText().trim());
                int min = Integer.parseInt(txtMin.getText().trim());
                if (spend <= 0 || value <= 0 || min < 0) throw new NumberFormatException();
                Map<Category, Double> rates = new LinkedHashMap<>();
                for (var en : rateFields.entrySet()) {
                    String t = en.getValue().getText().trim();
                    if (t.isEmpty()) {
                        rates.put(en.getKey(), null);
                        continue;
                    }
                    double v;
                    try {
                        v = Double.parseDouble(t);
                    } catch (NumberFormatException bad) {
                        v = -1;
                    }
                    if (v < 0 || v > 100) {
                        AlertUtils.showWarning("Invalid Value", "Points for '" + en.getKey().getName() + "' must be a number from 0 to 100 (or empty).");
                        en.getValue().requestFocus();
                        return;
                    }
                    rates.put(en.getKey(), v);
                }
                for (var en : rates.entrySet()) catRepo.savePointsRate(en.getKey().getId(), en.getValue());
                CompanySettings fresh = settingsRepository.getCompanySettings();
                fresh.setLoyaltyEnabled(chkEnabled.isSelected());
                fresh.setLoyaltySpendPerPoint(spend);
                fresh.setLoyaltyPointValue(value);
                fresh.setLoyaltyMinRedeem(min);
                if (settingsRepository.saveOrUpdate(fresh)) {
                    Notification.success("Loyalty settings updated.");
                } else {
                    AlertUtils.showError("Not Saved", "Could not save loyalty settings.");
                }
            } catch (NumberFormatException ex) {
                AlertUtils.showWarning("Invalid Value", "Rupees per point and point value must be more than 0. Minimum points must be 0 or more.");
            }
        });

        VBox box = new VBox(16, generalSection, catSection, btnSave);
        box.setPadding(new Insets(20));
        return wrapTabScroll(box);
    }

    private static String trimNumber(double v) {
        return v == Math.rint(v) ? String.valueOf((long) v) : String.valueOf(v);
    }

    private Node createPrinterSettingsTab() {
        CompanySettings company = settingsRepository.getCompanySettings();

        final String DEFAULT = "System Default Printer";
        ComboBox<String> comboPrinter = new ComboBox<>();
        comboPrinter.getItems().addAll(ReceiptPrinter.PDF_PRINTER_OPTION, DEFAULT);
        comboPrinter.getItems().addAll(ReceiptPrinter.installedPrinters());
        String saved = company.getReceiptPrinter();
        comboPrinter.setValue(saved != null && comboPrinter.getItems().contains(saved) ? saved : ReceiptPrinter.PDF_PRINTER_OPTION);
        comboPrinter.setMaxWidth(Double.MAX_VALUE);

        ComboBox<String> comboPaper = new ComboBox<>();
        comboPaper.getItems().addAll("76 mm / 80 mm (3 inch) roll", "58 mm (2 inch) roll");
        comboPaper.getSelectionModel().select(company.getReceiptWidthMm() == 58 ? 1 : 0);
        comboPaper.setMaxWidth(Double.MAX_VALUE);

        ComboBox<String> comboBillLang = new ComboBox<>();
        comboBillLang.getItems().addAll("Tamil (தமிழ்)", "Tamil + English", "English");
        ReceiptPrinter.BillLanguage curLang = ReceiptPrinter.getBillLanguage();
        comboBillLang.getSelectionModel().select(
                curLang == ReceiptPrinter.BillLanguage.BILINGUAL ? 1
                        : (curLang == ReceiptPrinter.BillLanguage.EN ? 2 : 0));
        comboBillLang.setMaxWidth(Double.MAX_VALUE);

        ComboBox<String> comboLogoPrint = new ComboBox<>();
        comboLogoPrint.getItems().addAll("Without Logo (Default)", "With Shop Logo");
        comboLogoPrint.getSelectionModel().select(company.isPrintLogo() ? 1 : 0);
        comboLogoPrint.setMaxWidth(Double.MAX_VALUE);

        CheckBox chkAuto = new CheckBox("Print receipt automatically after every bill");
        chkAuto.setSelected(company.isAutoPrint());

        CheckBox chkEscPos = new CheckBox("Direct ESC/POS Mode (sharp 203 DPI raw thermal mode for TVS RP / Epson)");
        chkEscPos.setSelected(ReceiptPrinter.isEscPosDirect());

        FormSection printerSection = new FormSection(
                "Thermal Receipt Printer",
                "Install your printer in Windows or macOS first, select it below, and save settings. All bills are centered automatically on 58mm / 80mm rolls.",
                2);
        printerSection.add(new FormField("Receipt Printer", false, comboPrinter), 0, 0);
        printerSection.add(new FormField("Paper Roll Width", false, comboPaper), 1, 0);
        printerSection.add(new FormField("Bill Language", false, comboBillLang), 0, 1);
        printerSection.add(new FormField("Receipt Logo Option", false, comboLogoPrint), 1, 1);
        printerSection.add(chkAuto, 0, 2, 2, 1);
        printerSection.add(chkEscPos, 0, 3, 2, 1);

        Supplier<CompanySettings> collect = () -> {
            int langIdx = comboBillLang.getSelectionModel().getSelectedIndex();
            ReceiptPrinter.setBillLanguage(langIdx == 1 ? ReceiptPrinter.BillLanguage.BILINGUAL
                    : (langIdx == 2 ? ReceiptPrinter.BillLanguage.EN : ReceiptPrinter.BillLanguage.TA));
            ReceiptPrinter.setEscPosDirect(chkEscPos.isSelected());
            CompanySettings fresh = settingsRepository.getCompanySettings();
            fresh.setReceiptPrinter(DEFAULT.equals(comboPrinter.getValue()) ? null : comboPrinter.getValue());
            fresh.setReceiptWidthMm(comboPaper.getSelectionModel().getSelectedIndex() == 1 ? 58 : 80);
            fresh.setPrintLogo(comboLogoPrint.getSelectionModel().getSelectedIndex() == 1);
            fresh.setAutoPrint(chkAuto.isSelected());
            return fresh;
        };

        Button btnSave = new Button("Save Printer Settings");
        btnSave.getStyleClass().add("btn-primary");
        btnSave.setOnAction(e -> {
            if (settingsRepository.saveOrUpdate(collect.get())) {
                Notification.success("Printer settings saved.");
            } else {
                AlertUtils.showError("Not Saved", "Could not save printer settings.");
            }
        });

        Button btnPreview = new Button("Preview Sample Receipt");
        btnPreview.getStyleClass().add("btn-subtle");
        btnPreview.setOnAction(e -> {
            settingsRepository.saveOrUpdate(collect.get());
            ReceiptPrinter.preview(ReceiptPrinter.sampleSale(), btnPreview.getScene().getWindow());
        });

        Button btnOpenSamplePdf = new Button("Open Sample PDF");
        btnOpenSamplePdf.getStyleClass().add("btn-subtle");
        btnOpenSamplePdf.setOnAction(e -> {
            settingsRepository.saveOrUpdate(collect.get());
            var r = ReceiptPrinter.openPdf(
                    ReceiptPrinter.sampleSale(), btnOpenSamplePdf.getScene().getWindow(), ReceiptPrinter.getBillLanguage());
            if (!r.ok()) AlertUtils.showError("PDF", r.message());
        });

        Button btnTestPrint = new Button("Test Print");
        btnTestPrint.getStyleClass().add("btn-subtle");
        btnTestPrint.setOnAction(e -> {
            settingsRepository.saveOrUpdate(collect.get());
            var r = ReceiptPrinter.print(ReceiptPrinter.sampleSale(), btnTestPrint.getScene().getWindow(), false);
            if (r.ok()) Notification.success(r.message());
            else AlertUtils.showError("Test Print", r.message());
        });

        HBox btnRow = new HBox(10, btnSave, btnPreview, btnOpenSamplePdf, btnTestPrint);
        btnRow.setAlignment(Pos.CENTER_LEFT);

        VBox box = new VBox(16, printerSection, btnRow);
        box.setPadding(new Insets(20));
        return wrapTabScroll(box);
    }

    private Node createTaxSettingsTab() {
        CompanySettings company = settingsRepository.getCompanySettings();
        FormSection section = new FormSection(
                "How GST is Calculated",
                "Selling prices follow Indian MRP GST-inclusive billing",
                1);

        Label body = new Label(
                "• Selling prices are GST-inclusive (like MRP). The bill total equals price × quantity.\n"
                        + "• GST inside each price is computed per line item and split equally into CGST and SGST.\n"
                        + "• Each product carries its own GST rate (0%, 5%, 12%, 18%, 28%). Edit it in Products.\n"
                        + "• Thermal receipts and A4 invoices display taxable value alongside CGST / SGST splits.\n"
                        + "• GSTR-1, GSTR-3B, and HSN summaries are available under Reports > GST & Tax.");
        body.setWrapText(true);
        body.getStyleClass().add("points-hint");

        Label gstin = new Label("Registered Shop GSTIN: " + (company.getGstin() == null || company.getGstin().isBlank()
                ? "Not set (configure in Shop Details)" : company.getGstin()));
        gstin.getStyleClass().add("form-label");

        section.add(body, 0, 0);
        section.add(gstin, 0, 1);

        VBox box = new VBox(16, section);
        box.setPadding(new Insets(20));
        return wrapTabScroll(box);
    }

    private Node createUserManagementTab() {
        DataTable<User> dt = new DataTable<User>()
                .setEntityName("users")
                .setPaginationEnabled(false);

        dt.getTable().getColumns().addAll(List.<TableColumn<User, ?>>of(
                DataTable.twoLineColumn("User", 220, "users",
                        u -> u.getFullName() != null && !u.getFullName().isBlank() ? u.getFullName() : u.getUsername(),
                        u -> "@" + u.getUsername(),
                        null),
                DataTable.textColumn("Username", 160, User::getUsername),
                DataTable.badgeColumn("Role", 130,
                        u -> u.getRole() != null ? u.getRole() : "USER",
                        u -> "ADMIN".equalsIgnoreCase(u.getRole()) ? StatusBadge.Tone.INFO : StatusBadge.Tone.NEUTRAL),
                DataTable.badgeColumn("Status", 120,
                        u -> u.isActive() ? "Active" : "Inactive",
                        u -> u.isActive() ? StatusBadge.Tone.SUCCESS : StatusBadge.Tone.DANGER)));

        dt.setItems(userRepository.findAll());
        VBox.setVgrow(dt, Priority.ALWAYS);

        VBox box = new VBox(12, dt);
        box.setPadding(new Insets(20));
        VBox.setVgrow(box, Priority.ALWAYS);
        return box;
    }

    private Node createBackupRestoreTab() {
        VBox root = new VBox(16);
        root.setPadding(new Insets(20));

        // 1. Database Backup & Upload (.zip / .db)
        VBox dbCard = new VBox(12);
        dbCard.getStyleClass().add("form-section");

        Label lblTitle = new Label("Database & Product Images Backup (.zip / .db)");
        lblTitle.getStyleClass().add("form-section-title");

        Label lblDesc = new Label("Create an instant backup (database, product images, and shop logo) or upload a .zip / .db backup to restore. A safety snapshot is always saved first.");
        lblDesc.setWrapText(true);
        lblDesc.getStyleClass().add("form-section-subtitle");

        VBox recentBackupsBox = new VBox(6);
        Runnable refreshRecentBackups = () -> {
            recentBackupsBox.getChildren().clear();
            File dir = new File(AppConfig.getBackupDirectory());
            File[] files = dir.exists()
                    ? dir.listFiles((d, name) -> {
                        String low = name.toLowerCase();
                        return low.endsWith(".zip") || low.endsWith(".db");
                    })
                    : null;
            if (files == null || files.length == 0) {
                Label none = new Label("No local backups found yet in " + AppConfig.getBackupDirectory());
                none.getStyleClass().add("supporting-text");
                recentBackupsBox.getChildren().add(none);
                return;
            }
            java.util.Arrays.sort(files, (a, b) -> Long.compare(b.lastModified(), a.lastModified()));
            int limit = Math.min(4, files.length);
            for (int i = 0; i < limit; i++) {
                File f = files[i];
                HBox row = new HBox(10);
                row.setAlignment(Pos.CENTER_LEFT);
                row.setStyle("-fx-background-color: #F8FAFC; -fx-border-color: #E2E8F0; -fx-border-radius: 6px; -fx-background-radius: 6px; -fx-padding: 8px 12px;");

                Label lblName = new Label(f.getName());
                lblName.setStyle("-fx-font-weight: 700; -fx-font-size: 12.5px; -fx-text-fill: #0F172A;");
                Label lblMeta = new Label(String.format("%.1f KB", f.length() / 1024.0));
                lblMeta.getStyleClass().add("supporting-text");

                Region sp = new Region();
                HBox.setHgrow(sp, Priority.ALWAYS);

                Button btnQuickRestore = new Button("Restore");
                btnQuickRestore.getStyleClass().add("btn-subtle");
                btnQuickRestore.setOnAction(ev -> {
                    if (AlertUtils.showConfirmation("Restore Backup",
                            "Restore database & data from:\n" + f.getName() + "\n\nA safety snapshot of your current database will be created first.")) {
                        boolean ok = f.getName().toLowerCase().endsWith(".zip")
                                ? BackupService.importPortableBundle(f)
                                : BackupService.restoreBackup(f);
                        if (ok) {
                            AlertUtils.showSuccess("Backup Restored", "Restored successfully from " + f.getName() + ".\nPlease restart the app to reload all screens.");
                        } else {
                            AlertUtils.showError("Restore Failed", "The selected file could not be restored.");
                        }
                    }
                });

                row.getChildren().addAll(lblName, lblMeta, sp, btnQuickRestore);
                recentBackupsBox.getChildren().add(row);
            }
        };

        HBox dbActions = new HBox(10);
        dbActions.setAlignment(Pos.CENTER_LEFT);

        Button btnBackup = new Button("Create Full Backup (.zip)");
        btnBackup.setGraphic(IconFactory.createSidebarIcon("download", "#FFFFFF"));
        btnBackup.getStyleClass().add("btn-primary");
        btnBackup.setOnAction(e -> {
            try {
                File backup = BackupService.createFullBackup(null);
                if (backup != null && backup.exists()) {
                    refreshRecentBackups.run();
                    AlertUtils.showSuccess("Backup Completed", "Full backup (database + product images) saved to:\n" + backup.getAbsolutePath());
                } else {
                    AlertUtils.showError("Backup Error", "Unable to create backup.");
                }
            } catch (Exception ex) {
                AlertUtils.showError("Error", "Backup failed: " + ex.getMessage());
            }
        });

        Button btnUploadDb = new Button("Upload / Restore (.zip / .db)");
        btnUploadDb.setGraphic(IconFactory.createSidebarIcon("upload", "#1E293B"));
        btnUploadDb.getStyleClass().add("btn-subtle");
        btnUploadDb.setOnAction(e -> {
            FileChooser fc = new FileChooser();
            fc.setTitle("Select Backup (.zip or .db) to Upload & Restore");
            fc.getExtensionFilters().addAll(
                    new FileChooser.ExtensionFilter("Backup Files (*.zip, *.db)", "*.zip", "*.db"),
                    new FileChooser.ExtensionFilter("Full Backup (*.zip)", "*.zip"),
                    new FileChooser.ExtensionFilter("SQLite Database (*.db)", "*.db"));
            File selected = fc.showOpenDialog(root.getScene() != null ? root.getScene().getWindow() : null);
            if (selected == null) return;
            boolean isZip = selected.getName().toLowerCase().endsWith(".zip");
            if (!isZip && !BackupService.isValidSqliteFile(selected)) {
                AlertUtils.showError("Invalid Backup File", "The selected file is not a valid SQLite database (.db) or store backup (.zip).");
                return;
            }
            if (AlertUtils.showConfirmation("Upload & Restore Backup",
                    "Replace current store data with:\n" + selected.getName() + "\n\nAn automatic backup of your current data will be saved first.")) {
                boolean ok = isZip
                        ? BackupService.importPortableBundle(selected)
                        : BackupService.restoreBackup(selected);
                if (ok) {
                    refreshRecentBackups.run();
                    AlertUtils.showSuccess("Backup Restored", "Uploaded and restored from:\n" + selected.getName() + "\n\nPlease restart the app so all screens reflect the restored data.");
                } else {
                    AlertUtils.showError("Restore Failed", "Could not restore the uploaded backup file.");
                }
            }
        });

        dbActions.getChildren().addAll(btnBackup, btnUploadDb);

        Label lblRecent = new Label("Recent Local Backups");
        lblRecent.getStyleClass().add("form-label");
        refreshRecentBackups.run();

        dbCard.getChildren().addAll(lblTitle, lblDesc, dbActions, lblRecent, recentBackupsBox);

        // 2. One-Click Secure Transfer (.apos)
        VBox transferCard = new VBox(12);
        transferCard.getStyleClass().add("form-section");

        Label lblTransferTitle = new Label("One-Click Secure Database Export & Import (.apos)");
        lblTransferTitle.getStyleClass().add("form-section-title");
        lblTransferTitle.setStyle("-fx-text-fill: #1D4ED8;");

        Label lblTransferDesc = new Label("Move your entire store (database, bills, electricity logs, product photos, and shop logo) to any Windows or Mac computer using an AES-256 encrypted + SHA-256 verified .apos file.");
        lblTransferDesc.setWrapText(true);
        lblTransferDesc.getStyleClass().add("form-section-subtitle");

        PasswordField txtPassOpt = new PasswordField();
        txtPassOpt.setPromptText("Optional backup password (leave blank for instant 1-Click Auto-Secure)");
        txtPassOpt.setPrefWidth(360);

        HBox transferActions = new HBox(10);
        transferActions.setAlignment(Pos.CENTER_LEFT);

        Button btnExportSecure = new Button("1-Click Secure Export (.apos)");
        btnExportSecure.setGraphic(IconFactory.createSidebarIcon("download", "#FFFFFF"));
        btnExportSecure.getStyleClass().add("btn-success");
        btnExportSecure.setOnAction(e -> {
            FileChooser fc = new FileChooser();
            fc.setTitle("Export Secure Store Bundle (.apos)");
            String stamp = java.time.LocalDate.now().toString();
            fc.setInitialFileName("annachi_secure_backup_" + stamp + ".apos");
            fc.getExtensionFilters().add(new FileChooser.ExtensionFilter("Secure Store Backup (*.apos)", "*.apos"));
            File dest = fc.showSaveDialog(root.getScene() != null ? root.getScene().getWindow() : null);
            if (dest == null) return;
            if (!dest.getName().toLowerCase().endsWith(".apos")) {
                dest = new File(dest.getParentFile(), dest.getName() + ".apos");
            }
            try {
                File out = BackupService.exportSecureBundle(dest, txtPassOpt.getText());
                AlertUtils.showSuccess("Secure Export Complete", "AES-256 encrypted bundle saved to:\n" + out.getAbsolutePath() + "\n\nCopy this .apos file to any computer and click '1-Click Secure Import'.");
            } catch (Exception ex) {
                AlertUtils.showError("Export Failed", "Could not export secure bundle: " + ex.getMessage());
            }
        });

        Button btnImportSecure = new Button("1-Click Secure Import (.apos / .zip / .db)");
        btnImportSecure.setGraphic(IconFactory.createSidebarIcon("upload", "#FFFFFF"));
        btnImportSecure.getStyleClass().add("btn-primary");
        btnImportSecure.setOnAction(e -> {
            FileChooser fc = new FileChooser();
            fc.setTitle("Import Store Backup (.apos / .zip / .db)");
            fc.getExtensionFilters().addAll(
                    new FileChooser.ExtensionFilter("All Store Backups (*.apos, *.zip, *.db)", "*.apos", "*.zip", "*.db"),
                    new FileChooser.ExtensionFilter("Secure Backup (*.apos)", "*.apos"),
                    new FileChooser.ExtensionFilter("Portable Bundle (*.zip)", "*.zip"));
            File src = fc.showOpenDialog(root.getScene() != null ? root.getScene().getWindow() : null);
            if (src == null) return;
            if (AlertUtils.showConfirmation("One-Click Secure Import",
                    "Verify & import database, product photos, and shop logo from:\n" + src.getName() + "\n\nA safety snapshot of your current data will be saved automatically first.")) {
                String pass = txtPassOpt.getText();
                if (BackupService.requiresCustomPassword(src) && (pass == null || pass.isBlank())) {
                    TextInputDialog dlg = new TextInputDialog();
                    dlg.setTitle("Backup Password Required");
                    dlg.setHeaderText("This secure backup is locked with a custom password.");
                    dlg.setContentText("Enter backup password:");
                    pass = dlg.showAndWait().orElse("");
                }
                BackupService.ImportResult res = BackupService.importAnyBackup(src, pass);
                if (res.ok()) {
                    refreshRecentBackups.run();
                    AlertUtils.showSuccess("Import Complete", res.message() + "\nPlease restart the app to reload all screens.");
                } else {
                    AlertUtils.showError("Import Failed", res.message());
                }
            }
        });

        transferActions.getChildren().addAll(btnExportSecure, btnImportSecure);
        HBox passRowSettings = new HBox(10, new Label("Security Key:"), txtPassOpt);
        passRowSettings.setAlignment(Pos.CENTER_LEFT);
        transferCard.getChildren().addAll(lblTransferTitle, lblTransferDesc, passRowSettings, transferActions);

        // 2b. Safe Product Catalog Sync
        VBox catalogCard = new VBox(10);
        catalogCard.getStyleClass().add("form-section");

        Label lblCatalogTitle = new Label("Safe Product Catalog Sync (Add Without Deleting Existing)");
        lblCatalogTitle.getStyleClass().add("form-section-title");

        Label lblCatalogDesc = new Label("Export all active products to a portable pack (.tsv), or merge a pack into this store's database. Existing products, stock, and prices are never deleted; duplicates (matched by barcode, code, or name) are safely skipped or enriched.");
        lblCatalogDesc.setWrapText(true);
        lblCatalogDesc.getStyleClass().add("form-section-subtitle");

        Button btnExportCatalog = new Button("Export Product Pack");
        btnExportCatalog.getStyleClass().add("btn-subtle");
        btnExportCatalog.setOnAction(e -> {
            FileChooser fc = new FileChooser();
            fc.setTitle("Export Product Catalog Pack");
            fc.setInitialFileName("default_catalog.tsv");
            fc.getExtensionFilters().add(new FileChooser.ExtensionFilter("Catalog Pack (*.tsv)", "*.tsv"));
            File out = fc.showSaveDialog(root.getScene().getWindow());
            if (out != null) {
                try {
                    int n = CatalogSyncService.exportCatalogPack(out);
                    AlertUtils.showSuccess("Catalog Exported", "Exported " + n + " products to " + out.getName()
                            + "\n\nTip: Place this file at src/main/resources/catalog/default_catalog.tsv before building to auto-merge on app update, or use 'Merge Product Pack' on the store PC.");
                } catch (Exception ex) {
                    AlertUtils.showError("Export Failed", ex.getMessage());
                }
            }
        });

        Button btnMergeCatalog = new Button("Merge Product Pack (Keep Existing)");
        btnMergeCatalog.getStyleClass().add("btn-primary");
        btnMergeCatalog.setOnAction(e -> {
            FileChooser fc = new FileChooser();
            fc.setTitle("Select Product Catalog Pack to Merge");
            fc.getExtensionFilters().add(new FileChooser.ExtensionFilter("Catalog Pack (*.tsv)", "*.tsv"));
            File in = fc.showOpenDialog(root.getScene().getWindow());
            if (in != null) {
                try {
                    CatalogSyncService.SyncResult res = CatalogSyncService.mergeCatalogPack(in);
                    AlertUtils.showSuccess("Catalog Synced Safely", res.message());
                } catch (Exception ex) {
                    AlertUtils.showError("Merge Failed", ex.getMessage());
                }
            }
        });

        HBox catalogActions = new HBox(10, btnExportCatalog, btnMergeCatalog);
        catalogCard.getChildren().addAll(lblCatalogTitle, lblCatalogDesc, catalogActions);

        // 3. Fresh Start / Clear Dummy Data
        VBox resetCard = new VBox(10);
        resetCard.setStyle("-fx-background-color: #FEF2F2; -fx-border-color: #FECACA; -fx-border-radius: 8px; -fx-background-radius: 8px; -fx-padding: 18px;");

        Label lblResetTitle = new Label("Fresh Start / Clear Dummy Data");
        lblResetTitle.setStyle("-fx-font-weight: 700; -fx-font-size: 14px; -fx-text-fill: #DC2626;");

        Label lblResetDesc = new Label("Clears all bills, purchases, products, customers, suppliers, and expenses to start live billing fresh. Keeps Shop Settings, Admin Login, and Categories intact (an automatic backup is created first).");
        lblResetDesc.setWrapText(true);
        lblResetDesc.setStyle("-fx-text-fill: #7F1D1D; -fx-font-size: 12px;");

        Button btnReset = new Button("Clear Dummy Data (Start Fresh Billing)");
        btnReset.getStyleClass().add("btn-danger");
        btnReset.setOnAction(e -> {
            if (AlertUtils.showConfirmation("Clear All Dummy Data",
                    "This will permanently delete all Products, Bills, Purchases, Customers, Suppliers, and Expenses.\n"
                            + "Shop Details, Categories, and Admin login will be kept.\n\nCreate a backup and reset now?")) {
                try {
                    BackupService.createBackup(null);
                    refreshRecentBackups.run();
                } catch (Exception ignored) {}
                if (DatabaseInitializer.resetDatabaseToFreshState(true)) {
                    AlertUtils.showSuccess("Database Cleared", "All dummy data cleared! Starting invoice number reset to 1.\nPlease add your real Suppliers & Products to begin live billing.");
                } else {
                    AlertUtils.showError("Reset Failed", "Could not reset database.");
                }
            }
        });

        resetCard.getChildren().addAll(lblResetTitle, lblResetDesc, btnReset);
        root.getChildren().addAll(dbCard, transferCard, catalogCard, resetCard);
        return wrapTabScroll(root);
    }

    private Node createUpdatesTab() {
        FormSection section = new FormSection(
                "Continuous Software Updates",
                "Installed Version: v" + AppConfig.APP_VERSION + "  |  Database preserved at: " + AppConfig.getDbPath(),
                1);

        Label lblSafe = new Label("Your store database is stored separately from the application JAR and is automatically backed up before every update.");
        lblSafe.setWrapText(true);
        lblSafe.setStyle("-fx-font-size: 12.5px; -fx-text-fill: #15803D; -fx-font-weight: 600;");

        TextField txtUrl = new TextField(AppUpdateService.getUpdateUrl());
        txtUrl.setPromptText("https://annachi-pos-updates.guttbrains.workers.dev/version.json");
        HBox.setHgrow(txtUrl, Priority.ALWAYS);

        Button btnSaveUrl = new Button("Save URL");
        btnSaveUrl.getStyleClass().add("btn-subtle");
        btnSaveUrl.setOnAction(e -> {
            AppUpdateService.setUpdateUrl(txtUrl.getText());
            Notification.success("Update server URL saved.");
        });

        Button btnResetUrl = new Button("Default");
        btnResetUrl.getStyleClass().add("btn-subtle");
        btnResetUrl.setOnAction(e -> {
            AppUpdateService.setUpdateUrl(null);
            txtUrl.setText(AppUpdateService.getUpdateUrl());
        });

        HBox urlRow = new HBox(8, txtUrl, btnSaveUrl, btnResetUrl);
        urlRow.setAlignment(Pos.CENTER_LEFT);

        Label lblStatus = new Label("Click 'Check for Updates' to check online for a newer release.");
        lblStatus.setWrapText(true);
        lblStatus.getStyleClass().add("supporting-text");

        TextArea txtNotes = new TextArea();
        txtNotes.setEditable(false);
        txtNotes.setWrapText(true);
        txtNotes.setPrefRowCount(5);
        txtNotes.setVisible(false);
        txtNotes.setManaged(false);

        ProgressBar progressBar = new ProgressBar(0);
        progressBar.setPrefWidth(360);
        progressBar.setVisible(false);
        progressBar.setManaged(false);

        final AppUpdateService.UpdateInfo[] foundUpdate = new AppUpdateService.UpdateInfo[1];

        Button btnCheck = new Button("Check for Updates");
        btnCheck.getStyleClass().add("btn-primary");

        Button btnInstall = new Button("Download & Install Update");
        btnInstall.getStyleClass().add("btn-success");
        btnInstall.setDisable(true);
        btnInstall.setVisible(false);
        btnInstall.setManaged(false);

        btnCheck.setOnAction(e -> {
            AppUpdateService.setUpdateUrl(txtUrl.getText());
            btnCheck.setDisable(true);
            lblStatus.setText("Checking for updates...");
            lblStatus.setStyle("-fx-font-size: 12.5px; -fx-text-fill: #2563EB;");
            new Thread(() -> {
                AppUpdateService.CheckResult res = AppUpdateService.checkForUpdate();
                Platform.runLater(() -> {
                    btnCheck.setDisable(false);
                    lblStatus.setText(res.message());
                    if (res.updateAvailable() && res.info() != null) {
                        foundUpdate[0] = res.info();
                        lblStatus.setStyle("-fx-font-size: 12.5px; -fx-font-weight: 700; -fx-text-fill: #15803D;");
                        txtNotes.setText(res.info().notes() != null && !res.info().notes().isBlank()
                                ? res.info().notes()
                                : "Update v" + res.info().version() + " ready to download.");
                        txtNotes.setVisible(true);
                        txtNotes.setManaged(true);
                        btnInstall.setText("Download & Install v" + res.info().version());
                        btnInstall.setDisable(false);
                        btnInstall.setVisible(true);
                        btnInstall.setManaged(true);
                    } else {
                        lblStatus.setStyle("-fx-font-size: 12.5px; -fx-text-fill: #475569;");
                    }
                });
            }, "pos-update-check").start();
        });

        btnInstall.setOnAction(e -> {
            AppUpdateService.UpdateInfo info = foundUpdate[0];
            if (info == null) return;
            if (!AlertUtils.showConfirmation("Install Update v" + info.version(),
                    "This will:\n"
                            + "1. Automatically back up your current database.\n"
                            + "2. Download v" + info.version() + " and verify integrity.\n"
                            + "3. Restart Annachi Supermarket POS with your existing data intact.\n\nProceed?")) {
                return;
            }
            btnCheck.setDisable(true);
            btnInstall.setDisable(true);
            progressBar.setProgress(ProgressBar.INDETERMINATE_PROGRESS);
            progressBar.setVisible(true);
            progressBar.setManaged(true);
            lblStatus.setText("Backing up database and downloading v" + info.version() + "...");

            new Thread(() -> {
                try {
                    File staged = AppUpdateService.downloadAndStageUpdate(info, pct ->
                            Platform.runLater(() -> progressBar.setProgress(pct)));
                    boolean restarted = AppUpdateService.applyAndRestart(staged);
                    if (!restarted) {
                        Platform.runLater(() -> {
                            progressBar.setVisible(false);
                            progressBar.setManaged(false);
                            btnCheck.setDisable(false);
                            lblStatus.setText("Update downloaded to: " + staged.getAbsolutePath()
                                    + " (replace your JAR or launch via Run_Supermarket_POS.bat).");
                        });
                    }
                } catch (Exception ex) {
                    Platform.runLater(() -> {
                        progressBar.setVisible(false);
                        progressBar.setManaged(false);
                        btnCheck.setDisable(false);
                        btnInstall.setDisable(false);
                        lblStatus.setText("Update failed: " + ex.getMessage());
                        lblStatus.setStyle("-fx-font-size: 12.5px; -fx-text-fill: #DC2626;");
                    });
                }
            }, "pos-update-download").start();
        });

        HBox actions = new HBox(10, btnCheck, btnInstall);
        actions.setAlignment(Pos.CENTER_LEFT);

        section.add(lblSafe, 0, 0);
        section.add(new FormField("Update Manifest URL", false, urlRow), 0, 1);
        section.add(actions, 0, 2);
        section.add(progressBar, 0, 3);
        section.add(lblStatus, 0, 4);
        section.add(txtNotes, 0, 5);

        VBox box = new VBox(16, section);
        box.setPadding(new Insets(20));
        return wrapTabScroll(box);
    }
}
