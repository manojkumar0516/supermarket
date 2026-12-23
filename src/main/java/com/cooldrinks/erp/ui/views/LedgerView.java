package com.cooldrinks.erp.ui.views;

import com.cooldrinks.erp.model.Customer;
import com.cooldrinks.erp.model.LedgerEntry;
import com.cooldrinks.erp.repository.AccountsRepository;
import com.cooldrinks.erp.repository.CustomerRepository;
import com.cooldrinks.erp.ui.IconFactory;
import com.cooldrinks.erp.ui.components.ActionToolbar;
import com.cooldrinks.erp.ui.components.DataTable;
import com.cooldrinks.erp.ui.components.PageHeader;
import com.cooldrinks.erp.utils.AlertUtils;
import com.cooldrinks.erp.utils.ExcelExporter;
import com.cooldrinks.erp.utils.FormatUtils;
import javafx.beans.property.SimpleStringProperty;
import javafx.scene.Node;
import javafx.scene.control.*;
import javafx.scene.layout.*;
import javafx.stage.FileChooser;

import java.io.File;
import java.util.ArrayList;
import java.util.List;

public class LedgerView {
    private final AccountsRepository accountsRepository = new AccountsRepository();
    private final CustomerRepository customerRepository = new CustomerRepository();
    private ComboBox<Customer> comboCustomer;
    private DataTable<LedgerEntry> dtLedger;

    public Node getView() {
        VBox root = new VBox(16);
        root.getStyleClass().add("page-container");

        Button btnExport = new Button("Export Excel");
        btnExport.setGraphic(IconFactory.createSidebarIcon("download", "#1E293B"));
        btnExport.getStyleClass().add("btn-subtle");
        btnExport.setOnAction(e -> exportExcel());

        PageHeader header = new PageHeader(
                "Customer Ledger",
                "Inspect debit, credit, and running balances across customer accounts",
                btnExport);

        comboCustomer = new ComboBox<>();
        comboCustomer.setPromptText("Select Customer");
        comboCustomer.setPrefWidth(280);
        comboCustomer.getItems().setAll(customerRepository.findAll());
        if (!comboCustomer.getItems().isEmpty()) comboCustomer.getSelectionModel().select(0);
        comboCustomer.setOnAction(e -> loadLedger());

        ActionToolbar toolbar = new ActionToolbar()
                .addLeft(new Label("Customer:"), comboCustomer);

        dtLedger = new DataTable<LedgerEntry>().setEntityName("entries");
        dtLedger.setEmpty("book", "No ledger entries", "Select a customer to view their debit and credit ledger.");
        VBox.setVgrow(dtLedger, Priority.ALWAYS);

        TableColumn<LedgerEntry, String> colDate = new TableColumn<>("Date");
        colDate.setCellValueFactory(cell -> new SimpleStringProperty(FormatUtils.formatDate(cell.getValue().getDate())));
        colDate.setPrefWidth(115);

        TableColumn<LedgerEntry, String> colPart = new TableColumn<>("Particulars");
        colPart.setCellValueFactory(cell -> new SimpleStringProperty(cell.getValue().getParticular()));
        colPart.setPrefWidth(280);

        TableColumn<LedgerEntry, String> colVType = new TableColumn<>("Voucher Type");
        colVType.setCellValueFactory(cell -> new SimpleStringProperty(cell.getValue().getVoucherType()));
        colVType.setPrefWidth(120);

        TableColumn<LedgerEntry, String> colVNo = new TableColumn<>("Voucher No");
        colVNo.setCellValueFactory(cell -> new SimpleStringProperty(cell.getValue().getVoucherNo()));
        colVNo.setPrefWidth(140);

        TableColumn<LedgerEntry, String> colDebit = new TableColumn<>("Debit (₹)");
        colDebit.setCellValueFactory(cell -> new SimpleStringProperty(FormatUtils.formatTwoDecimals(cell.getValue().getDebit())));
        colDebit.setPrefWidth(120);
        colDebit.setStyle("-fx-alignment: CENTER-RIGHT; -fx-text-fill: #DC2626;");

        TableColumn<LedgerEntry, String> colCredit = new TableColumn<>("Credit (₹)");
        colCredit.setCellValueFactory(cell -> new SimpleStringProperty(FormatUtils.formatTwoDecimals(cell.getValue().getCredit())));
        colCredit.setPrefWidth(120);
        colCredit.setStyle("-fx-alignment: CENTER-RIGHT; -fx-text-fill: #16A34A;");

        TableColumn<LedgerEntry, String> colBal = new TableColumn<>("Balance (₹)");
        colBal.setCellValueFactory(cell -> new SimpleStringProperty(FormatUtils.formatTwoDecimals(cell.getValue().getBalance())));
        colBal.setPrefWidth(130);
        colBal.setStyle("-fx-alignment: CENTER-RIGHT; -fx-font-weight: 700;");

        dtLedger.getTable().getColumns().addAll(List.of(colDate, colPart, colVType, colVNo, colDebit, colCredit, colBal));
        loadLedger();

        root.getChildren().addAll(header, toolbar, dtLedger);
        return root;
    }

    private void loadLedger() {
        Customer c = comboCustomer.getSelectionModel().getSelectedItem();
        if (c != null) {
            dtLedger.setItems(accountsRepository.getCustomerLedger(c.getId()));
        }
    }

    private void exportExcel() {
        Customer c = comboCustomer.getSelectionModel().getSelectedItem();
        if (c == null) return;
        FileChooser chooser = new FileChooser();
        chooser.setTitle("Export Customer Ledger");
        chooser.setInitialFileName("Ledger_" + c.getName().replaceAll(" ", "_") + ".xlsx");
        chooser.getExtensionFilters().add(new FileChooser.ExtensionFilter("Excel Files (*.xlsx)", "*.xlsx"));
        File file = chooser.showSaveDialog(dtLedger.getScene().getWindow());
        if (file != null) {
            List<String> headers = List.of("Date", "Particulars", "Voucher Type", "Voucher No", "Debit", "Credit", "Balance");
            List<List<Object>> rows = new ArrayList<>();
            for (LedgerEntry l : dtLedger.getTable().getItems()) {
                rows.add(List.of(l.getDate(), l.getParticular(), l.getVoucherType(), l.getVoucherNo(), l.getDebit(), l.getCredit(), l.getBalance()));
            }
            ExcelExporter.exportToExcel("Customer Ledger", headers, rows, file);
            AlertUtils.showSuccess("Exported", "Customer ledger exported.");
        }
    }
}
