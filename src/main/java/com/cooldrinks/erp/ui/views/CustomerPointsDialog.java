package com.cooldrinks.erp.ui.views;

import com.cooldrinks.erp.model.Customer;
import com.cooldrinks.erp.service.AuthenticationService;
import com.cooldrinks.erp.service.LoyaltyService;
import com.cooldrinks.erp.ui.IconFactory;
import com.cooldrinks.erp.ui.components.*;
import com.cooldrinks.erp.ui.design.DesignTokens;
import com.cooldrinks.erp.utils.AlertUtils;
import com.cooldrinks.erp.utils.FormatUtils;
import javafx.geometry.Pos;
import javafx.scene.control.*;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;

/** Shows a customer's loyalty points history and lets the shop add / remove points by hand. */
public class CustomerPointsDialog {

    public static void show(Customer customer, Runnable onChanged) {
        LoyaltyService.Rules rules = LoyaltyService.loadRules();
        AppDialog dialog = new AppDialog(
                null,
                "Loyalty Points — " + customer.getName(),
                "Points awarded at " + FormatUtils.formatCurrency(rules.spendPerPoint)
                        + "+ · 1 pt = " + FormatUtils.formatCurrency(rules.pointValue)
                        + " · Min redeem: " + rules.minRedeem + " pts"
                        + (rules.enabled ? "" : " (DISABLED IN SETTINGS)"),
                AppDialog.Size.LARGE
        );

        StatusBadge balBadge = StatusBadge.of("Balance: 0 pts", StatusBadge.Tone.INFO);
        dialog.getFooter().addLeft(balBadge);

        DataTable<LoyaltyService.Txn> dt = new DataTable<LoyaltyService.Txn>().setEntityName("transactions");
        dt.setPaginationEnabled(true);
        VBox.setVgrow(dt, Priority.ALWAYS);

        dt.getTable().getColumns().addAll(java.util.List.of(
                DataTable.textColumn("Date", 100, t -> FormatUtils.formatDate(t.date())),
                DataTable.badgeColumn("Type", 95, LoyaltyService.Txn::type,
                        t -> "EARN".equalsIgnoreCase(t.type()) ? StatusBadge.Tone.SUCCESS
                                : ("REDEEM".equalsIgnoreCase(t.type()) ? StatusBadge.Tone.WARNING : StatusBadge.Tone.INFO)),
                DataTable.textColumn("Points", 80, t -> (t.points() > 0 ? "+" : "") + t.points()),
                DataTable.intColumn("Balance", 80, LoyaltyService.Txn::balanceAfter),
                DataTable.textColumn("Bill No", 125, t -> t.invoiceNo() == null ? "-" : t.invoiceNo()),
                DataTable.textColumn("Details", 210, t -> t.remarks() == null ? "" : t.remarks())
        ));

        Runnable reload = () -> {
            int bal = LoyaltyService.getBalance(customer.getId());
            balBadge.setText("Balance: " + bal + " pts (worth " + FormatUtils.formatCurrency(bal * rules.pointValue) + ")");
            var txns = LoyaltyService.history(customer.getId());
            dt.setItems(txns);
            if (txns.isEmpty()) dt.setEmpty("check", "No Points History", "Points earned or redeemed on bills appear here.");
        };
        reload.run();

        VBox tableCard = new VBox(dt);
        tableCard.getStyleClass().add("table-card");
        VBox.setVgrow(tableCard, Priority.ALWAYS);

        VBox content = new VBox(12, tableCard);

        if (AuthenticationService.isAdmin()) {
            TextField txtPts = new TextField();
            txtPts.setPromptText("e.g. 50 or -20");
            FormField fPts = new FormField("Points Adjustment", true, txtPts);

            TextField txtReason = new TextField();
            txtReason.setPromptText("e.g. Festival bonus, manual correction");
            FormField fReason = new FormField("Reason", false, txtReason);
            HBox.setHgrow(fReason, Priority.ALWAYS);

            Button btnApply = new Button("Apply Adjustment");
            btnApply.setGraphic(IconFactory.createIcon("check", "#FFFFFF", 0.72));
            btnApply.getStyleClass().add("btn-primary");
            btnApply.setOnAction(e -> {
                fPts.clearError();
                int pts;
                try {
                    pts = Integer.parseInt(txtPts.getText().trim());
                } catch (Exception ex) {
                    fPts.setError("Whole number required.");
                    txtPts.requestFocus();
                    return;
                }
                String reason = txtReason.getText().trim().isEmpty() ? "Manual adjustment" : txtReason.getText().trim();
                String user = AuthenticationService.getCurrentUser() != null ? AuthenticationService.getCurrentUser().getUsername() : "admin";
                if (LoyaltyService.adjust(customer.getId(), pts, reason, user)) {
                    txtPts.clear();
                    txtReason.clear();
                    reload.run();
                    Notification.success("Loyalty points updated for " + customer.getName() + ".");
                    if (onChanged != null) onChanged.run();
                } else {
                    AlertUtils.showError("Not Saved", "Could not update points. Balance cannot drop below zero.");
                }
            });

            VBox btnWrap = new VBox(btnApply);
            btnWrap.setAlignment(Pos.BOTTOM_RIGHT);
            HBox adjustRow = new HBox(10, fPts, fReason, btnWrap);
            adjustRow.setAlignment(Pos.TOP_LEFT);
            adjustRow.getStyleClass().add("form-section-box");
            content.getChildren().add(adjustRow);
        }

        dialog.setContent(content);
        dialog.getFooter().addPrimary("Close", dialog::closeForce);
        dialog.showAndWait();
    }
}
