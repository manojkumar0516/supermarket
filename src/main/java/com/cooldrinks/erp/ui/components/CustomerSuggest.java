package com.cooldrinks.erp.ui.components;

import com.cooldrinks.erp.model.Customer;
import javafx.geometry.Bounds;
import javafx.scene.control.ListCell;
import javafx.scene.control.ListView;
import javafx.scene.control.TextField;
import javafx.scene.input.KeyEvent;
import javafx.scene.input.MouseButton;
import javafx.stage.Popup;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.Consumer;
import java.util.function.Supplier;

/**
 * Drop-down of matching customers under a text box (mobile or name).
 * Arrow keys move, Enter / click picks, Esc closes. Walk-in and customers without a mobile are not listed.
 */
public class CustomerSuggest {
    public enum Mode { MOBILE, NAME }

    private static final int MAX = 12;

    private final TextField field;
    private final Mode mode;
    private final Supplier<List<Customer>> loader;
    private final Consumer<Customer> onPick;
    private final Popup popup = new Popup();
    private final ListView<Customer> list = new ListView<>();
    private List<Customer> cache = null;
    private boolean suppress = false;

    public CustomerSuggest(TextField field, Mode mode, Supplier<List<Customer>> loader, Consumer<Customer> onPick) {
        this.field = field;
        this.mode = mode;
        this.loader = loader;
        this.onPick = onPick;

        list.getStyleClass().add("suggestion-list");
        list.setFocusTraversable(false);
        list.setPrefHeight(260);
        list.setCellFactory(lv -> new ListCell<>() {
            @Override
            protected void updateItem(Customer c, boolean empty) {
                super.updateItem(c, empty);
                if (empty || c == null) { setText(null); return; }
                setText(c.getName() + "   ·   " + c.getMobile() + "   ·   ⭐ " + c.getLoyaltyPoints() + " pts");
            }
        });
        list.getStyleClass().add("no-translate");
        popup.getContent().add(list);
        popup.setAutoHide(true);

        field.textProperty().addListener((obs, o, n) -> {
            if (suppress || !field.isFocused()) return;
            show(n);
        });
        field.focusedProperty().addListener((obs, o, focused) -> {
            if (focused) cache = null; else popup.hide();
        });
        field.addEventFilter(KeyEvent.KEY_PRESSED, this::onKey);
        list.setOnMouseClicked(e -> {
            if (e.getButton() == MouseButton.PRIMARY) pick(list.getSelectionModel().getSelectedItem());
        });
    }

    /** Sets the field text without opening the drop-down. */
    public void setTextQuietly(String text) {
        suppress = true;
        field.setText(text);
        suppress = false;
        popup.hide();
    }

    public void hide() { popup.hide(); }

    private void show(String text) {
        String q = text == null ? "" : text.trim().toLowerCase(Locale.ROOT);
        int minLen = mode == Mode.MOBILE ? 3 : 2;
        if (q.length() < minLen) { popup.hide(); return; }
        if (cache == null) cache = loader.get();

        List<Customer> starts = new ArrayList<>();
        List<Customer> contains = new ArrayList<>();
        for (Customer c : cache) {
            if (c.getMobile() == null || c.getMobile().isBlank()) continue;
            if ("WALK-IN".equalsIgnoreCase(c.getCode()) || "9999999999".equals(c.getMobile())) continue;
            String v = mode == Mode.MOBILE ? c.getMobile() : (c.getName() == null ? "" : c.getName().toLowerCase(Locale.ROOT));
            if (mode == Mode.MOBILE && v.equals(q)) { popup.hide(); return; } // exact number typed: nothing to suggest
            if (v.startsWith(q)) starts.add(c);
            else if (v.contains(q)) contains.add(c);
        }
        starts.addAll(contains);
        if (starts.isEmpty()) { popup.hide(); return; }
        list.getItems().setAll(starts.subList(0, Math.min(MAX, starts.size())));
        list.getSelectionModel().select(0);
        list.scrollTo(0);
        list.setPrefHeight(Math.min(260, list.getItems().size() * 30 + 6));
        if (!popup.isShowing() && field.getScene() != null && field.getScene().getWindow() != null) {
            Bounds b = field.localToScreen(field.getBoundsInLocal());
            if (b != null) {
                list.setPrefWidth(Math.max(b.getWidth(), 340));
                popup.show(field, b.getMinX(), b.getMaxY() + 2);
            }
        }
    }

    private void onKey(KeyEvent e) {
        if (!popup.isShowing()) return;
        switch (e.getCode()) {
            case DOWN -> { list.getSelectionModel().selectNext(); list.scrollTo(list.getSelectionModel().getSelectedIndex()); e.consume(); }
            case UP -> { list.getSelectionModel().selectPrevious(); list.scrollTo(list.getSelectionModel().getSelectedIndex()); e.consume(); }
            case ENTER -> { pick(list.getSelectionModel().getSelectedItem()); e.consume(); }
            case ESCAPE -> { popup.hide(); e.consume(); }
            default -> { }
        }
    }

    private void pick(Customer c) {
        popup.hide();
        if (c != null && onPick != null) onPick.accept(c);
    }
}
