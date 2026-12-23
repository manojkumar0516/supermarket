package com.cooldrinks.erp.ui.components;

import com.cooldrinks.erp.ui.IconFactory;
import com.cooldrinks.erp.ui.design.DesignTokens;
import javafx.animation.PauseTransition;
import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.TextField;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.util.Duration;

import java.util.function.Consumer;

/**
 * Debounced search input with embedded search icon and clear button.
 */
public class SearchInput extends HBox {
    private final TextField field = new TextField();
    private final Button clearBtn = new Button();
    private final PauseTransition debounce;

    public SearchInput(String prompt, Consumer<String> onSearch) {
        setAlignment(Pos.CENTER_LEFT);
        setSpacing(6);
        getStyleClass().add("search-input-box");

        var icon = IconFactory.createIcon("search", DesignTokens.TEXT_MUTED, 0.72);
        field.setPromptText(prompt);
        field.getStyleClass().add("search-input-field");
        HBox.setHgrow(field, Priority.ALWAYS);

        clearBtn.setGraphic(IconFactory.createIcon("close", DesignTokens.TEXT_MUTED, 0.62));
        clearBtn.getStyleClass().add("btn-action-icon");
        clearBtn.setVisible(false);
        clearBtn.setManaged(false);
        clearBtn.setOnAction(e -> {
            field.clear();
            field.requestFocus();
        });

        debounce = new PauseTransition(Duration.millis(180));
        debounce.setOnFinished(e -> {
            if (onSearch != null) onSearch.accept(getText());
        });

        field.textProperty().addListener((obs, oldV, newV) -> {
            boolean has = newV != null && !newV.isEmpty();
            clearBtn.setVisible(has);
            clearBtn.setManaged(has);
            debounce.playFromStart();
        });

        getChildren().addAll(icon, field, clearBtn);
    }

    public TextField getField() { return field; }
    public String getText() { return field.getText() == null ? "" : field.getText().trim(); }
    public void setText(String text) { field.setText(text); }
    public void clear() { field.clear(); }
}
