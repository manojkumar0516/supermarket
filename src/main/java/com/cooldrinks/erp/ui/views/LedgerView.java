package com.cooldrinks.erp.ui.views;

import com.cooldrinks.erp.model.Customer;
import com.cooldrinks.erp.model.LedgerEntry;
import com.cooldrinks.erp.repository.AccountsRepository;
import com.cooldrinks.erp.repository.CustomerRepository;
import com.cooldrinks.erp.utils.ExcelExporter;
import com.cooldrinks.erp.utils.FormatUtils;
import javafx.beans.property.SimpleDoubleProperty;
import javafx.beans.property.SimpleStringProperty;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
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
    private TableView<LedgerEntry> tableLedger;

    public Node getView() {
        VBox root = new VBox(15);
        root.setPadding(new Insets(10));

        HBox toolbar = new HBox(12);
        toolbar.setAlignment(Pos.CENTER_LEFT);
        toolbar.setStyle("-fx-background-color: #FFFFFF; -fx-padding: 12px; -fx-background-radius: 8px; -fx-border-color: #E2E8F0;");

        comboCustomer = new ComboBox<>();
        comboCustomer.setPromptText("Select Customer");
        comboCustomer.getItems().setAll(customerRepository.findAll());
        if (!comboCustomer.getItems().isEmpty()) comboCustomer.getSelectionModel().select(0);

        comboCustomer.setOnAction(e -> loadLedger());

        Button btnExport = new Button("EXPORT EXCEL");
        btnExport.setGraphic(com.cooldrinks.erp.ui.IconFactory.createSidebarIcon("reports", "#334155"));
        btnExport.getStyleClass().add("btn-secondary");
        btnExport.setOnAction(e -> exportExcel());

        toolbar.getChildren().addAll(new Label("Select Customer:"), comboCustomer, btnExport);

        tableLedger = new TableView<>();
        VBox.setVgrow(tableLedger, Priority.ALWAYS);

        TableColumn<LedgerEntry, String> colDate = new TableColumn<>("Date");
        colDate.setCellValueFactory(cell -> new SimpleStringProperty(FormatUtils.formatDate(cell.getValue().getDate())));

        TableColumn<LedgerEntry, String> colPart = new TableColumn<>("Particulars");
        colPart.setCellValueFactory(cell -> new SimpleStringProperty(cell.getValue().getParticular()));
        colPart.setPrefWidth(280);

        TableColumn<LedgerEntry, String> colVType = new TableColumn<>("Voucher Type");
        colVType.setCellValueFactory(cell -> new SimpleStringProperty(cell.getValue().getVoucherType()));

        TableColumn<LedgerEntry, String> colVNo = new TableColumn<>("Voucher No");
        colVNo.setCellValueFactory(cell -> new SimpleStringProperty(cell.getValue().getVoucherNo()));

        TableColumn<LedgerEntry, Double> colDebit = new TableColumn<>("Debit (₹)");
        colDebit.setCellValueFactory(cell -> new SimpleDoubleProperty(cell.getValue().getDebit()).asObject());

        TableColumn<LedgerEntry, Double> colCredit = new TableColumn<>("Credit (₹)");
        colCredit.setCellValueFactory(cell -> new SimpleDoubleProperty(cell.getValue().getCredit()).asObject());

        TableColumn<LedgerEntry, Double> colBal = new TableColumn<>("Balance (₹)");
        colBal.setCellValueFactory(cell -> new SimpleDoubleProperty(cell.getValue().getBalance()).asObject());

        tableLedger.getColumns().addAll(java.util.List.of(colDate, colPart, colVType, colVNo, colDebit, colCredit, colBal));
        loadLedger();

        root.getChildren().addAll(toolbar, tableLedger);
        return root;
    }

    private void loadLedger() {
        Customer c = comboCustomer.getSelectionModel().getSelectedItem();
        if (c != null) {
            tableLedger.getItems().setAll(accountsRepository.getCustomerLedger(c.getId()));
        }
    }

    private void exportExcel() {
        Customer c = comboCustomer.getSelectionModel().getSelectedItem();
        if (c == null) return;
        FileChooser chooser = new FileChooser();
        chooser.setTitle("Export Customer Ledger");
        chooser.setInitialFileName("Ledger_" + c.getName().replaceAll(" ", "_") + ".xlsx");
        File file = chooser.showSaveDialog(tableLedger.getScene().getWindow());
        if (file != null) {
            List<String> headers = List.of("Date", "Particulars", "Voucher Type", "Voucher No", "Debit", "Credit", "Balance");
            List<List<Object>> rows = new ArrayList<>();
            for (LedgerEntry l : tableLedger.getItems()) {
                rows.add(List.of(l.getDate(), l.getParticular(), l.getVoucherType(), l.getVoucherNo(), l.getDebit(), l.getCredit(), l.getBalance()));
            }
            ExcelExporter.exportToExcel("Customer Ledger", headers, rows, file);
        }
    }
}
