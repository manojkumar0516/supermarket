package com.cooldrinks.erp.ui.components;

import com.cooldrinks.erp.ui.IconFactory;
import com.cooldrinks.erp.ui.design.DesignTokens;
import javafx.geometry.Pos;
import javafx.geometry.Side;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.ContextMenu;
import javafx.scene.control.Tooltip;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;

/**
 * Shared management table toolbar: Search + Filters on the left, Columns/Refresh/Import-Export/Primary CTA on the right.
 */
public class TableToolbar extends HBox {
    private final HBox leftBox = new HBox(8);
    private final HBox rightBox = new HBox(8);

    public TableToolbar() {
        setAlignment(Pos.CENTER_LEFT);
        setSpacing(10);
        leftBox.setAlignment(Pos.CENTER_LEFT);
        rightBox.setAlignment(Pos.CENTER_RIGHT);

        Region sp = new Region();
        HBox.setHgrow(sp, Priority.ALWAYS);
        getChildren().addAll(leftBox, sp, rightBox);
    }

    public TableToolbar addLeft(Node... nodes) {
        leftBox.getChildren().addAll(nodes);
        return this;
    }

    public TableToolbar addRight(Node... nodes) {
        rightBox.getChildren().addAll(nodes);
        return this;
    }

    public Button addColumnsButton(DataTable<?> dataTable) {
        Button btn = new Button();
        btn.setGraphic(IconFactory.createIcon("columns", DesignTokens.TEXT_SECONDARY, 0.72));
        btn.getStyleClass().add("btn-subtle");
        btn.setTooltip(new Tooltip("Show / Hide Columns"));
        btn.setOnAction(e -> {
            ContextMenu menu = dataTable.buildColumnVisibilityMenu();
            menu.show(btn, Side.BOTTOM, 0, 4);
        });
        rightBox.getChildren().add(btn);
        return btn;
    }

    public Button addRefreshButton(Runnable onRefresh) {
        Button btn = new Button();
        btn.setGraphic(IconFactory.createIcon("refresh", DesignTokens.TEXT_SECONDARY, 0.72));
        btn.getStyleClass().add("btn-subtle");
        btn.setTooltip(new Tooltip("Refresh"));
        btn.setOnAction(e -> { if (onRefresh != null) onRefresh.run(); });
        rightBox.getChildren().add(btn);
        return btn;
    }
}
