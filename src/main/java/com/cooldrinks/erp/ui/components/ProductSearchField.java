package com.cooldrinks.erp.ui.components;

import com.cooldrinks.erp.model.Product;
import com.cooldrinks.erp.repository.ProductRepository;
import javafx.beans.property.ObjectProperty;
import javafx.beans.property.SimpleObjectProperty;
import javafx.geometry.Bounds;
import javafx.scene.control.ListView;
import javafx.scene.control.TextField;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.input.MouseButton;
import javafx.stage.Popup;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.Supplier;

/**
 * Text box that shows a drop-down of matching products while the user types.
 * Matches code, barcode, English name, Tamil name, brand and search tags.
 * Arrow keys move, Enter / click picks, Esc closes.
 */
public class ProductSearchField extends TextField {
    private static final int MAX_SUGGESTIONS = 30;

    private final Supplier<List<Product>> loader;
    private List<Product> cache = new ArrayList<>();
    private final Popup popup = new Popup();
    private final ListView<Product> list = new ListView<>();
    private final ObjectProperty<Product> selected = new SimpleObjectProperty<>();
    private Consumer<Product> onProductSelected;
    private boolean suppress = false;

    public ProductSearchField() {
        this(() -> new ProductRepository().findAll());
    }

    public ProductSearchField(Supplier<List<Product>> loader) {
        this.loader = loader;
        getStyleClass().add("product-search-field");
        setPromptText("Type code, name, Tamil name or tag...");

        list.getStyleClass().add("suggestion-list");
        list.setCellFactory(lv -> new ProductCell(false));
        list.setPrefHeight(320);
        list.setFocusTraversable(false);
        popup.getContent().add(list);
        popup.setAutoHide(true);

        textProperty().addListener((obs, o, n) -> {
            if (suppress) return;
            selected.set(null);
            showSuggestions(n);
        });
        focusedProperty().addListener((obs, o, focused) -> {
            if (focused) {
                refresh();
            } else {
                popup.hide();
            }
        });
        addEventFilter(KeyEvent.KEY_PRESSED, this::onKey);
        list.setOnMouseClicked(e -> {
            if (e.getButton() == MouseButton.PRIMARY) {
                pick(list.getSelectionModel().getSelectedItem());
            }
        });
    }

    /** Reloads products from the database (call after products are added or edited). */
    public void refresh() {
        cache = loader.get();
    }

    public ObjectProperty<Product> selectedProductProperty() { return selected; }
    public Product getSelectedProduct() { return selected.get(); }

    public void setSelectedProduct(Product p) {
        selected.set(p);
        suppress = true;
        setText(p == null ? "" : displayText(p));
        suppress = false;
        popup.hide();
    }

    public void setOnProductSelected(Consumer<Product> handler) { this.onProductSelected = handler; }

    public void clearSelection() { setSelectedProduct(null); }

    public static String displayText(Product p) {
        String s = "[" + p.getCode() + "] " + p.getName();
        if (p.getNameTamil() != null && !p.getNameTamil().isBlank()) s += " / " + p.getNameTamil();
        return s;
    }

    private void showSuggestions(String text) {
        if (text == null || text.isBlank()) {
            popup.hide();
            return;
        }
        if (cache.isEmpty()) refresh();
        List<Product> matches = ProductRepository.rank(cache, text, MAX_SUGGESTIONS);
        if (matches.isEmpty()) {
            popup.hide();
            return;
        }
        list.getItems().setAll(matches);
        list.getSelectionModel().select(0);
        list.scrollTo(0);
        if (!popup.isShowing() && getScene() != null && getScene().getWindow() != null) {
            Bounds b = localToScreen(getBoundsInLocal());
            if (b != null) {
                list.setPrefWidth(Math.max(b.getWidth(), 520));
                popup.show(this, b.getMinX(), b.getMaxY() + 2);
            }
        }
    }

    private void onKey(KeyEvent e) {
        if (!popup.isShowing()) {
            if (e.getCode() == KeyCode.DOWN) {
                showSuggestions(getText());
                e.consume();
            }
            return;
        }
        switch (e.getCode()) {
            case DOWN -> { list.getSelectionModel().selectNext(); list.scrollTo(list.getSelectionModel().getSelectedIndex()); e.consume(); }
            case UP -> { list.getSelectionModel().selectPrevious(); list.scrollTo(list.getSelectionModel().getSelectedIndex()); e.consume(); }
            case ENTER, TAB -> {
                Product p = exactMatch(getText());
                pick(p != null ? p : list.getSelectionModel().getSelectedItem());
                e.consume();
            }
            case ESCAPE -> { popup.hide(); e.consume(); }
            default -> { }
        }
    }

    private Product exactMatch(String text) {
        if (text == null) return null;
        String t = text.trim();
        for (Product p : cache) {
            if (t.equalsIgnoreCase(p.getCode()) || t.equals(p.getBarcode())) return p;
        }
        return null;
    }

    private void pick(Product p) {
        if (p == null) return;
        setSelectedProduct(p);
        if (onProductSelected != null) onProductSelected.accept(p);
    }
}
