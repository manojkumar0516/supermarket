package com.cooldrinks.erp.ui.views;

import com.cooldrinks.erp.config.AppConfig;
import com.cooldrinks.erp.model.Sale;
import com.cooldrinks.erp.repository.SalesRepository;
import com.cooldrinks.erp.service.PrintService;
import com.cooldrinks.erp.service.ReceiptPrinter;
import com.cooldrinks.erp.ui.IconFactory;
import com.cooldrinks.erp.ui.MainLayout;
import com.cooldrinks.erp.ui.components.*;
import com.cooldrinks.erp.ui.design.DesignTokens;
import com.cooldrinks.erp.ui.design.ThemeManager;
import com.cooldrinks.erp.utils.AlertUtils;
import com.cooldrinks.erp.utils.ExcelExporter;
import com.cooldrinks.erp.utils.FormatUtils;
import javafx.application.Platform;
import javafx.collections.FXCollections;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.print.PrinterJob;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.*;
import javafx.scene.layout.*;
import javafx.scene.web.WebView;
import javafx.stage.FileChooser;
import javafx.stage.Modality;
import javafx.stage.Stage;

import java.io.File;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.function.Supplier;

public class SalesListView {
    private final MainLayout mainLayout;
    private final SalesRepository salesRepository = new SalesRepository();
    private final PrintService printService = new PrintService();

    private DataTable<Sale> dataTable;
    private TableView<Sale> tableSales;
    private SearchInput searchInput;
    private ComboBox<String> comboStatus;
    private ComboBox<String> comboType;

    public SalesListView(MainLayout mainLayout) {
        this.mainLayout = mainLayout;
    }

    public Node getView() {
        VBox root = new VBox(16);
        root.getStyleClass().add("page-container");

        Button btnExportExcel = new Button("Export");
        btnExportExcel.setGraphic(IconFactory.createIcon("download", DesignTokens.TEXT_SECONDARY, 0.68));
        btnExportExcel.getStyleClass().add("btn-subtle");
        btnExportExcel.setOnAction(e -> exportExcel());

        Button btnNewSale = new Button("New Sale");
        btnNewSale.setGraphic(IconFactory.createIcon("plus", "#FFFFFF", 0.72));
        btnNewSale.getStyleClass().add("btn-primary");
        btnNewSale.setOnAction(e -> mainLayout.loadSalesBillingView());

        PageHeader header = new PageHeader(
                "Sales History",
                "Browse completed invoices, reprint thermal or A4 bills, edit sales, or export registers.",
                btnExportExcel, btnNewSale
        );

        TableToolbar toolbar = new TableToolbar();
        searchInput = new SearchInput("Search invoice no or customer name...", q -> applyFilters());
        searchInput.setPrefWidth(300);

        comboType = new ComboBox<>(FXCollections.observableArrayList("All Types", "Retail", "Wholesale"));
        comboType.getSelectionModel().select(0);
        comboType.setPrefWidth(130);
        comboType.setOnAction(e -> applyFilters());

        comboStatus = new ComboBox<>(FXCollections.observableArrayList("All Status", "PAID", "PARTIAL"));
        comboStatus.getSelectionModel().select(0);
        comboStatus.setPrefWidth(125);
        comboStatus.setOnAction(e -> applyFilters());

        toolbar.addLeft(searchInput);
        toolbar.addRight(comboType, comboStatus);

        dataTable = new DataTable<Sale>().setEntityName("invoices");
        dataTable.setPaginationEnabled(true);
        tableSales = dataTable.getTable();
        VBox.setVgrow(dataTable, Priority.ALWAYS);

        toolbar.addColumnsButton(dataTable);
        toolbar.addRefreshButton(this::loadSales);

        TableColumn<Sale, String> colInv = DataTable.twoLineColumn(
                "Invoice & Customer",
                250,
                "receipt",
                Sale::getInvoiceNo,
                s -> (s.getCustomerName() != null ? s.getCustomerName() : "Walk-in")
                        + " · " + FormatUtils.formatDate(s.getInvoiceDate()),
                null
        );

        TableColumn<Sale, String> colType = DataTable.badgeColumn(
                "Type",
                100,
                s -> s.isWholesale() ? "Wholesale" : "Retail",
                s -> s.isWholesale() ? StatusBadge.Tone.INFO : StatusBadge.Tone.NEUTRAL
        );

        TableColumn<Sale, String> colPayment = DataTable.textColumn("Mode", 90,
                s -> s.getPaymentType() != null ? s.getPaymentType() : "CASH");

        TableColumn<Sale, Number> colTotal = DataTable.currencyColumn("Grand Total", 110, Sale::getGrandTotal);

        TableColumn<Sale, Number> colDue = new TableColumn<>("Due");
        colDue.setMinWidth(95);
        colDue.setCellValueFactory(c -> new javafx.beans.property.SimpleDoubleProperty(c.getValue().getBalanceAmount()));
        colDue.setCellFactory(tc -> new TableCell<>() {
            @Override
            protected void updateItem(Number item, boolean empty) {
                super.updateItem(item, empty);
                if (empty || item == null) {
                    setText(null);
                    setStyle("");
                    getStyleClass().remove("table-cell-numeric");
                } else {
                    double v = item.doubleValue();
                    setText(v > 0.005 ? FormatUtils.formatCurrency(v) : "-");
                    setStyle(v > 0.005 ? "-fx-text-fill: " + DesignTokens.DANGER + "; -fx-font-weight: 700;" : "");
                    if (!getStyleClass().contains("table-cell-numeric")) {
                        getStyleClass().add("table-cell-numeric");
                    }
                }
            }
        });

        TableColumn<Sale, String> colStatus = DataTable.badgeColumn(
                "Status",
                95,
                s -> s.getStatus() != null ? s.getStatus() : "PAID",
                s -> "PAID".equalsIgnoreCase(s.getStatus()) ? StatusBadge.Tone.SUCCESS : StatusBadge.Tone.WARNING
        );

        TableColumn<Sale, Void> colActions = DataTable.actionsMenuColumn(s -> {
            MenuItem miPrint = new MenuItem("View / Print Bill", IconFactory.createIcon("printer", DesignTokens.PRIMARY, 0.65));
            miPrint.setOnAction(e -> showPrintDialog(s));

            MenuItem miEdit = new MenuItem("Edit Bill", IconFactory.createIcon("edit", DesignTokens.TEXT_SECONDARY, 0.65));
            miEdit.setOnAction(e -> salesRepository.getSaleByInvoiceNo(s.getInvoiceNo()).ifPresent(mainLayout::loadSalesBillingView));

            MenuItem miDelete = new MenuItem("Delete Invoice", IconFactory.createIcon("delete", DesignTokens.DANGER, 0.65));
            miDelete.setStyle("-fx-text-fill: " + DesignTokens.DANGER + ";");
            miDelete.setOnAction(e -> {
                if (AlertUtils.showConfirmation("Delete Sales Invoice",
                        "Are you sure you want to delete invoice '" + s.getInvoiceNo() + "'?\nThis will revert stock and customer ledger debits.")) {
                    if (salesRepository.deleteSaleInTransaction(s.getInvoiceNo())) {
                        Notification.success("Sales Invoice '" + s.getInvoiceNo() + "' deleted and stock reverted.");
                        loadSales();
                    } else {
                        AlertUtils.showError("Delete Failed", "Unable to delete sales invoice.");
                    }
                }
            });
            return List.of(miPrint, miEdit, miDelete);
        });

        tableSales.getColumns().addAll(List.of(colInv, colType, colPayment, colTotal, colDue, colStatus, colActions));
        tableSales.setRowFactory(tv -> {
            TableRow<Sale> row = new TableRow<>();
            row.setOnMouseClicked(e -> {
                if (e.getClickCount() == 2 && !row.isEmpty()) showPrintDialog(row.getItem());
            });
            return row;
        });

        VBox tableCard = new VBox(12, toolbar, dataTable);
        tableCard.getStyleClass().add("table-card");
        VBox.setVgrow(tableCard, Priority.ALWAYS);

        root.getChildren().addAll(header, tableCard);
        loadSales();
        return root;
    }

    private void loadSales() {
        dataTable.setLoading("Loading sales invoices...");
        CompletableFuture.supplyAsync(salesRepository::findAllSales)
                .thenAccept(rows -> Platform.runLater(() -> {
                    dataTable.setItems(rows);
                    applyFilters();
                }))
                .exceptionally(ex -> {
                    Platform.runLater(() -> dataTable.setError("Failed to Load Sales", ex.getMessage(), this::loadSales));
                    return null;
                });
    }

    private void applyFilters() {
        String q = searchInput != null ? searchInput.getText().toLowerCase() : "";
        String tFilter = comboType != null ? comboType.getValue() : "All Types";
        String sFilter = comboStatus != null ? comboStatus.getValue() : "All Status";

        dataTable.setPredicate(s -> {
            boolean matchQ = q.isEmpty()
                    || (s.getInvoiceNo() != null && s.getInvoiceNo().toLowerCase().contains(q))
                    || (s.getCustomerName() != null && s.getCustomerName().toLowerCase().contains(q));
            boolean matchT = "All Types".equals(tFilter)
                    || ("Wholesale".equals(tFilter) && s.isWholesale())
                    || ("Retail".equals(tFilter) && !s.isWholesale());
            boolean matchS = "All Status".equals(sFilter)
                    || (s.getStatus() != null && s.getStatus().equalsIgnoreCase(sFilter));
            return matchQ && matchT && matchS;
        });

        if (dataTable.getFilteredCount() == 0) {
            dataTable.setEmpty("receipt",
                    dataTable.getTotalCount() == 0 ? "No Sales Yet" : "No Matching Invoices",
                    dataTable.getTotalCount() == 0 ? "Complete a bill at Billing Counter to see it here." : "Try a different search or filter.");
        }
    }

    public static void showBillViewer(Sale sale) {
        if (sale == null) return;
        new SalesListView(null).showPrintDialog(sale);
    }

    private void showPrintDialog(Sale listRow) {
        Sale sale = salesRepository.getSaleByInvoiceNo(listRow.getInvoiceNo()).orElse(listRow);
        Stage dialog = new Stage();
        dialog.initModality(Modality.APPLICATION_MODAL);
        AppConfig.applyAppIcons(dialog);
        dialog.setTitle("Invoice Viewer — " + sale.getInvoiceNo());

        String html = printService.generateInvoiceHtml(sale);
        WebView webView = new WebView();
        webView.getEngine().loadContent(html);

        Label lblTitle = new Label("Invoice " + sale.getInvoiceNo());
        lblTitle.getStyleClass().add("text-section-title");

        ComboBox<String> comboFormat = new ComboBox<>(FXCollections.observableArrayList("Thermal Receipt", "A4 Tax Invoice"));
        comboFormat.setValue("Thermal Receipt");

        ComboBox<String> comboLang = new ComboBox<>(FXCollections.observableArrayList("Tamil (தமிழ்)", "Tamil + English", "English"));
        ReceiptPrinter.BillLanguage curLang = ReceiptPrinter.getBillLanguage();
        comboLang.getSelectionModel().select(
                curLang == ReceiptPrinter.BillLanguage.BILINGUAL ? 1
                        : (curLang == ReceiptPrinter.BillLanguage.EN ? 2 : 0));

        Supplier<ReceiptPrinter.BillLanguage> selectedLang = () -> {
            int idx = comboLang.getSelectionModel().getSelectedIndex();
            return idx == 1 ? ReceiptPrinter.BillLanguage.BILINGUAL
                    : (idx == 2 ? ReceiptPrinter.BillLanguage.EN : ReceiptPrinter.BillLanguage.TA);
        };

        Button btnPrint = new Button("Print Invoice");
        btnPrint.setGraphic(IconFactory.createIcon("printer", "#FFFFFF", 0.72));
        btnPrint.getStyleClass().add("btn-primary");
        btnPrint.setOnAction(e -> {
            if ("Thermal Receipt".equals(comboFormat.getValue())) {
                ReceiptPrinter.Result r = ReceiptPrinter.print(sale, dialog, true, selectedLang.get());
                if (!r.ok() && !r.message().contains("cancelled")) {
                    AlertUtils.showError("Print", r.message());
                }
                return;
            }
            try {
                PrinterJob job = PrinterJob.createPrinterJob();
                if (job != null) {
                    if (job.showPrintDialog(dialog)) {
                        webView.getEngine().print(job);
                        job.endJob();
                    }
                } else {
                    AlertUtils.showError("No Printer", "No printer installed or system print service is unavailable.");
                }
            } catch (Exception ex) {
                AlertUtils.showError("Print Error", "Could not send job to printer: " + ex.getMessage());
            }
        });

        Button btnWhatsApp = new Button("WhatsApp");
        btnWhatsApp.getStyleClass().add("btn-success");
        btnWhatsApp.setOnAction(e -> printService.sendWhatsApp(sale, null));

        Button btnOpenPdf = new Button("Open PDF");
        btnOpenPdf.setGraphic(IconFactory.createIcon("eye", DesignTokens.PRIMARY, 0.70));
        btnOpenPdf.getStyleClass().add("btn-primary-outline");
        btnOpenPdf.setOnAction(e -> {
            ReceiptPrinter.Result r = ReceiptPrinter.openPdf(sale, dialog, selectedLang.get());
            if (!r.ok()) AlertUtils.showError("PDF", r.message());
        });

        Button btnExportPdf = new Button("Save PDF");
        btnExportPdf.setGraphic(IconFactory.createIcon("file", DesignTokens.TEXT_SECONDARY, 0.70));
        btnExportPdf.getStyleClass().add("btn-subtle");
        btnExportPdf.setOnAction(e -> {
            FileChooser chooser = new FileChooser();
            chooser.setTitle("Save Invoice PDF");
            String safeInv = sale.getInvoiceNo().replaceAll("[^a-zA-Z0-9.-]", "_");
            chooser.setInitialFileName("Invoice_" + safeInv + ".pdf");
            File file = chooser.showSaveDialog(dialog.getScene().getWindow());
            if (file != null) {
                boolean pdfSuccess = "A4 Tax Invoice".equals(comboFormat.getValue())
                        ? printService.generateA4InvoicePdf(sale, file)
                        : ReceiptPrinter.savePdf(sale, file, selectedLang.get());
                if (pdfSuccess) {
                    Notification.success("Saved PDF: " + file.getName());
                } else {
                    AlertUtils.showError("PDF Export Failed", "Unable to generate invoice PDF.");
                }
            }
        });

        Button btnClose = new Button("Close");
        btnClose.getStyleClass().add("btn-subtle");
        btnClose.setOnAction(e -> dialog.close());

        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);

        HBox top = new HBox(10, lblTitle, comboFormat, comboLang, spacer, btnWhatsApp, btnOpenPdf, btnExportPdf, btnPrint, btnClose);
        top.getStyleClass().add("app-dialog-header");
        top.setAlignment(Pos.CENTER_LEFT);

        BorderPane border = new BorderPane();
        border.getStyleClass().add("app-dialog-root");
        border.setTop(top);
        Runnable showPreview = () -> {
            if ("Thermal Receipt".equals(comboFormat.getValue())) {
                border.setCenter(ReceiptPrinter.previewNode(sale, selectedLang.get()));
            } else {
                border.setCenter(webView);
            }
        };
        comboFormat.valueProperty().addListener((o, a, b) -> showPreview.run());
        comboLang.valueProperty().addListener((o, a, b) -> showPreview.run());
        showPreview.run();

        for (Node n : List.of(comboFormat, comboLang, btnWhatsApp, btnOpenPdf, btnExportPdf, btnPrint, btnClose)) {
            if (n instanceof Region r) r.setMinWidth(Region.USE_PREF_SIZE);
        }
        lblTitle.setMinWidth(0);

        Scene scene = new Scene(border, 940, 700);
        ThemeManager.apply(scene);
        dialog.setScene(scene);
        dialog.show();
    }

    private void exportExcel() {
        FileChooser chooser = new FileChooser();
        chooser.setTitle("Save Sales Register Excel");
        chooser.setInitialFileName("Sales_Register_" + LocalDate.now() + ".xlsx");
        chooser.getExtensionFilters().add(new FileChooser.ExtensionFilter("Excel Files", "*.xlsx"));

        File file = chooser.showSaveDialog(tableSales.getScene().getWindow());
        if (file != null) {
            List<String> headers = List.of("Invoice No", "Date", "Customer", "Payment Mode", "Grand Total", "Status");
            List<List<Object>> rows = new ArrayList<>();
            for (Sale s : tableSales.getItems()) {
                rows.add(List.of(s.getInvoiceNo(), s.getInvoiceDate(), s.getCustomerName(), s.getPaymentType(), s.getGrandTotal(), s.getStatus()));
            }
            ExcelExporter.exportToExcel("Sales Register", headers, rows, file);
            Notification.success("Exported " + rows.size() + " invoice(s).");
        }
    }
}
