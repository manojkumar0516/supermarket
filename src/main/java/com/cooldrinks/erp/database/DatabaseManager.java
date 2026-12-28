package com.cooldrinks.erp.database;

import com.cooldrinks.erp.config.AppConfig;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.sql.Statement;

public class DatabaseManager {
    private static final Logger logger = LoggerFactory.getLogger(DatabaseManager.class);
    private static String dbUrl;
    private static volatile boolean walConfigured = false;

    static {
        try {
            Class.forName("org.sqlite.JDBC");
            String dbPath = AppConfig.getDbPath();
            dbUrl = "jdbc:sqlite:" + dbPath;
            logger.info("Database URL initialized: {}", dbUrl);
        } catch (ClassNotFoundException e) {
            logger.error("SQLite JDBC Driver not found", e);
            throw new RuntimeException("SQLite JDBC Driver missing", e);
        }
    }

    public static Connection getConnection() throws SQLException {
        Connection conn = DriverManager.getConnection(dbUrl);
        try (Statement stmt = conn.createStatement()) {
            if (!walConfigured) {
                stmt.execute("PRAGMA journal_mode = WAL;");
                stmt.execute("PRAGMA synchronous = NORMAL;");
                walConfigured = true;
            }
            stmt.execute(
                    "PRAGMA foreign_keys = ON; " +
                    "PRAGMA busy_timeout = 5000; " +
                    "PRAGMA temp_store = MEMORY; " +
                    "PRAGMA cache_size = -32000; " +
                    "PRAGMA mmap_size = 134217728;"
            );
        }
        return conn;
    }

    @FunctionalInterface
    public interface TransactionConsumer {
        void accept(Connection conn) throws SQLException;
    }

    @FunctionalInterface
    public interface TransactionSupplier<T> {
        T get(Connection conn) throws SQLException;
    }

    public static void executeTransaction(TransactionConsumer consumer) throws SQLException {
        try (Connection conn = getConnection()) {
            boolean originalAutoCommit = conn.getAutoCommit();
            conn.setAutoCommit(false);
            try {
                consumer.accept(conn);
                conn.commit();
            } catch (Exception e) {
                conn.rollback();
                logger.error("Transaction rolled back due to error", e);
                if (e instanceof SQLException) {
                    throw (SQLException) e;
                } else {
                    throw new SQLException("Transaction failed: " + e.getMessage(), e);
                }
            } finally {
                conn.setAutoCommit(originalAutoCommit);
            }
        }
    }

    public static <T> T executeTransactionWithResult(TransactionSupplier<T> supplier) throws SQLException {
        try (Connection conn = getConnection()) {
            boolean originalAutoCommit = conn.getAutoCommit();
            conn.setAutoCommit(false);
            try {
                T result = supplier.get(conn);
                conn.commit();
                return result;
            } catch (Exception e) {
                conn.rollback();
                logger.error("Transaction rolled back due to error", e);
                if (e instanceof SQLException) {
                    throw (SQLException) e;
                } else {
                    throw new SQLException("Transaction failed: " + e.getMessage(), e);
                }
            } finally {
                conn.setAutoCommit(originalAutoCommit);
            }
        }
    }
}
