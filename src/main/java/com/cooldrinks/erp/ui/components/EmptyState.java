package com.cooldrinks.erp.ui.components;

import com.cooldrinks.erp.ui.IconFactory;
import com.cooldrinks.erp.ui.design.DesignTokens;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.layout.VBox;

/**
 * Reusable empty-state placeholder for tables and lists.
 */
public class EmptyState extends VBox {
    public EmptyState(String iconName, String title, String message) {
        this(iconName, title, message, null, null);
    }

    public EmptyState(String iconName, String title, String message, String actionText, Runnable onAction) {
        setSpacing(8);
        getStyleClass().add("state-box");

        var icon = IconFactory.createIcon(iconName != null ? iconName : "products", DesignTokens.TEXT_MUTED, 1.4);
        Label lblTitle = new Label(title);
        lblTitle.getStyleClass().add("state-title");
        Label lblMsg = new Label(message);
        lblMsg.getStyleClass().add("state-message");
        lblMsg.setWrapText(true);

        getChildren().addAll(icon, lblTitle, lblMsg);

        if (actionText != null && onAction != null) {
            Button btn = new Button(actionText);
            btn.getStyleClass().add("btn-primary");
            btn.setOnAction(e -> onAction.run());
            getChildren().add(btn);
        }
    }
}
