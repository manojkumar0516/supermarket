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

    public static boolean restoreBackup(File backupFile) {
        if (backupFile == null || !backupFile.exists()) {
            logger.error("Restore failed: Backup file does not exist");
            return false;
        }

        try {
            // First create safety snapshot of current database
            createBackup(AppConfig.getBackupDirectory() + File.separator + "pre_restore_snapshots");

            File currentDb = new File(AppConfig.getDbPath());
            Files.copy(backupFile.toPath(), currentDb.toPath(), StandardCopyOption.REPLACE_EXISTING);

            String username = AuthenticationService.getCurrentUser() != null ? AuthenticationService.getCurrentUser().getUsername() : "SYSTEM";
            AuditLogRepository.log(username, "RESTORE", "DATABASE", "Restored database from file: " + backupFile.getName());

            logger.info("Successfully restored database from: {}", backupFile.getAbsolutePath());
            return true;
        } catch (Exception e) {
            logger.error("Error restoring database from: {}", backupFile.getAbsolutePath(), e);
            return false;
        }
    }
}
