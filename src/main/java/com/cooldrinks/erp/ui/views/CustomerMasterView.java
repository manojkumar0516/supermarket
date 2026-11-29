package com.cooldrinks.erp.ui.views;

import com.cooldrinks.erp.model.Customer;
import com.cooldrinks.erp.repository.CustomerRepository;
import com.cooldrinks.erp.utils.AlertUtils;
import com.cooldrinks.erp.utils.FormatUtils;
import javafx.application.Platform;
import javafx.beans.property.SimpleDoubleProperty;
import javafx.beans.property.SimpleStringProperty;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.*;
import javafx.scene.layout.*;
import javafx.stage.Modality;
import javafx.stage.Stage;

import java.util.List;
import java.util.stream.Collectors;

public class CustomerMasterView {
    private final CustomerRepository customerRepository = new CustomerRepository();
    private TableView<Customer> tableCustomers;
    private final ObservableList<Customer> customerList = FXCollections.observableArrayList();
    private TextField txtSearch;
    private Label lblCount;

    public Node getView() {
        VBox root = new VBox(12);
        root.setPadding(new Insets(10));

        // 1. Top Search and Action Toolbar
        HBox toolbar = new HBox(12);
        toolbar.setAlignment(Pos.CENTER_LEFT);
        toolbar.setPadding(new Insets(10, 14, 10, 14));
        toolbar.setStyle("-fx-background-color: #FFFFFF; -fx-background-radius: 8px; -fx-border-color: #E2E8F0; -fx-border-radius: 8px;");

        txtSearch = new TextField();
        txtSearch.setPromptText("Search customer by name, mobile number, or code...");
        txtSearch.setPrefWidth(350);
        txtSearch.textProperty().addListener((obs, oldV, newV) -> filterCustomers());

        lblCount = new Label();
        lblCount.setStyle("-fx-font-size: 12px; -fx-text-fill: #64748B; -fx-font-weight: 600;");

        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);

        Button btnNewCustomer = new Button("+ ADD CUSTOMER");
        btnNewCustomer.getStyleClass().add("btn-primary");
        btnNewCustomer.setOnAction(e -> showCustomerFormDialog(null));

        toolbar.getChildren().addAll(txtSearch, lblCount, spacer, btnNewCustomer);

        // 2. Customers Table View
        tableCustomers = new TableView<>(customerList);
        tableCustomers.setPlaceholder(new Label("No customers found. Click '+ ADD CUSTOMER' to create one."));
        VBox.setVgrow(tableCustomers, Priority.ALWAYS);

        TableColumn<Customer, String> colCode = new TableColumn<>("Code");
        colCode.setCellValueFactory(cell -> new SimpleStringProperty(cell.getValue().getCode()));
        colCode.setPrefWidth(100);
        colCode.setStyle("-fx-alignment: CENTER; -fx-font-weight: bold; -fx-text-fill: #2563EB;");

        TableColumn<Customer, String> colName = new TableColumn<>("Customer Name");
        colName.setCellValueFactory(cell -> new SimpleStringProperty(cell.getValue().getName()));
        colName.setPrefWidth(220);

        TableColumn<Customer, String> colMobile = new TableColumn<>("Mobile Number");
        colMobile.setCellValueFactory(cell -> new SimpleStringProperty(cell.getValue().getMobile() != null ? cell.getValue().getMobile() : "-"));
        colMobile.setPrefWidth(140);
        colMobile.setStyle("-fx-alignment: CENTER;");

        TableColumn<Customer, String> colCity = new TableColumn<>("City / Area");
        colCity.setCellValueFactory(cell -> new SimpleStringProperty(cell.getValue().getCity() != null ? cell.getValue().getCity() : "-"));
        colCity.setPrefWidth(140);

        TableColumn<Customer, Double> colOutstanding = new TableColumn<>("Outstanding (Rs.)");
        colOutstanding.setCellValueFactory(cell -> new SimpleDoubleProperty(cell.getValue().getOutstanding()).asObject());
        colOutstanding.setPrefWidth(130);
        colOutstanding.setStyle("-fx-alignment: CENTER-RIGHT; -fx-font-weight: bold;");
        colOutstanding.setCellFactory(param -> new TableCell<>() {
            @Override
            protected void updateItem(Double item, boolean empty) {
                super.updateItem(item, empty);
                if (empty || item == null) {
                    setText(null);
                    setStyle("");
                } else {
                    setText(FormatUtils.formatTwoDecimals(item));
                    if (item > 0) {
                        setStyle("-fx-text-fill: #DC2626; -fx-font-weight: bold; -fx-alignment: CENTER-RIGHT;");
                    } else {
                        setStyle("-fx-text-fill: #059669; -fx-font-weight: bold; -fx-alignment: CENTER-RIGHT;");
                    }
                }
            }
        });

        TableColumn<Customer, String> colPoints = new TableColumn<>("Points");
        colPoints.setCellValueFactory(cell -> new SimpleStringProperty(
                "WALK-IN".equalsIgnoreCase(cell.getValue().getCode()) ? "-" : "⭐ " + cell.getValue().getLoyaltyPoints()));
        colPoints.setPrefWidth(90);
        colPoints.setStyle("-fx-alignment: CENTER; -fx-font-weight: bold; -fx-text-fill: #92400E;");

        TableColumn<Customer, Void> colAction = new TableColumn<>("Actions");
        colAction.setPrefWidth(210);
        colAction.setStyle("-fx-alignment: CENTER;");
        colAction.setCellFactory(param -> new TableCell<>() {
            private final Button btnEdit = new Button("Edit");
            private final Button btnDelete = new Button("Delete");
            private final Button btnPoints = new Button("Points");
            private final HBox container = new HBox(6, btnEdit, btnPoints, btnDelete);
            {
                btnPoints.getStyleClass().add("btn-subtle");
                btnPoints.setStyle("-fx-padding: 3px 8px; -fx-font-size: 11px;");
                btnPoints.setOnAction(e -> {
                    Customer c = getTableView().getItems().get(getIndex());
                    if ("WALK-IN".equalsIgnoreCase(c.getCode())) {
                        AlertUtils.showWarning("No Points", "Walk-in customers do not collect points. Save the customer with a mobile number.");
                        return;
                    }
                    CustomerPointsDialog.show(c, CustomerMasterView.this::refreshData);
                });
                btnEdit.getStyleClass().add("btn-subtle");
                btnEdit.setStyle("-fx-padding: 3px 8px; -fx-font-size: 11px;");
                btnDelete.setStyle("-fx-background-color: transparent; -fx-text-fill: #EF4444; -fx-font-size: 11px; -fx-cursor: hand;");
                container.setAlignment(Pos.CENTER);

                btnEdit.setOnAction(e -> {
                    Customer c = getTableView().getItems().get(getIndex());
                    showCustomerFormDialog(c);
                });

                btnDelete.setOnAction(e -> {
                    Customer c = getTableView().getItems().get(getIndex());
                    if ("Walk-in Customer".equalsIgnoreCase(c.getName())) {
                        AlertUtils.showError("Not Allowed", "Default Walk-in Customer cannot be deleted.");
                        return;
                    }
                    if (AlertUtils.showConfirmation("Delete Customer", "Are you sure you want to delete '" + c.getName() + "'?")) {
                        if (customerRepository.delete(c.getId())) {
                            AlertUtils.showSuccess("Deleted", "Customer deleted successfully!");
                            refreshData();
                        } else {
                            AlertUtils.showError("Failed", "Unable to delete customer.");
                        }
                    }
                });
            }

            @Override
            protected void updateItem(Void val, boolean empty) {
                super.updateItem(val, empty);
                setGraphic(empty ? null : container);
            }
        });

        tableCustomers.getColumns().addAll(colCode, colName, colMobile, colCity, colOutstanding, colPoints, colAction);

        root.getChildren().addAll(toolbar, tableCustomers);

        refreshData();
        return root;
    }

    private void refreshData() {
        List<Customer> all = customerRepository.findAll();
        customerList.setAll(all);
        lblCount.setText(all.size() + " Customers");
    }

    private void filterCustomers() {
        String q = txtSearch.getText().toLowerCase().trim();
        List<Customer> filtered = customerRepository.findAll().stream()
                .filter(c -> {
                    if (q.isEmpty()) return true;
                    String name = c.getName() != null ? c.getName().toLowerCase() : "";
                    String mobile = c.getMobile() != null ? c.getMobile().toLowerCase() : "";
                    String code = c.getCode() != null ? c.getCode().toLowerCase() : "";
                    return name.contains(q) || mobile.contains(q) || code.contains(q);
                })
                .collect(Collectors.toList());

        customerList.setAll(filtered);
        lblCount.setText(filtered.size() + " Customers");
    }

    private void showCustomerFormDialog(Customer editCust) {
        Stage dialog = new Stage();
        dialog.initModality(Modality.APPLICATION_MODAL);
        dialog.setTitle(editCust == null ? "Add New Customer" : "Edit Customer - " + editCust.getName());
        dialog.setResizable(false);

        VBox root = new VBox(14);
        root.setPadding(new Insets(20));
        root.setStyle("-fx-background-color: #FFFFFF;");

        Label lblTitle = new Label(editCust == null ? "ADD NEW CUSTOMER" : "EDIT CUSTOMER DETAILS");
        lblTitle.setStyle("-fx-font-size: 15px; -fx-font-weight: 800; -fx-text-fill: #0F172A;");

        GridPane grid = new GridPane();
        grid.setHgap(14);
        grid.setVgap(12);

        String autoCode = editCust != null ? editCust.getCode() : "CUST-" + (System.currentTimeMillis() % 100000);
        TextField txtCode = new TextField(autoCode);
        TextField txtName = new TextField(editCust != null ? editCust.getName() : "");
        txtName.setPromptText("Customer Full Name");

        TextField txtMobile = new TextField(editCust != null && editCust.getMobile() != null ? editCust.getMobile() : "");
        txtMobile.setPromptText("10-digit mobile number");

        TextField txtCity = new TextField(editCust != null && editCust.getCity() != null ? editCust.getCity() : "");
        txtCity.setPromptText("City / Area");

        TextField txtAddress = new TextField(editCust != null && editCust.getAddress() != null ? editCust.getAddress() : "");
        txtAddress.setPromptText("Address");

        grid.add(new Label("Customer Code:"), 0, 0); grid.add(txtCode, 1, 0);
        grid.add(new Label("Customer Name *:"), 0, 1); grid.add(txtName, 1, 1);
        grid.add(new Label("Mobile Number:"), 0, 2); grid.add(txtMobile, 1, 2);
        grid.add(new Label("City / Area:"), 0, 3); grid.add(txtCity, 1, 3);
        grid.add(new Label("Address:"), 0, 4); grid.add(txtAddress, 1, 4);

        HBox btnRow = new HBox(10);
        btnRow.setAlignment(Pos.CENTER_RIGHT);

        Button btnCancel = new Button("Cancel");
        btnCancel.getStyleClass().add("btn-subtle");
        btnCancel.setOnAction(e -> dialog.close());

        Button btnSave = new Button("Save Customer");
        btnSave.getStyleClass().add("btn-primary");
        btnSave.setOnAction(e -> {
            String name = txtName.getText().trim();
            if (name.isEmpty()) {
                AlertUtils.showError("Required", "Customer Name is required.");
                txtName.requestFocus();
                return;
            }

            Customer c = editCust != null ? editCust : new Customer();
            c.setCode(txtCode.getText().trim());
            c.setName(name);
            c.setMobile(txtMobile.getText().trim());
            c.setCity(txtCity.getText().trim());
            c.setAddress(txtAddress.getText().trim());
            c.setCustomerType("RETAIL");
            c.setActive(true);

            boolean ok = editCust == null ? customerRepository.save(c) : customerRepository.update(c);
            if (ok) {
                AlertUtils.showSuccess("Saved", "Customer saved successfully!");
                dialog.close();
                refreshData();
            } else {
                AlertUtils.showError("Save Error", "Unable to save customer.");
            }
        });

        btnRow.getChildren().addAll(btnCancel, btnSave);

        root.getChildren().addAll(lblTitle, grid, btnRow);

        Scene scene = new Scene(root, 440, 360);
        try {
            scene.getStylesheets().add(getClass().getResource("/css/styles.css").toExternalForm());
        } catch (Exception ignored) {}

        dialog.setScene(scene);
        Platform.runLater(txtName::requestFocus);
        dialog.showAndWait();
    }
}
