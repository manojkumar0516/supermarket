package com.cooldrinks.erp;

import com.cooldrinks.erp.database.DatabaseInitializer;
import com.cooldrinks.erp.ui.views.LoginView;
import javafx.application.Application;
import javafx.stage.Stage;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class MainApp extends Application {
    private static final Logger logger = LoggerFactory.getLogger(MainApp.class);

    @Override
    public void start(Stage primaryStage) {
        try {
            logger.info("Starting COOLDRINKS ERP application...");

            // Step 1: Load bundled static Tamil fonts so English & Tamil render cleanly on both macOS and Windows
            for (String fontPath : new String[]{"/fonts/NotoSansTamil-Regular.ttf", "/fonts/NotoSansTamil-Bold.ttf"}) {
                try (var fontStream = MainApp.class.getResourceAsStream(fontPath)) {
                    if (fontStream != null) {
                        javafx.scene.text.Font.loadFont(fontStream, 13);
                    }
                } catch (Exception ignored) {}
            }

            // Step 2: Initialize local SQLite Database and schema tables
            DatabaseInitializer.initialize();

            // Step 2: English / Tamil switch, AtlantaFX Enterprise Blue theme & UI helpers
            com.cooldrinks.erp.ui.design.ThemeManager.installBaseTheme();
            com.cooldrinks.erp.i18n.I18n.install();
            com.cooldrinks.erp.ui.TextSize.install();
            com.cooldrinks.erp.ui.SelectAllOnFocus.install();

            javafx.scene.image.Image appIcon = com.cooldrinks.erp.config.AppConfig.loadLogoImage(null);
            if (appIcon != null) primaryStage.getIcons().add(appIcon);

            // Step 3: Open Login View
            LoginView loginView = new LoginView(primaryStage);
            loginView.show();

        } catch (Exception e) {
            logger.error("Fatal error during application launch", e);
        }
    }

    public static void main(String[] args) {
        launch(args);
    }
}
