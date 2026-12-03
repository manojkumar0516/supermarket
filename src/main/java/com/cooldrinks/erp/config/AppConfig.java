package com.cooldrinks.erp.config;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.File;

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
