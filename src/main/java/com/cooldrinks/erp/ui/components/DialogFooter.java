package com.cooldrinks.erp.ui.components;

import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;

/**
 * Fixed modal footer with left auxiliary slot and right-aligned Cancel + Primary actions.
 */
public class DialogFooter extends HBox {
    private final HBox leftSlot = new HBox(8);
    private final HBox rightSlot = new HBox(10);

    public DialogFooter() {
        setAlignment(Pos.CENTER_LEFT);
        setSpacing(10);
        getStyleClass().add("app-dialog-footer");

        leftSlot.setAlignment(Pos.CENTER_LEFT);
        rightSlot.setAlignment(Pos.CENTER_RIGHT);

        Region sp = new Region();
        HBox.setHgrow(sp, Priority.ALWAYS);
        getChildren().addAll(leftSlot, sp, rightSlot);
    }

    public DialogFooter addLeft(Node... nodes) {
        leftSlot.getChildren().addAll(nodes);
        return this;
    }

    public Button addCancel(String label, Runnable onCancel) {
        Button btn = new Button(label != null ? label : "Cancel");
        btn.getStyleClass().add("btn-subtle");
        btn.setOnAction(e -> { if (onCancel != null) onCancel.run(); });
        rightSlot.getChildren().add(btn);
        return btn;
    }

    public Button addPrimary(String label, Runnable onAction) {
        Button btn = new Button(label);
        btn.getStyleClass().add("btn-primary");
        btn.setOnAction(e -> { if (onAction != null) onAction.run(); });
        rightSlot.getChildren().add(btn);
        return btn;
    }

    public Button addSecondaryOutline(String label, Runnable onAction) {
        Button btn = new Button(label);
        btn.getStyleClass().add("btn-primary-outline");
        btn.setOnAction(e -> { if (onAction != null) onAction.run(); });
        rightSlot.getChildren().add(btn);
        return btn;
    }

    public Button addDanger(String label, Runnable onAction) {
        Button btn = new Button(label);
        btn.getStyleClass().add("btn-danger-solid");
        btn.setOnAction(e -> { if (onAction != null) onAction.run(); });
        rightSlot.getChildren().add(btn);
        return btn;
    }

    public HBox getRightSlot() { return rightSlot; }
}
