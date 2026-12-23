package com.cooldrinks.erp.ui.components;

import javafx.scene.control.Label;

/**
 * Semantic status pill badge (uses text + color, never color alone).
 */
public class StatusBadge extends Label {
    public enum Tone { SUCCESS, WARNING, DANGER, INFO, NEUTRAL }

    public StatusBadge(String text, Tone tone) {
        setText(text);
        setMinWidth(USE_PREF_SIZE);
        setTone(tone);
    }

    public void setTone(Tone tone) {
        getStyleClass().setAll("status-badge");
        switch (tone) {
            case SUCCESS -> getStyleClass().add("badge-success");
            case WARNING -> getStyleClass().add("badge-warning");
            case DANGER -> getStyleClass().add("badge-danger");
            case INFO -> getStyleClass().add("badge-info");
            case NEUTRAL -> getStyleClass().add("badge-neutral");
        }
    }

    public static StatusBadge of(String text, Tone tone) {
        return new StatusBadge(text, tone);
    }
}
