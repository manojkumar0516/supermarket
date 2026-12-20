package com.cooldrinks.erp.ui.components;

import javafx.event.EventHandler;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.input.KeyEvent;

/**
 * Keyboard shortcuts that work only while a screen is shown.
 * All screens share one window, so a key handler added to the window must be removed when the
 * screen is replaced - otherwise old (hidden) screens keep reacting to the keys.
 */
public final class ScreenShortcuts {
    private ScreenShortcuts() {}

    public static void whileShowing(Node screenRoot, EventHandler<KeyEvent> handler) {
        screenRoot.sceneProperty().addListener((obs, oldScene, newScene) -> {
            if (oldScene != null) oldScene.removeEventFilter(KeyEvent.KEY_PRESSED, handler);
            if (newScene != null) newScene.addEventFilter(KeyEvent.KEY_PRESSED, handler);
        });
        Scene current = screenRoot.getScene();
        if (current != null) current.addEventFilter(KeyEvent.KEY_PRESSED, handler);
    }
}
