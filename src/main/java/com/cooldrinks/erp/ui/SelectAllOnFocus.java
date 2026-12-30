package com.cooldrinks.erp.ui;

import javafx.application.Platform;
import javafx.collections.ListChangeListener;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.*;
import javafx.scene.input.MouseEvent;
import javafx.stage.Window;

import java.util.regex.Pattern;

/**
 * Selects the full value in editable text inputs (especially prices, rates, qty and grams)
 * when focused or clicked, so cashiers can type a new price immediately and press Enter
 * without pressing Backspace/Delete first.
 */
public final class SelectAllOnFocus {
    private static final String WINDOW_HOOKED = "sa.windowHooked";
    private static final String SCENE_HOOKED = "sa.sceneHooked";
    private static final String NODE_HOOKED = "sa.nodeHooked";
    private static final Pattern NUMERIC_VALUE = Pattern.compile(
            "^[-+]?(?:\\d{1,6}(?:,\\d{2,3})*(?:\\.\\d*)?|\\d+\\.\\d+|\\.\\d+)$");

    private static boolean installed = false;

    private SelectAllOnFocus() {}

    public static synchronized void install() {
        if (installed) return;
        installed = true;
        for (Window w : Window.getWindows()) watch(w);
        Window.getWindows().addListener((ListChangeListener<Window>) c -> {
            while (c.next()) {
                for (Window w : c.getAddedSubList()) watch(w);
            }
        });
    }

    private static void watch(Window w) {
        if (w == null || w.getProperties().containsKey(WINDOW_HOOKED)) return;
        w.getProperties().put(WINDOW_HOOKED, Boolean.TRUE);
        w.sceneProperty().addListener((o, oldScene, newScene) -> hook(newScene));
        hook(w.getScene());
    }

    private static void hook(Scene scene) {
        if (scene == null || scene.getProperties().containsKey(SCENE_HOOKED)) return;
        scene.getProperties().put(SCENE_HOOKED, Boolean.TRUE);
        if (scene.getRoot() != null) walk(scene.getRoot());
        scene.rootProperty().addListener((o, oldRoot, newRoot) -> {
            if (newRoot != null) walk(newRoot);
        });
        scene.focusOwnerProperty().addListener((o, oldFocus, newFocus) -> {
            if (newFocus instanceof TextField tf) {
                boolean wasHooked = tf.getProperties().containsKey(NODE_HOOKED);
                attach(tf);
                if (!wasHooked && tf.isEditable()) {
                    Platform.runLater(() -> {
                        if (tf.isFocused() && tf.isEditable()
                                && !tf.getText().isEmpty() && tf.getSelectedText().isEmpty()) {
                            tf.selectAll();
                        }
                    });
                }
            } else if (newFocus instanceof Spinner<?> sp && sp.getEditor() != null) {
                attach(sp.getEditor());
            } else if (newFocus instanceof ComboBox<?> cb && cb.isEditable() && cb.getEditor() != null) {
                attach(cb.getEditor());
            }
        });
    }

    private static void walk(Node node) {
        if (node == null) return;
        if (node instanceof TextField tf) {
            attach(tf);
        } else if (node instanceof Spinner<?> sp && sp.getEditor() != null) {
            attach(sp.getEditor());
        } else if (node instanceof ComboBox<?> cb && cb.isEditable() && cb.getEditor() != null) {
            attach(cb.getEditor());
        }
        if (node instanceof TabPane tp) {
            for (Tab t : tp.getTabs()) walk(t.getContent());
        }
        if (node instanceof ScrollPane sp) walk(sp.getContent());
        if (node instanceof Parent p) {
            for (Node child : p.getChildrenUnmodifiable()) walk(child);
        }
    }

    /** Attaches click/focus select-all behavior once to a TextField. */
    public static void attach(TextField tf) {
        if (tf == null || tf.getProperties().containsKey(NODE_HOOKED)) return;
        tf.getProperties().put(NODE_HOOKED, Boolean.TRUE);

        final boolean[] selectOnRelease = {false};
        final double[] pressPos = {0, 0};

        tf.focusedProperty().addListener((obs, wasFocused, isNowFocused) -> {
            if (isNowFocused && tf.isEditable()) {
                Platform.runLater(() -> {
                    if (tf.isFocused() && tf.isEditable()
                            && !tf.getText().isEmpty() && tf.getSelectedText().isEmpty()) {
                        tf.selectAll();
                    }
                });
            }
        });

        tf.addEventFilter(MouseEvent.MOUSE_PRESSED, e -> {
            pressPos[0] = e.getX();
            pressPos[1] = e.getY();
            if (!tf.isEditable()) {
                selectOnRelease[0] = false;
            } else if (!tf.isFocused()) {
                selectOnRelease[0] = true;
            } else {
                selectOnRelease[0] = e.getClickCount() == 1 && isPriceOrQtyField(tf);
            }
        });

        tf.addEventFilter(MouseEvent.MOUSE_RELEASED, e -> {
            if (!selectOnRelease[0]) return;
            selectOnRelease[0] = false;
            double dist = Math.hypot(e.getX() - pressPos[0], e.getY() - pressPos[1]);
            if (dist < 4.0) {
                Platform.runLater(() -> {
                    if (tf.isFocused() && tf.isEditable()
                            && !tf.getText().isEmpty() && tf.getSelectedText().isEmpty()) {
                        tf.selectAll();
                    }
                });
            }
        });
    }

    private static boolean isPriceOrQtyField(TextField tf) {
        if (tf.getParent() instanceof Spinner<?>) return true;
        String t = tf.getText();
        if (t == null) return false;
        String trimmed = t.trim();
        return !trimmed.isEmpty() && NUMERIC_VALUE.matcher(trimmed).matches();
    }
}
