package com.cooldrinks.erp.service;

import com.cooldrinks.erp.model.User;
import com.cooldrinks.erp.repository.AuditLogRepository;
import com.cooldrinks.erp.repository.UserRepository;
import com.cooldrinks.erp.utils.PasswordUtils;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.Optional;

public class AuthenticationService {
    private static final Logger logger = LoggerFactory.getLogger(AuthenticationService.class);
    private static User currentUser;

    private final UserRepository userRepository = new UserRepository();

    public boolean login(String username, String plainPassword) {
        Optional<User> opt = userRepository.findByUsername(username);
        if (opt.isPresent()) {
            User user = opt.get();
            if (PasswordUtils.verifyPassword(plainPassword, user.getPasswordHash())) {
                currentUser = user;
                AuditLogRepository.log(user.getUsername(), "LOGIN", "AUTH", "User logged in successfully");
                logger.info("User {} logged in successfully with role {}", username, user.getRole());
                return true;
            }
        }
        AuditLogRepository.log(username, "LOGIN_FAILED", "AUTH", "Invalid credentials attempted");
        logger.warn("Failed login attempt for username: {}", username);
        return false;
    }

    public void logout() {
        if (currentUser != null) {
            AuditLogRepository.log(currentUser.getUsername(), "LOGOUT", "AUTH", "User logged out");
            logger.info("User {} logged out", currentUser.getUsername());
            currentUser = null;
        }
    }

    public static User getCurrentUser() {
        return currentUser;
    }

    public static boolean hasRole(String... roles) {
        if (currentUser == null) return false;
        if ("ADMIN".equalsIgnoreCase(currentUser.getRole())) return true;
        for (String role : roles) {
            if (role.equalsIgnoreCase(currentUser.getRole())) {
                return true;
            }
        }
        return false;
    }

    public static boolean isAdmin() {
        return currentUser != null && "ADMIN".equalsIgnoreCase(currentUser.getRole());
    }
}
