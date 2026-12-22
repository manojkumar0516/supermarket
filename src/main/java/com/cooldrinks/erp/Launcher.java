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
        MainApp.main(args);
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
