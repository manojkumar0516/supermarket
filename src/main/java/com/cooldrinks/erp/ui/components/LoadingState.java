package com.cooldrinks.erp.ui.components;

import javafx.scene.control.Label;
import javafx.scene.control.ProgressIndicator;
import javafx.scene.layout.VBox;

/**
 * Reusable loading indicator placeholder for async data loads.
 */
public class LoadingState extends VBox {
    public LoadingState(String message) {
        setSpacing(10);
        getStyleClass().add("state-box");

        ProgressIndicator spinner = new ProgressIndicator();
        spinner.setPrefSize(32, 32);
        Label lbl = new Label(message != null ? message : "Loading...");
        lbl.getStyleClass().add("state-message");

        getChildren().addAll(spinner, lbl);
    }
}
