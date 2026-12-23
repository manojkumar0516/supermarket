package com.cooldrinks.erp.ui.components;

import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;

/**
 * Unified horizontal action bar with left and right slots.
 */
public class ActionToolbar extends HBox {
    private final HBox leftSlot = new HBox(8);
    private final HBox rightSlot = new HBox(8);

    public ActionToolbar() {
        setAlignment(Pos.CENTER_LEFT);
        setSpacing(10);
        leftSlot.setAlignment(Pos.CENTER_LEFT);
        rightSlot.setAlignment(Pos.CENTER_RIGHT);
        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);
        getChildren().addAll(leftSlot, spacer, rightSlot);
    }

    public ActionToolbar addLeft(Node... nodes) {
        leftSlot.getChildren().addAll(nodes);
        return this;
    }

    public ActionToolbar addRight(Node... nodes) {
        rightSlot.getChildren().addAll(nodes);
        return this;
    }
}
