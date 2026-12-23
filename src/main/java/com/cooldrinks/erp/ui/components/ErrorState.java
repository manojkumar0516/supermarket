package com.cooldrinks.erp.ui.components;

import com.cooldrinks.erp.ui.IconFactory;
import com.cooldrinks.erp.ui.design.DesignTokens;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.layout.VBox;

/**
 * Reusable error state with retry callback.
 */
public class ErrorState extends VBox {
    public ErrorState(String title, String message, Runnable onRetry) {
        setSpacing(8);
        getStyleClass().add("state-box");

        var icon = IconFactory.createIcon("alert", DesignTokens.DANGER, 1.3);
        Label lblTitle = new Label(title != null ? title : "Something went wrong");
        lblTitle.getStyleClass().add("state-title");
        Label lblMsg = new Label(message != null ? message : "Unable to load data.");
        lblMsg.getStyleClass().add("state-message");
        lblMsg.setWrapText(true);

        getChildren().addAll(icon, lblTitle, lblMsg);

        if (onRetry != null) {
            Button retry = new Button("Retry");
            retry.getStyleClass().add("btn-subtle");
            retry.setOnAction(e -> onRetry.run());
            getChildren().add(retry);
        }
    }
}
