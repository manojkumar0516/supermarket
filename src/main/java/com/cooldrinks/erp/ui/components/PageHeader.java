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
 */
public class PageHeader extends HBox {
    private final Label titleLabel;
    private final Label subtitleLabel;
    private final HBox actionsBox;

    public PageHeader(String title, String subtitle, Node... actions) {
        setAlignment(Pos.CENTER_LEFT);
        setSpacing(12);

        titleLabel = Typography.pageTitle(title);
        subtitleLabel = Typography.caption(subtitle != null ? subtitle : "");
        if (subtitle == null || subtitle.isBlank()) {
            subtitleLabel.setVisible(false);
            subtitleLabel.setManaged(false);
        }

        VBox titleStack = new VBox(2, titleLabel, subtitleLabel);
        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);

        actionsBox = new HBox(8, actions);
        actionsBox.setAlignment(Pos.CENTER_RIGHT);

        getChildren().addAll(titleStack, spacer, actionsBox);
    }

    public Label getTitleLabel() { return titleLabel; }
    public Label getSubtitleLabel() { return subtitleLabel; }
    public HBox getActionsBox() { return actionsBox; }
}
