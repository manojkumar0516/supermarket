package com.cooldrinks.erp.config;

import javafx.scene.image.Image;
import javafx.scene.image.ImageView;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.File;
import java.io.InputStream;

public class AppConfig {
    private static final Logger logger = LoggerFactory.getLogger(AppConfig.class);

    public static final String APP_NAME = "ANNACHI SUPERMARKET POS";
    public static final String APP_SUBTITLE = "RETAIL BILLING & INVENTORY MANAGEMENT";
    public static final String APP_VERSION = "2.0.0";

    // Application Data Directory
    private static final String USER_HOME = System.getProperty("user.home");
    private static final String APPDATA = System.getenv("APPDATA");

    public static String getAppBaseDir() {
        String baseDir;
        if (APPDATA != null && !APPDATA.isEmpty()) {
            baseDir = APPDATA + File.separator + "SupermarketPOS";
        } else {
            baseDir = USER_HOME + File.separator + ".supermarket_pos";
        }
        ensureDir(baseDir);
        return baseDir;
    }

    public static String getDbDirectory() {
        String dir = getAppBaseDir() + File.separator + "database";
        ensureDir(dir);
        return dir;
    }

    public static String getDbPath() {
        return getDbDirectory() + File.separator + "supermarket_pos.db";
    }

    public static String getBackupDirectory() {
        String dir = getAppBaseDir() + File.separator + "backups";
        ensureDir(dir);
        return dir;
    }

    public static String getExportDirectory() {
        String dir = getAppBaseDir() + File.separator + "exports";
        ensureDir(dir);
        return dir;
    }

    public static String getReportsDirectory() {
        String dir = getAppBaseDir() + File.separator + "reports";
        ensureDir(dir);
        return dir;
    }

    public static String getLogDirectory() {
        String dir = getAppBaseDir() + File.separator + "logs";
        ensureDir(dir);
        return dir;
    }

    public static String getImagesDirectory() {
        String dir = getAppBaseDir() + File.separator + "images";
        ensureDir(dir);
        return dir;
    }

    public static Image loadLogoImage(String customLogoPath) {
        if (customLogoPath != null && !customLogoPath.trim().isEmpty()) {
            try {
                File f = new File(customLogoPath.trim());
                if (f.exists()) {
                    Image img = new Image(f.toURI().toString());
                    if (!img.isError()) return img;
                }
            } catch (Exception ignored) {}
        }
        try (InputStream is = AppConfig.class.getResourceAsStream("/images/annachi_logo.png")) {
            if (is != null) {
                Image img = new Image(is);
                if (!img.isError()) return img;
            }
        } catch (Exception ignored) {}
        return null;
    }

    public static ImageView createLogoView(String customLogoPath, double maxW, double maxH) {
        Image img = loadLogoImage(customLogoPath);
        if (img == null) return null;
        ImageView iv = new ImageView(img);
        iv.setFitWidth(maxW);
        iv.setFitHeight(maxH);
        iv.setPreserveRatio(true);
        iv.setSmooth(true);
        return iv;
    }

    /** Loads the outlined monochrome logo for thermal/PDF bills (falls back to the color logo if missing). */
    public static Image loadBillLogoImage(String customLogoPath) {
        if (customLogoPath != null && !customLogoPath.trim().isEmpty()) {
            try {
                File f = new File(customLogoPath.trim());
                if (f.exists()) {
                    Image img = new Image(f.toURI().toString());
                    if (!img.isError()) return img;
                }
            } catch (Exception ignored) {}
        }
        try (InputStream is = AppConfig.class.getResourceAsStream("/images/annachi_logo_outline.png")) {
            if (is != null) {
                Image img = new Image(is);
                if (!img.isError()) return img;
            }
        } catch (Exception ignored) {}
        return loadLogoImage(null);
    }

    public static ImageView createBillLogoView(String customLogoPath, double maxW, double maxH) {
        Image img = loadBillLogoImage(customLogoPath);
        if (img == null) return null;
        ImageView iv = new ImageView(img);
        iv.setFitWidth(maxW);
        iv.setFitHeight(maxH);
        iv.setPreserveRatio(true);
        iv.setSmooth(true);
        return iv;
    }

    private static void ensureDir(String path) {
        File dir = new File(path);
        if (!dir.exists()) {
            boolean created = dir.mkdirs();
            if (created) {
                logger.info("Created directory: {}", path);
            }
        }
    }
}
