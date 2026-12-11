package com.cooldrinks.erp.ui.views;

import com.cooldrinks.erp.model.Customer;
import com.cooldrinks.erp.model.EmptyReturn;
import com.cooldrinks.erp.repository.CustomerRepository;
import com.cooldrinks.erp.repository.EmptyReturnRepository;
import com.cooldrinks.erp.utils.AlertUtils;
import com.cooldrinks.erp.utils.FormatUtils;
import javafx.beans.property.SimpleIntegerProperty;
import javafx.beans.property.SimpleStringProperty;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.*;
import javafx.scene.layout.*;
import javafx.stage.Modality;
import javafx.stage.Stage;

import java.time.LocalDate;

public class EmptyReturnView {
    private final EmptyReturnRepository emptyReturnRepository = new EmptyReturnRepository();
    private final CustomerRepository customerRepository = new CustomerRepository();
    private TableView<EmptyReturn> tableReturns;
    private TableView<Customer> tableCustomerSummary;

    public Node getView() {
        VBox root = new VBox(15);
        root.setPadding(new Insets(10));

        // Toolbar
        HBox toolbar = new HBox(12);
        toolbar.setAlignment(Pos.CENTER_LEFT);
        toolbar.setStyle("-fx-background-color: #FFFFFF; -fx-padding: 12px; -fx-background-radius: 8px; -fx-border-color: #E2E8F0;");

        Button btnNewReturn = new Button("RECORD BOTTLE / CRATE RETURN");
        btnNewReturn.setGraphic(com.cooldrinks.erp.ui.IconFactory.createSidebarIcon("refresh", "#FFFFFF"));
        btnNewReturn.getStyleClass().add("btn-primary");
        btnNewReturn.setOnAction(e -> showReturnForm());

        toolbar.getChildren().addAll(new Label("Beverage Container Tracking:"), btnNewReturn);

        // Split Pane: Left Customer Outstanding Summary, Right Returnable Transactions Log
        HBox splitBox = new HBox(15);
        VBox.setVgrow(splitBox, Priority.ALWAYS);

        // Left Table: Customer Summary
        VBox leftBox = new VBox(8);
        leftBox.setPrefWidth(450);
        Label lblCustSummary = new Label("CUSTOMER OUTSTANDING CONTAINERS");
        lblCustSummary.setStyle("-fx-font-weight: bold; -fx-text-fill: #111827;");

        tableCustomerSummary = new TableView<>();
        VBox.setVgrow(tableCustomerSummary, Priority.ALWAYS);

        TableColumn<Customer, String> cCust = new TableColumn<>("Customer Name");
        cCust.setCellValueFactory(cell -> new SimpleStringProperty(cell.getValue().getName()));
        cCust.setPrefWidth(180);

        TableColumn<Customer, Integer> cBot = new TableColumn<>("Pending Bottles");
        cBot.setCellValueFactory(cell -> new SimpleIntegerProperty(cell.getValue().getPendingBottles()).asObject());

        TableColumn<Customer, Integer> cCrat = new TableColumn<>("Pending Crates");
        cCrat.setCellValueFactory(cell -> new SimpleIntegerProperty(cell.getValue().getPendingCrates()).asObject());

        tableCustomerSummary.getColumns().addAll(java.util.List.of(cCust, cBot, cCrat));
        leftBox.getChildren().addAll(lblCustSummary, tableCustomerSummary);

        // Right Table: Returnable Transactions History
        VBox rightBox = new VBox(8);
        HBox.setHgrow(rightBox, Priority.ALWAYS);
        Label lblLogTitle = new Label("RETURNABLE CONTAINER TRANSACTIONS LOG");
        lblLogTitle.setStyle("-fx-font-weight: bold; -fx-text-fill: #111827;");

        tableReturns = new TableView<>();
        VBox.setVgrow(tableReturns, Priority.ALWAYS);

        TableColumn<EmptyReturn, String> colNo = new TableColumn<>("Voucher No");
        colNo.setCellValueFactory(cell -> new SimpleStringProperty(cell.getValue().getReturnNo()));

        TableColumn<EmptyReturn, String> colDate = new TableColumn<>("Date");
        colDate.setCellValueFactory(cell -> new SimpleStringProperty(FormatUtils.formatDate(cell.getValue().getDate())));

        TableColumn<EmptyReturn, String> colCustName = new TableColumn<>("Customer");
        colCustName.setCellValueFactory(cell -> new SimpleStringProperty(cell.getValue().getCustomerName()));
        colCustName.setPrefWidth(180);

        TableColumn<EmptyReturn, String> colType = new TableColumn<>("Item Type");
        colType.setCellValueFactory(cell -> new SimpleStringProperty(cell.getValue().getItemType()));

        TableColumn<EmptyReturn, Integer> colIss = new TableColumn<>("Issued");
        colIss.setCellValueFactory(cell -> new SimpleIntegerProperty(cell.getValue().getIssuedQty()).asObject());

        TableColumn<EmptyReturn, Integer> colRet = new TableColumn<>("Returned");
        colRet.setCellValueFactory(cell -> new SimpleIntegerProperty(cell.getValue().getReturnedQty()).asObject());

        TableColumn<EmptyReturn, Integer> colBal = new TableColumn<>("Net Balance");
        colBal.setCellValueFactory(cell -> new SimpleIntegerProperty(cell.getValue().getBalance()).asObject());

        tableReturns.getColumns().addAll(java.util.List.of(colNo, colDate, colCustName, colType, colIss, colRet, colBal));
        rightBox.getChildren().addAll(lblLogTitle, tableReturns);

        splitBox.getChildren().addAll(leftBox, rightBox);

        loadData();

        root.getChildren().addAll(toolbar, splitBox);
        return root;
    }

    private void loadData() {
        tableCustomerSummary.getItems().setAll(customerRepository.findAll());
        tableReturns.getItems().setAll(emptyReturnRepository.findAll());
    }

    private void showReturnForm() {
        Stage dialog = new Stage();
        dialog.initModality(Modality.APPLICATION_MODAL);
        dialog.setTitle("Record Empty Bottle / Crate Return");

        GridPane grid = new GridPane();
        grid.setHgap(15); grid.setVgap(10); grid.setPadding(new Insets(20));

        ComboBox<Customer> comboCustomer = new ComboBox<>();
        comboCustomer.getItems().setAll(customerRepository.findAll());
        if (!comboCustomer.getItems().isEmpty()) comboCustomer.getSelectionModel().select(0);

        ComboBox<String> comboType = new ComboBox<>();
        comboType.getItems().addAll("BOTTLE", "CRATE");
        comboType.getSelectionModel().select("CRATE");

        Spinner<Integer> spinReturned = new Spinner<>(1, 500, 1);
        spinReturned.setEditable(true);

        TextField txtRemarks = new TextField("Customer returned empties at godown");

        grid.add(new Label("Customer:"), 0, 0); grid.add(comboCustomer, 1, 0);
        grid.add(new Label("Container Type:"), 0, 1); grid.add(comboType, 1, 1);
        grid.add(new Label("Returned Qty:"), 0, 2); grid.add(spinReturned, 1, 2);
        grid.add(new Label("Remarks:"), 0, 3); grid.add(txtRemarks, 1, 3);

        Button btnSave = new Button("SAVE CONTAINER ENTRY");
        btnSave.setGraphic(com.cooldrinks.erp.ui.IconFactory.createSidebarIcon("check", "#FFFFFF"));
        btnSave.getStyleClass().add("btn-primary");
        btnSave.setOnAction(e -> {
            Customer c = comboCustomer.getSelectionModel().getSelectedItem();
            if (c != null) {
                EmptyReturn er = new EmptyReturn();
                er.setReturnNo("RET-CNT-" + System.currentTimeMillis() / 1000);
                er.setDate(LocalDate.now().toString());
                er.setCustomerId(c.getId());
                er.setItemType(comboType.getValue());
                er.setIssuedQty(0);
                er.setReturnedQty(spinReturned.getValue());
                er.setRemarks(txtRemarks.getText().trim());
                er.setCreatedBy("admin");

                if (emptyReturnRepository.saveEmptyReturn(er)) {
                    AlertUtils.showSuccess("Saved", "Empty container return entry saved!");
                    dialog.close();
                    loadData();
                }
            }
        });

        VBox root = new VBox(15, grid, btnSave);
        root.setAlignment(Pos.CENTER);
        dialog.setScene(new Scene(root, 450, 340));
        dialog.show();
    }
}
