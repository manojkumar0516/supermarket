package com.cooldrinks.erp.ui.views;

import com.cooldrinks.erp.model.CompanySettings;
import com.cooldrinks.erp.model.Gstr3bSummary;
import com.cooldrinks.erp.model.GstrItemDetail;
import com.cooldrinks.erp.repository.ReportRepository;
import com.cooldrinks.erp.repository.SettingsRepository;
import com.cooldrinks.erp.utils.ExcelExporter;
import com.cooldrinks.erp.utils.FormatUtils;
import com.cooldrinks.erp.utils.PDFUtils;
import javafx.beans.property.SimpleDoubleProperty;
import javafx.beans.property.SimpleIntegerProperty;
import javafx.beans.property.SimpleStringProperty;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.*;
import javafx.scene.layout.*;
import javafx.stage.FileChooser;

import java.io.File;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;

public class GSTComplianceView {
    private final ReportRepository reportRepository = new ReportRepository();
    private final SettingsRepository settingsRepository = new SettingsRepository();

    private DatePicker dateFrom;
    private DatePicker dateTo;
    private Label lblReportTitle;
    private Label lblBreakdownTitle;
    private Label lblToastTitle;
    private Label lblToastDesc;
    private VBox toastPopup;

    private Button btnTabGstr1;
    private Button btnTabGstr2;
    private Button btnTabGstr3b;

    private TableView<GstrItemDetail> tableItemWise;
    private TableView<Gstr3bSummary> tableGstr3b;

    private String activeTab = "GSTR1"; // GSTR1, GSTR2, GSTR3B

    public Node getView() {
        VBox rootLayout = new VBox(16);
        rootLayout.setPadding(new Insets(16));
        rootLayout.setStyle("-fx-background-color: #F8FAFC;");

        // 1. Top Header & Action Controls Bar
        HBox headerBar = new HBox(15);
        headerBar.setAlignment(Pos.CENTER_LEFT);
        headerBar.setStyle("-fx-background-color: #FFFFFF; -fx-padding: 14px 20px; -fx-background-radius: 10px; -fx-border-color: #E2E8F0;");

        lblReportTitle = new Label("GSTR-1 DETAILED (ITEM-WISE)");
        lblReportTitle.setStyle("-fx-font-size: 18px; -fx-font-weight: bold; -fx-text-fill: #0F172A;");

        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);

        Label lblPeriod = new Label("PERIOD");
        lblPeriod.setStyle("-fx-font-size: 12px; -fx-font-weight: bold; -fx-text-fill: #64748B;");

        dateFrom = new DatePicker(LocalDate.now().withDayOfMonth(1));
        dateTo = new DatePicker(LocalDate.now());
        dateFrom.setPrefWidth(130);
        dateTo.setPrefWidth(130);

        Button btnRefresh = new Button("REFRESH");
        btnRefresh.setGraphic(com.cooldrinks.erp.ui.IconFactory.createSidebarIcon("refresh", "#334155"));
        btnRefresh.setStyle("-fx-background-color: #4F46E5; -fx-text-fill: white; -fx-font-weight: bold; -fx-padding: 8px 16px; -fx-background-radius: 6px; -fx-cursor: hand;");
        btnRefresh.setOnAction(e -> refreshData());

        Button btnExcel = new Button("EXCEL");
        btnExcel.setGraphic(com.cooldrinks.erp.ui.IconFactory.createSidebarIcon("reports", "#334155"));
        btnExcel.setStyle("-fx-background-color: #FFFFFF; -fx-border-color: #10B981; -fx-text-fill: #10B981; -fx-font-weight: bold; -fx-padding: 8px 16px; -fx-background-radius: 6px; -fx-cursor: hand;");
        btnExcel.setOnAction(e -> exportExcel());

        Button btnPdf = new Button("PDF");
        btnPdf.setGraphic(com.cooldrinks.erp.ui.IconFactory.createSidebarIcon("file", "#334155"));
        btnPdf.setStyle("-fx-background-color: #FFFFFF; -fx-border-color: #EF4444; -fx-text-fill: #EF4444; -fx-font-weight: bold; -fx-padding: 8px 16px; -fx-background-radius: 6px; -fx-cursor: hand;");
        btnPdf.setOnAction(e -> exportPdf());

        headerBar.getChildren().addAll(lblReportTitle, spacer, lblPeriod, dateFrom, dateTo, btnRefresh, btnExcel, btnPdf);

        // 2. Horizontal Sub-Navigation Tab Bar
        HBox tabBar = new HBox(10);
        tabBar.setAlignment(Pos.CENTER_LEFT);

        btnTabGstr1 = createTabButton("GSTR-1 (Sales)", "GSTR1");
        btnTabGstr2 = createTabButton("GSTR-2 (Purchases)", "GSTR2");
        btnTabGstr3b = createTabButton("GSTR-3B Summary", "GSTR3B");

        tabBar.getChildren().addAll(btnTabGstr1, btnTabGstr2, btnTabGstr3b);

        // 3. Card Container for Tables
        VBox cardContainer = new VBox(12);
        VBox.setVgrow(cardContainer, Priority.ALWAYS);
        cardContainer.setStyle("-fx-background-color: #FFFFFF; -fx-background-radius: 10px; -fx-border-color: #E2E8F0; -fx-padding: 16px;");

        lblBreakdownTitle = new Label("GSTR-1 Breakdown (Sales & Returns)");
        lblBreakdownTitle.setStyle("-fx-font-size: 16px; -fx-font-weight: bold; -fx-text-fill: #1E293B;");

        // StackPane for Tables
        StackPane tableStack = new StackPane();
        VBox.setVgrow(tableStack, Priority.ALWAYS);

        // Build Table 1: Item-wise Table (GSTR-1 & GSTR-2)
        buildItemWiseTable();

        // Build Table 2: GSTR-3B Summary Table
        buildGstr3bTable();

        tableStack.getChildren().addAll(tableItemWise, tableGstr3b);

        cardContainer.getChildren().addAll(lblBreakdownTitle, tableStack);

        rootLayout.getChildren().addAll(headerBar, tabBar, cardContainer);

        // Toast Notification Overlay
        StackPane rootStack = new StackPane();
        rootStack.getChildren().add(rootLayout);

        toastPopup = new VBox(4);
        toastPopup.setMaxSize(240, 60);
        toastPopup.setPadding(new Insets(10, 15, 10, 15));
        toastPopup.setStyle("-fx-background-color: #FFFFFF; -fx-background-radius: 8px; -fx-border-color: #CBD5E1; -fx-effect: dropshadow(three-pass-box, rgba(0,0,0,0.15), 10, 0, 0, 4);");
        lblToastTitle = new Label("Report Generated");
        lblToastTitle.setStyle("-fx-font-size: 13px; -fx-font-weight: bold; -fx-text-fill: #1E293B;");
        lblToastDesc = new Label("Found 0 detailed rows.");
        lblToastDesc.setStyle("-fx-font-size: 12px; -fx-text-fill: #64748B;");
        toastPopup.getChildren().addAll(lblToastTitle, lblToastDesc);
        StackPane.setAlignment(toastPopup, Pos.BOTTOM_RIGHT);
        StackPane.setMargin(toastPopup, new Insets(0, 30, 30, 0));

        rootStack.getChildren().add(toastPopup);

        // Initialize state
        switchTab("GSTR1");

        return rootStack;
    }

    private Button createTabButton(String title, String tabId) {
        Button btn = new Button(title);
        btn.setPadding(new Insets(10, 20, 10, 20));
        btn.setStyle("-fx-background-color: #FFFFFF; -fx-border-color: #CBD5E1; -fx-text-fill: #475569; -fx-font-weight: bold; -fx-font-size: 14px; -fx-background-radius: 8px; -fx-cursor: hand;");
        btn.setOnAction(e -> switchTab(tabId));
        return btn;
    }

    private void switchTab(String tabId) {
        activeTab = tabId;

        // Reset styles
        String inactiveStyle = "-fx-background-color: #FFFFFF; -fx-border-color: #CBD5E1; -fx-text-fill: #475569; -fx-font-weight: bold; -fx-font-size: 14px; -fx-background-radius: 8px; -fx-cursor: hand;";
        btnTabGstr1.setStyle(inactiveStyle);
        btnTabGstr2.setStyle(inactiveStyle);
        btnTabGstr3b.setStyle(inactiveStyle);

        String activeStyle = "-fx-background-color: #EFF6FF; -fx-border-color: #2563EB; -fx-text-fill: #1D4ED8; -fx-font-weight: bold; -fx-font-size: 14px; -fx-background-radius: 8px; -fx-border-radius: 8px; -fx-cursor: hand;";

        if ("GSTR1".equals(tabId)) {
            btnTabGstr1.setStyle(activeStyle);
            lblReportTitle.setText("GSTR-1 DETAILED (ITEM-WISE)");
            lblBreakdownTitle.setText("GSTR-1 Breakdown (Sales & Returns)");
            tableItemWise.setVisible(true);
            tableGstr3b.setVisible(false);
        } else if ("GSTR2".equals(tabId)) {
            btnTabGstr2.setStyle(activeStyle);
            lblReportTitle.setText("GSTR-2 DETAILED (ITEM-WISE)");
            lblBreakdownTitle.setText("GSTR-2 Breakdown (Purchases & Returns)");
            tableItemWise.setVisible(true);
            tableGstr3b.setVisible(false);
        } else if ("GSTR3B".equals(tabId)) {
            btnTabGstr3b.setStyle(activeStyle);
            lblReportTitle.setText("GSTR-3B SUMMARY");
            lblBreakdownTitle.setText("GSTR-3B Tax Summary");
            tableItemWise.setVisible(false);
            tableGstr3b.setVisible(true);
        }

        refreshData();
    }

    private void buildItemWiseTable() {
        tableItemWise = new TableView<>();
        tableItemWise.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_ALL_COLUMNS);

        TableColumn<GstrItemDetail, String> colDate = new TableColumn<>("DATE");
        colDate.setCellValueFactory(cell -> new SimpleStringProperty(formatDisplayDate(cell.getValue().getDate())));
        colDate.setPrefWidth(90);

        TableColumn<GstrItemDetail, String> colBillNo = new TableColumn<>("BILL NO");
        colBillNo.setCellValueFactory(cell -> new SimpleStringProperty(cell.getValue().getBillNo()));
        colBillNo.setPrefWidth(110);

        TableColumn<GstrItemDetail, String> colGstin = new TableColumn<>("GSTIN");
        colGstin.setCellValueFactory(cell -> new SimpleStringProperty(cell.getValue().getGstin()));
        colGstin.setPrefWidth(140);

        TableColumn<GstrItemDetail, String> colHsn = new TableColumn<>("HSN");
        colHsn.setCellValueFactory(cell -> new SimpleStringProperty(cell.getValue().getHsn()));
        colHsn.setPrefWidth(90);

        TableColumn<GstrItemDetail, String> colDesc = new TableColumn<>("ITEM DESCRIPTION");
        colDesc.setCellValueFactory(cell -> new SimpleStringProperty(cell.getValue().getItemDescription()));
        colDesc.setPrefWidth(220);

        TableColumn<GstrItemDetail, Integer> colQty = new TableColumn<>("QTY");
        colQty.setCellValueFactory(cell -> new SimpleIntegerProperty(cell.getValue().getQty()).asObject());
        colQty.setStyle("-fx-alignment: CENTER-RIGHT;");
        colQty.setPrefWidth(70);

        TableColumn<GstrItemDetail, String> colTaxPct = new TableColumn<>("TAX%");
        colTaxPct.setCellValueFactory(cell -> new SimpleStringProperty(String.format("%.0f%%", cell.getValue().getTaxPercent())));
        colTaxPct.setStyle("-fx-alignment: CENTER;");
        colTaxPct.setPrefWidth(70);

        TableColumn<GstrItemDetail, String> colTaxable = new TableColumn<>("TAXABLE");
        colTaxable.setCellValueFactory(cell -> new SimpleStringProperty(FormatUtils.formatCurrency(cell.getValue().getTaxable())));
        colTaxable.setStyle("-fx-alignment: CENTER-RIGHT;");
        colTaxable.setPrefWidth(100);

        TableColumn<GstrItemDetail, String> colCgst = new TableColumn<>("CGST");
        colCgst.setCellValueFactory(cell -> new SimpleStringProperty(FormatUtils.formatCurrency(cell.getValue().getCgst())));
        colCgst.setStyle("-fx-alignment: CENTER-RIGHT;");
        colCgst.setPrefWidth(90);

        TableColumn<GstrItemDetail, String> colSgst = new TableColumn<>("SGST");
        colSgst.setCellValueFactory(cell -> new SimpleStringProperty(FormatUtils.formatCurrency(cell.getValue().getSgst())));
        colSgst.setStyle("-fx-alignment: CENTER-RIGHT;");
        colSgst.setPrefWidth(90);

        TableColumn<GstrItemDetail, String> colTotal = new TableColumn<>("TOTAL");
        colTotal.setCellValueFactory(cell -> new SimpleStringProperty(FormatUtils.formatCurrency(cell.getValue().getTotal())));
        colTotal.setStyle("-fx-alignment: CENTER-RIGHT; -fx-font-weight: bold;");
        colTotal.setPrefWidth(110);

        tableItemWise.getColumns().addAll(java.util.List.of(colDate, colBillNo, colGstin, colHsn, colDesc, colQty, colTaxPct, colTaxable, colCgst, colSgst, colTotal));
    }

    private void buildGstr3bTable() {
        tableGstr3b = new TableView<>();
        tableGstr3b.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_ALL_COLUMNS);

        TableColumn<Gstr3bSummary, String> colCategory = new TableColumn<>("SUMMARY CATEGORY");
        colCategory.setCellValueFactory(cell -> new SimpleStringProperty(cell.getValue().getCategory()));
        colCategory.setPrefWidth(300);

        TableColumn<Gstr3bSummary, String> colTaxable = new TableColumn<>("TAXABLE VALUE (₹)");
        colTaxable.setCellValueFactory(cell -> new SimpleStringProperty(FormatUtils.formatCurrency(cell.getValue().getTaxableValue())));
        colTaxable.setStyle("-fx-alignment: CENTER-RIGHT;");
        colTaxable.setPrefWidth(130);

        TableColumn<Gstr3bSummary, String> colCgst = new TableColumn<>("CGST (₹)");
        colCgst.setCellValueFactory(cell -> new SimpleStringProperty(FormatUtils.formatCurrency(cell.getValue().getCgst())));
        colCgst.setStyle("-fx-alignment: CENTER-RIGHT;");
        colCgst.setPrefWidth(120);

        TableColumn<Gstr3bSummary, String> colSgst = new TableColumn<>("SGST (₹)");
        colSgst.setCellValueFactory(cell -> new SimpleStringProperty(FormatUtils.formatCurrency(cell.getValue().getSgst())));
        colSgst.setStyle("-fx-alignment: CENTER-RIGHT;");
        colSgst.setPrefWidth(120);

        TableColumn<Gstr3bSummary, String> colIgst = new TableColumn<>("IGST (₹)");
        colIgst.setCellValueFactory(cell -> new SimpleStringProperty(FormatUtils.formatCurrency(cell.getValue().getIgst())));
        colIgst.setStyle("-fx-alignment: CENTER-RIGHT;");
        colIgst.setPrefWidth(120);

        TableColumn<Gstr3bSummary, String> colTotalTax = new TableColumn<>("TOTAL TAX (₹)");
        colTotalTax.setCellValueFactory(cell -> new SimpleStringProperty(FormatUtils.formatCurrency(cell.getValue().getTotalTax())));
        colTotalTax.setStyle("-fx-alignment: CENTER-RIGHT; -fx-font-weight: bold;");
        colTotalTax.setPrefWidth(140);

        tableGstr3b.getColumns().addAll(java.util.List.of(colCategory, colTaxable, colCgst, colSgst, colIgst, colTotalTax));
    }

    private void refreshData() {
        String from = dateFrom.getValue().toString();
        String to = dateTo.getValue().toString();

        if ("GSTR1".equals(activeTab)) {
            List<GstrItemDetail> data = reportRepository.getGstr1ItemWise(from, to);
            tableItemWise.getItems().setAll(data);
            lblToastDesc.setText("Found " + data.size() + " detailed rows.");
        } else if ("GSTR2".equals(activeTab)) {
            List<GstrItemDetail> data = reportRepository.getGstr2ItemWise(from, to);
            tableItemWise.getItems().setAll(data);
            lblToastDesc.setText("Found " + data.size() + " detailed rows.");
        } else if ("GSTR3B".equals(activeTab)) {
            List<Gstr3bSummary> data = reportRepository.getGstr3bSummary(from, to);
            tableGstr3b.getItems().setAll(data);
            lblToastDesc.setText("Generated 3 summary rows.");
        }

        toastPopup.setVisible(true);
    }

    private void exportExcel() {
        String from = dateFrom.getValue().toString();
        String to = dateTo.getValue().toString();
        String periodText = from + " to " + to;
        CompanySettings company = settingsRepository.getCompanySettings();

        FileChooser chooser = new FileChooser();
        chooser.setTitle("Save GST Excel Report");

        if ("GSTR1".equals(activeTab)) {
            chooser.setInitialFileName("GSTR1_Detailed_" + from + "_to_" + to + ".xlsx");
            File file = chooser.showSaveDialog(tableItemWise.getScene().getWindow());
            if (file != null) {
                List<String> headers = List.of("DATE", "BILL NO", "GSTIN", "HSN", "ITEM DESCRIPTION", "QTY", "TAX%", "TAXABLE", "CGST", "SGST", "TOTAL");
                List<List<Object>> rows = new ArrayList<>();
                for (GstrItemDetail item : tableItemWise.getItems()) {
                    rows.add(List.of(item.getDate(), item.getBillNo(), item.getGstin(), item.getHsn(), item.getItemDescription(), item.getQty(), item.getTaxPercent() + "%", item.getTaxable(), item.getCgst(), item.getSgst(), item.getTotal()));
                }
                ExcelExporter.exportToExcelWithHeader(company, "GSTR-1 Detailed (Item-Wise)", periodText, headers, rows, file);
            }
        } else if ("GSTR2".equals(activeTab)) {
            chooser.setInitialFileName("GSTR2_Detailed_" + from + "_to_" + to + ".xlsx");
            File file = chooser.showSaveDialog(tableItemWise.getScene().getWindow());
            if (file != null) {
                List<String> headers = List.of("DATE", "BILL NO", "GSTIN", "HSN", "ITEM DESCRIPTION", "QTY", "TAX%", "TAXABLE", "CGST", "SGST", "TOTAL");
                List<List<Object>> rows = new ArrayList<>();
                for (GstrItemDetail item : tableItemWise.getItems()) {
                    rows.add(List.of(item.getDate(), item.getBillNo(), item.getGstin(), item.getHsn(), item.getItemDescription(), item.getQty(), item.getTaxPercent() + "%", item.getTaxable(), item.getCgst(), item.getSgst(), item.getTotal()));
                }
                ExcelExporter.exportToExcelWithHeader(company, "GSTR-2 Detailed (Item-Wise)", periodText, headers, rows, file);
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
        }
    }

    private void exportPdf() {
        String from = dateFrom.getValue().toString();
        String to = dateTo.getValue().toString();
        String periodText = from + " to " + to;
        CompanySettings company = settingsRepository.getCompanySettings();

        FileChooser chooser = new FileChooser();
        chooser.setTitle("Save GST PDF Report");

        if ("GSTR1".equals(activeTab)) {
            chooser.setInitialFileName("GSTR1_Detailed_" + from + "_to_" + to + ".pdf");
            File file = chooser.showSaveDialog(tableItemWise.getScene().getWindow());
            if (file != null) {
                List<String> headers = List.of("Date", "Bill No", "GSTIN", "HSN", "Item Description", "Qty", "Tax%", "Taxable", "CGST", "SGST", "Total");
                List<List<Object>> rows = new ArrayList<>();
                for (GstrItemDetail item : tableItemWise.getItems()) {
                    rows.add(List.of(item.getDate(), item.getBillNo(), item.getGstin(), item.getHsn(), item.getItemDescription(), item.getQty(), item.getTaxPercent() + "%", FormatUtils.formatCurrency(item.getTaxable()), FormatUtils.formatCurrency(item.getCgst()), FormatUtils.formatCurrency(item.getSgst()), FormatUtils.formatCurrency(item.getTotal())));
                }
                PDFUtils.createReportPdfWithHeader(company, "GSTR-1 Detailed (Item-Wise)", periodText, headers, rows, file);
            }
        } else if ("GSTR2".equals(activeTab)) {
            chooser.setInitialFileName("GSTR2_Detailed_" + from + "_to_" + to + ".pdf");
            File file = chooser.showSaveDialog(tableItemWise.getScene().getWindow());
            if (file != null) {
                List<String> headers = List.of("Date", "Bill No", "GSTIN", "HSN", "Item Description", "Qty", "Tax%", "Taxable", "CGST", "SGST", "Total");
                List<List<Object>> rows = new ArrayList<>();
                for (GstrItemDetail item : tableItemWise.getItems()) {
                    rows.add(List.of(item.getDate(), item.getBillNo(), item.getGstin(), item.getHsn(), item.getItemDescription(), item.getQty(), item.getTaxPercent() + "%", FormatUtils.formatCurrency(item.getTaxable()), FormatUtils.formatCurrency(item.getCgst()), FormatUtils.formatCurrency(item.getSgst()), FormatUtils.formatCurrency(item.getTotal())));
                }
                PDFUtils.createReportPdfWithHeader(company, "GSTR-2 Detailed (Item-Wise)", periodText, headers, rows, file);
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
        }
    }

    private String formatDisplayDate(String rawDate) {
        if (rawDate == null || rawDate.isEmpty()) return "";
        try {
            LocalDate d = LocalDate.parse(rawDate);
            return d.format(DateTimeFormatter.ofPattern("dd-MM-yyyy"));
        } catch (Exception e) {
            return rawDate;
        }
    }
}
