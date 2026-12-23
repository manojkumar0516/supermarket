package com.cooldrinks.erp.ui.views;

import com.cooldrinks.erp.model.Customer;
import com.cooldrinks.erp.model.EmptyReturn;
import com.cooldrinks.erp.repository.CustomerRepository;
import com.cooldrinks.erp.repository.EmptyReturnRepository;
import com.cooldrinks.erp.ui.IconFactory;
import com.cooldrinks.erp.ui.components.AppDialog;
import com.cooldrinks.erp.ui.components.DataTable;
import com.cooldrinks.erp.ui.components.FormField;
import com.cooldrinks.erp.ui.components.FormSection;
import com.cooldrinks.erp.ui.components.Notification;
import com.cooldrinks.erp.ui.components.PageHeader;
import com.cooldrinks.erp.utils.FormatUtils;
import javafx.beans.property.SimpleIntegerProperty;
import javafx.beans.property.SimpleStringProperty;
import javafx.geometry.Insets;
import javafx.scene.Node;
import javafx.scene.control.*;
import javafx.scene.layout.*;
import javafx.stage.Window;

import java.time.LocalDate;
import java.util.List;

public class EmptyReturnView {
    private final EmptyReturnRepository emptyReturnRepository = new EmptyReturnRepository();
    private final CustomerRepository customerRepository = new CustomerRepository();
    private DataTable<EmptyReturn> dtReturns;
    private DataTable<Customer> dtCustomerSummary;

    public Node getView() {
        VBox root = new VBox(16);
        root.getStyleClass().add("page-container");

        Button btnNewReturn = new Button("Record Bottle / Crate Return");
        btnNewReturn.setGraphic(IconFactory.createSidebarIcon("plus", "#FFFFFF"));
        btnNewReturn.getStyleClass().add("btn-primary");
        btnNewReturn.setOnAction(e -> showReturnForm(root.getScene() != null ? root.getScene().getWindow() : null));

        PageHeader header = new PageHeader(
                "Empty Container Tracking",
                "Track pending returnable bottles and crates per customer",
                btnNewReturn);

        HBox splitBox = new HBox(16);
        VBox.setVgrow(splitBox, Priority.ALWAYS);

        VBox leftBox = new VBox(10);
        leftBox.setPrefWidth(440);
        Label lblCustSummary = new Label("Customer Pending Containers");
        lblCustSummary.getStyleClass().add("section-title");

        dtCustomerSummary = new DataTable<Customer>().setEntityName("customers");
        dtCustomerSummary.setEmpty("users", "No customers", "Customer container balances will appear here.");
        VBox.setVgrow(dtCustomerSummary, Priority.ALWAYS);

        TableColumn<Customer, String> cCust = new TableColumn<>("Customer Name");
        cCust.setCellValueFactory(cell -> new SimpleStringProperty(cell.getValue().getName()));
        cCust.setPrefWidth(190);
        cCust.setStyle("-fx-font-weight: 700;");

        TableColumn<Customer, Integer> cBot = new TableColumn<>("Pending Bottles");
        cBot.setCellValueFactory(cell -> new SimpleIntegerProperty(cell.getValue().getPendingBottles()).asObject());
        cBot.setPrefWidth(115);
        cBot.setStyle("-fx-alignment: CENTER-RIGHT;");

        TableColumn<Customer, Integer> cCrat = new TableColumn<>("Pending Crates");
        cCrat.setCellValueFactory(cell -> new SimpleIntegerProperty(cell.getValue().getPendingCrates()).asObject());
        cCrat.setPrefWidth(115);
        cCrat.setStyle("-fx-alignment: CENTER-RIGHT;");

        dtCustomerSummary.getTable().getColumns().addAll(List.of(cCust, cBot, cCrat));
        leftBox.getChildren().addAll(lblCustSummary, dtCustomerSummary);

        VBox rightBox = new VBox(10);
        HBox.setHgrow(rightBox, Priority.ALWAYS);
        Label lblLogTitle = new Label("Container Transactions Log");
        lblLogTitle.getStyleClass().add("section-title");

        dtReturns = new DataTable<EmptyReturn>().setEntityName("transactions");
        dtReturns.setEmpty("refresh", "No returns recorded", "Recorded bottle and crate movements will appear here.");
        VBox.setVgrow(dtReturns, Priority.ALWAYS);

        TableColumn<EmptyReturn, String> colNo = new TableColumn<>("Voucher No");
        colNo.setCellValueFactory(cell -> new SimpleStringProperty(cell.getValue().getReturnNo()));
        colNo.setPrefWidth(130);
        colNo.setStyle("-fx-font-weight: 700; -fx-text-fill: #2563EB;");

        TableColumn<EmptyReturn, String> colDate = new TableColumn<>("Date");
        colDate.setCellValueFactory(cell -> new SimpleStringProperty(FormatUtils.formatDate(cell.getValue().getDate())));
        colDate.setPrefWidth(105);

        TableColumn<EmptyReturn, String> colCustName = new TableColumn<>("Customer");
        colCustName.setCellValueFactory(cell -> new SimpleStringProperty(cell.getValue().getCustomerName()));
        colCustName.setPrefWidth(180);

        TableColumn<EmptyReturn, String> colType = new TableColumn<>("Type");
        colType.setCellValueFactory(cell -> new SimpleStringProperty(cell.getValue().getItemType()));
        colType.setPrefWidth(95);

        TableColumn<EmptyReturn, Integer> colIss = new TableColumn<>("Issued");
        colIss.setCellValueFactory(cell -> new SimpleIntegerProperty(cell.getValue().getIssuedQty()).asObject());
        colIss.setPrefWidth(75);
        colIss.setStyle("-fx-alignment: CENTER-RIGHT;");

        TableColumn<EmptyReturn, Integer> colRet = new TableColumn<>("Returned");
        colRet.setCellValueFactory(cell -> new SimpleIntegerProperty(cell.getValue().getReturnedQty()).asObject());
        colRet.setPrefWidth(80);
        colRet.setStyle("-fx-alignment: CENTER-RIGHT; -fx-text-fill: #16A34A; -fx-font-weight: 700;");

        TableColumn<EmptyReturn, Integer> colBal = new TableColumn<>("Net Balance");
        colBal.setCellValueFactory(cell -> new SimpleIntegerProperty(cell.getValue().getBalance()).asObject());
        colBal.setPrefWidth(95);
        colBal.setStyle("-fx-alignment: CENTER-RIGHT; -fx-font-weight: 700;");

        dtReturns.getTable().getColumns().addAll(List.of(colNo, colDate, colCustName, colType, colIss, colRet, colBal));
        rightBox.getChildren().addAll(lblLogTitle, dtReturns);

        splitBox.getChildren().addAll(leftBox, rightBox);
        loadData();

        root.getChildren().addAll(header, splitBox);
        return root;
    }

    private void loadData() {
        dtCustomerSummary.setItems(customerRepository.findAll());
        dtReturns.setItems(emptyReturnRepository.findAll());
    }

    private void showReturnForm(Window owner) {
        AppDialog dialog = new AppDialog(owner, "Record Bottle / Crate Return", "Log containers returned by customer", AppDialog.Size.SMALL);

        ComboBox<Customer> comboCustomer = new ComboBox<>();
        comboCustomer.getItems().setAll(customerRepository.findAll());
        comboCustomer.setMaxWidth(Double.MAX_VALUE);
        if (!comboCustomer.getItems().isEmpty()) comboCustomer.getSelectionModel().select(0);

        ComboBox<String> comboType = new ComboBox<>();
        comboType.getItems().addAll("BOTTLE", "CRATE");
        comboType.getSelectionModel().select("CRATE");
        comboType.setMaxWidth(Double.MAX_VALUE);

        Spinner<Integer> spinReturned = new Spinner<>(1, 500, 1);
        spinReturned.setEditable(true);
        spinReturned.setMaxWidth(Double.MAX_VALUE);

        TextField txtRemarks = new TextField("Customer returned empties at godown");

        FormSection section = new FormSection("Return Details", null, 1);
        section.add(new FormField("Customer", true, comboCustomer), 0, 0);
        section.add(new FormField("Container Type", true, comboType), 0, 1);
        section.add(new FormField("Returned Quantity", true, spinReturned), 0, 2);
        section.add(new FormField("Remarks", false, txtRemarks), 0, 3);

        VBox content = new VBox(section);
        content.setPadding(new Insets(18));
        dialog.setContent(content);

        dialog.getFooter().addCancel("Cancel", dialog::closeForce);
        dialog.getFooter().addPrimary("Save Container Entry", () -> {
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
                    dialog.closeForce();
                    loadData();
                    Notification.success("Empty container return entry recorded.");
                }
            }
        });

        dialog.showAndWait();
    }
}
