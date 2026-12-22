package com.cooldrinks.erp.ui.views;

import com.cooldrinks.erp.model.CompanySettings;
import com.cooldrinks.erp.model.Gstr3bSummary;
import com.cooldrinks.erp.model.GstrItemDetail;
import com.cooldrinks.erp.model.Product;
import com.cooldrinks.erp.repository.ProductRepository;
import com.cooldrinks.erp.repository.ReportRepository;
import com.cooldrinks.erp.repository.SettingsRepository;
import com.cooldrinks.erp.utils.AlertUtils;
import com.cooldrinks.erp.utils.ExcelExporter;
import com.cooldrinks.erp.utils.FormatUtils;
import com.cooldrinks.erp.utils.PDFUtils;
import javafx.application.Platform;
import javafx.beans.property.SimpleStringProperty;
import javafx.collections.FXCollections;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.*;
import javafx.scene.layout.*;
import javafx.stage.FileChooser;
import org.apache.poi.ss.usermodel.*;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.xssf.usermodel.XSSFColor;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.concurrent.CompletableFuture;

/**
 * Modern, common-man friendly GST Hub:
 * - Plain-language KPI cards (Sales GST Collected, Purchase Tax Credit, Net Tax)
 * - 1-Click GST Rate Pills (0%, 5%, 12%, 18%, 28%) with MRP-inclusive preview
 * - 42 CBIC Reference Quick Guide + 15-Column Excel Export/Import
 * - Non-blocking background queries for fast screen switching
 */
public class GSTComplianceView {
    private final ReportRepository reportRepository = new ReportRepository();
    private final SettingsRepository settingsRepository = new SettingsRepository();
    private final ProductRepository productRepository = new ProductRepository();

    private DatePicker dateFrom;
    private DatePicker dateTo;
    private Label lblReportTitle;
    private Label lblBreakdownTitle;
    private Label lblKpiSalesGst;
    private Label lblKpiPurchaseGst;
    private Label lblKpiNetGst;

    private Button btnTabMaster;
    private Button btnTabCbic;
    private Button btnTabGstr1;
    private Button btnTabGstr2;
    private Button btnTabGstr3b;

    private VBox gstMasterPane;
    private VBox cbicRefPane;
    private TableView<GstrItemDetail> tableItemWise;
    private TableView<Gstr3bSummary> tableGstr3b;

    private TableView<Product> tableGstMaster;
    private TextField txtMasterSearch;
    private ComboBox<String> cmbMasterCatFilter;
    private List<Product> allProductsCache = new ArrayList<>();
    private Product selectedMasterProduct;
    private Label lblSelectedProd;
    private TextField txtEditSubCat;
    private TextField txtEditHsn;
    private TextField txtEditGstPct;
    private TextField txtEditPurRate;
    private TextField txtEditSellRate;
    private TextField txtEditMrp;
    private Label lblSplitPreview;

    private TableView<CbicRule> tableCbic;
    private TextField txtCbicSearch;

    private String activeTab = "MASTER"; // Default to simple Products GST Setup

    public record CbicRule(int sNo, String category, String subCategory, String description, String brand,
                           String hsnCode, double gstPercent, String taxStatus, String source) {
        public double cgstPercent() { return gstPercent / 2.0; }
        public double sgstPercent() { return gstPercent / 2.0; }
        public double igstPercent() { return gstPercent; }
    }

    private static final List<CbicRule> CBIC_RULES = List.of(
            new CbicRule(1, "Grocery", "Rice", "Rice – loose", "", "1006", 0, "0% Tax when loose (Unpacked)", "CBIC Chapter 10"),
            new CbicRule(2, "Grocery", "Rice", "Rice – pre-packaged & labelled", "", "1006", 5, "5% GST for Branded / Packed Rice", "CBIC Schedule I"),
            new CbicRule(3, "Grocery", "Wheat", "Wheat – loose", "", "1001", 0, "0% Tax when loose", "CBIC Nil Schedule"),
            new CbicRule(4, "Grocery", "Wheat flour", "Wheat flour – loose", "", "1101", 0, "0% Tax when loose", "CBIC Nil Schedule"),
            new CbicRule(5, "Grocery", "Wheat flour", "Wheat flour – pre-packaged & labelled", "", "1101", 5, "5% GST for Packed Flour / Atta", "CBIC Schedule I"),
            new CbicRule(6, "Grocery", "Pulses", "Pulses – loose", "", "0713", 0, "0% Tax for loose Dal / Pulses", "CBIC Nil Schedule"),
            new CbicRule(7, "Grocery", "Pulses", "Pulses – pre-packaged & labelled", "", "0713", 5, "5% GST for Packed Pulses", "CBIC Schedule I"),
            new CbicRule(8, "Grocery", "Salt", "Common salt", "", "2501", 0, "0% Exempt", "CBIC Rate Schedule"),
            new CbicRule(9, "Grocery", "Sugar", "Sugar (cane/beet)", "", "1701", 5, "5% GST", "CBIC Rate Schedule"),
            new CbicRule(10, "Oil", "Edible oils", "Edible vegetable oils (Cooking Oil)", "", "1507-1515", 5, "5% GST", "CBIC Rate Schedule"),
            new CbicRule(11, "Dairy", "Milk", "Fresh/pasteurised milk (not UHT)", "", "0401", 0, "0% Exempt", "CBIC Nil Schedule"),
            new CbicRule(12, "Dairy", "Milk", "UHT milk (Tetra pack)", "", "0401", 5, "5% GST", "CBIC Schedule I"),
            new CbicRule(13, "Dairy", "Curd / Lassi", "Curd, lassi, buttermilk – loose", "", "0403", 0, "0% Exempt", "CBIC Nil Schedule"),
            new CbicRule(14, "Dairy", "Curd / Lassi", "Curd, lassi, buttermilk – packed", "", "0403", 5, "5% GST", "CBIC Schedule I"),
            new CbicRule(15, "Dairy", "Paneer", "Paneer – loose", "", "0406", 0, "0% Exempt", "CBIC Nil Schedule"),
            new CbicRule(16, "Dairy", "Paneer", "Paneer – packed", "", "0406", 5, "5% GST", "CBIC Schedule I"),
            new CbicRule(17, "Dairy", "Butter / Ghee", "Butter, ghee and milk fats", "", "0405", 12, "12% GST", "CBIC Schedule II"),
            new CbicRule(18, "Dairy", "Cheese", "Cheese", "", "0406", 12, "12% GST", "CBIC Schedule II"),
            new CbicRule(19, "Food", "Honey", "Natural honey – loose", "", "0409", 0, "0% Exempt", "CBIC Nil Schedule"),
            new CbicRule(20, "Food", "Honey", "Natural honey – packed/labelled", "", "0409", 5, "5% GST", "CBIC Schedule I"),
            new CbicRule(21, "Food", "Tea", "Tea", "", "0902", 5, "5% GST", "CBIC Schedule I"),
            new CbicRule(22, "Food", "Coffee", "Roasted coffee", "", "0901", 5, "5% GST", "CBIC Schedule I"),
            new CbicRule(23, "Food", "Pepper", "Pepper & Spices / Masala", "", "0904", 5, "5% GST", "CBIC Schedule I"),
            new CbicRule(24, "Food", "Ginger", "Fresh ginger", "", "0910", 0, "0% Exempt", "CBIC Nil Schedule"),
            new CbicRule(25, "Food", "Turmeric", "Fresh turmeric", "", "0910", 0, "0% Exempt", "CBIC Nil Schedule"),
            new CbicRule(26, "Food", "Dry fruits", "Almonds / Pistachios / Cashews", "", "0802", 12, "12% GST", "CBIC Schedule II"),
            new CbicRule(27, "Food", "Raisins", "Dried grapes / raisins", "", "0806", 5, "5% GST", "CBIC Schedule I"),
            new CbicRule(28, "Food", "Sauces", "Sauces, Ketchup & Jam", "", "2103", 12, "12% GST", "CBIC Schedule II"),
            new CbicRule(29, "Food", "Namkeen", "Ready-to-eat namkeen / mixture", "", "2106 90", 12, "12% GST", "CBIC Schedule II"),
            new CbicRule(30, "Food", "Ice cream", "Ice cream and edible ice", "", "2105 00 00", 18, "18% GST", "CBIC Schedule III"),
            new CbicRule(31, "Food", "Chocolate", "Chocolate and cocoa", "", "1806", 18, "18% GST", "CBIC Schedule III"),
            new CbicRule(32, "Beverages", "Water", "Drinking water (20L Bottles)", "", "2201", 12, "12% GST", "CBIC Schedule II"),
            new CbicRule(33, "Beverages", "Aerated drinks", "Aerated / Cool Drinks (Soda/Cola)", "", "2202", 40, "28% + 12% Cess (40%)", "CBIC Cess Notification"),
            new CbicRule(34, "Beverages", "Other drinks", "Fruit / Non-alcoholic drinks", "", "2202", 18, "18% GST", "CBIC Schedule III"),
            new CbicRule(35, "Vegetables", "Fresh vegetables", "Potatoes, fresh", "", "0701", 0, "0% Exempt", "CBIC Nil Schedule"),
            new CbicRule(36, "Vegetables", "Fresh vegetables", "Tomatoes, fresh", "", "0702", 0, "0% Exempt", "CBIC Nil Schedule"),
            new CbicRule(37, "Vegetables", "Fresh vegetables", "Onions / garlic, fresh", "", "0703", 0, "0% Exempt", "CBIC Nil Schedule"),
            new CbicRule(38, "Vegetables", "Fresh vegetables", "Carrots, fresh", "", "0706", 0, "0% Exempt", "CBIC Nil Schedule"),
            new CbicRule(39, "Vegetables", "Fresh vegetables", "Cabbage / cauliflower, fresh", "", "0704", 0, "0% Exempt", "CBIC Nil Schedule"),
            new CbicRule(40, "Vegetables", "Fresh fruit", "Fresh fruits", "", "08", 0, "0% Exempt", "CBIC Nil Schedule"),
            new CbicRule(41, "Personal Care", "Sanitary products", "Sanitary napkins", "", "9619", 0, "0% Exempt", "CBIC Rate Schedule"),
            new CbicRule(42, "Personal Care", "Diapers", "Baby diapers", "", "9619", 5, "5% GST", "CBIC Rate Schedule")
    );

    public Node getView() {
        VBox rootLayout = new VBox(12);
        rootLayout.setPadding(new Insets(14));
        rootLayout.setStyle("-fx-background-color: #F8FAFC;");

        // 1. Clean Header + Period Filter
        HBox headerBar = new HBox(12);
        headerBar.setAlignment(Pos.CENTER_LEFT);
        headerBar.setStyle("-fx-background-color: #FFFFFF; -fx-padding: 12px 16px; -fx-background-radius: 10px; -fx-border-color: #E2E8F0; -fx-border-radius: 10px;");

        VBox titleStack = new VBox(2);
        lblReportTitle = new Label("EASY GST MANAGER");
        lblReportTitle.setStyle("-fx-font-size: 16px; -fx-font-weight: 800; -fx-text-fill: #0F172A;");
        Label lblSubNote = new Label("Customer Bills automatically show GST inside MRP — no extra tax added on top.");
        lblSubNote.setStyle("-fx-font-size: 11.5px; -fx-text-fill: #059669; -fx-font-weight: 700;");
        titleStack.getChildren().addAll(lblReportTitle, lblSubNote);

        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);

        dateFrom = new DatePicker(LocalDate.now().withDayOfMonth(1));
        dateTo = new DatePicker(LocalDate.now());
        dateFrom.setPrefWidth(122);
        dateTo.setPrefWidth(122);

        Button btnRefresh = new Button("Refresh");
        btnRefresh.getStyleClass().add("btn-primary");
        btnRefresh.setOnAction(e -> refreshDataAsync());

        Button btnExcel = new Button("Export Excel");
        btnExcel.getStyleClass().add("btn-success");
        btnExcel.setOnAction(e -> exportExcel());

        Button btnPdf = new Button("Export PDF");
        btnPdf.getStyleClass().add("btn-subtle");
        btnPdf.setOnAction(e -> exportPdf());

        headerBar.getChildren().addAll(titleStack, spacer, new Label("From:"), dateFrom, new Label("To:"), dateTo, btnRefresh, btnExcel, btnPdf);

        // 2. Simple Visual Summary KPI Strip
        HBox kpiRow = new HBox(12);
        lblKpiSalesGst = new Label("₹ 0.00");
        lblKpiSalesGst.setStyle("-fx-font-size: 18px; -fx-font-weight: 800; -fx-text-fill: #1D4ED8;");
        lblKpiPurchaseGst = new Label("₹ 0.00");
        lblKpiPurchaseGst.setStyle("-fx-font-size: 18px; -fx-font-weight: 800; -fx-text-fill: #059669;");
        lblKpiNetGst = new Label("₹ 0.00");
        lblKpiNetGst.setStyle("-fx-font-size: 18px; -fx-font-weight: 800; -fx-text-fill: #DC2626;");

        VBox k1 = kpiCard("SALES GST COLLECTED (WITHIN MRP)", lblKpiSalesGst, "#FFFFFF", "#2563EB");
        VBox k2 = kpiCard("PURCHASE GST CREDIT (ITC PAID)", lblKpiPurchaseGst, "#FFFFFF", "#059669");
        VBox k3 = kpiCard("NET GST PAYABLE (SALES - PURCHASE)", lblKpiNetGst, "#FFFFFF", "#DC2626");
        HBox.setHgrow(k1, Priority.ALWAYS);
        HBox.setHgrow(k2, Priority.ALWAYS);
        HBox.setHgrow(k3, Priority.ALWAYS);
        kpiRow.getChildren().addAll(k1, k2, k3);

        // 3. Modern Segmented Tab Bar
        HBox tabBar = new HBox(4);
        tabBar.setAlignment(Pos.CENTER_LEFT);
        tabBar.setStyle("-fx-background-color: #F1F5F9; -fx-padding: 4px; -fx-background-radius: 10px; -fx-border-color: #E2E8F0; -fx-border-radius: 10px;");

        btnTabMaster = createTabButton("Products GST Setup", "MASTER");
        btnTabCbic = createTabButton("GST% Guide (42 Items)", "CBIC");
        btnTabGstr1 = createTabButton("Sales GST (GSTR-1)", "GSTR1");
        btnTabGstr2 = createTabButton("Purchase GST (GSTR-2)", "GSTR2");
        btnTabGstr3b = createTabButton("Monthly Summary (GSTR-3B)", "GSTR3B");

        tabBar.getChildren().addAll(btnTabMaster, btnTabCbic, btnTabGstr1, btnTabGstr2, btnTabGstr3b);

        // 4. Content Container
        VBox cardContainer = new VBox(10);
        VBox.setVgrow(cardContainer, Priority.ALWAYS);
        cardContainer.setStyle("-fx-background-color: #FFFFFF; -fx-background-radius: 10px; -fx-border-color: #E2E8F0; -fx-border-radius: 10px; -fx-padding: 14px;");

        lblBreakdownTitle = new Label("Products GST Setup");
        lblBreakdownTitle.setStyle("-fx-font-size: 14px; -fx-font-weight: 800; -fx-text-fill: #1E293B;");

        StackPane tableStack = new StackPane();
        VBox.setVgrow(tableStack, Priority.ALWAYS);

        buildGstMasterPane();
        buildCbicRefPane();
        buildItemWiseTable();
        buildGstr3bTable();

        tableStack.getChildren().addAll(gstMasterPane, cbicRefPane, tableItemWise, tableGstr3b);
        cardContainer.getChildren().addAll(lblBreakdownTitle, tableStack);

        rootLayout.getChildren().addAll(headerBar, kpiRow, tabBar, cardContainer);

        switchTab("MASTER");
        loadKpisAsync();
        return rootLayout;
    }

    private Button createTabButton(String title, String tabId) {
        Button btn = new Button(title);
        btn.setPadding(new Insets(7, 14, 7, 14));
        btn.setStyle("-fx-background-color: transparent; -fx-text-fill: #64748B; -fx-font-weight: 600; -fx-font-size: 12.5px; -fx-background-radius: 7px; -fx-cursor: hand;");
        btn.setOnAction(e -> switchTab(tabId));
        return btn;
    }

    private void switchTab(String tabId) {
        activeTab = tabId;
        String inactive = "-fx-background-color: transparent; -fx-text-fill: #64748B; -fx-font-weight: 600; -fx-font-size: 12.5px; -fx-background-radius: 7px; -fx-cursor: hand;";
        String active = "-fx-background-color: #FFFFFF; -fx-text-fill: #2563EB; -fx-font-weight: 700; -fx-font-size: 12.5px; -fx-background-radius: 7px; -fx-effect: dropshadow(gaussian, rgba(15,23,42,0.08), 6, 0, 0, 1); -fx-cursor: hand;";

        btnTabMaster.setStyle(inactive);
        btnTabCbic.setStyle(inactive);
        btnTabGstr1.setStyle(inactive);
        btnTabGstr2.setStyle(inactive);
        btnTabGstr3b.setStyle(inactive);

        gstMasterPane.setVisible(false);
        cbicRefPane.setVisible(false);
        tableItemWise.setVisible(false);
        tableGstr3b.setVisible(false);

        switch (tabId) {
            case "MASTER" -> {
                btnTabMaster.setStyle(active);
                lblBreakdownTitle.setText("Click any product below and choose its GST% (0%, 5%, 12%, 18%, 28%) — CGST/SGST splits automatically");
                gstMasterPane.setVisible(true);
            }
            case "CBIC" -> {
                btnTabCbic.setStyle(active);
                lblBreakdownTitle.setText("Quick Guide: 42 Common Supermarket Items with Official HSN Codes & GST Rates");
                cbicRefPane.setVisible(true);
            }
            case "GSTR1" -> {
                btnTabGstr1.setStyle(active);
                lblBreakdownTitle.setText("Item-wise GST Collected in Customer Bills (Included in MRP)");
                tableItemWise.setVisible(true);
            }
            case "GSTR2" -> {
                btnTabGstr2.setStyle(active);
                lblBreakdownTitle.setText("Item-wise GST Paid on Supplier Purchases");
                tableItemWise.setVisible(true);
            }
            case "GSTR3B" -> {
                btnTabGstr3b.setStyle(active);
                lblBreakdownTitle.setText("Monthly Tax Summary (Sales GST vs Purchase Credit)");
                tableGstr3b.setVisible(true);
            }
        }
        refreshDataAsync();
    }

    private void buildGstMasterPane() {
        gstMasterPane = new VBox(10);

        HBox filterRow = new HBox(10);
        filterRow.setAlignment(Pos.CENTER_LEFT);
        txtMasterSearch = new TextField();
        txtMasterSearch.setPromptText("Search product name, code, category or HSN...");
        txtMasterSearch.setPrefWidth(260);
        txtMasterSearch.textProperty().addListener((o, ov, nv) -> filterMasterTable());

        cmbMasterCatFilter = new ComboBox<>();
        cmbMasterCatFilter.getItems().add("All Categories");
        cmbMasterCatFilter.setValue("All Categories");
        cmbMasterCatFilter.setPrefWidth(180);
        cmbMasterCatFilter.setOnAction(e -> filterMasterTable());

        Button btnImportExcel = new Button("Import GST Excel");
        btnImportExcel.getStyleClass().add("btn-subtle");
        btnImportExcel.setOnAction(e -> importGstMasterExcel());

        Button btnExportExcel = new Button("Export 15-Col GST Excel");
        btnExportExcel.getStyleClass().add("btn-success");
        btnExportExcel.setOnAction(e -> exportGstMasterExcel());

        Region sp = new Region();
        HBox.setHgrow(sp, Priority.ALWAYS);
        filterRow.getChildren().addAll(new Label("Find Product:"), txtMasterSearch, cmbMasterCatFilter, sp, btnImportExcel, btnExportExcel);

        tableGstMaster = new TableView<>();
        VBox.setVgrow(tableGstMaster, Priority.ALWAYS);
        tableGstMaster.setPlaceholder(new Label("Loading products..."));

        tableGstMaster.getColumns().addAll(List.of(
                strCol("S.No", 45, p -> String.valueOf(tableGstMaster.getItems().indexOf(p) + 1)),
                strCol("Category", 115, p -> nz(p.getCategoryName())),
                strCol("Sub Category", 100, p -> nz(p.getSubCategory())),
                strCol("Product Name", 230, p -> nz(p.getName())),
                strCol("Brand", 85, p -> nz(p.getBrandName())),
                strCol("HSN Code", 85, p -> nz(p.getHsnCode())),
                strCol("GST %", 65, p -> fmtPct(p.getGstPercent())),
                strCol("CGST %", 60, p -> fmtPct(p.getGstPercent() / 2.0)),
                strCol("SGST %", 60, p -> fmtPct(p.getGstPercent() / 2.0)),
                strCol("IGST %", 60, p -> fmtPct(p.getGstPercent())),
                strCol("Pur ₹", 75, p -> String.format("%.2f", p.getPurchaseRate())),
                strCol("Sell ₹", 75, p -> String.format("%.2f", p.getSellingRate())),
                strCol("MRP ₹", 75, p -> String.format("%.2f", p.getMrp())),
                strCol("Status", 145, p -> p.getGstPercent() > 0 ? "Included in MRP" : "0% (No Tax)")
        ));

        // Common-man friendly quick editor panel at bottom
        VBox editorCard = new VBox(8);
        editorCard.setStyle("-fx-background-color: #EFF6FF; -fx-border-color: #93C5FD; -fx-border-radius: 10px; -fx-background-radius: 10px; -fx-padding: 12px;");

        HBox row1 = new HBox(10);
        row1.setAlignment(Pos.CENTER_LEFT);
        lblSelectedProd = new Label("1. Click a product above to set GST");
        lblSelectedProd.setStyle("-fx-font-weight: 800; -fx-text-fill: #1E3A8A; -fx-font-size: 13px;");
        Region spEd = new Region();
        HBox.setHgrow(spEd, Priority.ALWAYS);
        lblSplitPreview = new Label("Example on ₹100 MRP → Base ₹100.00 + GST ₹0.00");
        lblSplitPreview.setStyle("-fx-font-size: 12px; -fx-font-weight: 700; -fx-text-fill: #059669;");
        row1.getChildren().addAll(lblSelectedProd, spEd, lblSplitPreview);

        HBox row2 = new HBox(8);
        row2.setAlignment(Pos.CENTER_LEFT);
        txtEditHsn = new TextField();     txtEditHsn.setPromptText("HSN"); txtEditHsn.setPrefWidth(85);
        txtEditGstPct = new TextField();  txtEditGstPct.setPromptText("GST%"); txtEditGstPct.setPrefWidth(60);
        txtEditSubCat = new TextField();  txtEditSubCat.setPromptText("Sub Category"); txtEditSubCat.setPrefWidth(110);
        txtEditPurRate = new TextField(); txtEditPurRate.setPromptText("Pur ₹"); txtEditPurRate.setPrefWidth(70);
        txtEditSellRate = new TextField();txtEditSellRate.setPromptText("Sell ₹"); txtEditSellRate.setPrefWidth(70);
        txtEditMrp = new TextField();     txtEditMrp.setPromptText("MRP ₹"); txtEditMrp.setPrefWidth(70);

        Button btnSave = new Button("Save Changes");
        btnSave.getStyleClass().add("btn-primary");
        btnSave.setOnAction(e -> saveEditedMasterProduct());

        // 1-Click Quick GST % buttons
        HBox quickRates = new HBox(6);
        quickRates.setAlignment(Pos.CENTER_LEFT);
        quickRates.getChildren().add(new Label("Quick GST%:"));
        for (int rate : new int[]{0, 5, 12, 18, 28}) {
            Button b = new Button(rate == 0 ? "0% (No Tax)" : rate + "%");
            b.getStyleClass().add("btn-subtle");
            b.setStyle("-fx-font-size: 11px; -fx-font-weight: 700; -fx-padding: 4px 10px;");
            b.setOnAction(e -> txtEditGstPct.setText(String.valueOf(rate)));
            quickRates.getChildren().add(b);
        }

        txtEditGstPct.textProperty().addListener((o, ov, nv) -> {
            double g = parseD(nv, 0);
            double base = g > 0 ? 100.0 / (1.0 + g / 100.0) : 100.0;
            double halfTax = (100.0 - base) / 2.0;
            lblSplitPreview.setText(String.format("₹100 MRP = ₹%.2f Base + ₹%.2f CGST + ₹%.2f SGST (%s GST)",
                    base, halfTax, halfTax, fmtPct(g)));
        });

        row2.getChildren().addAll(
                quickRates,
                new Label("HSN:"), txtEditHsn,
                new Label("GST%:"), txtEditGstPct,
                new Label("SubCat:"), txtEditSubCat,
                new Label("Pur:"), txtEditPurRate,
                new Label("Sell:"), txtEditSellRate,
                new Label("MRP:"), txtEditMrp,
                btnSave
        );
        editorCard.getChildren().addAll(row1, row2);

        tableGstMaster.getSelectionModel().selectedItemProperty().addListener((o, ov, sel) -> {
            selectedMasterProduct = sel;
            if (sel != null) {
                lblSelectedProd.setText(nz(sel.getCode()) + " • " + nz(sel.getName()));
                txtEditSubCat.setText(nz(sel.getSubCategory()));
                txtEditHsn.setText(nz(sel.getHsnCode()));
                txtEditGstPct.setText(fmtNum(sel.getGstPercent()));
                txtEditPurRate.setText(String.format("%.2f", sel.getPurchaseRate()));
                txtEditSellRate.setText(String.format("%.2f", sel.getSellingRate()));
                txtEditMrp.setText(String.format("%.2f", sel.getMrp()));
            }
        });

        gstMasterPane.getChildren().addAll(filterRow, tableGstMaster, editorCard);
    }

    private void buildCbicRefPane() {
        cbicRefPane = new VBox(10);

        HBox top = new HBox(10);
        top.setAlignment(Pos.CENTER_LEFT);
        txtCbicSearch = new TextField();
        txtCbicSearch.setPromptText("Type item name like Rice, Oil, Tea, Chocolate, Diaper...");
        txtCbicSearch.setPrefWidth(340);
        txtCbicSearch.textProperty().addListener((o, ov, nv) -> {
            String q = nv == null ? "" : nv.trim().toLowerCase();
            if (q.isEmpty()) {
                tableCbic.setItems(FXCollections.observableArrayList(CBIC_RULES));
            } else {
                tableCbic.setItems(FXCollections.observableArrayList(
                        CBIC_RULES.stream().filter(r ->
                                r.category().toLowerCase().contains(q)
                                        || r.subCategory().toLowerCase().contains(q)
                                        || r.description().toLowerCase().contains(q)
                                        || r.hsnCode().toLowerCase().contains(q)
                                        || fmtPct(r.gstPercent()).toLowerCase().contains(q)).toList()));
            }
        });

        Button btnApplyToSelected = new Button("Apply Selected HSN & GST% to Product");
        btnApplyToSelected.getStyleClass().add("btn-primary");
        btnApplyToSelected.setOnAction(e -> {
            CbicRule rule = tableCbic.getSelectionModel().getSelectedItem();
            if (rule == null) {
                AlertUtils.showWarning("Select Item", "Click any row in the Quick Guide table first.");
                return;
            }
            if (selectedMasterProduct == null) {
                AlertUtils.showWarning("Select Product First", "Go to 'Products GST Setup (Easy)', click a product row, then click Apply here.");
                return;
            }
            selectedMasterProduct.setSubCategory(rule.subCategory());
            selectedMasterProduct.setHsnCode(rule.hsnCode());
            selectedMasterProduct.setGstPercent(rule.gstPercent());
            if (productRepository.update(selectedMasterProduct)) {
                AlertUtils.showSuccess("Applied", selectedMasterProduct.getName() + " updated to HSN " + rule.hsnCode() + " (" + fmtPct(rule.gstPercent()) + ").");
                switchTab("MASTER");
            }
        });

        top.getChildren().addAll(new Label("Search Guide:"), txtCbicSearch, btnApplyToSelected);

        tableCbic = new TableView<>();
        VBox.setVgrow(tableCbic, Priority.ALWAYS);
        tableCbic.getColumns().addAll(List.of(
                strCol("S.No", 45, r -> String.valueOf(r.sNo())),
                strCol("Category", 95, CbicRule::category),
                strCol("Item Type", 110, CbicRule::subCategory),
                strCol("Description", 250, CbicRule::description),
                strCol("HSN Code", 90, CbicRule::hsnCode),
                strCol("GST %", 70, r -> fmtPct(r.gstPercent())),
                strCol("CGST / SGST", 110, r -> fmtPct(r.cgstPercent()) + " + " + fmtPct(r.sgstPercent())),
                strCol("Simple Rule", 230, CbicRule::taxStatus),
                strCol("Reference", 160, CbicRule::source)
        ));
        tableCbic.setItems(FXCollections.observableArrayList(CBIC_RULES));

        cbicRefPane.getChildren().addAll(top, tableCbic);
    }

    private void buildItemWiseTable() {
        tableItemWise = new TableView<>();
        tableItemWise.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_ALL_COLUMNS);

        tableItemWise.getColumns().addAll(List.of(
                strCol("Date", 85, c -> formatDisplayDate(c.getDate())),
                strCol("Bill No", 105, GstrItemDetail::getBillNo),
                strCol("GSTIN", 130, GstrItemDetail::getGstin),
                strCol("HSN", 80, GstrItemDetail::getHsn),
                strCol("Product Name", 200, GstrItemDetail::getItemDescription),
                strCol("Qty", 55, c -> String.valueOf(c.getQty())),
                strCol("GST%", 60, c -> fmtPct(c.getTaxPercent())),
                strCol("Base Value", 95, c -> FormatUtils.formatCurrency(c.getTaxable())),
                strCol("CGST", 80, c -> FormatUtils.formatCurrency(c.getCgst())),
                strCol("SGST", 80, c -> FormatUtils.formatCurrency(c.getSgst())),
                strCol("Bill Total (MRP)", 110, c -> FormatUtils.formatCurrency(c.getTotal()))
        ));
    }

    private void buildGstr3bTable() {
        tableGstr3b = new TableView<>();
        tableGstr3b.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_ALL_COLUMNS);

        tableGstr3b.getColumns().addAll(List.of(
                strCol("Summary Category", 280, Gstr3bSummary::getCategory),
                strCol("Taxable Value (₹)", 130, s -> FormatUtils.formatCurrency(s.getTaxableValue())),
                strCol("CGST (₹)", 110, s -> FormatUtils.formatCurrency(s.getCgst())),
                strCol("SGST (₹)", 110, s -> FormatUtils.formatCurrency(s.getSgst())),
                strCol("IGST (₹)", 110, s -> FormatUtils.formatCurrency(s.getIgst())),
                strCol("Total Tax (₹)", 130, s -> FormatUtils.formatCurrency(s.getTotalTax()))
        ));
    }

    private void loadKpisAsync() {
        String from = dateFrom.getValue().toString();
        String to = dateTo.getValue().toString();
        CompletableFuture.runAsync(() -> {
            List<Gstr3bSummary> sum = reportRepository.getGstr3bSummary(from, to);
            double salesTax = sum.size() > 0 ? sum.get(0).getTotalTax() : 0;
            double purTax = sum.size() > 1 ? sum.get(1).getTotalTax() : 0;
            double net = salesTax - purTax;
            Platform.runLater(() -> {
                lblKpiSalesGst.setText(FormatUtils.formatCurrency(salesTax));
                lblKpiPurchaseGst.setText(FormatUtils.formatCurrency(purTax));
                lblKpiNetGst.setText(FormatUtils.formatCurrency(net));
            });
        });
    }

    private void refreshDataAsync() {
        String tab = activeTab;
        String from = dateFrom.getValue().toString();
        String to = dateTo.getValue().toString();
        loadKpisAsync();

        CompletableFuture.runAsync(() -> {
            switch (tab) {
                case "GSTR1" -> {
                    List<GstrItemDetail> data = reportRepository.getGstr1ItemWise(from, to);
                    Platform.runLater(() -> tableItemWise.getItems().setAll(data));
                }
                case "GSTR2" -> {
                    List<GstrItemDetail> data = reportRepository.getGstr2ItemWise(from, to);
                    Platform.runLater(() -> tableItemWise.getItems().setAll(data));
                }
                case "GSTR3B" -> {
                    List<Gstr3bSummary> data = reportRepository.getGstr3bSummary(from, to);
                    Platform.runLater(() -> tableGstr3b.getItems().setAll(data));
                }
                case "MASTER" -> {
                    List<Product> prods = productRepository.findAll();
                    Set<String> cats = new TreeSet<>(String.CASE_INSENSITIVE_ORDER);
                    for (Product p : prods) {
                        if (p.getCategoryName() != null && !p.getCategoryName().isBlank()) cats.add(p.getCategoryName().trim());
                    }
                    Platform.runLater(() -> {
                        allProductsCache = prods;
                        String prevCat = cmbMasterCatFilter.getValue();
                        cmbMasterCatFilter.getItems().setAll("All Categories");
                        cmbMasterCatFilter.getItems().addAll(cats);
                        cmbMasterCatFilter.setValue(prevCat != null && cmbMasterCatFilter.getItems().contains(prevCat) ? prevCat : "All Categories");
                        filterMasterTable();
                    });
                }
            }
        });
    }

    private void saveEditedMasterProduct() {
        if (selectedMasterProduct == null) {
            AlertUtils.showWarning("Select Product", "Click any product row in the table first.");
            return;
        }
        selectedMasterProduct.setSubCategory(txtEditSubCat.getText().trim());
        selectedMasterProduct.setHsnCode(txtEditHsn.getText().trim());
        selectedMasterProduct.setGstPercent(parseD(txtEditGstPct.getText(), selectedMasterProduct.getGstPercent()));
        selectedMasterProduct.setPurchaseRate(parseD(txtEditPurRate.getText(), selectedMasterProduct.getPurchaseRate()));
        selectedMasterProduct.setSellingRate(parseD(txtEditSellRate.getText(), selectedMasterProduct.getSellingRate()));
        selectedMasterProduct.setMrp(parseD(txtEditMrp.getText(), selectedMasterProduct.getMrp()));

        if (productRepository.update(selectedMasterProduct)) {
            tableGstMaster.refresh();
            AlertUtils.showSuccess("Saved", "Updated GST & HSN for " + selectedMasterProduct.getName());
        } else {
            AlertUtils.showError("Error", "Could not update product.");
        }
    }

    private void filterMasterTable() {
        String q = txtMasterSearch != null && txtMasterSearch.getText() != null ? txtMasterSearch.getText().trim().toLowerCase() : "";
        String cat = cmbMasterCatFilter != null ? cmbMasterCatFilter.getValue() : "All Categories";
        List<Product> filtered = allProductsCache.stream().filter(p -> {
            if (cat != null && !"All Categories".equals(cat) && !cat.equalsIgnoreCase(nz(p.getCategoryName()))) return false;
            if (q.isEmpty()) return true;
            return nz(p.getName()).toLowerCase().contains(q)
                    || nz(p.getCode()).toLowerCase().contains(q)
                    || nz(p.getCategoryName()).toLowerCase().contains(q)
                    || nz(p.getSubCategory()).toLowerCase().contains(q)
                    || nz(p.getHsnCode()).toLowerCase().contains(q);
        }).toList();
        tableGstMaster.getItems().setAll(filtered);
    }

    private void exportGstMasterExcel() {
        FileChooser fc = new FileChooser();
        fc.setTitle("Export 15-Col GST Product Master (.xlsx)");
        fc.setInitialFileName("Annachi_Supermarket_GST_Master_" + LocalDate.now() + ".xlsx");
        fc.getExtensionFilters().add(new FileChooser.ExtensionFilter("Excel Workbook (*.xlsx)", "*.xlsx"));
        File dest = fc.showSaveDialog(gstMasterPane.getScene().getWindow());
        if (dest == null) return;

        try (XSSFWorkbook wb = new XSSFWorkbook()) {
            Sheet sheet = wb.createSheet("GST Product Master");
            sheet.createFreezePane(0, 1);

            CellStyle hdrStyle = wb.createCellStyle();
            org.apache.poi.ss.usermodel.Font hdrFont = wb.createFont();
            hdrFont.setBold(true);
            hdrFont.setColor(IndexedColors.WHITE.getIndex());
            hdrStyle.setFont(hdrFont);
            if (hdrStyle instanceof org.apache.poi.xssf.usermodel.XSSFCellStyle xs) {
                xs.setFillForegroundColor(new XSSFColor(new byte[]{0x17, 0x36, 0x5D}, null));
                xs.setFillPattern(FillPatternType.SOLID_FOREGROUND);
            }

            DataFormat df = wb.createDataFormat();
            CellStyle pctStyle = wb.createCellStyle();
            pctStyle.setDataFormat(df.getFormat("0.##\"%\""));

            String[] headers = {
                    "S.No", "Category", "Sub Category", "Product Name / Description", "Brand",
                    "HSN Code", "GST Rate %", "CGST %", "SGST %", "IGST %",
                    "Purchase Rate ₹", "Selling Rate ₹", "MRP ₹", "Tax Status / Notes", "Source / Verification"
            };
            Row hdrRow = sheet.createRow(0);
            for (int c = 0; c < headers.length; c++) {
                Cell cell = hdrRow.createCell(c);
                cell.setCellValue(headers[c]);
                cell.setCellStyle(hdrStyle);
            }

            List<Product> rows = tableGstMaster.getItems().isEmpty() ? allProductsCache : tableGstMaster.getItems();
            int rIdx = 1;
            for (Product p : rows) {
                Row row = sheet.createRow(rIdx);
                int excelRow = rIdx + 1;
                row.createCell(0).setCellValue(rIdx);
                row.createCell(1).setCellValue(nz(p.getCategoryName()));
                row.createCell(2).setCellValue(nz(p.getSubCategory()));
                row.createCell(3).setCellValue(nz(p.getName()));
                row.createCell(4).setCellValue(nz(p.getBrandName()));
                row.createCell(5).setCellValue(nz(p.getHsnCode()));

                Cell cG = row.createCell(6); cG.setCellValue(p.getGstPercent()); cG.setCellStyle(pctStyle);
                Cell cH = row.createCell(7); cH.setCellFormula("G" + excelRow + "/2"); cH.setCellStyle(pctStyle);
                Cell cI = row.createCell(8); cI.setCellFormula("G" + excelRow + "/2"); cI.setCellStyle(pctStyle);
                Cell cJ = row.createCell(9); cJ.setCellFormula("G" + excelRow); cJ.setCellStyle(pctStyle);

                row.createCell(10).setCellValue(p.getPurchaseRate());
                row.createCell(11).setCellValue(p.getSellingRate());
                row.createCell(12).setCellValue(p.getMrp());
                row.createCell(13).setCellValue(p.getGstPercent() > 0 ? "GST included in MRP" : "Nil-rated / 0% GST");
                row.createCell(14).setCellValue("Annachi Store Master (Code " + nz(p.getCode()) + ")");
                rIdx++;
            }

            for (int c = 0; c < headers.length; c++) sheet.autoSizeColumn(c);
            try (FileOutputStream out = new FileOutputStream(dest)) {
                wb.write(out);
            }
            AlertUtils.showSuccess("Exported GST Master", "Exported " + (rIdx - 1) + " products to " + dest.getName());
        } catch (Exception ex) {
            AlertUtils.showError("Export Error", "Could not export GST Master Excel: " + ex.getMessage());
        }
    }

    private void importGstMasterExcel() {
        FileChooser fc = new FileChooser();
        fc.setTitle("Import 15-Col GST Product Master (.xlsx)");
        fc.getExtensionFilters().add(new FileChooser.ExtensionFilter("Excel Workbook (*.xlsx)", "*.xlsx"));
        File src = fc.showOpenDialog(gstMasterPane.getScene().getWindow());
        if (src == null) return;

        try (FileInputStream fis = new FileInputStream(src);
             Workbook wb = new XSSFWorkbook(fis)) {
            Sheet sheet = wb.getSheet("GST Product Master");
            if (sheet == null) sheet = wb.getSheetAt(0);
            DataFormatter fmt = new DataFormatter();
            List<Product> existing = productRepository.findAll();
            Map<String, Product> byName = new HashMap<>();
            for (Product p : existing) {
                if (p.getName() != null) byName.put(p.getName().trim().toLowerCase(), p);
            }

            int updated = 0;
            for (int r = 1; r <= sheet.getLastRowNum(); r++) {
                Row row = sheet.getRow(r);
                if (row == null) continue;
                String name = fmt.formatCellValue(row.getCell(3)).trim();
                if (name.isEmpty()) continue;
                Product match = byName.get(name.toLowerCase());
                if (match == null) continue;

                String subCat = fmt.formatCellValue(row.getCell(2)).trim();
                String hsn = fmt.formatCellValue(row.getCell(5)).trim();
                String gstStr = fmt.formatCellValue(row.getCell(6)).replace("%", "").trim();
                String purStr = fmt.formatCellValue(row.getCell(10)).replace("₹", "").replace(",", "").trim();
                String sellStr = fmt.formatCellValue(row.getCell(11)).replace("₹", "").replace(",", "").trim();
                String mrpStr = fmt.formatCellValue(row.getCell(12)).replace("₹", "").replace(",", "").trim();

                if (!subCat.isEmpty()) match.setSubCategory(subCat);
                if (!hsn.isEmpty()) match.setHsnCode(hsn);
                if (!gstStr.isEmpty()) {
                    double g = parseD(gstStr, match.getGstPercent());
                    if (g > 0 && g < 1.0) g = g * 100.0;
                    match.setGstPercent(g);
                }
                if (!purStr.isEmpty()) match.setPurchaseRate(parseD(purStr, match.getPurchaseRate()));
                if (!sellStr.isEmpty()) match.setSellingRate(parseD(sellStr, match.getSellingRate()));
                if (!mrpStr.isEmpty()) match.setMrp(parseD(mrpStr, match.getMrp()));

                if (productRepository.update(match)) updated++;
            }
            refreshDataAsync();
            AlertUtils.showSuccess("GST Master Imported", "Updated HSN/GST/Rates for " + updated + " products.");
        } catch (Exception ex) {
            AlertUtils.showError("Import Failed", "Error reading GST Master Excel: " + ex.getMessage());
        }
    }

    private void exportExcel() {
        if ("MASTER".equals(activeTab)) {
            exportGstMasterExcel();
            return;
        }
        String from = dateFrom.getValue().toString();
        String to = dateTo.getValue().toString();
        String periodText = from + " to " + to;
        CompanySettings company = settingsRepository.getCompanySettings();

        FileChooser chooser = new FileChooser();
        chooser.setTitle("Save GST Excel Report");

        if ("GSTR1".equals(activeTab) || "GSTR2".equals(activeTab)) {
            String title = "GSTR1".equals(activeTab) ? "GSTR-1 Detailed (Item-Wise)" : "GSTR-2 Detailed (Item-Wise)";
            chooser.setInitialFileName(activeTab + "_Detailed_" + from + "_to_" + to + ".xlsx");
            File file = chooser.showSaveDialog(tableItemWise.getScene().getWindow());
            if (file != null) {
                List<String> headers = List.of("DATE", "BILL NO", "GSTIN", "HSN", "ITEM DESCRIPTION", "QTY", "TAX%", "TAXABLE", "CGST", "SGST", "TOTAL");
                List<List<Object>> rows = new ArrayList<>();
                for (GstrItemDetail item : tableItemWise.getItems()) {
                    rows.add(List.of(item.getDate(), item.getBillNo(), item.getGstin(), item.getHsn(), item.getItemDescription(), item.getQty(), fmtPct(item.getTaxPercent()), item.getTaxable(), item.getCgst(), item.getSgst(), item.getTotal()));
                }
                ExcelExporter.exportToExcelWithHeader(company, title, periodText, headers, rows, file);
            }
        } else if ("GSTR3B".equals(activeTab)) {
            chooser.setInitialFileName("GSTR3B_Summary_" + from + "_to_" + to + ".xlsx");
            File file = chooser.showSaveDialog(tableGstr3b.getScene().getWindow());
            if (file != null) {
                List<String> headers = List.of("SUMMARY CATEGORY", "TAXABLE VALUE", "CGST", "SGST", "IGST", "TOTAL TAX");
                List<List<Object>> rows = new ArrayList<>();
                for (Gstr3bSummary s : tableGstr3b.getItems()) {
                    rows.add(List.of(s.getCategory(), s.getTaxableValue(), s.getCgst(), s.getSgst(), s.getIgst(), s.getTotalTax()));
                }
                ExcelExporter.exportToExcelWithHeader(company, "GSTR-3B Tax Summary", periodText, headers, rows, file);
            }
        } else if ("CBIC".equals(activeTab)) {
            chooser.setInitialFileName("CBIC_Reference_Schedule.xlsx");
            File file = chooser.showSaveDialog(tableCbic.getScene().getWindow());
            if (file != null) {
                List<String> headers = List.of("S.No", "Category", "Sub Category", "Description", "HSN Code", "GST %", "CGST %", "SGST %", "IGST %", "Tax Status", "Source");
                List<List<Object>> rows = new ArrayList<>();
                for (CbicRule r : tableCbic.getItems()) {
                    rows.add(List.of(r.sNo(), r.category(), r.subCategory(), r.description(), r.hsnCode(), fmtPct(r.gstPercent()), fmtPct(r.cgstPercent()), fmtPct(r.sgstPercent()), fmtPct(r.igstPercent()), r.taxStatus(), r.source()));
                }
                ExcelExporter.exportToExcelWithHeader(company, "CBIC GST Reference Schedule", "", headers, rows, file);
            }
        }
    }

    private void exportPdf() {
        String from = dateFrom.getValue().toString();
        String to = dateTo.getValue().toString();
        String periodText = from + " to " + to;
        CompanySettings company = settingsRepository.getCompanySettings();

        FileChooser chooser = new FileChooser();
        chooser.setTitle("Save GST PDF Report");

        if ("GSTR1".equals(activeTab) || "GSTR2".equals(activeTab)) {
            String title = "GSTR1".equals(activeTab) ? "GSTR-1 Detailed (Item-Wise)" : "GSTR-2 Detailed (Item-Wise)";
            chooser.setInitialFileName(activeTab + "_Detailed_" + from + "_to_" + to + ".pdf");
            File file = chooser.showSaveDialog(tableItemWise.getScene().getWindow());
            if (file != null) {
                List<String> headers = List.of("Date", "Bill No", "GSTIN", "HSN", "Item Description", "Qty", "Tax%", "Taxable", "CGST", "SGST", "Total");
                List<List<Object>> rows = new ArrayList<>();
                for (GstrItemDetail item : tableItemWise.getItems()) {
                    rows.add(List.of(item.getDate(), item.getBillNo(), item.getGstin(), item.getHsn(), item.getItemDescription(), item.getQty(), fmtPct(item.getTaxPercent()), FormatUtils.formatCurrency(item.getTaxable()), FormatUtils.formatCurrency(item.getCgst()), FormatUtils.formatCurrency(item.getSgst()), FormatUtils.formatCurrency(item.getTotal())));
                }
                PDFUtils.createReportPdfWithHeader(company, title, periodText, headers, rows, file);
            }
        } else if ("GSTR3B".equals(activeTab)) {
            chooser.setInitialFileName("GSTR3B_Summary_" + from + "_to_" + to + ".pdf");
            File file = chooser.showSaveDialog(tableGstr3b.getScene().getWindow());
            if (file != null) {
                List<String> headers = List.of("Category", "Taxable Value", "CGST", "SGST", "IGST", "Total Tax");
                List<List<Object>> rows = new ArrayList<>();
                for (Gstr3bSummary s : tableGstr3b.getItems()) {
                    rows.add(List.of(s.getCategory(), FormatUtils.formatCurrency(s.getTaxableValue()), FormatUtils.formatCurrency(s.getCgst()), FormatUtils.formatCurrency(s.getSgst()), FormatUtils.formatCurrency(s.getIgst()), FormatUtils.formatCurrency(s.getTotalTax())));
                }
                PDFUtils.createReportPdfWithHeader(company, "GSTR-3B Tax Summary", periodText, headers, rows, file);
            }
        } else if ("MASTER".equals(activeTab)) {
            chooser.setInitialFileName("GST_Product_Master_" + LocalDate.now() + ".pdf");
            File file = chooser.showSaveDialog(tableGstMaster.getScene().getWindow());
            if (file != null) {
                List<String> headers = List.of("Code", "Product", "Category", "HSN", "GST%", "Pur ₹", "Sell ₹", "MRP ₹");
                List<List<Object>> rows = new ArrayList<>();
                for (Product p : tableGstMaster.getItems()) {
                    rows.add(List.of(nz(p.getCode()), nz(p.getName()), nz(p.getCategoryName()), nz(p.getHsnCode()), fmtPct(p.getGstPercent()),
                            String.format("%.2f", p.getPurchaseRate()), String.format("%.2f", p.getSellingRate()), String.format("%.2f", p.getMrp())));
                }
                PDFUtils.createReportPdfWithHeader(company, "GST Product Master", LocalDate.now().toString(), headers, rows, file);
            }
        }
    }

    private static VBox kpiCard(String title, Label val, String bg, String accent) {
        VBox b = new VBox(4);
        b.setPadding(new Insets(12, 16, 12, 16));
        b.setStyle(String.format("-fx-background-color: %s; -fx-border-color: #E2E8F0 #E2E8F0 #E2E8F0 %s; -fx-border-width: 1px 1px 1px 3.5px; -fx-border-radius: 10px; -fx-background-radius: 10px;", bg, accent));
        Label t = new Label(title);
        t.setStyle("-fx-font-size: 10.5px; -fx-font-weight: 700; -fx-text-fill: #64748B;");
        b.getChildren().addAll(t, val);
        return b;
    }

    private static <T> TableColumn<T, String> strCol(String title, double width, java.util.function.Function<T, String> fn) {
        TableColumn<T, String> col = new TableColumn<>(title);
        col.setPrefWidth(width);
        col.setCellValueFactory(c -> new SimpleStringProperty(fn.apply(c.getValue())));
        return col;
    }

    private static String nz(String s) { return s == null ? "" : s.trim(); }
    private static String fmtNum(double v) { return Math.abs(v - Math.rint(v)) < 0.01 ? String.format("%.0f", v) : String.format("%.2f", v); }
    private static String fmtPct(double v) { return fmtNum(v) + "%"; }
    private static double parseD(String s, double fb) {
        try { return Double.parseDouble(s.trim().replace(",", "")); } catch (Exception e) { return fb; }
    }

    private String formatDisplayDate(String rawDate) {
        if (rawDate == null || rawDate.isEmpty()) return "";
        try {
            return LocalDate.parse(rawDate).format(DateTimeFormatter.ofPattern("dd-MM-yyyy"));
        } catch (Exception e) {
            return rawDate;
        }
    }
}
