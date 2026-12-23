package com.cooldrinks.erp.ui.components;

import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.layout.HBox;

/**
 * Horizontal filter strip with optional Clear Filters button.
 */
public class FilterBar extends HBox {
    private final Button btnClear = new Button("Clear Filters");

    public FilterBar(Runnable onClear) {
        setAlignment(Pos.CENTER_LEFT);
        setSpacing(8);

        btnClear.getStyleClass().add("btn-subtle");
        btnClear.setVisible(false);
        btnClear.setManaged(false);
        btnClear.setOnAction(e -> {
            if (onClear != null) onClear.run();
        });
        getChildren().add(btnClear);
    }

    public void addFilter(Node control) {
        int idx = Math.max(0, getChildren().size() - 1);
        getChildren().add(idx, control);
    }

    public void setActiveFilterCount(int count) {
        boolean show = count > 0;
        btnClear.setVisible(show);
        btnClear.setManaged(show);
        if (show) {
            btnClear.setText("Clear (" + count + ")");
        }
    }
}
