package com.cooldrinks.erp.ui.components;

import com.cooldrinks.erp.ui.TextSize;
import javafx.scene.control.Button;
import javafx.scene.control.Tooltip;

/** Top-bar button that cycles text size: A (Normal) -> A+ (Large) -> A++ (Extra Large). */
public final class TextSizeButton {
    private TextSizeButton() {}

    public static Button create() {
        Button b = new Button();
        b.getStyleClass().addAll("btn-language", "btn-text-size", "no-translate", TextSize.SKIP_CLASS);
        Runnable refresh = () -> {
            b.setText(TextSize.get().badge);
            b.setTooltip(new Tooltip("Text size: " + TextSize.get().label + " (click to change)"));
        };
        refresh.run();
        b.setOnAction(e -> TextSize.set(TextSize.get().next()));
        TextSize.addListener(refresh);
        return b;
    }
}
