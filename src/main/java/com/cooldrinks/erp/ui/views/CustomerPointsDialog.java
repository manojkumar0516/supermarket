package com.cooldrinks.erp.ui.views;

import com.cooldrinks.erp.model.Customer;
import com.cooldrinks.erp.service.AuthenticationService;
import com.cooldrinks.erp.service.LoyaltyService;
import com.cooldrinks.erp.utils.AlertUtils;
import com.cooldrinks.erp.utils.FormatUtils;
import javafx.beans.property.SimpleStringProperty;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Scene;
import javafx.scene.control.*;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;
import javafx.stage.Modality;
import javafx.stage.Stage;

/** Shows a customer's loyalty points history and lets the shop add / remove points by hand. */
public class CustomerPointsDialog {

    public static void show(Customer customer, Runnable onChanged) {
        Stage stage = new Stage();
        stage.initModality(Modality.APPLICATION_MODAL);
        stage.setTitle("Loyalty Points - " + customer.getName());

        VBox root = new VBox(12);
        root.setPadding(new Insets(18));
        root.getStyleClass().add("dialog-body");

        LoyaltyService.Rules rules = LoyaltyService.loadRules();
        Label lblBalance = new Label();
        lblBalance.getStyleClass().add("points-balance");
        Label lblRules = new Label("Category-wise points awarded when bill reaches " + FormatUtils.formatCurrency(rules.spendPerPoint)
                + "+  |  1 point = " + FormatUtils.formatCurrency(rules.pointValue)
                + "  |  Minimum " + rules.minRedeem + " points to use"
                + (rules.enabled ? "" : "  |  POINTS ARE SWITCHED OFF IN SETTINGS"));
        lblRules.getStyleClass().add("points-hint");

        TableView<LoyaltyService.Txn> table = new TableView<>();
        table.setPlaceholder(new Label("No points history yet."));
        VBox.setVgrow(table, Priority.ALWAYS);
        table.getColumns().add(col("Date", 95, t -> FormatUtils.formatDate(t.date())));
        table.getColumns().add(col("Type", 85, LoyaltyService.Txn::type));
        table.getColumns().add(col("Points", 70, t -> (t.points() > 0 ? "+" : "") + t.points()));
        table.getColumns().add(col("Balance", 75, t -> String.valueOf(t.balanceAfter())));
        table.getColumns().add(col("Bill No", 120, t -> t.invoiceNo() == null ? "-" : t.invoiceNo()));
        table.getColumns().add(col("Details", 230, t -> t.remarks() == null ? "" : t.remarks()));

        Runnable reload = () -> {
            int bal = LoyaltyService.getBalance(customer.getId());
            lblBalance.setText("⭐ " + customer.getName() + " (" + (customer.getMobile() == null ? "-" : customer.getMobile())
                    + ")  -  Balance: " + bal + " points (worth " + FormatUtils.formatCurrency(bal * rules.pointValue) + ")");
            table.getItems().setAll(LoyaltyService.history(customer.getId()));
        };
        reload.run();

        // Manual add / remove
        TextField txtPts = new TextField();
        txtPts.setPromptText("Points (e.g. 50 or -20)");
        txtPts.setPrefWidth(160);
        TextField txtReason = new TextField();
        txtReason.setPromptText("Reason (e.g. Festival bonus, correction)");
        HBox.setHgrow(txtReason, Priority.ALWAYS);
        Button btnApply = new Button("Add / Remove Points");
        btnApply.getStyleClass().add("btn-primary");
        btnApply.setOnAction(e -> {
            int pts;
            try {
                pts = Integer.parseInt(txtPts.getText().trim());
            } catch (Exception ex) {
                AlertUtils.showWarning("Invalid Points", "Enter a whole number, e.g. 50 to add or -20 to remove.");
                return;
            }
            String reason = txtReason.getText().trim().isEmpty() ? "Manual adjustment" : txtReason.getText().trim();
            String user = AuthenticationService.getCurrentUser() != null ? AuthenticationService.getCurrentUser().getUsername() : "admin";
            if (LoyaltyService.adjust(customer.getId(), pts, reason, user)) {
                txtPts.clear();
                txtReason.clear();
                reload.run();
                if (onChanged != null) onChanged.run();
            } else {
                AlertUtils.showError("Not Saved", "Could not change points. The balance cannot go below zero.");
            }
        });
        HBox adjustRow = new HBox(8, txtPts, txtReason, btnApply);
        adjustRow.setAlignment(Pos.CENTER_LEFT);

        Button btnClose = new Button("Close");
        btnClose.getStyleClass().add("btn-subtle");
        btnClose.setOnAction(e -> stage.close());
        HBox closeRow = new HBox(btnClose);
        closeRow.setAlignment(Pos.CENTER_RIGHT);

        boolean admin = AuthenticationService.isAdmin();
        root.getChildren().addAll(lblBalance, lblRules, table);
        if (admin) root.getChildren().add(adjustRow);
        root.getChildren().add(closeRow);

        Scene scene = new Scene(root, 760, 520);
        try {
            scene.getStylesheets().add(CustomerPointsDialog.class.getResource("/css/styles.css").toExternalForm());
        } catch (Exception ignored) {}
        stage.setScene(scene);
        stage.showAndWait();
    }

    private static TableColumn<LoyaltyService.Txn, String> col(String title, double width,
                                                              java.util.function.Function<LoyaltyService.Txn, String> f) {
        TableColumn<LoyaltyService.Txn, String> c = new TableColumn<>(title);
        c.setCellValueFactory(cell -> new SimpleStringProperty(f.apply(cell.getValue())));
        c.setPrefWidth(width);
        return c;
    }
}
