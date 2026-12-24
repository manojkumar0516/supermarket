package com.cooldrinks.erp.ui.design;

import atlantafx.base.theme.PrimerLight;
import javafx.application.Application;
import javafx.scene.Scene;

/**
 * Installs AtlantaFX Primer Light as the base user-agent stylesheet and applies
 * the centralized Enterprise Blue modular light theme to any Scene.
 */
public final class ThemeManager {
    private static volatile boolean baseApplied = false;

    private ThemeManager() {}

    public static synchronized void installBaseTheme() {
        if (baseApplied) return;
        for (String fontPath : new String[]{"/fonts/NotoSansTamil-Regular.ttf", "/fonts/NotoSansTamil-Bold.ttf"}) {
            try (var fontStream = ThemeManager.class.getResourceAsStream(fontPath)) {
                if (fontStream != null) {
                    javafx.scene.text.Font.loadFont(fontStream, 13);
                }
            } catch (Exception ignored) {}
        }
        Application.setUserAgentStylesheet(new PrimerLight().getUserAgentStylesheet());
        baseApplied = true;
    }

    public static void apply(Scene scene) {
        if (scene == null) return;
        installBaseTheme();
        addStylesheetIfMissing(scene, "/css/themes/light.css");
    }

    /** Applies both the legacy stylesheet (for unmigrated views) and the new modular Enterprise Blue theme. */
    public static void applyWithLegacyFallback(Scene scene) {
        if (scene == null) return;
        installBaseTheme();
        addStylesheetIfMissing(scene, "/css/styles.css");
        addStylesheetIfMissing(scene, "/css/themes/light.css");
    }

    private static void addStylesheetIfMissing(Scene scene, String resourcePath) {
        try {
            var url = ThemeManager.class.getResource(resourcePath);
            if (url != null) {
                String external = url.toExternalForm();
                if (!scene.getStylesheets().contains(external)) {
                    scene.getStylesheets().add(external);
                }
            }
        } catch (Exception ignored) {}
    }
}
