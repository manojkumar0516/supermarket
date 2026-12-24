package com.cooldrinks.erp.ui.views;

import com.cooldrinks.erp.model.CompanySettings;
import com.cooldrinks.erp.model.Gstr3bSummary;
import com.cooldrinks.erp.model.GstrItemDetail;
import com.cooldrinks.erp.model.Product;
import com.cooldrinks.erp.repository.ProductRepository;
import com.cooldrinks.erp.repository.ReportRepository;
import com.cooldrinks.erp.repository.SettingsRepository;
import com.cooldrinks.erp.ui.IconFactory;
import com.cooldrinks.erp.ui.components.*;
import com.cooldrinks.erp.ui.design.DesignTokens;
import com.cooldrinks.erp.utils.AlertUtils;
import com.cooldrinks.erp.utils.ExcelExporter;
import com.cooldrinks.erp.utils.FormatUtils;
import com.cooldrinks.erp.utils.PDFUtils;
import javafx.application.Platform;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.*;
import javafx.scene.layout.*;
import javafx.stage.FileChooser;
import javafx.stage.Window;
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
 * Enterprise Blue GST Manager:
 * - MetricCards (Sales GST Collected, Purchase Tax Credit, Net Tax)
 * - Clean DataTable views for Products GST Setup, 42 CBIC Reference, GSTR-1/2, GSTR-3B
 * - Quick GST% pill editor + 15-Column Excel Export/Import + PDF Export
 */
public class GSTComplianceView {
    private final ReportRepository reportRepository = new ReportRepository();
    private final SettingsRepository settingsRepository = new SettingsRepository();
    private final ProductRepository productRepository = new ProductRepository();

    private DatePicker dateFrom;
    private DatePicker dateTo;
    private MetricCard cardSalesGst;
    private MetricCard cardPurchaseGst;
    private MetricCard cardNetGst;

    private ToggleButton btnTabMaster;
    private ToggleButton btnTabCbic;
    private ToggleButton btnTabGstr1;
    private ToggleButton btnTabGstr2;
    private ToggleButton btnTabGstr3b;

    private VBox gstMasterPane;
    private VBox cbicRefPane;
    private VBox itemWiseCard;
    private VBox gstr3bCard;

    private DataTable<Product> dtGstMaster;
    private DataTable<CbicRule> dtCbic;
    private DataTable<GstrItemDetail> dtItemWise;
    private DataTable<Gstr3bSummary> dtGstr3b;

    private SearchInput searchMaster;
    private ComboBox<String> cmbMasterCatFilter;
    private List<Product> allProductsCache = new ArrayList<>();
    private Product selectedMasterProduct;
    private StatusBadge badgeSelectedProd;
    private TextField txtEditSubCat;
    private TextField txtEditHsn;
    private TextField txtEditGstPct;
    private TextField txtEditPurRate;
    private TextField txtEditSellRate;
    private TextField txtEditMrp;
    private Label lblSplitPreview;

    private SearchInput searchCbic;
    private String activeTab = "MASTER";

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
        VBox rootLayout = new VBox(16);
        rootLayout.getStyleClass().add("page-container");

        dateFrom = new DatePicker(LocalDate.now().withDayOfMonth(1));
        dateTo = new DatePicker(LocalDate.now());
        dateFrom.setPrefWidth(124);
        dateTo.setPrefWidth(124);
        dateFrom.setMinWidth(Region.USE_PREF_SIZE);
        dateTo.setMinWidth(Region.USE_PREF_SIZE);

        Button btnRefresh = new Button("Refresh");
        btnRefresh.setGraphic(IconFactory.createIcon("refresh", DesignTokens.TEXT_SECONDARY, 0.68));
        btnRefresh.getStyleClass().add("btn-subtle");
        btnRefresh.setMinWidth(Region.USE_PREF_SIZE);
        btnRefresh.setOnAction(e -> refreshDataAsync());

        Button btnExcel = new Button("Export Excel");
        btnExcel.setGraphic(IconFactory.createIcon("download", DesignTokens.PRIMARY, 0.68));
        btnExcel.getStyleClass().add("btn-primary-outline");
        btnExcel.setMinWidth(Region.USE_PREF_SIZE);
        btnExcel.setOnAction(e -> exportExcel());

        Button btnPdf = new Button("Export PDF");
        btnPdf.setGraphic(IconFactory.createIcon("file", "#FFFFFF", 0.68));
        btnPdf.getStyleClass().add("btn-primary");
        btnPdf.setMinWidth(Region.USE_PREF_SIZE);
        btnPdf.setOnAction(e -> exportPdf());

        PageHeader header = new PageHeader(
                "GST & Tax Management",
                "Customer bills include GST inside MRP. Configure HSN/GST slabs and export GSTR returns.",
                btnRefresh, btnExcel, btnPdf
        );

        Label lblFrom = new Label("From:");
        lblFrom.setMinWidth(Region.USE_PREF_SIZE);
        Label lblTo = new Label("To:");
        lblTo.setMinWidth(Region.USE_PREF_SIZE);
        HBox dateRangeBar = new HBox(8, lblFrom, dateFrom, lblTo, dateTo);
        dateRangeBar.setAlignment(Pos.CENTER_RIGHT);
        dateRangeBar.setMinWidth(Region.USE_PREF_SIZE);

        cardSalesGst = new MetricCard("Sales GST Collected", "₹0.00", "Included in MRP", DesignTokens.PRIMARY);
        cardPurchaseGst = new MetricCard("Purchase GST Credit (ITC)", "₹0.00", "Input tax credit paid", DesignTokens.SUCCESS);
        cardNetGst = new MetricCard("Net GST Payable", "₹0.00", "Sales GST − Purchase ITC", DesignTokens.DANGER);
        HBox kpiRow = new HBox(14, cardSalesGst, cardPurchaseGst, cardNetGst);
        for (Node n : kpiRow.getChildren()) HBox.setHgrow(n, Priority.ALWAYS);

        // Segmented Navigation Switch
        ToggleGroup tg = new ToggleGroup();
        btnTabMaster = new ToggleButton("Products GST Setup");
        btnTabCbic = new ToggleButton("CBIC GST% Guide (42)");
        btnTabGstr1 = new ToggleButton("Sales GST (GSTR-1)");
        btnTabGstr2 = new ToggleButton("Purchase GST (GSTR-2)");
        btnTabGstr3b = new ToggleButton("Monthly Summary (GSTR-3B)");

        for (ToggleButton tb : List.of(btnTabMaster, btnTabCbic, btnTabGstr1, btnTabGstr2, btnTabGstr3b)) {
            tb.setToggleGroup(tg);
            tb.setMinWidth(Region.USE_PREF_SIZE);
        }
        btnTabMaster.setSelected(true);

        FlowPane tabBar = new FlowPane(4, 4, btnTabMaster, btnTabCbic, btnTabGstr1, btnTabGstr2, btnTabGstr3b);
        tabBar.getStyleClass().add("price-mode-switch");
        tabBar.setAlignment(Pos.CENTER_LEFT);
        tabBar.setPrefWrapLength(740);

        btnTabMaster.setOnAction(e -> switchTab("MASTER"));
        btnTabCbic.setOnAction(e -> switchTab("CBIC"));
        btnTabGstr1.setOnAction(e -> switchTab("GSTR1"));
        btnTabGstr2.setOnAction(e -> switchTab("GSTR2"));
        btnTabGstr3b.setOnAction(e -> switchTab("GSTR3B"));

        StackPane contentStack = new StackPane();
        VBox.setVgrow(contentStack, Priority.ALWAYS);

        buildGstMasterPane();
        buildCbicRefPane();
        buildItemWisePane();
        buildGstr3bPane();

        contentStack.getChildren().addAll(gstMasterPane, cbicRefPane, itemWiseCard, gstr3bCard);

        FlowPane tabHeaderRow = new FlowPane(12, 8, tabBar, dateRangeBar);
        tabHeaderRow.setAlignment(Pos.CENTER_LEFT);

        rootLayout.getChildren().addAll(header, kpiRow, tabHeaderRow, contentStack);
        switchTab("MASTER");
        loadKpisAsync();

        ScrollPane pageScroll = new ScrollPane(rootLayout);
        pageScroll.setFitToWidth(true);
        pageScroll.setHbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
        pageScroll.getStyleClass().add("hidden-scroll");
        pageScroll.setStyle("-fx-background-color: transparent; -fx-background: transparent;");
        return pageScroll;
    }

    private void switchTab(String tabId) {
        activeTab = tabId;
        for (ToggleButton tb : List.of(btnTabMaster, btnTabCbic, btnTabGstr1, btnTabGstr2, btnTabGstr3b)) {
            tb.getStyleClass().setAll("price-mode-btn");
            if (tb.isSelected()) tb.getStyleClass().add("price-mode-btn-active");
        }
        gstMasterPane.setVisible("MASTER".equals(tabId));
        cbicRefPane.setVisible("CBIC".equals(tabId));
        itemWiseCard.setVisible("GSTR1".equals(tabId) || "GSTR2".equals(tabId));
        gstr3bCard.setVisible("GSTR3B".equals(tabId));
        refreshDataAsync();
    }

    private void buildGstMasterPane() {
        gstMasterPane = new VBox(12);

        TableToolbar toolbar = new TableToolbar();
        searchMaster = new SearchInput("Search product name, code, category, or HSN...", q -> filterMasterTable());
        HBox.setHgrow(searchMaster, Priority.ALWAYS);

        cmbMasterCatFilter = new ComboBox<>();
        cmbMasterCatFilter.getItems().add("All Categories");
        cmbMasterCatFilter.setValue("All Categories");
        cmbMasterCatFilter.setPrefWidth(155);
        cmbMasterCatFilter.setMinWidth(130);
        cmbMasterCatFilter.setOnAction(e -> filterMasterTable());

        Button btnImportExcel = new Button("Import Excel");
        btnImportExcel.setTooltip(new Tooltip("Import 15-Col GST Excel"));
        btnImportExcel.getStyleClass().add("btn-subtle");
        btnImportExcel.setMinWidth(Region.USE_PREF_SIZE);
        btnImportExcel.setOnAction(e -> importGstMasterExcel());

        Button btnExportExcel = new Button("Export Excel");
        btnExportExcel.setTooltip(new Tooltip("Export 15-Col GST Excel"));
        btnExportExcel.getStyleClass().add("btn-primary-outline");
        btnExportExcel.setMinWidth(Region.USE_PREF_SIZE);
        btnExportExcel.setOnAction(e -> exportGstMasterExcel());

        dtGstMaster = new DataTable<Product>().setEntityName("products");
        dtGstMaster.setPaginationEnabled(true);
        dtGstMaster.setMinHeight(240);
        dtGstMaster.setPrefHeight(290);
        VBox.setVgrow(dtGstMaster, Priority.ALWAYS);

        toolbar.addLeft(searchMaster);
        toolbar.addRight(cmbMasterCatFilter, btnImportExcel, btnExportExcel);
        toolbar.addColumnsButton(dtGstMaster);

        TableColumn<Product, String> colProd = DataTable.twoLineColumn(
                "Product", 240, "cube", Product::getName,
                p -> nz(p.getCode()) + " · " + nz(p.getCategoryName())
                        + (nz(p.getSubCategory()).isEmpty() ? "" : " (" + nz(p.getSubCategory()) + ")"),
                Product::getImagePath
        );
        TableColumn<Product, String> colHsn = DataTable.textColumn("HSN", 85, p -> nz(p.getHsnCode()).isEmpty() ? "-" : nz(p.getHsnCode()));
        TableColumn<Product, String> colGst = DataTable.badgeColumn("GST Slab", 96,
                p -> fmtPct(p.getGstPercent()),
                p -> {
                    double g = p.getGstPercent();
                    if (g <= 0) return StatusBadge.Tone.NEUTRAL;
                    if (g <= 5) return StatusBadge.Tone.SUCCESS;
                    if (g <= 12) return StatusBadge.Tone.INFO;
                    return StatusBadge.Tone.WARNING;
                });
        TableColumn<Product, String> colSplit = DataTable.textColumn("CGST / SGST", 110,
                p -> fmtPct(p.getGstPercent() / 2.0) + " + " + fmtPct(p.getGstPercent() / 2.0));
        TableColumn<Product, Number> colPur = DataTable.currencyColumn("Purchase ₹", 95, Product::getPurchaseRate);
        TableColumn<Product, Number> colSell = DataTable.currencyColumn("Sell ₹", 90, Product::getSellingRate);
        TableColumn<Product, Number> colMrp = DataTable.currencyColumn("MRP ₹", 90, Product::getMrp);

        dtGstMaster.getTable().getColumns().addAll(List.of(colProd, colHsn, colGst, colSplit, colPur, colSell, colMrp));

        VBox tableCard = new VBox(12, toolbar, dtGstMaster);
        tableCard.getStyleClass().add("table-card");
        VBox.setVgrow(tableCard, Priority.ALWAYS);

        // Quick GST & HSN Editor Section (Clean 2-row FormSection)
        badgeSelectedProd = StatusBadge.of("Click a product row above to edit GST", StatusBadge.Tone.INFO);
        lblSplitPreview = new Label("₹100 MRP = ₹100.00 Base + ₹0.00 GST");
        lblSplitPreview.getStyleClass().add("text-caption");

        txtEditHsn = new TextField(); txtEditHsn.setPromptText("HSN");
        txtEditGstPct = new TextField(); txtEditGstPct.setPromptText("0–28");
        txtEditSubCat = new TextField(); txtEditSubCat.setPromptText("Sub Category");
        txtEditPurRate = new TextField(); txtEditPurRate.setPromptText("0.00");
        txtEditSellRate = new TextField(); txtEditSellRate.setPromptText("0.00");
        txtEditMrp = new TextField(); txtEditMrp.setPromptText("0.00");

        FlowPane quickRates = new FlowPane(6, 4);
        quickRates.setAlignment(Pos.CENTER_LEFT);
        for (int rate : new int[]{0, 5, 12, 18, 28}) {
            Button b = new Button(rate == 0 ? "0% Exempt" : rate + "%");
            b.getStyleClass().add("btn-subtle");
            b.setStyle("-fx-padding: 3px 9px; -fx-font-size: 11.5px; -fx-min-height: 28px;");
            b.setMinWidth(Region.USE_PREF_SIZE);
            b.setOnAction(e -> txtEditGstPct.setText(String.valueOf(rate)));
            quickRates.getChildren().add(b);
        }

        txtEditGstPct.textProperty().addListener((o, ov, nv) -> {
            double g = parseD(nv, 0);
            double base = g > 0 ? 100.0 / (1.0 + g / 100.0) : 100.0;
            double halfTax = (100.0 - base) / 2.0;
            lblSplitPreview.setText(String.format("₹100 MRP = ₹%.2f Base + ₹%.2f CGST + ₹%.2f SGST (%s)",
                    base, halfTax, halfTax, fmtPct(g)));
        });

        Button btnSave = new Button("Save GST Changes");
        btnSave.setGraphic(IconFactory.createIcon("check", "#FFFFFF", 0.70));
        btnSave.getStyleClass().add("btn-primary");
        btnSave.setMinWidth(Region.USE_PREF_SIZE);
        btnSave.setOnAction(e -> saveEditedMasterProduct());

        FlowPane editorHeader = new FlowPane(10, 8, badgeSelectedProd, quickRates, lblSplitPreview, btnSave);
        editorHeader.setAlignment(Pos.CENTER_LEFT);

        FormSection editorFields = new FormSection("Quick HSN & Rate Editor", null, 3);
        editorFields.add(new FormField("HSN Code", false, txtEditHsn), 0, 0)
                    .add(new FormField("GST %", false, txtEditGstPct), 1, 0)
                    .add(new FormField("Sub Category", false, txtEditSubCat), 2, 0)
                    .add(new FormField("Purchase ₹", false, txtEditPurRate), 0, 1)
                    .add(new FormField("Sell Rate ₹", false, txtEditSellRate), 1, 1)
                    .add(new FormField("MRP ₹", false, txtEditMrp), 2, 1);
        editorFields.getChildren().add(1, editorHeader);

        dtGstMaster.getTable().getSelectionModel().selectedItemProperty().addListener((o, ov, sel) -> {
            selectedMasterProduct = sel;
            if (sel != null) {
                badgeSelectedProd.setText(nz(sel.getCode()) + " · " + nz(sel.getName()));
                txtEditSubCat.setText(nz(sel.getSubCategory()));
                txtEditHsn.setText(nz(sel.getHsnCode()));
                txtEditGstPct.setText(fmtNum(sel.getGstPercent()));
                txtEditPurRate.setText(String.format("%.2f", sel.getPurchaseRate()));
                txtEditSellRate.setText(String.format("%.2f", sel.getSellingRate()));
                txtEditMrp.setText(String.format("%.2f", sel.getMrp()));
            }
        });

        gstMasterPane.getChildren().addAll(tableCard, editorFields);
    }

    private void buildCbicRefPane() {
        cbicRefPane = new VBox(12);

        TableToolbar toolbar = new TableToolbar();
        searchCbic = new SearchInput("Search CBIC guide (Rice, Oil, Tea, Diaper, HSN)...", q -> {
            String lq = q.toLowerCase();
            dtCbic.setPredicate(r -> lq.isEmpty()
                    || r.category().toLowerCase().contains(lq)
                    || r.subCategory().toLowerCase().contains(lq)
                    || r.description().toLowerCase().contains(lq)
                    || r.hsnCode().toLowerCase().contains(lq)
                    || fmtPct(r.gstPercent()).toLowerCase().contains(lq));
        });
        HBox.setHgrow(searchCbic, Priority.ALWAYS);

        Button btnApplyToSelected = new Button("Apply HSN & GST% to Selected Product");
        btnApplyToSelected.getStyleClass().add("btn-primary");
        btnApplyToSelected.setOnAction(e -> {
            CbicRule rule = dtCbic.getTable().getSelectionModel().getSelectedItem();
            if (rule == null) {
                AlertUtils.showWarning("Select Item", "Click any row in the CBIC Guide table first.");
                return;
            }
            if (selectedMasterProduct == null) {
                AlertUtils.showWarning("Select Product First", "Select a product in 'Products GST Setup', then click Apply here.");
                return;
            }
            selectedMasterProduct.setSubCategory(rule.subCategory());
            selectedMasterProduct.setHsnCode(rule.hsnCode());
            selectedMasterProduct.setGstPercent(rule.gstPercent());
            if (productRepository.update(selectedMasterProduct)) {
                Notification.success("Applied HSN " + rule.hsnCode() + " (" + fmtPct(rule.gstPercent()) + ") to " + selectedMasterProduct.getName());
                btnTabMaster.setSelected(true);
                switchTab("MASTER");
            }
        });

        dtCbic = new DataTable<CbicRule>().setEntityName("CBIC rules");
        dtCbic.setPaginationEnabled(true);
        VBox.setVgrow(dtCbic, Priority.ALWAYS);

        toolbar.addLeft(searchCbic);
        toolbar.addRight(btnApplyToSelected);

        dtCbic.getTable().getColumns().addAll(List.of(
                DataTable.twoLineColumn("Item & Category", 240, "tag",
                        CbicRule::description, r -> r.category() + " · " + r.subCategory(), null),
                DataTable.textColumn("HSN Code", 95, CbicRule::hsnCode),
                DataTable.badgeColumn("GST %", 85, r -> fmtPct(r.gstPercent()),
                        r -> r.gstPercent() == 0 ? StatusBadge.Tone.NEUTRAL
                                : (r.gstPercent() <= 5 ? StatusBadge.Tone.SUCCESS : StatusBadge.Tone.INFO)),
                DataTable.textColumn("CGST / SGST", 110, r -> fmtPct(r.cgstPercent()) + " + " + fmtPct(r.sgstPercent())),
                DataTable.textColumn("Simple Rule", 210, CbicRule::taxStatus),
                DataTable.textColumn("Reference", 150, CbicRule::source)
        ));
        dtCbic.setItems(CBIC_RULES);

        cbicRefPane.getChildren().addAll(toolbar, dtCbic);
        cbicRefPane.getStyleClass().add("table-card");
    }

    private void buildItemWisePane() {
        dtItemWise = new DataTable<GstrItemDetail>().setEntityName("tax items");
        dtItemWise.setPaginationEnabled(true);
        VBox.setVgrow(dtItemWise, Priority.ALWAYS);

        dtItemWise.getTable().getColumns().addAll(List.of(
                DataTable.twoLineColumn("Product & Bill", 230, "receipt",
                        GstrItemDetail::getItemDescription,
                        c -> c.getBillNo() + " · " + formatDisplayDate(c.getDate())
                                + (c.getHsn() != null && !c.getHsn().isBlank() ? " · HSN " + c.getHsn() : ""),
                        null),
                DataTable.textColumn("GSTIN", 125, c -> nz(c.getGstin()).isEmpty() ? "-" : c.getGstin()),
                DataTable.intColumn("Qty", 64, GstrItemDetail::getQty),
                DataTable.badgeColumn("GST %", 82, c -> fmtPct(c.getTaxPercent()),
                        c -> c.getTaxPercent() <= 0 ? StatusBadge.Tone.NEUTRAL : StatusBadge.Tone.INFO),
                DataTable.currencyColumn("Taxable", 100, GstrItemDetail::getTaxable),
                DataTable.currencyColumn("CGST", 88, GstrItemDetail::getCgst),
                DataTable.currencyColumn("SGST", 88, GstrItemDetail::getSgst),
                DataTable.currencyColumn("Total (MRP)", 110, GstrItemDetail::getTotal)
        ));

        itemWiseCard = new VBox(dtItemWise);
        itemWiseCard.getStyleClass().add("table-card");
    }

    private void buildGstr3bPane() {
        dtGstr3b = new DataTable<Gstr3bSummary>().setEntityName("summary rows");
        dtGstr3b.setPaginationEnabled(false);
        VBox.setVgrow(dtGstr3b, Priority.ALWAYS);

        dtGstr3b.getTable().getColumns().addAll(List.of(
                DataTable.textColumn("Summary Category", 280, Gstr3bSummary::getCategory),
                DataTable.currencyColumn("Taxable Value", 130, Gstr3bSummary::getTaxableValue),
                DataTable.currencyColumn("CGST", 110, Gstr3bSummary::getCgst),
                DataTable.currencyColumn("SGST", 110, Gstr3bSummary::getSgst),
                DataTable.currencyColumn("IGST", 110, Gstr3bSummary::getIgst),
                DataTable.currencyColumn("Total Tax", 130, Gstr3bSummary::getTotalTax)
        ));

        gstr3bCard = new VBox(dtGstr3b);
        gstr3bCard.getStyleClass().add("table-card");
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
                cardSalesGst.setValue(FormatUtils.formatCurrency(salesTax));
                cardPurchaseGst.setValue(FormatUtils.formatCurrency(purTax));
                cardNetGst.setValue(FormatUtils.formatCurrency(net));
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
                    Platform.runLater(() -> {
                        dtItemWise.setItems(data);
                        if (data.isEmpty()) dtItemWise.setEmpty("receipt", "No Sales GST Data", "No invoices found in selected date range.");
                    });
                }
                case "GSTR2" -> {
                    List<GstrItemDetail> data = reportRepository.getGstr2ItemWise(from, to);
                    Platform.runLater(() -> {
                        dtItemWise.setItems(data);
                        if (data.isEmpty()) dtItemWise.setEmpty("receipt", "No Purchase GST Data", "No supplier bills found in selected date range.");
                    });
                }
                case "GSTR3B" -> {
                    List<Gstr3bSummary> data = reportRepository.getGstr3bSummary(from, to);
                    Platform.runLater(() -> dtGstr3b.setItems(data));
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
                        dtGstMaster.setItems(prods);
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
            dtGstMaster.getTable().refresh();
            Notification.success("Updated HSN & GST for " + selectedMasterProduct.getName());
        } else {
            AlertUtils.showError("Error", "Could not update product.");
        }
    }

    private void filterMasterTable() {
        String q = searchMaster != null ? searchMaster.getText().toLowerCase() : "";
        String cat = cmbMasterCatFilter != null ? cmbMasterCatFilter.getValue() : "All Categories";
        dtGstMaster.setPredicate(p -> {
            if (cat != null && !"All Categories".equals(cat) && !cat.equalsIgnoreCase(nz(p.getCategoryName()))) return false;
            if (q.isEmpty()) return true;
            return nz(p.getName()).toLowerCase().contains(q)
                    || nz(p.getCode()).toLowerCase().contains(q)
                    || nz(p.getCategoryName()).toLowerCase().contains(q)
                    || nz(p.getSubCategory()).toLowerCase().contains(q)
                    || nz(p.getHsnCode()).toLowerCase().contains(q);
        });
    }

    private Window getOwner() {
        return gstMasterPane.getScene() != null ? gstMasterPane.getScene().getWindow() : null;
    }

    private void exportGstMasterExcel() {
        FileChooser fc = new FileChooser();
        fc.setTitle("Export 15-Col GST Product Master (.xlsx)");
        fc.setInitialFileName("Annachi_Supermarket_GST_Master_" + LocalDate.now() + ".xlsx");
        fc.getExtensionFilters().add(new FileChooser.ExtensionFilter("Excel Workbook (*.xlsx)", "*.xlsx"));
        File dest = fc.showSaveDialog(getOwner());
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

            List<Product> rows = allProductsCache;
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
            try (FileOutputStream out = new FileOutputStream(dest)) { wb.write(out); }
            Notification.success("Exported " + (rIdx - 1) + " products to " + dest.getName());
        } catch (Exception ex) {
            AlertUtils.showError("Export Error", "Could not export GST Master Excel: " + ex.getMessage());
        }
    }

    private void importGstMasterExcel() {
        FileChooser fc = new FileChooser();
        fc.setTitle("Import 15-Col GST Product Master (.xlsx)");
        fc.getExtensionFilters().add(new FileChooser.ExtensionFilter("Excel Workbook (*.xlsx)", "*.xlsx"));
        File src = fc.showOpenDialog(getOwner());
        if (src == null) return;

        try (FileInputStream fis = new FileInputStream(src); Workbook wb = new XSSFWorkbook(fis)) {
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
            Notification.success("Imported GST Master: updated " + updated + " products.");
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
            File file = chooser.showSaveDialog(getOwner());
            if (file != null) {
                List<String> headers = List.of("DATE", "BILL NO", "GSTIN", "HSN", "ITEM DESCRIPTION", "QTY", "TAX%", "TAXABLE", "CGST", "SGST", "TOTAL");
                List<List<Object>> rows = new ArrayList<>();
                for (GstrItemDetail item : dtItemWise.getTable().getItems()) {
                    rows.add(List.of(item.getDate(), item.getBillNo(), item.getGstin(), item.getHsn(), item.getItemDescription(), item.getQty(), fmtPct(item.getTaxPercent()), item.getTaxable(), item.getCgst(), item.getSgst(), item.getTotal()));
                }
                ExcelExporter.exportToExcelWithHeader(company, title, periodText, headers, rows, file);
                Notification.success("Exported " + file.getName());
            }
        } else if ("GSTR3B".equals(activeTab)) {
            chooser.setInitialFileName("GSTR3B_Summary_" + from + "_to_" + to + ".xlsx");
            File file = chooser.showSaveDialog(getOwner());
            if (file != null) {
                List<String> headers = List.of("SUMMARY CATEGORY", "TAXABLE VALUE", "CGST", "SGST", "IGST", "TOTAL TAX");
                List<List<Object>> rows = new ArrayList<>();
                for (Gstr3bSummary s : dtGstr3b.getTable().getItems()) {
                    rows.add(List.of(s.getCategory(), s.getTaxableValue(), s.getCgst(), s.getSgst(), s.getIgst(), s.getTotalTax()));
                }
                ExcelExporter.exportToExcelWithHeader(company, "GSTR-3B Tax Summary", periodText, headers, rows, file);
                Notification.success("Exported " + file.getName());
            }
        } else if ("CBIC".equals(activeTab)) {
            chooser.setInitialFileName("CBIC_Reference_Schedule.xlsx");
            File file = chooser.showSaveDialog(getOwner());
            if (file != null) {
                List<String> headers = List.of("S.No", "Category", "Sub Category", "Description", "HSN Code", "GST %", "CGST %", "SGST %", "IGST %", "Tax Status", "Source");
                List<List<Object>> rows = new ArrayList<>();
                for (CbicRule r : CBIC_RULES) {
                    rows.add(List.of(r.sNo(), r.category(), r.subCategory(), r.description(), r.hsnCode(), fmtPct(r.gstPercent()), fmtPct(r.cgstPercent()), fmtPct(r.sgstPercent()), fmtPct(r.igstPercent()), r.taxStatus(), r.source()));
                }
                ExcelExporter.exportToExcelWithHeader(company, "CBIC GST Reference Schedule", "", headers, rows, file);
                Notification.success("Exported " + file.getName());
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
            File file = chooser.showSaveDialog(getOwner());
            if (file != null) {
                List<String> headers = List.of("Date", "Bill No", "GSTIN", "HSN", "Item Description", "Qty", "Tax%", "Taxable", "CGST", "SGST", "Total");
                List<List<Object>> rows = new ArrayList<>();
                for (GstrItemDetail item : dtItemWise.getTable().getItems()) {
                    rows.add(List.of(item.getDate(), item.getBillNo(), item.getGstin(), item.getHsn(), item.getItemDescription(), item.getQty(), fmtPct(item.getTaxPercent()), FormatUtils.formatCurrency(item.getTaxable()), FormatUtils.formatCurrency(item.getCgst()), FormatUtils.formatCurrency(item.getSgst()), FormatUtils.formatCurrency(item.getTotal())));
                }
                PDFUtils.createReportPdfWithHeader(company, title, periodText, headers, rows, file);
                Notification.success("Saved PDF: " + file.getName());
            }
        } else if ("GSTR3B".equals(activeTab)) {
            chooser.setInitialFileName("GSTR3B_Summary_" + from + "_to_" + to + ".pdf");
            File file = chooser.showSaveDialog(getOwner());
            if (file != null) {
                List<String> headers = List.of("Category", "Taxable Value", "CGST", "SGST", "IGST", "Total Tax");
                List<List<Object>> rows = new ArrayList<>();
                for (Gstr3bSummary s : dtGstr3b.getTable().getItems()) {
                    rows.add(List.of(s.getCategory(), FormatUtils.formatCurrency(s.getTaxableValue()), FormatUtils.formatCurrency(s.getCgst()), FormatUtils.formatCurrency(s.getSgst()), FormatUtils.formatCurrency(s.getIgst()), FormatUtils.formatCurrency(s.getTotalTax())));
                }
                PDFUtils.createReportPdfWithHeader(company, "GSTR-3B Tax Summary", periodText, headers, rows, file);
                Notification.success("Saved PDF: " + file.getName());
            }
        } else if ("MASTER".equals(activeTab)) {
            chooser.setInitialFileName("GST_Product_Master_" + LocalDate.now() + ".pdf");
            File file = chooser.showSaveDialog(getOwner());
            if (file != null) {
                List<String> headers = List.of("Code", "Product", "Category", "HSN", "GST%", "Pur ₹", "Sell ₹", "MRP ₹");
                List<List<Object>> rows = new ArrayList<>();
                for (Product p : allProductsCache) {
                    rows.add(List.of(nz(p.getCode()), nz(p.getName()), nz(p.getCategoryName()), nz(p.getHsnCode()), fmtPct(p.getGstPercent()),
                            String.format("%.2f", p.getPurchaseRate()), String.format("%.2f", p.getSellingRate()), String.format("%.2f", p.getMrp())));
                }
                PDFUtils.createReportPdfWithHeader(company, "GST Product Master", LocalDate.now().toString(), headers, rows, file);
                Notification.success("Saved PDF: " + file.getName());
            }
        }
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
