package com.cooldrinks.erp.service;

import com.cooldrinks.erp.config.AppConfig;
import com.cooldrinks.erp.database.DatabaseManager;
import com.cooldrinks.erp.repository.AuditLogRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import javax.crypto.AEADBadTagException;
import javax.crypto.Cipher;
import javax.crypto.SecretKey;
import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.PBEKeySpec;
import javax.crypto.spec.SecretKeySpec;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.sql.Connection;
import java.sql.Statement;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Properties;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import java.util.zip.ZipOutputStream;

public class BackupService {
    private static final Logger logger = LoggerFactory.getLogger(BackupService.class);
    private static final byte[] SECURE_MAGIC = "APOSSEC1".getBytes(StandardCharsets.US_ASCII);
    private static final char[] APP_PORTABLE_SECRET = "Annachi#SupermarketPOS@2026$CrossPCKey!".toCharArray();

    public enum ImportStatus { OK, PASSWORD_REQUIRED, WRONG_PASSWORD, INVALID_FILE, ERROR }

    public record ImportResult(ImportStatus status, String message) {
        public boolean ok() { return status == ImportStatus.OK; }
    }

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
        try (var fis = new FileInputStream(file)) {
            int read = fis.read(header);
            if (read < 16) return false;
            String magic = new String(header, StandardCharsets.US_ASCII);
            return magic.startsWith("SQLite format 3");
        } catch (Exception e) {
            return false;
        }
    }

    public static boolean isSecureBundleFile(File file) {
        if (file == null || !file.exists() || !file.isFile() || file.length() < 40) return false;
        byte[] header = new byte[8];
        try (var fis = new FileInputStream(file)) {
            int read = fis.read(header);
            if (read < 8) return false;
            return java.util.Arrays.equals(header, SECURE_MAGIC);
        } catch (Exception e) {
            return false;
        }
    }

    public static boolean requiresCustomPassword(File file) {
        if (!isSecureBundleFile(file)) return false;
        byte[] header = new byte[9];
        try (var fis = new FileInputStream(file)) {
            if (fis.read(header) < 9) return false;
            return header[8] == 1;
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
     * Exports a single encrypted, tamper-evident portable store bundle (.apos) containing
     * the live SQLite database (with SHA-256 checksum), product photos, and shop logo.
     * Pass optionalPassphrase=null/blank for instant One-Click import on any computer.
     */
    public static File exportSecureBundle(File destFile, String optionalPassphrase) throws Exception {
        if (destFile == null) throw new IOException("Destination file is required.");
        if (destFile.getParentFile() != null && !destFile.getParentFile().exists()) {
            destFile.getParentFile().mkdirs();
        }

        File tempZip = Files.createTempFile("apos_zip_", ".zip").toFile();
        try {
            exportPortableBundleInternal(tempZip, true);

            byte flagCustomPass = (optionalPassphrase != null && !optionalPassphrase.isBlank()) ? (byte) 1 : (byte) 0;
            char[] secretChars = flagCustomPass == 1 ? optionalPassphrase.toCharArray() : APP_PORTABLE_SECRET;

            byte[] salt = new byte[16];
            byte[] iv = new byte[12];
            SecureRandom rng = new SecureRandom();
            rng.nextBytes(salt);
            rng.nextBytes(iv);

            SecretKey key = deriveAesKey(secretChars, salt);
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.ENCRYPT_MODE, key, new GCMParameterSpec(128, iv));

            byte[] plainZip = Files.readAllBytes(tempZip.toPath());
            byte[] cipherBytes = cipher.doFinal(plainZip);

            try (FileOutputStream fos = new FileOutputStream(destFile)) {
                fos.write(SECURE_MAGIC);
                fos.write(flagCustomPass);
                fos.write(salt);
                fos.write(iv);
                fos.write(cipherBytes);
            }

            String username = AuthenticationService.getCurrentUser() != null ? AuthenticationService.getCurrentUser().getUsername() : "SYSTEM";
            AuditLogRepository.log(username, "EXPORT", "SECURE_BUNDLE", "Exported secure portable bundle: " + destFile.getName());
            return destFile;
        } finally {
            tempZip.delete();
        }
    }

    /** Imports an encrypted .apos secure bundle onto this computer. */
    public static ImportResult importSecureBundle(File srcFile, String optionalPassphrase) {
        if (srcFile == null || !srcFile.exists() || !isSecureBundleFile(srcFile)) {
            return new ImportResult(ImportStatus.INVALID_FILE, "Not a valid Annachi Secure Backup (.apos) file.");
        }

        File tempZip = null;
        try (FileInputStream fis = new FileInputStream(srcFile)) {
            byte[] magic = fis.readNBytes(8);
            if (!java.util.Arrays.equals(magic, SECURE_MAGIC)) {
                return new ImportResult(ImportStatus.INVALID_FILE, "Invalid backup file header.");
            }
            int flag = fis.read();
            if (flag < 0) return new ImportResult(ImportStatus.INVALID_FILE, "Truncated backup file.");
            if (flag == 1 && (optionalPassphrase == null || optionalPassphrase.isBlank())) {
                return new ImportResult(ImportStatus.PASSWORD_REQUIRED, "This backup is password-protected.");
            }
            byte[] salt = fis.readNBytes(16);
            byte[] iv = fis.readNBytes(12);
            byte[] cipherBytes = fis.readAllBytes();
            if (salt.length < 16 || iv.length < 12 || cipherBytes.length < 16) {
                return new ImportResult(ImportStatus.INVALID_FILE, "Corrupted secure backup file.");
            }

            char[] secretChars = flag == 1 ? optionalPassphrase.toCharArray() : APP_PORTABLE_SECRET;
            SecretKey key = deriveAesKey(secretChars, salt);
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.DECRYPT_MODE, key, new GCMParameterSpec(128, iv));

            byte[] plainZip;
            try {
                plainZip = cipher.doFinal(cipherBytes);
            } catch (AEADBadTagException badTag) {
                return new ImportResult(
                        flag == 1 ? ImportStatus.WRONG_PASSWORD : ImportStatus.INVALID_FILE,
                        flag == 1 ? "Incorrect backup password." : "Integrity verification failed (file was altered or corrupted).");
            }

            tempZip = Files.createTempFile("apos_dec_", ".zip").toFile();
            Files.write(tempZip.toPath(), plainZip);

            boolean ok = importPortableBundle(tempZip);
            if (!ok) {
                return new ImportResult(ImportStatus.ERROR, "Backup decrypted, but database restore failed.");
            }
            return new ImportResult(ImportStatus.OK, "Secure backup verified and imported successfully from " + srcFile.getName());
        } catch (Exception e) {
            logger.error("Failed importing secure bundle {}", srcFile.getAbsolutePath(), e);
            return new ImportResult(ImportStatus.ERROR, "Import error: " + e.getMessage());
        } finally {
            if (tempZip != null) tempZip.delete();
        }
    }

    /** Unified One-Click importer accepting .apos (encrypted), .zip (portable), or .db (SQLite). */
    public static ImportResult importAnyBackup(File file, String optionalPassphrase) {
        if (file == null || !file.exists()) {
            return new ImportResult(ImportStatus.INVALID_FILE, "Backup file does not exist.");
        }
        if (isSecureBundleFile(file) || file.getName().toLowerCase().endsWith(".apos")) {
            return importSecureBundle(file, optionalPassphrase);
        }
        if (file.getName().toLowerCase().endsWith(".zip")) {
            boolean ok = importPortableBundle(file);
            return ok ? new ImportResult(ImportStatus.OK, "Portable .zip backup imported successfully.")
                    : new ImportResult(ImportStatus.INVALID_FILE, "The .zip archive did not contain a valid store database.");
        }
        if (isValidSqliteFile(file)) {
            boolean ok = restoreBackup(file);
            return ok ? new ImportResult(ImportStatus.OK, "SQLite database restored successfully.")
                    : new ImportResult(ImportStatus.ERROR, "Could not restore SQLite database.");
        }
        return new ImportResult(ImportStatus.INVALID_FILE, "Unsupported backup file format.");
    }

    private static SecretKey deriveAesKey(char[] password, byte[] salt) throws Exception {
        PBEKeySpec spec = new PBEKeySpec(password, salt, 65536, 256);
        try {
            SecretKeyFactory skf = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256");
            byte[] encoded = skf.generateSecret(spec).getEncoded();
            return new SecretKeySpec(encoded, "AES");
        } finally {
            spec.clearPassword();
        }
    }

    private static String sha256Hex(File f) throws Exception {
        MessageDigest md = MessageDigest.getInstance("SHA-256");
        try (InputStream in = new FileInputStream(f)) {
            byte[] buf = new byte[8192];
            int r;
            while ((r = in.read(buf)) > 0) md.update(buf, 0, r);
        }
        StringBuilder sb = new StringBuilder();
        for (byte b : md.digest()) sb.append(String.format("%02x", b));
        return sb.toString();
    }

    /**
     * Exports a single portable .zip containing the live SQLite database, all product images,
     * and the shop logo so the entire store can be moved cleanly to another Mac or Windows PC.
     */
    public static File exportPortableBundle(File destZip) throws IOException {
        File out = exportPortableBundleInternal(destZip, false);
        String username = AuthenticationService.getCurrentUser() != null ? AuthenticationService.getCurrentUser().getUsername() : "SYSTEM";
        AuditLogRepository.log(username, "EXPORT", "PORTABLE_ZIP", "Exported portable bundle: " + destZip.getName());
        return out;
    }

    private static File exportPortableBundleInternal(File destZip, boolean skipAudit) throws IOException {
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

            try (var zos = new ZipOutputStream(new FileOutputStream(destZip))) {
                addFileToZip(zos, tempDb, "database/supermarket_pos.db");

                // Add manifest with SHA-256 integrity hash
                try {
                    Properties props = new Properties();
                    props.setProperty("app", "AnnachiSupermarketPOS");
                    props.setProperty("exported_at", LocalDateTime.now().toString());
                    props.setProperty("db_sha256", sha256Hex(tempDb));
                    props.setProperty("db_bytes", String.valueOf(tempDb.length()));
                    ByteArrayOutputStream manifestOut = new ByteArrayOutputStream();
                    props.store(manifestOut, "Annachi POS Portable Store Manifest");
                    zos.putNextEntry(new ZipEntry("manifest.properties"));
                    zos.write(manifestOut.toByteArray());
                    zos.closeEntry();
                } catch (Exception ignored) {}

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

            if (!skipAudit) {
                // Handled by caller
            }
            return destZip;
        } finally {
            tempDb.delete();
        }
    }

    /**
     * Imports a portable .zip exported from another computer: restores the database,
     * verifies optional SHA-256 manifest, extracts product images and shop logo,
     * and remaps stored file paths to this computer.
     */
    public static boolean importPortableBundle(File zipFile) {
        if (zipFile == null || !zipFile.exists()) return false;
        try {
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
            String expectedSha = null;

            try (var zis = new ZipInputStream(new FileInputStream(zipFile))) {
                ZipEntry entry;
                while ((entry = zis.getNextEntry()) != null) {
                    if (entry.isDirectory()) continue;
                    String name = entry.getName().replace("\\", "/");
                    if (name.equals("database/supermarket_pos.db") || (!hasDb && name.toLowerCase().endsWith(".db"))) {
                        Files.copy(zis, extractedDb.toPath(), StandardCopyOption.REPLACE_EXISTING);
                        hasDb = true;
                    } else if (name.equals("manifest.properties")) {
                        Properties props = new Properties();
                        props.load(zis);
                        expectedSha = props.getProperty("db_sha256");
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
            if (expectedSha != null && !expectedSha.isBlank()) {
                String actualSha = sha256Hex(extractedDb);
                if (!expectedSha.equalsIgnoreCase(actualSha)) {
                    logger.error("Manifest SHA-256 mismatch: expected {}, got {}", expectedSha, actualSha);
                    extractedDb.delete();
                    return false;
                }
            }

            try (Connection conn = DatabaseManager.getConnection();
                 Statement st = conn.createStatement()) {
                st.execute("PRAGMA wal_checkpoint(TRUNCATE);");
            } catch (Exception ignored) {}

            File currentDb = new File(AppConfig.getDbPath());
            new File(currentDb.getAbsolutePath() + "-wal").delete();
            new File(currentDb.getAbsolutePath() + "-shm").delete();
            Files.copy(extractedDb.toPath(), currentDb.toPath(), StandardCopyOption.REPLACE_EXISTING);
            extractedDb.delete();

            com.cooldrinks.erp.database.DatabaseInitializer.initialize();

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

    private static void addFileToZip(ZipOutputStream zos, File file, String entryName) throws IOException {
        zos.putNextEntry(new ZipEntry(entryName));
        Files.copy(file.toPath(), zos);
        zos.closeEntry();
    }
}
