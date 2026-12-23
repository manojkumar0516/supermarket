package com.cooldrinks.erp.ui.components;

import javafx.scene.Node;
import javafx.scene.control.Label;
import javafx.scene.layout.ColumnConstraints;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;

/**
 * Logical form section card with title and responsive 1- or 2-column grid.
 */
public class FormSection extends VBox {
    private final GridPane grid = new GridPane();
    private int cols = 2;

    public FormSection(String title, String subtitle, int columns) {
        this.cols = Math.max(1, columns);
        setSpacing(12);
        getStyleClass().add("form-section-box");

        Label lblTitle = new Label(title);
        lblTitle.getStyleClass().add("form-section-title");
        VBox head = new VBox(2, lblTitle);
        if (subtitle != null && !subtitle.isBlank()) {
            Label lblSub = new Label(subtitle);
            lblSub.getStyleClass().add("text-caption");
            lblSub.setWrapText(true);
            head.getChildren().add(lblSub);
        }

        grid.setHgap(14);
        grid.setVgap(12);
        for (int i = 0; i < this.cols; i++) {
            ColumnConstraints cc = new ColumnConstraints();
            cc.setPercentWidth(100.0 / this.cols);
            cc.setHgrow(Priority.ALWAYS);
            grid.getColumnConstraints().add(cc);
        }

        getChildren().addAll(head, grid);
    }

    public FormSection add(Node node, int col, int row) {
        grid.add(node, col, row);
        return this;
    }

    public FormSection add(Node node, int col, int row, int colSpan, int rowSpan) {
        grid.add(node, col, row, colSpan, rowSpan);
        return this;
    }

    public GridPane getGrid() { return grid; }
}
