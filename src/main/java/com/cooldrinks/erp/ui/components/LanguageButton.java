package com.cooldrinks.erp.ui.components;

import com.cooldrinks.erp.i18n.I18n;
import javafx.scene.control.Button;
import javafx.scene.control.Tooltip;

/** "தமிழ்" / "English" switch shown on the login screen and in the top bar. */
public final class LanguageButton {
    private LanguageButton() {}

    public static Button create() {
        Button b = new Button();
        b.getStyleClass().addAll("btn-language", "no-translate", "tamil-text");
        b.setTooltip(new Tooltip("Change language / மொழி மாற்று"));
        Runnable refresh = () -> b.setText(I18n.isTamil() ? "English" : "தமிழ்");
        refresh.run();
        b.setOnAction(e -> {
            I18n.toggle();
            refresh.run();
        });
        I18n.addLanguageListener(refresh);
        return b;
    }
}
