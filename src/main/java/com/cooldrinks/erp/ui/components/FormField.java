package com.cooldrinks.erp.ui.components;

import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Label;
import javafx.scene.layout.HBox;
import javafx.scene.layout.VBox;

/**
 * Form field wrapper: label above control, required indicator, supporting hint, and inline validation error.
 */
public class FormField extends VBox {
    private final Node control;
    private final Label errorLabel = new Label();
    private final Label hintLabel = new Label();

    public FormField(String labelText, boolean required, Node control) {
        this(labelText, required, null, control);
    }

    public FormField(String labelText, boolean required, String hint, Node control) {
        this.control = control;
        setSpacing(4);

        Label lbl = new Label(labelText);
        lbl.getStyleClass().add("text-field-label");
        HBox labelRow = new HBox(3, lbl);
        labelRow.setAlignment(Pos.CENTER_LEFT);
        if (required) {
            Label star = new Label("*");
            star.setStyle("-fx-text-fill: #DC2626; -fx-font-weight: 700; -fx-font-size: 12.5px;");
            labelRow.getChildren().add(star);
        }

        hintLabel.getStyleClass().add("text-caption");
        hintLabel.setWrapText(true);
        if (hint != null && !hint.isBlank()) {
            hintLabel.setText(hint);
        } else {
            hintLabel.setVisible(false);
            hintLabel.setManaged(false);
        }

        errorLabel.getStyleClass().add("field-error-label");
        errorLabel.setWrapText(true);
        errorLabel.setVisible(false);
        errorLabel.setManaged(false);

        getChildren().addAll(labelRow, control, hintLabel, errorLabel);
    }

    public void setError(String message) {
        if (message == null || message.isBlank()) {
            clearError();
            return;
        }
        errorLabel.setText(message);
        errorLabel.setVisible(true);
        errorLabel.setManaged(true);
        if (!control.getStyleClass().contains("field-error")) {
            control.getStyleClass().add("field-error");
        }
    }

    public void clearError() {
        errorLabel.setText("");
        errorLabel.setVisible(false);
        errorLabel.setManaged(false);
        control.getStyleClass().remove("field-error");
    }

    public Node getControl() { return control; }
}
