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
     * On the next sign-in the app forces a new password. Needs access to this computer.
     */
    private static void resetAdminPassword() {
        try {
            DatabaseInitializer.initialize();
            try (Connection c = DatabaseManager.getConnection();
                 PreparedStatement ps = c.prepareStatement("UPDATE users SET password_hash = ?, active = 1 WHERE username = 'admin';")) {
                ps.setString(1, PasswordUtils.hashPassword("admin123"));
                int n = ps.executeUpdate();
                if (n > 0) {
                    System.out.println("Done. Sign in as  admin  /  admin123  and set a new password.");
                } else {
                    System.out.println("No user named 'admin' was found.");
                }
            }
        } catch (Exception e) {
            System.out.println("Could not reset the password: " + e.getMessage());
        }
    }
}
