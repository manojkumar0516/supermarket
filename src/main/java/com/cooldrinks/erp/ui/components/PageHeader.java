package com.cooldrinks.erp.ui.components;

import com.cooldrinks.erp.ui.design.Typography;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Label;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;

/**
 * Standardized page heading with optional subtitle and right-aligned action buttons.
 * Wraps actions cleanly onto a second row on A+/A++ or narrow screens to prevent horizontal overflow.
 */
public class PageHeader extends VBox {
    private final Label titleLabel;
    private final Label subtitleLabel;
    private final HBox row1 = new HBox(12);
    private final HBox row2 = new HBox(8);
    private final VBox titleStack;
    private final Region spacer = new Region();
    private final HBox actionsBox;
    private boolean wrapped = false;

    public PageHeader(String title, String subtitle, Node... actions) {
        setSpacing(8);
        row1.setAlignment(Pos.CENTER_LEFT);
        row2.setAlignment(Pos.CENTER_RIGHT);

        titleLabel = Typography.pageTitle(title);
        subtitleLabel = Typography.caption(subtitle != null ? subtitle : "");
        if (subtitle == null || subtitle.isBlank()) {
            subtitleLabel.setVisible(false);
            subtitleLabel.setManaged(false);
        }

        titleStack = new VBox(2, titleLabel, subtitleLabel);
        titleStack.setMinWidth(0);
        HBox.setHgrow(titleStack, Priority.SOMETIMES);
        titleLabel.setWrapText(true);
        subtitleLabel.setWrapText(true);

        HBox.setHgrow(spacer, Priority.ALWAYS);

        actionsBox = new HBox(8, actions);
        actionsBox.setAlignment(Pos.CENTER_RIGHT);
        actionsBox.setMinWidth(Region.USE_PREF_SIZE);

        row1.getChildren().addAll(titleStack, spacer, actionsBox);
        getChildren().add(row1);

        widthProperty().addListener((o, ov, nv) -> updateWrap(nv.doubleValue()));
    }

    @Override
    protected void layoutChildren() {
        updateWrap(getWidth());
        super.layoutChildren();
    }

    private void updateWrap(double availWidth) {
        if (availWidth <= 0 || actionsBox.getChildren().isEmpty()) return;
        double need = Math.min(360, titleStack.prefWidth(-1)) + actionsBox.prefWidth(-1) + 24;
        boolean shouldWrap = need > availWidth;
        if (shouldWrap == wrapped) return;
        wrapped = shouldWrap;
        if (shouldWrap) {
            row1.getChildren().removeAll(spacer, actionsBox);
            HBox.setHgrow(titleStack, Priority.ALWAYS);
            row2.getChildren().setAll(actionsBox);
            if (!getChildren().contains(row2)) getChildren().add(row2);
        } else {
            getChildren().remove(row2);
            row2.getChildren().clear();
            HBox.setHgrow(titleStack, Priority.SOMETIMES);
            if (!row1.getChildren().contains(actionsBox)) {
                row1.getChildren().addAll(spacer, actionsBox);
            }
        }
    }

    public Label getTitleLabel() { return titleLabel; }
    public Label getSubtitleLabel() { return subtitleLabel; }
    public HBox getActionsBox() { return actionsBox; }
}
