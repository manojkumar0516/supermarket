package com.cooldrinks.erp.ui.components;

import javafx.geometry.Pos;
import javafx.scene.control.Label;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;

/**
 * Compact Enterprise Blue KPI card.
 */
public class MetricCard extends VBox {
    private final Label lblTitle = new Label("");
    private final Label lblValue = new Label("0");
    private final Label lblSubtitle = new Label("");

    public MetricCard(String title, String initialValue, String subtitle, String accentColor) {
        setSpacing(4);
        getStyleClass().add("metric-card");

        lblTitle.setText(title);
        lblTitle.getStyleClass().add("metric-card-title");

        lblValue.setText(initialValue);
        lblValue.getStyleClass().add("metric-card-value");
        if (accentColor != null && !accentColor.isBlank()) {
            lblValue.setStyle("-fx-text-fill: " + accentColor + ";");
        }

        lblSubtitle.setText(subtitle != null ? subtitle : "");
        lblSubtitle.getStyleClass().add("text-caption");
        if (subtitle == null || subtitle.isBlank()) {
            lblSubtitle.setVisible(false);
            lblSubtitle.setManaged(false);
        }

        HBox top = new HBox(8, lblTitle);
        top.setAlignment(Pos.CENTER_LEFT);
        Region sp = new Region();
        HBox.setHgrow(sp, Priority.ALWAYS);
        top.getChildren().add(sp);

        getChildren().addAll(top, lblValue, lblSubtitle);
    }

    public void setTitle(String title) { lblTitle.setText(title != null ? title : ""); }
    public void setValue(String value) { lblValue.setText(value); }
    public void setSubtitle(String sub) {
        lblSubtitle.setText(sub == null ? "" : sub);
        boolean show = sub != null && !sub.isBlank();
        lblSubtitle.setVisible(show);
        lblSubtitle.setManaged(show);
    }

    public void makeClickable(Runnable action) { setOnClick(action); }

    public void setOnClick(Runnable action) {
        if (action == null) return;
        getStyleClass().add("metric-card-clickable");
        setOnMouseClicked(e -> action.run());
    }
}
