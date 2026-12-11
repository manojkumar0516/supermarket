package com.cooldrinks.erp.service;

import com.cooldrinks.erp.config.AppConfig;
import com.cooldrinks.erp.database.DatabaseManager;
import com.cooldrinks.erp.repository.AuditLogRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.sql.Connection;
import java.sql.Statement;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;

public class BackupService {
    private static final Logger logger = LoggerFactory.getLogger(BackupService.class);

    public static File createBackup(String customTargetDir) throws IOException {
        String backupFolder = (customTargetDir != null && !customTargetDir.trim().isEmpty())
                ? customTargetDir
                : AppConfig.getBackupDirectory();

        File targetDir = new File(backupFolder);
        if (!targetDir.exists()) {
            targetDir.mkdirs();
        }

        String timestamp = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyy_MM_dd_HH_mm_ss"));
        String backupFileName = "cooldrinks_backup_" + timestamp + ".db";
        File backupFile = new File(targetDir, backupFileName);

        File currentDb = new File(AppConfig.getDbPath());
        if (!currentDb.exists()) {
            throw new IOException("Source database file does not exist: " + AppConfig.getDbPath());
        }

        // Perform SQLite VACUUM INTO for thread-safe live database copy
        try (Connection conn = DatabaseManager.getConnection();
             Statement stmt = conn.createStatement()) {
            String sql = "VACUUM INTO '" + backupFile.getAbsolutePath().replace("\\", "/") + "';";
            stmt.execute(sql);
            logger.info("Created online SQLite database backup at: {}", backupFile.getAbsolutePath());
        } catch (Exception e) {
            logger.warn("Online VACUUM INTO failed, falling back to direct file copy", e);
            Files.copy(currentDb.toPath(), backupFile.toPath(), StandardCopyOption.REPLACE_EXISTING);
        }

        String username = AuthenticationService.getCurrentUser() != null ? AuthenticationService.getCurrentUser().getUsername() : "SYSTEM";
        AuditLogRepository.log(username, "BACKUP", "DATABASE", "Created backup file: " + backupFile.getName());

        return backupFile;
    }

    /** Creates a full backup .zip containing the live SQLite database, all product images, and shop logo. */
    public static File createFullBackup(String customTargetDir) throws IOException {
        String backupFolder = (customTargetDir != null && !customTargetDir.trim().isEmpty())
                ? customTargetDir
                : AppConfig.getBackupDirectory();
        File targetDir = new File(backupFolder);
        if (!targetDir.exists()) targetDir.mkdirs();

        String timestamp = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyy_MM_dd_HH_mm_ss"));
        File zipFile = new File(targetDir, "anachi_backup_" + timestamp + ".zip");
        return exportPortableBundle(zipFile);
    }

    public static boolean isValidSqliteFile(File file) {
        if (file == null || !file.exists() || !file.isFile() || file.length() < 100) return false;
        byte[] header = new byte[16];
        try (var fis = new java.io.FileInputStream(file)) {
            int read = fis.read(header);
            if (read < 16) return false;
            String magic = new String(header, java.nio.charset.StandardCharsets.US_ASCII);
            return magic.startsWith("SQLite format 3");
        } catch (Exception e) {
            return false;
        }
    }

    public static boolean restoreBackup(File backupFile) {
        if (!isValidSqliteFile(backupFile)) {
            logger.error("Restore failed: Invalid or missing SQLite database file: {}", backupFile);
            return false;
        }

        try {
            // First create safety snapshot of current database
            createBackup(AppConfig.getBackupDirectory() + File.separator + "pre_restore_snapshots");

            try (Connection conn = DatabaseManager.getConnection();
                 Statement st = conn.createStatement()) {
                st.execute("PRAGMA wal_checkpoint(TRUNCATE);");
            } catch (Exception ignored) {}

            File currentDb = new File(AppConfig.getDbPath());
            new File(currentDb.getAbsolutePath() + "-wal").delete();
            new File(currentDb.getAbsolutePath() + "-shm").delete();
            Files.copy(backupFile.toPath(), currentDb.toPath(), StandardCopyOption.REPLACE_EXISTING);

            com.cooldrinks.erp.database.DatabaseInitializer.initialize();

            String username = AuthenticationService.getCurrentUser() != null ? AuthenticationService.getCurrentUser().getUsername() : "SYSTEM";
            AuditLogRepository.log(username, "RESTORE", "DATABASE", "Restored database from file: " + backupFile.getName());

            logger.info("Successfully restored database from: {}", backupFile.getAbsolutePath());
            return true;
        } catch (Exception e) {
            logger.error("Error restoring database from: {}", backupFile.getAbsolutePath(), e);
            return false;
        }
    }

    /**
     * Exports a single portable .zip containing the live SQLite database, all product images,
     * and the shop logo so the entire store can be moved cleanly to another Mac or Windows PC.
     */
    public static File exportPortableBundle(File destZip) throws IOException {
        if (destZip == null) throw new IOException("Destination file is required.");
        if (destZip.getParentFile() != null && !destZip.getParentFile().exists()) {
            destZip.getParentFile().mkdirs();
        }

        File tempDb = Files.createTempFile("portable_pos_", ".db").toFile();
        try {
            try (Connection conn = DatabaseManager.getConnection();
                 Statement stmt = conn.createStatement()) {
                stmt.execute("VACUUM INTO '" + tempDb.getAbsolutePath().replace("\\", "/") + "';");
            } catch (Exception e) {
                File currentDb = new File(AppConfig.getDbPath());
                if (!currentDb.exists()) throw new IOException("Source database not found.");
                Files.copy(currentDb.toPath(), tempDb.toPath(), StandardCopyOption.REPLACE_EXISTING);
            }

            try (var zos = new java.util.zip.ZipOutputStream(new java.io.FileOutputStream(destZip))) {
                // 1. Database
                addFileToZip(zos, tempDb, "database/supermarket_pos.db");

                // 2. Product images directory + any referenced product image files
                java.util.Set<String> addedImages = new java.util.HashSet<>();
                File imgDir = new File(AppConfig.getImagesDirectory());
                if (imgDir.exists() && imgDir.isDirectory()) {
                    File[] files = imgDir.listFiles();
                    if (files != null) {
                        for (File f : files) {
                            if (f.isFile() && addedImages.add(f.getName())) {
                                addFileToZip(zos, f, "images/" + f.getName());
                            }
                        }
                    }
                }
                try (Connection conn = DatabaseManager.getConnection();
                     Statement st = conn.createStatement();
                     var rs = st.executeQuery("SELECT image_path FROM products WHERE image_path IS NOT NULL AND TRIM(image_path) != '';")) {
                    while (rs.next()) {
                        String ip = rs.getString(1);
                        if (ip == null || ip.isBlank()) continue;
                        File imgFile = new File(ip.trim());
                        if (imgFile.exists() && imgFile.isFile() && addedImages.add(imgFile.getName())) {
                            addFileToZip(zos, imgFile, "images/" + imgFile.getName());
                        }
                    }
                } catch (Exception ignored) {}

                // 3. Shop logo if present outside images dir
                try (Connection conn = DatabaseManager.getConnection();
                     Statement st = conn.createStatement();
                     var rs = st.executeQuery("SELECT logo_path FROM company_settings LIMIT 1;")) {
                    if (rs.next()) {
                        String lp = rs.getString("logo_path");
                        if (lp != null && !lp.isBlank()) {
                            File logoFile = new File(lp.trim());
                            if (logoFile.exists() && logoFile.isFile()) {
                                addFileToZip(zos, logoFile, "logo/" + logoFile.getName());
                            }
                        }
                    }
                } catch (Exception ignored) {}
            }

            String username = AuthenticationService.getCurrentUser() != null ? AuthenticationService.getCurrentUser().getUsername() : "SYSTEM";
            AuditLogRepository.log(username, "EXPORT", "PORTABLE_ZIP", "Exported portable bundle: " + destZip.getName());
            return destZip;
        } finally {
            tempDb.delete();
        }
    }

    /**
     * Imports a portable .zip exported from another computer: restores the database,
     * extracts product images and shop logo, and remaps stored file paths to this computer.
     */
    public static boolean importPortableBundle(File zipFile) {
        if (zipFile == null || !zipFile.exists()) return false;
        try {
            // Safety snapshot first
            try {
                createBackup(AppConfig.getBackupDirectory() + File.separator + "pre_restore_snapshots");
            } catch (Exception ignored) {}

            File imgDir = new File(AppConfig.getImagesDirectory());
            if (!imgDir.exists()) imgDir.mkdirs();
            File logoDir = new File(AppConfig.getAppBaseDir() + File.separator + "logo");
            if (!logoDir.exists()) logoDir.mkdirs();

            File extractedDb = Files.createTempFile("import_pos_", ".db").toFile();
            boolean hasDb = false;
            String importedLogoPath = null;

            try (var zis = new java.util.zip.ZipInputStream(new java.io.FileInputStream(zipFile))) {
                java.util.zip.ZipEntry entry;
                while ((entry = zis.getNextEntry()) != null) {
                    if (entry.isDirectory()) continue;
                    String name = entry.getName().replace("\\", "/");
                    if (name.equals("database/supermarket_pos.db") || (!hasDb && name.toLowerCase().endsWith(".db"))) {
                        Files.copy(zis, extractedDb.toPath(), StandardCopyOption.REPLACE_EXISTING);
                        hasDb = true;
                    } else if (name.startsWith("images/")) {
                        String fileName = new File(name).getName();
                        if (!fileName.isBlank()) {
                            File out = new File(imgDir, fileName);
                            Files.copy(zis, out.toPath(), StandardCopyOption.REPLACE_EXISTING);
                        }
                    } else if (name.startsWith("logo/")) {
                        String fileName = new File(name).getName();
                        if (!fileName.isBlank()) {
                            File out = new File(logoDir, fileName);
                            Files.copy(zis, out.toPath(), StandardCopyOption.REPLACE_EXISTING);
                            importedLogoPath = out.getAbsolutePath();
                        }
                    }
                    zis.closeEntry();
                }
            }

            if (!hasDb || !isValidSqliteFile(extractedDb)) {
                extractedDb.delete();
                return false;
            }

            // Checkpoint WAL, replace DB and clear any stale WAL/SHM sidecar files
            try (Connection conn = DatabaseManager.getConnection();
                 Statement st = conn.createStatement()) {
                st.execute("PRAGMA wal_checkpoint(TRUNCATE);");
            } catch (Exception ignored) {}

            File currentDb = new File(AppConfig.getDbPath());
            new File(currentDb.getAbsolutePath() + "-wal").delete();
            new File(currentDb.getAbsolutePath() + "-shm").delete();
            Files.copy(extractedDb.toPath(), currentDb.toPath(), StandardCopyOption.REPLACE_EXISTING);
            extractedDb.delete();

            // Ensure any older backup schema is upgraded cleanly
            com.cooldrinks.erp.database.DatabaseInitializer.initialize();

            // Remap product image paths and shop logo path to this computer's directories
            try (Connection conn = DatabaseManager.getConnection()) {
                try (Statement st = conn.createStatement();
                     var rs = st.executeQuery("SELECT id, image_path FROM products WHERE image_path IS NOT NULL AND image_path != '';");
                     var upd = conn.prepareStatement("UPDATE products SET image_path = ? WHERE id = ?;")) {
                    while (rs.next()) {
                        String oldPath = rs.getString("image_path");
                        String fname = new File(oldPath.replace("\\", "/")).getName();
                        File localImg = new File(imgDir, fname);
                        if (localImg.exists()) {
                            upd.setString(1, localImg.getAbsolutePath());
                            upd.setInt(2, rs.getInt("id"));
                            upd.addBatch();
                        }
                    }
                    upd.executeBatch();
                }
                if (importedLogoPath != null) {
                    try (var psLogo = conn.prepareStatement("UPDATE company_settings SET logo_path = ?;")) {
                        psLogo.setString(1, importedLogoPath);
                        psLogo.executeUpdate();
                    }
                }
            }

            String username = AuthenticationService.getCurrentUser() != null ? AuthenticationService.getCurrentUser().getUsername() : "SYSTEM";
            AuditLogRepository.log(username, "IMPORT", "PORTABLE_ZIP", "Imported portable bundle: " + zipFile.getName());
            return true;
        } catch (Exception e) {
            logger.error("Error importing portable bundle: {}", zipFile.getAbsolutePath(), e);
            return false;
        }
    }

    private static void addFileToZip(java.util.zip.ZipOutputStream zos, File file, String entryName) throws IOException {
        zos.putNextEntry(new java.util.zip.ZipEntry(entryName));
        Files.copy(file.toPath(), zos);
        zos.closeEntry();
    }
}
