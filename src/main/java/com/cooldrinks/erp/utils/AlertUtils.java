package com.cooldrinks.erp.utils;

import com.cooldrinks.erp.config.AppConfig;
import com.cooldrinks.erp.ui.IconFactory;
import com.cooldrinks.erp.ui.design.DesignTokens;
import com.cooldrinks.erp.ui.design.ThemeManager;
import javafx.scene.control.Alert;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonBar;
import javafx.scene.control.ButtonType;
import javafx.scene.layout.StackPane;
import javafx.stage.Stage;

import java.util.Optional;

public class AlertUtils {

    public static void styleAlert(Alert alert) {
        alert.setHeaderText(null);
        ThemeManager.apply(alert.getDialogPane().getScene());
        if (alert.getDialogPane().getScene().getWindow() instanceof Stage s) AppConfig.applyAppIcons(s);
        alert.getDialogPane().setMinWidth(400);
        alert.getDialogPane().setMaxWidth(520);
        boolean isConfirmation = alert.getAlertType() == Alert.AlertType.CONFIRMATION;
        for (ButtonType bt : alert.getButtonTypes()) {
            if (alert.getDialogPane().lookupButton(bt) instanceof Button btn) {
                if (bt.getButtonData() == ButtonBar.ButtonData.OK_DONE || bt == ButtonType.OK) {
                    btn.getStyleClass().add("btn-primary");
                    btn.setDefaultButton(!isConfirmation);
                } else if (bt.getButtonData() == ButtonBar.ButtonData.CANCEL_CLOSE || bt == ButtonType.CANCEL) {
                    btn.getStyleClass().add("btn-subtle");
                }
            }
        }
    }

    private static void styleAlert(Alert alert, String iconName, String colorHex, String bgHex, String borderHex, boolean isConfirmation) {
        alert.setHeaderText(null);
        ThemeManager.apply(alert.getDialogPane().getScene());
        if (alert.getDialogPane().getScene().getWindow() instanceof Stage s) AppConfig.applyAppIcons(s);
        alert.getDialogPane().setMinWidth(400);
        alert.getDialogPane().setMaxWidth(500);

        StackPane badge = new StackPane(IconFactory.createIcon(iconName, colorHex, 0.95));
        badge.setPrefSize(40, 40);
        badge.setMinSize(40, 40);
        badge.setStyle("-fx-background-color: " + bgHex + "; -fx-background-radius: 8px; -fx-border-color: " + borderHex + "; -fx-border-radius: 8px;");
        alert.setGraphic(badge);

        if (alert.getDialogPane().lookupButton(ButtonType.OK) instanceof Button okBtn) {
            okBtn.getStyleClass().add("btn-primary");
            // Prevent accidental Enter confirmation on confirmation dialogs
            okBtn.setDefaultButton(!isConfirmation);
        }
        if (alert.getDialogPane().lookupButton(ButtonType.CANCEL) instanceof Button cancelBtn) {
            cancelBtn.getStyleClass().add("btn-subtle");
        }
    }

    public static void showSuccess(String title, String message) {
        Alert alert = new Alert(Alert.AlertType.INFORMATION);
        alert.setTitle(title);
        alert.setContentText(message);
        styleAlert(alert, "check", DesignTokens.SUCCESS, DesignTokens.SUCCESS_BG, "#BBF7D0", false);
        alert.showAndWait();
    }

    public static void showWarning(String title, String message) {
        Alert alert = new Alert(Alert.AlertType.WARNING);
        alert.setTitle(title);
        alert.setContentText(message);
        styleAlert(alert, "alert", DesignTokens.WARNING, DesignTokens.WARNING_BG, "#FDE68A", false);
        alert.showAndWait();
    }

    public static void showError(String title, String message) {
        Alert alert = new Alert(Alert.AlertType.ERROR);
        alert.setTitle(title);
        alert.setContentText(message);
        styleAlert(alert, "alert", DesignTokens.DANGER, DesignTokens.DANGER_BG, "#FECACA", false);
        alert.showAndWait();
    }

    public static boolean showConfirmation(String title, String message) {
        Alert alert = new Alert(Alert.AlertType.CONFIRMATION);
        alert.setTitle(title);
        alert.setContentText(message);
        styleAlert(alert, "info", DesignTokens.PRIMARY, DesignTokens.PRIMARY_LIGHT, DesignTokens.PRIMARY_BORDER, true);
        Optional<ButtonType> result = alert.showAndWait();
        return result.isPresent() && result.get() == ButtonType.OK;
    }
}
