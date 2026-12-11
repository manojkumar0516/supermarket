package com.cooldrinks.erp.ui.views;

import com.cooldrinks.erp.model.Sale;
import com.cooldrinks.erp.repository.SalesRepository;
import com.cooldrinks.erp.service.PrintService;
import com.cooldrinks.erp.ui.MainLayout;
import com.cooldrinks.erp.utils.AlertUtils;
import com.cooldrinks.erp.utils.ExcelExporter;
import com.cooldrinks.erp.utils.FormatUtils;
import javafx.beans.property.SimpleStringProperty;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.collections.FXCollections;
import javafx.scene.control.*;
import javafx.scene.layout.*;
import javafx.stage.FileChooser;
import javafx.stage.Modality;
import javafx.stage.Stage;

import java.io.File;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

public class SalesListView {
    private final MainLayout mainLayout;
    private final SalesRepository salesRepository = new SalesRepository();
    private final PrintService printService = new PrintService();
    private TableView<Sale> tableSales;

    public SalesListView(MainLayout mainLayout) {
        this.mainLayout = mainLayout;
    }

    public Node getView() {
        VBox root = new VBox(15);
        root.setPadding(new Insets(10));

        // Search & Filter Toolbar
        HBox toolbar = new HBox(12);
        toolbar.setAlignment(Pos.CENTER_LEFT);
        toolbar.setStyle("-fx-background-color: #FFFFFF; -fx-padding: 12px; -fx-background-radius: 8px; -fx-border-color: #E2E8F0;");

        TextField txtSearch = new TextField();
        txtSearch.setPromptText("Search by Invoice No or Customer Name...");
        HBox.setHgrow(txtSearch, Priority.ALWAYS);

        Button btnExportExcel = new Button("EXPORT EXCEL");
        btnExportExcel.setGraphic(com.cooldrinks.erp.ui.IconFactory.createSidebarIcon("reports", "#334155"));
        btnExportExcel.getStyleClass().add("btn-secondary");
        btnExportExcel.setOnAction(e -> exportExcel());

        Button btnNewSale = new Button("NEW SALE");
        btnNewSale.setGraphic(com.cooldrinks.erp.ui.IconFactory.createSidebarIcon("add", "#FFFFFF"));
        btnNewSale.getStyleClass().add("btn-primary");
        btnNewSale.setOnAction(e -> mainLayout.loadSalesBillingView());

        toolbar.getChildren().addAll(new Label("Filter:"), txtSearch, btnExportExcel, btnNewSale);

        // Sales Invoices Table
        tableSales = new TableView<>();
        VBox.setVgrow(tableSales, Priority.ALWAYS);

        TableColumn<Sale, String> colInv = new TableColumn<>("Invoice No");
        colInv.setCellValueFactory(cell -> new SimpleStringProperty(cell.getValue().getInvoiceNo()));

        TableColumn<Sale, String> colDate = new TableColumn<>("Date");
        colDate.setCellValueFactory(cell -> new SimpleStringProperty(FormatUtils.formatDate(cell.getValue().getInvoiceDate())));

        TableColumn<Sale, String> colCust = new TableColumn<>("Customer Name");
        colCust.setCellValueFactory(cell -> new SimpleStringProperty(cell.getValue().getCustomerName()));
        colCust.setPrefWidth(220);

        TableColumn<Sale, String> colPayment = new TableColumn<>("Payment Mode");
        colPayment.setCellValueFactory(cell -> new SimpleStringProperty(cell.getValue().getPaymentType()));

        TableColumn<Sale, String> colTotal = new TableColumn<>("Grand Total");
        colTotal.setCellValueFactory(cell -> new SimpleStringProperty(FormatUtils.formatCurrency(cell.getValue().getGrandTotal())));

        TableColumn<Sale, String> colStatus = new TableColumn<>("Status");
        colStatus.setCellValueFactory(cell -> new SimpleStringProperty(cell.getValue().getStatus()));

        TableColumn<Sale, Void> colActions = new TableColumn<>("Actions");
        colActions.setPrefWidth(115);
        colActions.setMinWidth(108);
        colActions.setStyle("-fx-alignment: CENTER;");
        colActions.setCellFactory(param -> new TableCell<>() {
            private final Button btnPrint = new Button();
            private final Button btnEdit = new Button();
            private final Button btnDelete = new Button();
            private final HBox container = new HBox(6, btnPrint, btnEdit, btnDelete);
            {
                btnPrint.setGraphic(com.cooldrinks.erp.ui.IconFactory.createIcon("printer", "#2563EB", 0.62));
                btnPrint.getStyleClass().add("btn-action-icon");
                btnPrint.setTooltip(new Tooltip("View / Print Bill"));
                btnPrint.setOnAction(e -> {
                    Sale sale = getTableView().getItems().get(getIndex());
                    showPrintDialog(sale);
                });

                btnEdit.setGraphic(com.cooldrinks.erp.ui.IconFactory.createIcon("edit", "#D97706", 0.62));
                btnEdit.getStyleClass().add("btn-action-icon");
                btnEdit.setTooltip(new Tooltip("Edit Bill"));
                btnEdit.setOnAction(e -> {
                    Sale s = getTableView().getItems().get(getIndex());
                    salesRepository.getSaleByInvoiceNo(s.getInvoiceNo()).ifPresent(fullSale -> {
                        mainLayout.loadSalesBillingView(fullSale);
                    });
                });

                btnDelete.setGraphic(com.cooldrinks.erp.ui.IconFactory.createIcon("delete", "#DC2626", 0.62));
                btnDelete.getStyleClass().add("btn-action-icon");
                btnDelete.setTooltip(new Tooltip("Delete Invoice"));
                btnDelete.setOnAction(e -> {
                    Sale s = getTableView().getItems().get(getIndex());
                    boolean confirm = AlertUtils.showConfirmation("Delete Sales Invoice",
                            "Are you sure you want to delete invoice '" + s.getInvoiceNo() + "'?\nThis will revert stock and customer ledger debits.");
                    if (confirm) {
                        boolean ok = salesRepository.deleteSaleInTransaction(s.getInvoiceNo());
                        if (ok) {
                            AlertUtils.showSuccess("Invoice Deleted", "Sales Invoice '" + s.getInvoiceNo() + "' deleted and stock reverted.");
                            loadSales();
                        } else {
                            AlertUtils.showError("Delete Failed", "Unable to delete sales invoice.");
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

        TableColumn<Sale, String> colType = new TableColumn<>("Type");
        colType.setCellValueFactory(cell -> new SimpleStringProperty(cell.getValue().isWholesale() ? "Wholesale" : "Retail"));
        TableColumn<Sale, String> colDue = new TableColumn<>("Due");
        colDue.setCellValueFactory(cell -> new SimpleStringProperty(cell.getValue().getBalanceAmount() > 0.005
                ? FormatUtils.formatCurrency(cell.getValue().getBalanceAmount()) : "-"));
        colDue.setStyle("-fx-alignment: CENTER-RIGHT; -fx-text-fill: #DC2626; -fx-font-weight: bold;");
        tableSales.getColumns().addAll(java.util.List.of(colInv, colDate, colCust, colType, colPayment, colTotal, colDue, colStatus, colActions));
        loadSales();

        txtSearch.textProperty().addListener((obs, oldVal, newVal) -> {
            filterSales(newVal);
        });

        root.getChildren().addAll(toolbar, tableSales);
        return root;
    }

    private void loadSales() {
        tableSales.getItems().setAll(salesRepository.findAllSales());
    }

    private void filterSales(String query) {
        if (query == null || query.trim().isEmpty()) {
            loadSales();
            return;
        }
        String l = query.toLowerCase();
        List<Sale> filtered = new ArrayList<>();
        for (Sale s : salesRepository.findAllSales()) {
            if (s.getInvoiceNo().toLowerCase().contains(l) || s.getCustomerName().toLowerCase().contains(l)) {
                filtered.add(s);
            }
        }
        tableSales.getItems().setAll(filtered);
    }

    public static void showBillViewer(Sale sale) {
        if (sale == null) return;
        new SalesListView(null).showPrintDialog(sale);
    }

    private void showPrintDialog(Sale listRow) {
        // The list row has no item lines: load the full bill so the receipt shows every item.
        Sale sale = salesRepository.getSaleByInvoiceNo(listRow.getInvoiceNo()).orElse(listRow);
        Stage dialog = new Stage();
        dialog.initModality(Modality.APPLICATION_MODAL);
        dialog.setTitle("INVOICE VIEW - " + sale.getInvoiceNo());

        String html = printService.generateInvoiceHtml(sale);
        javafx.scene.web.WebView webView = new javafx.scene.web.WebView();
        webView.getEngine().loadContent(html);

        Label lblTitle = new Label("INVOICE VIEW");
        lblTitle.setStyle("-fx-font-size: 16px; -fx-font-weight: 900; -fx-text-fill: #1e293b;");

        ComboBox<String> comboFormat = new ComboBox<>(FXCollections.observableArrayList("Thermal Receipt", "A4 Tax Invoice"));
        comboFormat.setValue("Thermal Receipt");

        ComboBox<String> comboLang = new ComboBox<>(FXCollections.observableArrayList("Tamil (தமிழ்)", "Tamil + English", "English"));
        com.cooldrinks.erp.service.ReceiptPrinter.BillLanguage curLang = com.cooldrinks.erp.service.ReceiptPrinter.getBillLanguage();
        comboLang.getSelectionModel().select(
                curLang == com.cooldrinks.erp.service.ReceiptPrinter.BillLanguage.BILINGUAL ? 1
                        : (curLang == com.cooldrinks.erp.service.ReceiptPrinter.BillLanguage.EN ? 2 : 0));

        java.util.function.Supplier<com.cooldrinks.erp.service.ReceiptPrinter.BillLanguage> selectedLang = () -> {
            int idx = comboLang.getSelectionModel().getSelectedIndex();
            return idx == 1 ? com.cooldrinks.erp.service.ReceiptPrinter.BillLanguage.BILINGUAL
                    : (idx == 2 ? com.cooldrinks.erp.service.ReceiptPrinter.BillLanguage.EN
                    : com.cooldrinks.erp.service.ReceiptPrinter.BillLanguage.TA);
        };

        Button btnPrint = new Button("PRINT INVOICE");
        btnPrint.setGraphic(com.cooldrinks.erp.ui.IconFactory.createSidebarIcon("printer", "#FFFFFF"));
        btnPrint.setStyle("-fx-background-color: #2563eb; -fx-text-fill: white; -fx-font-weight: bold; -fx-cursor: hand;");
        btnPrint.setOnAction(e -> {
            if ("Thermal Receipt".equals(comboFormat.getValue())) {
                com.cooldrinks.erp.service.ReceiptPrinter.Result r = com.cooldrinks.erp.service.ReceiptPrinter.print(sale, dialog, true, selectedLang.get());
                if (!r.ok() && !r.message().contains("cancelled")) {
                    com.cooldrinks.erp.utils.AlertUtils.showError("Print", r.message());
                }
                return;
            }
            try {
                javafx.print.PrinterJob job = javafx.print.PrinterJob.createPrinterJob();
                if (job != null) {
                    boolean proceed = job.showPrintDialog(dialog);
                    if (proceed) {
                        webView.getEngine().print(job);
                        job.endJob();
                    }
                } else {
                    com.cooldrinks.erp.utils.AlertUtils.showError("No Printer", "No printer installed or system print service is unavailable.");
                }
            } catch (Exception ex) {
                com.cooldrinks.erp.utils.AlertUtils.showError("Print Error", "Could not send job to printer: " + ex.getMessage());
            }
        });

        Button btnWhatsApp = new Button("SHARE WHATSAPP");
        btnWhatsApp.setStyle("-fx-background-color: #25D366; -fx-text-fill: white; -fx-font-weight: bold; -fx-cursor: hand;");
        btnWhatsApp.setOnAction(e -> printService.sendWhatsApp(sale, null));

        Button btnOpenPdf = new Button("OPEN PDF");
        btnOpenPdf.setGraphic(com.cooldrinks.erp.ui.IconFactory.createSidebarIcon("eye", "#334155"));
        btnOpenPdf.setStyle("-fx-background-color: #0EA5E9; -fx-text-fill: white; -fx-font-weight: bold; -fx-cursor: hand;");
        btnOpenPdf.setOnAction(e -> {
            com.cooldrinks.erp.service.ReceiptPrinter.Result r =
                    com.cooldrinks.erp.service.ReceiptPrinter.openPdf(sale, dialog, selectedLang.get());
            if (!r.ok()) com.cooldrinks.erp.utils.AlertUtils.showError("PDF", r.message());
        });

        Button btnExportPdf = new Button("EXPORT PDF");
        btnExportPdf.setGraphic(com.cooldrinks.erp.ui.IconFactory.createSidebarIcon("file", "#FFFFFF"));
        btnExportPdf.setStyle("-fx-background-color: #059669; -fx-text-fill: white; -fx-font-weight: bold; -fx-cursor: hand;");
        btnExportPdf.setOnAction(e -> {
            javafx.stage.FileChooser chooser = new javafx.stage.FileChooser();
            chooser.setTitle("Save Invoice PDF");
            String safeInv = sale.getInvoiceNo().replaceAll("[^a-zA-Z0-9.-]", "_");
            chooser.setInitialFileName("Invoice_" + safeInv + ".pdf");
            File file = chooser.showSaveDialog(dialog.getScene().getWindow());
            if (file != null) {
                // Same format as shown: Thermal = the shop bill, A4 = full-page tax invoice
                boolean pdfSuccess = "A4 Tax Invoice".equals(comboFormat.getValue())
                        ? printService.generateA4InvoicePdf(sale, file)
                        : com.cooldrinks.erp.service.ReceiptPrinter.savePdf(sale, file, selectedLang.get());
                if (pdfSuccess) {
                    com.cooldrinks.erp.utils.AlertUtils.showSuccess("PDF Saved", "Invoice PDF saved successfully to " + file.getName());
                } else {
                    com.cooldrinks.erp.utils.AlertUtils.showError("PDF Export Failed", "Unable to generate invoice PDF.");
                }
            }
        });

        Button btnClose = new Button("Close");
        btnClose.setStyle("-fx-background-color: #64748b; -fx-text-fill: white; -fx-font-weight: bold; -fx-cursor: hand;");
        btnClose.setOnAction(e -> dialog.close());

        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);

        HBox top = new HBox(10, lblTitle, comboFormat, comboLang, spacer, btnWhatsApp, btnOpenPdf, btnExportPdf, btnPrint, btnClose);
        top.setPadding(new Insets(10, 15, 10, 15));
        top.setAlignment(Pos.CENTER_LEFT);
        top.setStyle("-fx-background-color: #f8fafc; -fx-border-color: #e2e8f0; -fx-border-width: 0 0 1 0;");

        BorderPane border = new BorderPane();
        border.setTop(top);
        Runnable showPreview = () -> {
            if ("Thermal Receipt".equals(comboFormat.getValue())) {
                border.setCenter(com.cooldrinks.erp.service.ReceiptPrinter.previewNode(sale, selectedLang.get()));
            } else {
                border.setCenter(webView);
            }
        };
        comboFormat.valueProperty().addListener((o, a, b) -> showPreview.run());
        comboLang.valueProperty().addListener((o, a, b) -> showPreview.run());
        showPreview.run();
        // Buttons keep their full text; the title shortens first on small screens.
        for (javafx.scene.Node n : List.of(comboFormat, comboLang, btnWhatsApp, btnOpenPdf, btnExportPdf, btnPrint, btnClose)) {
            if (n instanceof Region r) r.setMinWidth(Region.USE_PREF_SIZE);
        }
        lblTitle.setMinWidth(0);

        Scene scene = new Scene(border, 900, 700);
        dialog.setScene(scene);
        dialog.show();
    }

    private void exportExcel() {
        FileChooser chooser = new FileChooser();
        chooser.setTitle("Save Sales Register Excel");
        chooser.setInitialFileName("Sales_Register_" + LocalDate.now().toString() + ".xlsx");
        chooser.getExtensionFilters().add(new FileChooser.ExtensionFilter("Excel Files", "*.xlsx"));

        File file = chooser.showSaveDialog(tableSales.getScene().getWindow());
        if (file != null) {
            List<String> headers = List.of("Invoice No", "Date", "Customer", "Payment Mode", "Grand Total", "Status");
            List<List<Object>> rows = new ArrayList<>();
            for (Sale s : tableSales.getItems()) {
                rows.add(List.of(s.getInvoiceNo(), s.getInvoiceDate(), s.getCustomerName(), s.getPaymentType(), s.getGrandTotal(), s.getStatus()));
            }
            ExcelExporter.exportToExcel("Sales Register", headers, rows, file);
        }
    }
}
