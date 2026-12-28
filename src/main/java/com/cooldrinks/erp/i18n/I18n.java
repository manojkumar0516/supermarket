package com.cooldrinks.erp.i18n;

import javafx.collections.ListChangeListener;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.*;
import javafx.stage.Stage;
import javafx.stage.Window;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.prefs.Preferences;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Whole-app English / Tamil switch.
 *
 * Screens are written in English. When Tamil is on, every open window is translated on
 * screen after each layout pass: labels, buttons, check boxes, tabs, table headers,
 * prompt texts, tooltips and window titles. Words come from /i18n/ta.tsv
 * ("English<TAB>Tamil" per line). Text typed by users, product names and other data
 * are never changed, and switching back to English restores the original text.
 */
public final class I18n {
    private static final Logger logger = LoggerFactory.getLogger(I18n.class);

    public enum Lang { EN, TA }

    private static final String ORIGINAL = "i18n.original";
    private static final String SHOWN = "i18n.shown";
    private static final String ORIGINAL_PROMPT = "i18n.originalPrompt";
    private static final String SHOWN_PROMPT = "i18n.shownPrompt";
    private static final String ADDED_TAMIL_FONT = "i18n.addedTamilFont";
    /** Style classes whose text is data (product names etc.) and must not be translated. */
    private static final Set<String> SKIP_CLASSES = Set.of(
            "product-cell-name", "product-cell-tamil", "cart-name", "cart-name-tamil", "no-translate");
    private static final Pattern NUMBER = Pattern.compile("(₹\\s?|Rs\\.\\s?)?-?\\d[\\d,]*(\\.\\d+)?");
    private static final Pattern LEADING_SYMBOLS = Pattern.compile("^([^\\p{L}\\p{N}(+\\[]+)");

    private static final Map<String, String> TA = new HashMap<>();
    private static final Map<String, String> TA_LOWER = new HashMap<>();
    private static Lang current = Lang.EN;
    private static boolean installed = false;
    private static final List<Runnable> listeners = new ArrayList<>();

    private I18n() {}

    // ------------------------------------------------------------------ setup

    /** Loads the dictionary, restores the last language and starts watching windows. Call once at start-up. */
    public static synchronized void install() {
        if (installed) return;
        installed = true;
        loadDictionary();
        current = "TA".equals(prefs().get("language", "EN")) ? Lang.TA : Lang.EN;
        for (Window w : Window.getWindows()) watch(w);
        Window.getWindows().addListener((ListChangeListener<Window>) c -> {
            while (c.next()) {
                for (Window w : c.getAddedSubList()) watch(w);
            }
        });
    }

    public static Lang getLanguage() { return current; }

    public static boolean isTamil() { return current == Lang.TA; }

    /** Switches language for all open windows and remembers it for next start. */
    public static void setLanguage(Lang lang) {
        current = lang;
        prefs().put("language", lang.name());
        for (Window w : new ArrayList<>(Window.getWindows())) {
            if (w.getScene() != null) apply(w);
        }
        for (Runnable r : listeners) r.run();
    }

    public static void toggle() { setLanguage(isTamil() ? Lang.EN : Lang.TA); }

    public static void addLanguageListener(Runnable r) { listeners.add(r); }

    /** Translates a single English text (used for messages built in code). */
    public static String tr(String english) {
        if (english == null || current == Lang.EN) return english;
        String t = translate(english);
        return t != null ? t : english;
    }

    public static int dictionarySize() { return TA.size(); }

    // ---------------------------------------------------------------- watching

    private static void watch(Window w) {
        w.sceneProperty().addListener((o, a, scene) -> hook(w, scene));
        hook(w, w.getScene());
        w.showingProperty().addListener((o, a, showing) -> { if (showing) apply(w); });
    }

    private static boolean hasSkipClass(Node node) {
        List<String> classes = node.getStyleClass();
        for (int i = 0, n = classes.size(); i < n; i++) {
            if (SKIP_CLASSES.contains(classes.get(i))) return true;
        }
        return false;
    }

    private static void hook(Window w, Scene scene) {
        if (scene == null || scene.getProperties().containsKey("i18n.hooked")) return;
        scene.getProperties().put("i18n.hooked", Boolean.TRUE);
        final boolean[] scheduled = {false};
        final boolean[] running = {false};
        final long[] lastRunNs = {0L};
        scene.addPostLayoutPulseListener(() -> {
            long now = System.nanoTime();
            if (current == Lang.TA && !running[0] && !scheduled[0] && (now - lastRunNs[0]) >= 250_000_000L) {
                scheduled[0] = true;
                javafx.application.Platform.runLater(() -> {
                    scheduled[0] = false;
                    if (current == Lang.TA && !running[0]) {
                        running[0] = true;
                        lastRunNs[0] = System.nanoTime();
                        try {
                            apply(w);
                        } finally {
                            running[0] = false;
                        }
                    }
                });
            }
        });
    }

    private static void apply(Window w) {
        Scene scene = w.getScene();
        if (scene == null) return;
        if (w instanceof Stage s) {
            String title = s.getTitle();
            if (title != null) {
                String orig = (String) s.getProperties().getOrDefault(ORIGINAL, title);
                if (!title.equals(s.getProperties().get(SHOWN))) orig = title;
                String shown = current == Lang.TA ? Objects.requireNonNullElse(translate(orig), orig) : orig;
                s.getProperties().put(ORIGINAL, orig);
                s.getProperties().put(SHOWN, shown);
                if (!shown.equals(title)) s.setTitle(shown);
            }
        }
        if (scene.getRoot() != null) {
            if (current == Lang.TA) {
                if (!scene.getRoot().getStyleClass().contains("app-lang-tamil")) {
                    scene.getRoot().getStyleClass().add("app-lang-tamil");
                }
            } else {
                scene.getRoot().getStyleClass().remove("app-lang-tamil");
            }
            walk(scene.getRoot());
        }
    }

    private static void walk(Node node) {
        if (node == null || hasSkipClass(node)) return;

        if (node instanceof Labeled l && !l.textProperty().isBound() && !(node instanceof TableColumnHeaderSkipMarker)) {
            translateLabeled(l);
        }
        if (node instanceof TextInputControl t && !(node instanceof PasswordField) && !t.promptTextProperty().isBound()) {
            translatePrompt(t, t.getPromptText(), t::setPromptText);
        }
        if (node instanceof ComboBoxBase<?> cb && !cb.promptTextProperty().isBound()) {
            translatePrompt(cb, cb.getPromptText(), cb::setPromptText);
        }
        if (node instanceof Control c && c.getTooltip() != null) {
            translateTooltip(c.getTooltip());
        }
        if (node instanceof TableView<?> tv) {
            tv.getColumns().forEach(I18n::translateColumn);
            walk(tv.getPlaceholder());
            return; // Do not walk thousands of virtualized TableRow/TableCell nodes
        }
        if (node instanceof TreeTableView<?> tt) {
            tt.getColumns().forEach(I18n::translateColumn);
            return;
        }
        if (node instanceof ListView<?> lv) {
            walk(lv.getPlaceholder());
            return;
        }
        if (node instanceof TabPane tp) {
            for (Tab tab : tp.getTabs()) {
                translateTab(tab);
                walk(tab.getContent());
            }
            return;
        }
        if (node instanceof ScrollPane sp) {
            walk(sp.getContent());
            return;
        }
        if (node instanceof Labeled l && l.getGraphic() != null) {
            walk(l.getGraphic());
        }
        if (node instanceof Parent p) {
            List<Node> children = p.getChildrenUnmodifiable();
            for (int i = 0, n = children.size(); i < n; i++) walk(children.get(i));
        }
    }

    /** Marker interface so nothing is skipped by accident; kept for clarity of the instanceof check. */
    private interface TableColumnHeaderSkipMarker {}

    // ------------------------------------------------------------ translators

    private static void translateLabeled(Labeled l) {
        String text = l.getText();
        if (text == null || text.isBlank()) return;
        Map<Object, Object> props = l.getProperties();
        String orig = text.equals(props.get(SHOWN)) ? (String) props.get(ORIGINAL) : text;
        String shown = current == Lang.TA ? Objects.requireNonNullElse(translate(orig), orig) : orig;
        props.put(ORIGINAL, orig);
        props.put(SHOWN, shown);
        if (!shown.equals(text)) l.setText(shown);
        syncTamilFontClass(l, shown);
    }

    private static void translatePrompt(Node n, String prompt, java.util.function.Consumer<String> setter) {
        if (prompt == null || prompt.isBlank()) return;
        Map<Object, Object> props = n.getProperties();
        String orig = prompt.equals(props.get(SHOWN_PROMPT)) ? (String) props.get(ORIGINAL_PROMPT) : prompt;
        String shown = current == Lang.TA ? Objects.requireNonNullElse(translate(orig), orig) : orig;
        props.put(ORIGINAL_PROMPT, orig);
        props.put(SHOWN_PROMPT, shown);
        if (!shown.equals(prompt)) setter.accept(shown);
        syncTamilFontClass(n, shown);
    }

    private static void syncTamilFontClass(Node node, String text) {
        boolean needsTamil = current == Lang.TA && containsTamil(text);
        if (needsTamil) {
            if (!node.getStyleClass().contains("tamil-text")) {
                node.getStyleClass().add("tamil-text");
                node.getProperties().put(ADDED_TAMIL_FONT, Boolean.TRUE);
            }
        } else if (Boolean.TRUE.equals(node.getProperties().get(ADDED_TAMIL_FONT))) {
            node.getStyleClass().remove("tamil-text");
            node.getProperties().remove(ADDED_TAMIL_FONT);
        }
    }

    private static boolean containsTamil(String s) {
        if (s == null) return false;
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c >= '\u0B80' && c <= '\u0BFF') return true;
        }
        return false;
    }

    private static void translateTooltip(Tooltip tip) {
        if (tip.textProperty().isBound()) return;
        String text = tip.getText();
        if (text == null || text.isBlank()) return;
        Map<Object, Object> props = tip.getProperties();
        String orig = text.equals(props.get(SHOWN)) ? (String) props.get(ORIGINAL) : text;
        String shown = current == Lang.TA ? Objects.requireNonNullElse(translate(orig), orig) : orig;
        props.put(ORIGINAL, orig);
        props.put(SHOWN, shown);
        if (!shown.equals(text)) tip.setText(shown);
    }

    private static void translateColumn(TableColumnBase<?, ?> col) {
        if (!col.textProperty().isBound()) {
            String text = col.getText();
            if (text != null && !text.isBlank()) {
                Map<Object, Object> props = col.getProperties();
                String orig = text.equals(props.get(SHOWN)) ? (String) props.get(ORIGINAL) : text;
                String shown = current == Lang.TA ? Objects.requireNonNullElse(translate(orig), orig) : orig;
                props.put(ORIGINAL, orig);
                props.put(SHOWN, shown);
                if (!shown.equals(text)) col.setText(shown);
            }
        }
        for (Object child : col.getColumns()) translateColumn((TableColumnBase<?, ?>) child);
    }

    private static void translateTab(Tab tab) {
        if (tab.textProperty().isBound()) return;
        String text = tab.getText();
        if (text == null || text.isBlank()) return;
        Map<Object, Object> props = tab.getProperties();
        String orig = text.equals(props.get(SHOWN)) ? (String) props.get(ORIGINAL) : text;
        String shown = current == Lang.TA ? Objects.requireNonNullElse(translate(orig), orig) : orig;
        props.put(ORIGINAL, orig);
        props.put(SHOWN, shown);
        if (!shown.equals(text)) tab.setText(shown);
    }

    // ------------------------------------------------------------- dictionary

    /**
     * Returns the Tamil text, or null if unknown. Tries, in order: exact, ignoring case,
     * without leading icons, number templates ("{n} Products"), "Label: value" and
     * "part | part" pieces.
     */
    static String translate(String text) {
        if (text == null) return null;
        String trimmed = text.strip();
        if (trimmed.isEmpty()) return null;

        String hit = lookup(trimmed);
        if (hit != null) return keepOuterSpaces(text, hit);

        // Leading icons / emoji: "🖨 Last Bill (F9)"
        Matcher lead = LEADING_SYMBOLS.matcher(trimmed);
        if (lead.find() && lead.end() < trimmed.length()) {
            String rest = translate(trimmed.substring(lead.end()));
            if (rest != null) return keepOuterSpaces(text, lead.group(1) + rest.strip());
        }

        // Pieces separated by " | " (status lines)
        if (trimmed.contains("|")) {
            String[] parts = trimmed.split("\\|", -1);
            boolean any = false;
            StringBuilder b = new StringBuilder();
            for (int i = 0; i < parts.length; i++) {
                String p = parts[i];
                String tp = p.isBlank() ? null : translate(p);
                if (tp != null) any = true;
                b.append(tp != null ? tp : p);
                if (i < parts.length - 1) b.append('|');
            }
            if (any) return keepOuterSpaces(text, b.toString().strip());
        }

        // Numbers inside: "37 Products", "Stock: 97", "(3 items)"
        Matcher m = NUMBER.matcher(trimmed);
        List<String> nums = new ArrayList<>();
        StringBuilder tmpl = new StringBuilder();
        int last = 0;
        while (m.find()) {
            tmpl.append(trimmed, last, m.start()).append("{n}");
            nums.add(m.group());
            last = m.end();
        }
        if (!nums.isEmpty()) {
            tmpl.append(trimmed.substring(last));
            String t = lookup(tmpl.toString());
            if (t != null) {
                for (String n : nums) t = t.replaceFirst(Pattern.quote("{n}"), Matcher.quoteReplacement(n));
                return keepOuterSpaces(text, t);
            }
        }

        // "Label: value" — translate the label part only
        int colon = trimmed.indexOf(": ");
        if (colon > 0 && colon < 40) {
            String head = lookup(trimmed.substring(0, colon + 1));
            if (head == null) head = lookup(trimmed.substring(0, colon));
            if (head != null) {
                String tail = trimmed.substring(colon + 2);
                String tailT = translate(tail);
                String h = head.endsWith(":") ? head : head + ":";
                return keepOuterSpaces(text, h + " " + (tailT != null ? tailT : tail));
            }
        }
        return null;
    }

    private static String lookup(String key) {
        String v = TA.get(key);
        if (v == null) v = TA_LOWER.get(normalize(key));
        return v;
    }

    private static String normalize(String s) {
        return s.toLowerCase(Locale.ROOT).replaceAll("\\s+", " ").strip();
    }

    private static String keepOuterSpaces(String original, String translated) {
        int lead = 0;
        while (lead < original.length() && original.charAt(lead) == ' ') lead++;
        int trail = 0;
        while (trail < original.length() - lead && original.charAt(original.length() - 1 - trail) == ' ') trail++;
        return " ".repeat(lead) + translated.strip() + " ".repeat(trail);
    }

    private static void loadDictionary() {
        try (InputStream in = I18n.class.getResourceAsStream("/i18n/ta.tsv")) {
            if (in == null) {
                logger.warn("Tamil dictionary /i18n/ta.tsv not found");
                return;
            }
            BufferedReader r = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8));
            String line;
            while ((line = r.readLine()) != null) {
                if (line.isBlank() || line.startsWith("#")) continue;
                int tab = line.indexOf('\t');
                if (tab <= 0) continue;
                String en = line.substring(0, tab).strip();
                String ta = line.substring(tab + 1).strip();
                if (en.isEmpty() || ta.isEmpty()) continue;
                TA.put(en, ta);
                TA_LOWER.putIfAbsent(normalize(en), ta);
            }
            logger.info("Loaded {} Tamil UI translations", TA.size());
        } catch (Exception e) {
            logger.error("Could not load Tamil dictionary", e);
        }
    }

    private static Preferences prefs() {
        return Preferences.userRoot().node("supermarket-pos");
    }
}
