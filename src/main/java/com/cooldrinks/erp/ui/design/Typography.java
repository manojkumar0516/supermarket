package com.cooldrinks.erp.ui.design;

import javafx.scene.control.Label;

/**
 * Consistent typography factories aligned with DESIGN_SYSTEM.md.
 */
public final class Typography {
    private Typography() {}

    public static Label pageTitle(String text) {
        Label l = new Label(text);
        l.getStyleClass().add("text-page-title");
        return l;
    }

    public static Label dialogTitle(String text) {
        Label l = new Label(text);
        l.getStyleClass().add("text-dialog-title");
        return l;
    }

    public static Label sectionTitle(String text) {
        Label l = new Label(text);
        l.getStyleClass().add("text-section-title");
        return l;
    }

    public static Label body(String text) {
        Label l = new Label(text);
        l.getStyleClass().add("text-body");
        return l;
    }

    public static Label fieldLabel(String text) {
        Label l = new Label(text);
        l.getStyleClass().add("text-field-label");
        return l;
    }

    public static Label caption(String text) {
        Label l = new Label(text);
        l.getStyleClass().add("text-caption");
        return l;
    }
}
