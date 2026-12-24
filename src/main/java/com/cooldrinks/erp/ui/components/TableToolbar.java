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
import javafx.scene.layout.VBox;

/**
 * Shared management table toolbar: Search + Filters on the left, Columns/Refresh/Import-Export/Primary CTA on the right.
 * Automatically wraps the right action group onto a second line when enlarged text (A+/A++) or narrow screens need room.
 */
public class TableToolbar extends VBox {
    private final HBox row1 = new HBox(10);
    private final HBox row2 = new HBox(8);
    private final HBox leftBox = new HBox(8);
    private final HBox rightBox = new HBox(8);
    private final Region spacer = new Region();
    private boolean wrapped = false;

    public TableToolbar() {
        setSpacing(8);
        row1.setAlignment(Pos.CENTER_LEFT);
        row2.setAlignment(Pos.CENTER_RIGHT);

        leftBox.setAlignment(Pos.CENTER_LEFT);
        leftBox.setMinWidth(0);
        HBox.setHgrow(leftBox, Priority.SOMETIMES);

        rightBox.setAlignment(Pos.CENTER_RIGHT);
        rightBox.setMinWidth(Region.USE_PREF_SIZE);

        HBox.setHgrow(spacer, Priority.ALWAYS);
        row1.getChildren().addAll(leftBox, spacer, rightBox);
        getChildren().add(row1);

        widthProperty().addListener((o, ov, nv) -> updateWrap(nv.doubleValue()));
    }

    @Override
    protected void layoutChildren() {
        updateWrap(getWidth());
        super.layoutChildren();
    }

    private void updateWrap(double availWidth) {
        if (availWidth <= 0) return;
        double need = leftBox.prefWidth(-1) + rightBox.prefWidth(-1) + 20;
        boolean shouldWrap = need > availWidth;
        if (shouldWrap == wrapped) return;
        wrapped = shouldWrap;
        if (shouldWrap) {
            row1.getChildren().removeAll(spacer, rightBox);
            HBox.setHgrow(leftBox, Priority.ALWAYS);
            row2.getChildren().setAll(rightBox);
            if (!getChildren().contains(row2)) getChildren().add(row2);
        } else {
            getChildren().remove(row2);
            row2.getChildren().clear();
            HBox.setHgrow(leftBox, Priority.SOMETIMES);
            if (!row1.getChildren().contains(rightBox)) {
                row1.getChildren().addAll(spacer, rightBox);
            }
        }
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
        btn.setMinWidth(Region.USE_PREF_SIZE);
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
        btn.setMinWidth(Region.USE_PREF_SIZE);
        btn.setTooltip(new Tooltip("Refresh"));
        btn.setOnAction(e -> { if (onRefresh != null) onRefresh.run(); });
        rightBox.getChildren().add(btn);
        return btn;
    }
}
