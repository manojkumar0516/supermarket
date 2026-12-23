package com.cooldrinks.erp.ui.components;

import com.cooldrinks.erp.ui.IconFactory;
import com.cooldrinks.erp.ui.design.DesignTokens;
import javafx.animation.PauseTransition;
import javafx.application.Platform;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.control.Label;
import javafx.scene.layout.HBox;
import javafx.scene.layout.StackPane;
import javafx.util.Duration;

/**
 * Non-blocking toast notification overlay anchored inside MainLayout's workspace stack.
 */
public final class Notification {
    public enum Type { SUCCESS, INFO, WARNING, ERROR }

    private static StackPane hostPane;

    private Notification() {}

    public static void attachHost(StackPane host) {
        hostPane = host;
    }

    public static void show(Type type, String message) {
        if (hostPane == null || message == null || message.isBlank()) return;
        Platform.runLater(() -> {
            String iconName = switch (type) {
                case SUCCESS -> "check";
                case WARNING, ERROR -> "alert";
                case INFO -> "info";
            };
            String iconColor = switch (type) {
                case SUCCESS -> "#4ADE80";
                case WARNING -> "#FBBF24";
                case ERROR -> "#F87171";
                case INFO -> "#60A5FA";
            };

            HBox toast = new HBox(10);
            toast.setAlignment(Pos.CENTER_LEFT);
            toast.getStyleClass().addAll("toast-box", "no-translate");
            toast.setMaxWidth(440);
            toast.setMaxHeight(HBox.USE_PREF_SIZE);

            Label lbl = new Label(message);
            lbl.getStyleClass().add("toast-text");
            lbl.setWrapText(true);
            toast.getChildren().addAll(IconFactory.createIcon(iconName, iconColor, 0.78), lbl);

            StackPane.setAlignment(toast, Pos.BOTTOM_RIGHT);
            StackPane.setMargin(toast, new Insets(0, 20, 20, 0));
            hostPane.getChildren().add(toast);

            PauseTransition hide = new PauseTransition(Duration.seconds(type == Type.ERROR ? 4.5 : 3.0));
            hide.setOnFinished(e -> hostPane.getChildren().remove(toast));
            hide.play();
        });
    }

    public static void success(String msg) { show(Type.SUCCESS, msg); }
    public static void info(String msg) { show(Type.INFO, msg); }
    public static void warning(String msg) { show(Type.WARNING, msg); }
    public static void error(String msg) { show(Type.ERROR, msg); }
}
