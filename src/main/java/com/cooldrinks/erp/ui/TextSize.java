package com.cooldrinks.erp.ui;

import javafx.collections.ListChangeListener;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.*;
import javafx.stage.Stage;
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
        LARGE("A+", "Large", 1.12, 14),
        EXTRA("A++", "Extra Large", 1.24, 15);

        public final String badge, label;
        final double factor, min;

        Level(String badge, String label, double factor, double min) {
            this.badge = badge; this.label = label; this.factor = factor; this.min = min;
        }

        public Level next() { return values()[(ordinal() + 1) % values().length]; }
    }

    private static final String BASE = "ts.base", ORIG_STYLE = "ts.orig", APPLIED = "ts.applied", DONE_LEVEL = "ts.doneLevel";
    /** Add this style class to a node to keep its size unchanged (e.g. the receipt preview). */
    public static final String SKIP_CLASS = "fixed-text-size";
    private static final Pattern FONT_SIZE = Pattern.compile("-fx-font-size\\s*:\\s*([0-9.]+)px");
    private static final Pattern PREF_HEIGHT = Pattern.compile("-fx-pref-height\\s*:[^;]+;?");
    private static final Pattern MAX_HEIGHT = Pattern.compile("-fx-max-height\\s*:[^;]+;?");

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
        final boolean[] scheduled = {false};
        final long[] lastRunNs = {0L};
        // Debounced post-layout sizing: avoids walking thousands of nodes on every hover/scroll/keystroke pulse.
        scene.addPostLayoutPulseListener(() -> {
            long now = System.nanoTime();
            if (scheduled[0] || (now - lastRunNs[0]) < 400_000_000L) return;
            scheduled[0] = true;
            javafx.application.Platform.runLater(() -> {
                scheduled[0] = false;
                lastRunNs[0] = System.nanoTime();
                try {
                    if (scene.getRoot() != null) {
                        walk(scene.getRoot());
                        ensureModalFits(scene);
                    }
                } catch (RuntimeException ex) {
                    org.slf4j.LoggerFactory.getLogger(TextSize.class).error("Text size failed", ex);
                }
            });
        });
    }

    private static void ensureModalFits(Scene scene) {
        if (!(scene.getWindow() instanceof Stage stage)) return;
        if (stage.getModality() == javafx.stage.Modality.NONE || stage.isMaximized()) return;
        Parent root = scene.getRoot();
        if (root == null) return;

        Object key = stage.getProperties().get("ts.lastFitLevel");
        if (current.equals(key) && Boolean.TRUE.equals(stage.getProperties().get("ts.fitted"))) return;

        stage.setResizable(true);
        javafx.application.Platform.runLater(() -> {
            try {
                root.applyCss();
                root.layout();
                var bounds = javafx.stage.Screen.getPrimary().getVisualBounds();
                double maxW = bounds.getWidth() * 0.94;
                double maxH = bounds.getHeight() * 0.92;
                double curW = scene.getWidth() > 0 ? scene.getWidth() : stage.getWidth();
                double prefW = Math.max(curW, root.prefWidth(-1));
                double prefH = root.prefHeight(Math.min(maxW, prefW));
                double neededW = Math.min(maxW, prefW + 24);
                double neededH = Math.min(maxH, prefH + 44);
                boolean changed = false;
                if (neededW > stage.getWidth() + 4) {
                    stage.setWidth(neededW);
                    changed = true;
                }
                if (neededH > stage.getHeight() + 4) {
                    stage.setHeight(neededH);
                    changed = true;
                }
                if (changed) {
                    stage.centerOnScreen();
                }
                stage.getProperties().put("ts.lastFitLevel", current);
                stage.getProperties().put("ts.fitted", Boolean.TRUE);
            } catch (Exception ignored) {}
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
        if (node instanceof TableView<?> tv) {
            if (tv.getColumnResizePolicy() == TableView.UNCONSTRAINED_RESIZE_POLICY) {
                tv.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_ALL_COLUMNS);
            }
            walk(tv.getPlaceholder());
        }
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
        if (current.equals(props.get(DONE_LEVEL)) && applied != null && applied.equals(style)) {
            return;
        }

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
            double raw = Math.max(current.min, base * current.factor);
            double capped = base >= 22 ? Math.min(38, raw) : Math.min(24, raw);
            double size = Math.round(capped);
            String cleaned = MAX_HEIGHT.matcher(PREF_HEIGHT.matcher(orig).replaceAll("")).replaceAll("");
            String sep = cleaned.isBlank() || cleaned.trim().endsWith(";") ? "" : ";";
            wanted = cleaned + sep + " -fx-font-size: " + (int) size + "px;";
        }
        String text = c instanceof Labeled l ? l.getText()
                : c instanceof TextInputControl t ? t.getText() : null;
        if (containsTamil(text) && !wanted.contains("-fx-font-family")) {
            String tf = tamilFontFamily();
            if (tf != null) {
                String sep = wanted.isBlank() || wanted.trim().endsWith(";") ? "" : ";";
                wanted = wanted + sep + " -fx-font-family: '" + tf + "';";
            }
        }
        if (!wanted.equals(style)) c.setStyle(wanted);
        props.put(APPLIED, wanted);
        props.put(DONE_LEVEL, current);
    }

    private static String cachedTamilFont = null;
    private static boolean tamilFontChecked = false;

    private static String tamilFontFamily() {
        if (!tamilFontChecked) {
            tamilFontChecked = true;
            var families = javafx.scene.text.Font.getFamilies();
            for (String f : List.of("Noto Sans Tamil", "Nirmala UI", "Kohinoor Tamil", "Tamil MN", "Tamil Sangam MN", "Latha")) {
                if (families.contains(f)) {
                    cachedTamilFont = f;
                    break;
                }
            }
        }
        return cachedTamilFont;
    }

    private static boolean containsTamil(String s) {
        if (s == null || s.isEmpty()) return false;
        for (int i = 0; i < s.length(); i++) {
            char ch = s.charAt(i);
            if (ch >= '\u0B80' && ch <= '\u0BFF') return true;
        }
        return false;
    }
}
