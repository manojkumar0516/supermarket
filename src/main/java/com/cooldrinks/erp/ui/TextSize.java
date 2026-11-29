package com.cooldrinks.erp.ui;

import javafx.collections.ListChangeListener;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.*;
import javafx.stage.Window;

import java.util.ArrayList;
import java.util.List;
import java.util.prefs.Preferences;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Text size for the whole app: Normal / Large / Extra Large.
 * Every label, button, text box and table cell is made bigger by a factor, with a minimum size so
 * small grey text stays readable. "Normal" puts back the original look exactly.
 * Saved per computer, like the language.
 */
public final class TextSize {
    public enum Level {
        NORMAL("A", "Normal", 1.0, 0),
        LARGE("A+", "Large", 1.2, 14),
        EXTRA("A++", "Extra Large", 1.4, 15);

        public final String badge, label;
        final double factor, min;

        Level(String badge, String label, double factor, double min) {
            this.badge = badge; this.label = label; this.factor = factor; this.min = min;
        }

        public Level next() { return values()[(ordinal() + 1) % values().length]; }
    }

    private static final String BASE = "ts.base", ORIG_STYLE = "ts.orig", APPLIED = "ts.applied";
    /** Add this style class to a node to keep its size unchanged (e.g. the receipt preview). */
    public static final String SKIP_CLASS = "fixed-text-size";
    private static final Pattern FONT_SIZE = Pattern.compile("-fx-font-size\\s*:\\s*([0-9.]+)px");

    private static Level current = Level.LARGE;
    private static boolean installed = false;
    private static final List<Runnable> listeners = new ArrayList<>();

    private TextSize() {}

    private static Preferences prefs() { return Preferences.userRoot().node("supermarket-pos"); }

    public static synchronized void install() {
        if (installed) return;
        installed = true;
        try { current = Level.valueOf(prefs().get("textSize", Level.LARGE.name())); } catch (Exception e) { current = Level.LARGE; }
        for (Window w : Window.getWindows()) watch(w);
        Window.getWindows().addListener((ListChangeListener<Window>) c -> {
            while (c.next()) for (Window w : c.getAddedSubList()) watch(w);
        });
    }

    public static Level get() { return current; }

    public static void set(Level level) {
        current = level;
        try { prefs().put("textSize", level.name()); } catch (Exception ignored) {}
        for (Window w : new ArrayList<>(Window.getWindows())) {
            if (w.getScene() != null && w.getScene().getRoot() != null) walk(w.getScene().getRoot());
        }
        for (Runnable r : listeners) r.run();
    }

    public static void addListener(Runnable r) { listeners.add(r); }

    /** Sizes a screen right away (normally this happens automatically after each layout pass). */
    public static void applyNow(Node root) { walk(root); }

    private static void watch(Window w) {
        w.sceneProperty().addListener((o, a, s) -> hook(s));
        hook(w.getScene());
    }

    private static void hook(Scene scene) {
        if (scene == null || scene.getProperties().containsKey("ts.hooked")) return;
        scene.getProperties().put("ts.hooked", Boolean.TRUE);
        // After each layout pass, size whatever is new. Nodes already done are only compared, not changed.
        scene.addPostLayoutPulseListener(() -> {
            // A text-size problem must never stop the screen from drawing.
            try {
                if (scene.getRoot() != null) walk(scene.getRoot());
            } catch (RuntimeException ex) {
                org.slf4j.LoggerFactory.getLogger(TextSize.class).error("Text size failed", ex);
            }
        });
    }

    private static void walk(Node node) {
        if (node == null || node.getStyleClass().contains(SKIP_CLASS)) return;
        if (node instanceof Labeled || node instanceof TextInputControl || node instanceof ComboBoxBase<?>) {
            resize((Control) node);
        }
        if (node instanceof TabPane tp) {
            for (Tab t : tp.getTabs()) walk(t.getContent());
        }
        if (node instanceof ScrollPane sp) walk(sp.getContent());
        if (node instanceof Labeled l && l.getGraphic() != null) walk(l.getGraphic());
        if (node instanceof TableView<?> tv) walk(tv.getPlaceholder());
        if (node instanceof ListView<?> lv) walk(lv.getPlaceholder());
        if (node instanceof Parent p) {
            for (Node child : p.getChildrenUnmodifiable()) walk(child);
        }
    }

    private static void resize(Control c) {
        if (c.styleProperty().isBound()) return; // style controlled elsewhere - never fight it
        var props = c.getProperties();
        String style = c.getStyle() == null ? "" : c.getStyle();
        Object applied = props.get(APPLIED);

        if (applied == null || !applied.equals(style)) {
            // First time, or the program changed the style since: remember the program's own style.
            props.put(ORIG_STYLE, style);
            Matcher m = FONT_SIZE.matcher(style);
            double explicit = -1;
            while (m.find()) explicit = Double.parseDouble(m.group(1));
            if (explicit > 0) {
                props.put(BASE, explicit);
            } else if (!props.containsKey(BASE)) {
                double f = c instanceof Labeled l ? l.getFont().getSize()
                        : c instanceof TextInputControl t ? t.getFont().getSize() : 13;
                props.put(BASE, f);
            }
        }

        String orig = (String) props.get(ORIG_STYLE);
        double base = (Double) props.get(BASE);
        String wanted;
        if (current == Level.NORMAL) {
            wanted = orig;
        } else {
            double size = Math.round(Math.max(current.min, base * current.factor));
            String sep = orig.isBlank() || orig.trim().endsWith(";") ? "" : ";";
            wanted = orig + sep + " -fx-font-size: " + (int) size + "px;";
        }
        if (!wanted.equals(style)) c.setStyle(wanted);
        props.put(APPLIED, wanted);
    }
}
