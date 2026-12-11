package com.cooldrinks.erp.ui.views;

import com.cooldrinks.erp.model.Sale;
import com.cooldrinks.erp.repository.SalesRepository;
import com.cooldrinks.erp.service.PrintService;
import com.cooldrinks.erp.ui.MainLayout;
import com.cooldrinks.erp.utils.AlertUtils;
import com.cooldrinks.erp.utils.FormatUtils;
import javafx.beans.property.SimpleStringProperty;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.collections.FXCollections;
import javafx.scene.control.*;
import javafx.scene.layout.*;
import javafx.stage.Modality;
import javafx.stage.Stage;

import java.util.ArrayList;
import java.util.List;

public class EstimateBillsView {
    private final MainLayout mainLayout;
    private final SalesRepository salesRepository = new SalesRepository();
    private final PrintService printService = new PrintService();
    private TableView<Sale> tableEstimates;

    public EstimateBillsView(MainLayout mainLayout) {
        this.mainLayout = mainLayout;
    }

    public Node getView() {
        VBox root = new VBox(15);
        root.setPadding(new Insets(10));

        // Header Toolbar
        HBox toolbar = new HBox(12);
        toolbar.setAlignment(Pos.CENTER_LEFT);
        toolbar.setStyle("-fx-background-color: #FFFFFF; -fx-padding: 12px; -fx-background-radius: 8px; -fx-border-color: #E2E8F0;");

        TextField txtSearch = new TextField();
        txtSearch.setPromptText("Search by Estimate No or Customer Name...");
        HBox.setHgrow(txtSearch, Priority.ALWAYS);

        Button btnNewEstimate = new Button("NEW ESTIMATE BILL");
        btnNewEstimate.setGraphic(com.cooldrinks.erp.ui.IconFactory.createSidebarIcon("add", "#FFFFFF"));
        btnNewEstimate.setStyle("-fx-background-color: #7C3AED; -fx-text-fill: white; -fx-font-weight: bold; -fx-cursor: hand;");
        btnNewEstimate.setOnAction(e -> {
            mainLayout.loadSalesBillingView();
        });

        toolbar.getChildren().addAll(new Label("Filter Estimates:"), txtSearch, btnNewEstimate);

        // Estimates Table
        tableEstimates = new TableView<>();
        VBox.setVgrow(tableEstimates, Priority.ALWAYS);

        TableColumn<Sale, String> colEstNo = new TableColumn<>("Estimate No");
        colEstNo.setCellValueFactory(cell -> new SimpleStringProperty(cell.getValue().getInvoiceNo()));

        TableColumn<Sale, String> colDate = new TableColumn<>("Date");
        colDate.setCellValueFactory(cell -> new SimpleStringProperty(FormatUtils.formatDate(cell.getValue().getInvoiceDate())));

        TableColumn<Sale, String> colCust = new TableColumn<>("Customer Name");
        colCust.setCellValueFactory(cell -> new SimpleStringProperty(cell.getValue().getCustomerName()));
        colCust.setPrefWidth(220);

        TableColumn<Sale, String> colTotal = new TableColumn<>("Estimate Total");
        colTotal.setCellValueFactory(cell -> new SimpleStringProperty(FormatUtils.formatCurrency(cell.getValue().getGrandTotal())));

        TableColumn<Sale, String> colStatus = new TableColumn<>("Status");
        colStatus.setCellValueFactory(cell -> new SimpleStringProperty("DUMMY ESTIMATE"));
        colStatus.setStyle("-fx-text-fill: #7C3AED; -fx-font-weight: bold;");

        TableColumn<Sale, Void> colActions = new TableColumn<>("Actions");
        colActions.setPrefWidth(135);
        colActions.setStyle("-fx-alignment: CENTER;");
        colActions.setCellFactory(param -> new TableCell<>() {
            private final Button btnPrint = new Button();
            private final Button btnConvert = new Button();
            private final Button btnDelete = new Button();
            private final HBox container = new HBox(6, btnPrint, btnConvert, btnDelete);
            {
                container.setAlignment(Pos.CENTER);
                btnPrint.setGraphic(com.cooldrinks.erp.ui.IconFactory.createIcon("printer", "#475569", 0.62));
                btnPrint.getStyleClass().add("btn-action-icon");
                btnPrint.setTooltip(new Tooltip("Print Quote"));
                btnPrint.setOnAction(e -> {
                    Sale sale = getTableView().getItems().get(getIndex());
                    salesRepository.getSaleByInvoiceNo(sale.getInvoiceNo()).ifPresent(fullSale -> showPrintPreviewDialog(fullSale));
                });

                btnConvert.setGraphic(com.cooldrinks.erp.ui.IconFactory.createIcon("billing", "#2563EB", 0.62));
                btnConvert.getStyleClass().add("btn-action-icon");
                btnConvert.setTooltip(new Tooltip("Convert to Tax Invoice"));
                btnConvert.setOnAction(e -> {
                    Sale s = getTableView().getItems().get(getIndex());
                    salesRepository.getSaleByInvoiceNo(s.getInvoiceNo()).ifPresent(fullSale -> {
                        mainLayout.loadSalesBillingView(fullSale);
                    });
                });

                btnDelete.setGraphic(com.cooldrinks.erp.ui.IconFactory.createIcon("delete", "#DC2626", 0.62));
                btnDelete.getStyleClass().add("btn-action-icon");
                btnDelete.setTooltip(new Tooltip("Delete Estimate"));
                btnDelete.setOnAction(e -> {
                    Sale s = getTableView().getItems().get(getIndex());
                    boolean confirm = AlertUtils.showConfirmation("Delete Estimate",
                            "Are you sure you want to delete estimate '" + s.getInvoiceNo() + "'?");
                    if (confirm) {
                        salesRepository.deleteSaleInTransaction(s.getInvoiceNo());
                        loadEstimates();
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

        tableEstimates.getColumns().addAll(java.util.List.of(colEstNo, colDate, colCust, colTotal, colStatus, colActions));
        loadEstimates();

        txtSearch.textProperty().addListener((obs, oldVal, newVal) -> {
            filterEstimates(newVal);
        });

        root.getChildren().addAll(toolbar, tableEstimates);
        return root;
    }

    private void loadEstimates() {
        tableEstimates.getItems().setAll(salesRepository.findEstimateSales());
    }

    private void filterEstimates(String query) {
        if (query == null || query.trim().isEmpty()) {
            loadEstimates();
            return;
        }
        String l = query.toLowerCase();
        List<Sale> filtered = new ArrayList<>();
        for (Sale s : salesRepository.findEstimateSales()) {
            if (s.getInvoiceNo().toLowerCase().contains(l) || s.getCustomerName().toLowerCase().contains(l)) {
                filtered.add(s);
            }
        }
        tableEstimates.getItems().setAll(filtered);
    }

    private void showPrintPreviewDialog(Sale sale) {
        Stage dialog = new Stage();
        dialog.initModality(Modality.APPLICATION_MODAL);
        dialog.setTitle("INVOICE VIEW - " + sale.getInvoiceNo());

        String html = printService.generateInvoiceHtml(sale);
        javafx.scene.web.WebView webView = new javafx.scene.web.WebView();
        webView.getEngine().loadContent(html);

        Label lblTitle = new Label("INVOICE VIEW");
        lblTitle.setStyle("-fx-font-size: 16px; -fx-font-weight: 900; -fx-text-fill: #1e293b;");

        ComboBox<String> comboFormat = new ComboBox<>(FXCollections.observableArrayList("A5 Split", "A4 Standard", "Thermal 3-Inch"));
        comboFormat.setValue("A5 Split");

        Button btnPrint = new Button("PRINT QUOTATION");
        btnPrint.setGraphic(com.cooldrinks.erp.ui.IconFactory.createSidebarIcon("printer", "#FFFFFF"));
        btnPrint.setStyle("-fx-background-color: #2563eb; -fx-text-fill: white; -fx-font-weight: bold; -fx-cursor: hand;");
        btnPrint.setOnAction(e -> {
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

        Button btnClose = new Button("Close");
        btnClose.setStyle("-fx-background-color: #64748b; -fx-text-fill: white; -fx-font-weight: bold; -fx-cursor: hand;");
        btnClose.setOnAction(e -> dialog.close());

        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);

        HBox top = new HBox(12, lblTitle, comboFormat, spacer, btnPrint, btnClose);
        top.setPadding(new Insets(10, 15, 10, 15));
        top.setAlignment(Pos.CENTER_LEFT);
        top.setStyle("-fx-background-color: #f8fafc; -fx-border-color: #e2e8f0; -fx-border-width: 0 0 1 0;");

        BorderPane border = new BorderPane();
        border.setTop(top);
        border.setCenter(webView);

        Scene scene = new Scene(border, 900, 700);
        dialog.setScene(scene);
        dialog.show();
    }
}
