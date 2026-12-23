package com.cooldrinks.erp.ui.views;

import com.cooldrinks.erp.model.Sale;
import com.cooldrinks.erp.repository.SalesRepository;
import com.cooldrinks.erp.service.PrintService;
import com.cooldrinks.erp.ui.IconFactory;
import com.cooldrinks.erp.ui.MainLayout;
import com.cooldrinks.erp.ui.components.ActionToolbar;
import com.cooldrinks.erp.ui.components.AppDialog;
import com.cooldrinks.erp.ui.components.DataTable;
import com.cooldrinks.erp.ui.components.PageHeader;
import com.cooldrinks.erp.ui.components.SearchInput;
import com.cooldrinks.erp.ui.components.StatusBadge;
import com.cooldrinks.erp.utils.AlertUtils;
import com.cooldrinks.erp.utils.FormatUtils;
import javafx.beans.property.SimpleStringProperty;
import javafx.collections.FXCollections;
import javafx.geometry.Insets;
import javafx.scene.Node;
import javafx.scene.control.*;
import javafx.scene.layout.*;
import javafx.scene.web.WebView;
import javafx.stage.Window;

import java.util.List;

public class EstimateBillsView {
    private final MainLayout mainLayout;
    private final SalesRepository salesRepository = new SalesRepository();
    private final PrintService printService = new PrintService();
    private DataTable<Sale> dtEstimates;

    public EstimateBillsView(MainLayout mainLayout) {
        this.mainLayout = mainLayout;
    }

    public Node getView() {
        VBox root = new VBox(16);
        root.getStyleClass().add("page-container");

        Button btnNewEstimate = new Button("New Estimate");
        btnNewEstimate.setGraphic(IconFactory.createSidebarIcon("plus", "#FFFFFF"));
        btnNewEstimate.getStyleClass().add("btn-primary");
        btnNewEstimate.setOnAction(e -> mainLayout.loadSalesBillingView());

        PageHeader header = new PageHeader(
                "Quotations & Estimates",
                "View draft quotations, print estimates, or convert them to tax invoices",
                btnNewEstimate);

        SearchInput searchInput = new SearchInput("Search by Estimate No or Customer Name...", q -> {
            String l = q != null ? q.trim().toLowerCase() : "";
            dtEstimates.setPredicate(s -> l.isEmpty()
                    || (s.getInvoiceNo() != null && s.getInvoiceNo().toLowerCase().contains(l))
                    || (s.getCustomerName() != null && s.getCustomerName().toLowerCase().contains(l)));
        });
        searchInput.setPrefWidth(320);

        Button btnRefresh = new Button("Refresh");
        btnRefresh.setGraphic(IconFactory.createSidebarIcon("refresh", "#334155"));
        btnRefresh.getStyleClass().add("btn-subtle");
        btnRefresh.setOnAction(e -> loadEstimates());

        ActionToolbar toolbar = new ActionToolbar()
                .addLeft(searchInput)
                .addRight(btnRefresh);

        dtEstimates = new DataTable<Sale>().setEntityName("estimates");
        dtEstimates.setEmpty("file", "No estimates found", "Saved quotation estimates will appear here.");
        VBox.setVgrow(dtEstimates, Priority.ALWAYS);

        TableColumn<Sale, String> colEstNo = new TableColumn<>("Estimate No");
        colEstNo.setCellValueFactory(cell -> new SimpleStringProperty(cell.getValue().getInvoiceNo()));
        colEstNo.setPrefWidth(150);
        colEstNo.setStyle("-fx-font-weight: 700; -fx-text-fill: #2563EB;");

        TableColumn<Sale, String> colDate = new TableColumn<>("Date");
        colDate.setCellValueFactory(cell -> new SimpleStringProperty(FormatUtils.formatDate(cell.getValue().getInvoiceDate())));
        colDate.setPrefWidth(120);

        TableColumn<Sale, String> colCust = new TableColumn<>("Customer Name");
        colCust.setCellValueFactory(cell -> new SimpleStringProperty(cell.getValue().getCustomerName()));
        colCust.setPrefWidth(240);

        TableColumn<Sale, String> colTotal = new TableColumn<>("Estimate Total");
        colTotal.setCellValueFactory(cell -> new SimpleStringProperty(FormatUtils.formatCurrency(cell.getValue().getGrandTotal())));
        colTotal.setPrefWidth(140);
        colTotal.setStyle("-fx-alignment: CENTER-RIGHT; -fx-font-weight: 700;");

        TableColumn<Sale, String> colStatus = DataTable.badgeColumn(
                "Status",
                140,
                s -> "ESTIMATE",
                s -> StatusBadge.Tone.INFO);

        TableColumn<Sale, Void> colActions = DataTable.actionsMenuColumn(sale -> {
            MenuItem print = new MenuItem("Print Quotation");
            print.setOnAction(e -> salesRepository.getSaleByInvoiceNo(sale.getInvoiceNo())
                    .ifPresent(fullSale -> showPrintPreviewDialog(fullSale, dtEstimates.getScene() != null ? dtEstimates.getScene().getWindow() : null)));

            MenuItem convert = new MenuItem("Convert to Tax Invoice");
            convert.setOnAction(e -> salesRepository.getSaleByInvoiceNo(sale.getInvoiceNo())
                    .ifPresent(mainLayout::loadSalesBillingView));

            MenuItem del = new MenuItem("Delete Estimate");
            del.getStyleClass().add("danger-menu-item");
            del.setOnAction(e -> {
                if (AlertUtils.showConfirmation("Delete Estimate",
                        "Are you sure you want to delete estimate '" + sale.getInvoiceNo() + "'?")) {
                    salesRepository.deleteSaleInTransaction(sale.getInvoiceNo());
                    loadEstimates();
                }
            });
            return List.of(print, convert, del);
        });

        dtEstimates.getTable().getColumns().addAll(List.of(colEstNo, colDate, colCust, colTotal, colStatus, colActions));
        loadEstimates();

        root.getChildren().addAll(header, toolbar, dtEstimates);
        return root;
    }

    private void loadEstimates() {
        dtEstimates.setItems(salesRepository.findEstimateSales());
    }

    private void showPrintPreviewDialog(Sale sale, Window owner) {
        AppDialog dialog = new AppDialog(owner, "Quotation Preview — " + sale.getInvoiceNo(), "Review or print quotation", AppDialog.Size.EXPANDED);

        String html = printService.generateInvoiceHtml(sale);
        WebView webView = new WebView();
        webView.getEngine().loadContent(html);
        VBox.setVgrow(webView, Priority.ALWAYS);

        ComboBox<String> comboFormat = new ComboBox<>(FXCollections.observableArrayList("A5 Split", "A4 Standard", "Thermal 3-Inch"));
        comboFormat.setValue("A5 Split");

        HBox formatBar = new HBox(10, new Label("Format:"), comboFormat);
        formatBar.setPadding(new Insets(12, 16, 0, 16));

        VBox content = new VBox(10, formatBar, webView);
        VBox.setVgrow(webView, Priority.ALWAYS);
        dialog.setContent(content);

        dialog.getFooter().addSecondaryOutline("Close", dialog::closeForce);
        dialog.getFooter().addPrimary("Print Quotation", () -> {
            try {
                javafx.print.PrinterJob job = javafx.print.PrinterJob.createPrinterJob();
                if (job != null) {
                    boolean proceed = job.showPrintDialog(dialog.getStage());
                    if (proceed) {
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

        dialog.showAndWait();
    }
}
