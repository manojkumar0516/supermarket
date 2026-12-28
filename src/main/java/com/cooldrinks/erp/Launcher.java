package com.cooldrinks.erp;

import com.cooldrinks.erp.database.DatabaseInitializer;
import com.cooldrinks.erp.database.DatabaseManager;
import com.cooldrinks.erp.utils.PasswordUtils;

import java.sql.Connection;
import java.sql.PreparedStatement;

public class Launcher {
    public static void main(String[] args) {
        if (args.length > 0 && "--reset-admin-password".equals(args[0])) {
            resetAdminPassword();
            return;
        }
        if (args.length > 0 && "--perf-check".equals(args[0])) {
            runPerfCheck();
            return;
        }
        MainApp.main(args);
    }

    /** Read-only performance diagnostic to validate speed on any customer PC (zero data changes). */
    public static void runPerfCheck() {
        System.out.println("============================================================");
        System.out.println("  ANNACHI SUPERMARKET POS — PERFORMANCE CHECK (READ-ONLY)");
        System.out.println("============================================================");
        Runtime rt = Runtime.getRuntime();
        System.out.printf("OS: %s %s | Arch: %s | Java: %s | CPUs: %d | MaxRAM: %d MB%n",
                System.getProperty("os.name"), System.getProperty("os.version"),
                System.getProperty("os.arch"), System.getProperty("java.version"),
                rt.availableProcessors(), rt.maxMemory() / (1024 * 1024));
        try {
            DatabaseInitializer.initialize();
            long t0 = System.nanoTime();
            try (Connection c = DatabaseManager.getConnection()) {
                printTiming("DB Connect + PRAGMAs", t0, 50, 150, "");
            }

            var prodRepo = new com.cooldrinks.erp.repository.ProductRepository();
            long t1 = System.nanoTime();
            var prods = prodRepo.findAll();
            printTiming("Load All Products", t1, 80, 250, prods.size() + " rows");

            long t2 = System.nanoTime();
            var ranked = com.cooldrinks.erp.repository.ProductRepository.rank(prods, "rice", 250);
            printTiming("Search/Rank 'rice'", t2, 15, 50, ranked.size() + " matches");

            var custRepo = new com.cooldrinks.erp.repository.CustomerRepository();
            long t3 = System.nanoTime();
            var custs = custRepo.findAll();
            printTiming("Load All Customers", t3, 60, 200, custs.size() + " rows");

            var repRepo = new com.cooldrinks.erp.repository.ReportRepository();
            long t4 = System.nanoTime();
            repRepo.getDashboardMetrics();
            printTiming("Dashboard Metrics", t4, 100, 300, "");

            var salesRepo = new com.cooldrinks.erp.repository.SalesRepository();
            long t5 = System.nanoTime();
            var recent = salesRepo.findRecentSales(50);
            printTiming("Recent 50 Sales", t5, 80, 250, recent.size() + " rows");

            System.out.println("------------------------------------------------------------");
            System.out.println("Done. No database records were modified.");
        } catch (Exception e) {
            System.out.println("Perf check error: " + e.getMessage());
        }
    }

    private static void printTiming(String label, long startNs, long fastMs, long okMs, String extra) {
        double ms = (System.nanoTime() - startNs) / 1_000_000.0;
        String verdict = ms <= fastMs ? "FAST" : (ms <= okMs ? "OK" : "SLOW");
        String suffix = extra.isEmpty() ? "" : " (" + extra + ")";
        System.out.printf("  [%-4s] %-24s : %6.1f ms%s%n", verdict, label, ms, suffix);
    }

    /**
     * Owner forgot the password: sets user "admin" back to admin123 (and makes it active).
     * Creates "admin" if it was deleted/renamed. Needs access to this computer.
     */
    public static boolean resetAdminPassword() {
        try {
            DatabaseInitializer.initialize();
            String hash = PasswordUtils.hashPassword("admin123");
            try (Connection c = DatabaseManager.getConnection()) {
                int n;
                try (PreparedStatement ps = c.prepareStatement(
                        "UPDATE users SET password_hash = ?, active = 1, role = 'ADMIN' WHERE LOWER(username) = 'admin';")) {
                    ps.setString(1, hash);
                    n = ps.executeUpdate();
                }
                if (n == 0) {
                    try (PreparedStatement ins = c.prepareStatement(
                            "INSERT INTO users (username, password_hash, full_name, role, active) VALUES ('admin', ?, 'System Administrator', 'ADMIN', 1);")) {
                        ins.setString(1, hash);
                        n = ins.executeUpdate();
                    }
                }
                if (n > 0) {
                    System.out.println("Done. Sign in as  admin  /  admin123  and set a new password.");
                    return true;
                }
            }
        } catch (Exception e) {
            System.out.println("Could not reset the password: " + e.getMessage());
        }
        return false;
    }
}
