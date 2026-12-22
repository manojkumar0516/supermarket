package com.cooldrinks.erp.utils;

import com.cooldrinks.erp.ui.IconFactory;
import javafx.scene.control.Alert;
import javafx.scene.control.ButtonType;
import javafx.scene.layout.StackPane;

import java.util.Optional;

public class AlertUtils {

    private static void styleAlert(Alert alert, String iconName, String colorHex, String bgHex, String borderHex) {
        alert.setHeaderText(null);
        try {
            var css = AlertUtils.class.getResource("/css/styles.css");
            if (css != null) {
                alert.getDialogPane().getStylesheets().add(css.toExternalForm());
            }
        } catch (Exception ignored) {}

        alert.getDialogPane().setMinWidth(380);
        alert.getDialogPane().setMaxWidth(480);

        StackPane badge = new StackPane(IconFactory.createIcon(iconName, colorHex, 0.95));
        badge.setPrefSize(40, 40);
        badge.setMinSize(40, 40);
        badge.setStyle("-fx-background-color: " + bgHex + "; -fx-background-radius: 10px; -fx-border-color: " + borderHex + "; -fx-border-radius: 10px;");
        alert.setGraphic(badge);

        javafx.scene.Node okBtn = alert.getDialogPane().lookupButton(ButtonType.OK);
        if (okBtn instanceof javafx.scene.control.Button b) {
            b.setDefaultButton(true);
            b.setStyle("-fx-background-color: #2563EB; -fx-text-fill: #FFFFFF; -fx-font-weight: 700; -fx-padding: 7px 18px; -fx-background-radius: 7px;");
        }
    }

    public static void showSuccess(String title, String message) {
        Alert alert = new Alert(Alert.AlertType.INFORMATION);
        alert.setTitle(title);
        alert.setContentText(message);
        styleAlert(alert, "check", "#059669", "#ECFDF5", "#A7F3D0");
        alert.showAndWait();
    }

    public static void showWarning(String title, String message) {
        Alert alert = new Alert(Alert.AlertType.WARNING);
        alert.setTitle(title);
        alert.setContentText(message);
        styleAlert(alert, "alert", "#D97706", "#FFFBEB", "#FDE68A");
        alert.showAndWait();
    }

    public static void showError(String title, String message) {
        Alert alert = new Alert(Alert.AlertType.ERROR);
        alert.setTitle(title);
        alert.setContentText(message);
        styleAlert(alert, "alert", "#DC2626", "#FEF2F2", "#FECACA");
        alert.showAndWait();
    }

    public static boolean showConfirmation(String title, String message) {
        Alert alert = new Alert(Alert.AlertType.CONFIRMATION);
        alert.setTitle(title);
        alert.setContentText(message);
        styleAlert(alert, "check", "#2563EB", "#EFF6FF", "#BFDBFE");
        Optional<ButtonType> result = alert.showAndWait();
        return result.isPresent() && result.get() == ButtonType.OK;
    }
}
