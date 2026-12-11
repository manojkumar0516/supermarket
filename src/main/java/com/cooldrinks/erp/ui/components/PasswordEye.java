package com.cooldrinks.erp.ui.components;

import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.PasswordField;
import javafx.scene.control.TextField;
import javafx.scene.control.Tooltip;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.StackPane;

/**
 * Adds an eye button to a password box: click to show the typed password, click again to hide it.
 * The original PasswordField keeps working as before (getText, Enter key, etc.).
 */
public final class PasswordEye {
    private PasswordEye() {}

    public static HBox wrap(PasswordField pf) {
        TextField shown = new TextField();
        shown.textProperty().bindBidirectional(pf.textProperty());
        shown.promptTextProperty().bind(pf.promptTextProperty());
        shown.setStyle(pf.getStyle()); // copied, not bound - the text-size feature must be able to change it
        shown.getStyleClass().setAll(pf.getStyleClass());
        shown.getStyleClass().remove("password-field");
        shown.setVisible(false);
        shown.setManaged(false);
        // Enter in the visible box does the same as Enter in the password box
        shown.setOnAction(e -> { if (pf.getOnAction() != null) pf.getOnAction().handle(e); });

        StackPane fields = new StackPane(pf, shown);
        HBox.setHgrow(fields, Priority.ALWAYS);
        pf.setMaxWidth(Double.MAX_VALUE);
        shown.setMaxWidth(Double.MAX_VALUE);

        Button eye = new Button();
        eye.setGraphic(com.cooldrinks.erp.ui.IconFactory.createSidebarIcon("eye", "#475569"));
        eye.getStyleClass().addAll("btn-subtle", "btn-eye", "no-translate");
        eye.setFocusTraversable(false);
        eye.setTooltip(new Tooltip("Show / hide password"));
        eye.setOnAction(e -> {
            boolean show = !shown.isVisible();
            shown.setVisible(show); shown.setManaged(show);
            pf.setVisible(!show); pf.setManaged(!show);
            eye.setGraphic(com.cooldrinks.erp.ui.IconFactory.createSidebarIcon("eye", show ? "#2563EB" : "#475569"));
            (show ? shown : pf).requestFocus();
            (show ? shown : pf).positionCaret(pf.getText().length());
        });

        HBox box = new HBox(6, fields, eye);
        box.setAlignment(Pos.CENTER_LEFT);
        eye.prefHeightProperty().bind(pf.heightProperty());
        return box;
    }
}
