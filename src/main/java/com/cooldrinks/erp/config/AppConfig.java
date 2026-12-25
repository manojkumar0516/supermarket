package com.cooldrinks.erp.config;

import javafx.scene.image.Image;
import javafx.scene.image.ImageView;
import javafx.stage.Stage;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.awt.Taskbar;
import java.awt.image.BufferedImage;
import java.io.File;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import javax.imageio.ImageIO;

public class AppConfig {
    private static final Logger logger = LoggerFactory.getLogger(AppConfig.class);

    public static final String APP_NAME = "ANNACHI SUPERMARKET POS";
    public static final String APP_SUBTITLE = "RETAIL BILLING & INVENTORY MANAGEMENT";
    public static final String APP_VERSION = "2.1.3";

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

    private static List<Image> cachedAppIcons;
    private static boolean dockIconInstalled = false;

    /** Applies crisp multi-size Annachi Supermarket logo icons to any JavaFX window/stage. */
    public static void applyAppIcons(Stage stage) {
        if (stage == null) return;
        List<Image> icons = getAppIcons();
        if (!icons.isEmpty() && stage.getIcons().isEmpty()) {
            stage.getIcons().addAll(icons);
        }
    }

    /** Installs the Annachi logo onto the OS Dock / Taskbar (macOS Dock & supported desktops). */
    public static void installTaskbarDockIcon() {
        if (dockIconInstalled) return;
        dockIconInstalled = true;
        try {
            if (!Taskbar.isTaskbarSupported()) return;
            Taskbar taskbar = Taskbar.getTaskbar();
            if (!taskbar.isSupported(Taskbar.Feature.ICON_IMAGE)) return;
            for (String res : new String[]{"/images/icons/annachi_256.png", "/images/annachi_logo.png"}) {
                try (InputStream is = AppConfig.class.getResourceAsStream(res)) {
                    if (is != null) {
                        BufferedImage img = ImageIO.read(is);
                        if (img != null) {
                            taskbar.setIconImage(img);
                            return;
                        }
                    }
                }
            }
        } catch (Throwable ignored) {
            // Headless or unsupported desktop environment
        }
    }

    private static synchronized List<Image> getAppIcons() {
        if (cachedAppIcons != null) return cachedAppIcons;
        List<Image> list = new ArrayList<>();
        for (int size : new int[]{16, 32, 48, 64, 128, 256}) {
            try (InputStream is = AppConfig.class.getResourceAsStream("/images/icons/annachi_" + size + ".png")) {
                if (is != null) {
                    Image img = new Image(is);
                    if (!img.isError()) list.add(img);
                }
            } catch (Exception ignored) {}
        }
        if (list.isEmpty()) {
            Image fallback = loadLogoImage(null);
            if (fallback != null) list.add(fallback);
        }
        cachedAppIcons = Collections.unmodifiableList(list);
        return cachedAppIcons;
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
