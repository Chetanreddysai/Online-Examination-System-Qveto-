package com.qveto.exam.service;

import com.qveto.exam.dao.UserDAO;
import com.qveto.exam.model.ExamResult;
import com.qveto.exam.model.Role;
import com.qveto.exam.model.User;
import com.qveto.exam.util.DBConnection;
import com.qveto.exam.util.PasswordUtil;
import com.qveto.exam.util.SessionManager;
import com.qveto.exam.validation.InputValidator;
import com.qveto.exam.validation.ValidationResult;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * Service orchestrating authentication, registration, and session initialization.
 * Integrates JDBC UserDAO with OfflineDataStore (disk-persisted JSON fallback)
 * when the MySQL server is not locally running.
 */
public class AuthService {

    private final UserDAO userDAO;

    public AuthService() {
        this.userDAO = new UserDAO();
    }

    public AuthService(UserDAO userDAO) {
        this.userDAO = userDAO;
    }

    private OfflineDataStore store() {
        return OfflineDataStore.getInstance();
    }

    private User findOfflineUserById(int userId) {
        for (User u : store().users().values()) {
            if (u.getUserId() == userId) {
                return u;
            }
        }
        return null;
    }

    /**
     * Authenticates a user with email and password.
     *
     * @param email user email
     * @param password raw password
     * @return User object on success, null on failure
     */
    public User login(String email, String password) {
        if (email == null || password == null) {
            return null;
        }

        String normalizedEmail = email.trim().toLowerCase();

        // 1. Try Live Database if reachable
        if (DBConnection.isDatabaseConnected()) {
            User dbUser = userDAO.authenticate(normalizedEmail, password);
            if (dbUser != null) {
                SessionManager.setCurrentUser(dbUser);
                return dbUser;
            }
        }

        // 2. Offline / Standalone Persistent Fallback
        User mockUser = store().users().get(normalizedEmail);
        if (mockUser != null) {
            String expectedHash = store().passwordHashes().get(normalizedEmail);
            if (expectedHash == null || expectedHash.isEmpty()) {
                expectedHash = mockUser.getPasswordHash();
            }
            if (expectedHash != null && PasswordUtil.verify(password, expectedHash)) {
                SessionManager.setCurrentUser(mockUser);
                return mockUser;
            }
        }

        return null;
    }

    /**
     * Registers a new student account.
     */
    public ValidationResult register(String fullName, String email, String password, String confirmPassword, String phone) {
        ValidationResult validation = InputValidator.validateRegistration(fullName, email, password, confirmPassword);
        if (!validation.isValid()) {
            return validation;
        }

        String normalizedEmail = email.trim().toLowerCase();

        // Check uniqueness in live database or offline store
        if (DBConnection.isDatabaseConnected()) {
            if (userDAO.findByEmail(normalizedEmail) != null) {
                return ValidationResult.failure("An account with this email already exists.");
            }

            User newUser = new User(0, fullName.trim(), normalizedEmail, Role.STUDENT, phone != null ? phone.trim() : null);
            boolean created = userDAO.register(newUser, password);
            if (!created) {
                return ValidationResult.failure("Failed to create account due to database error.");
            }
            return ValidationResult.success();
        }

        // Offline Fallback Registration (persisted to local JSON store)
        if (store().users().containsKey(normalizedEmail)) {
            return ValidationResult.failure("An account with this email already exists.");
        }

        int newId = store().nextUserId();
        String hash = PasswordUtil.hash(password);
        User newUser = new User(newId, fullName.trim(), normalizedEmail, hash, Role.STUDENT, phone != null ? phone.trim() : null, null);
        store().users().put(normalizedEmail, newUser);
        store().passwordHashes().put(normalizedEmail, hash);
        store().save();

        return ValidationResult.success();
    }

    /**
     * Updates profile details (display name and phone) for the given user.
     */
    public ValidationResult updateProfile(int userId, String fullName, String phone) {
        if (fullName == null || fullName.trim().length() < 2) {
            return ValidationResult.failure("Full name must be at least 2 characters.");
        }

        String trimmedName = fullName.trim();
        String trimmedPhone = phone != null ? phone.trim() : null;

        User current = SessionManager.getCurrentUser();
        if (current != null && current.getUserId() == userId) {
            current.setFullName(trimmedName);
            current.setPhone(trimmedPhone);
        }

        if (DBConnection.isDatabaseConnected()) {
            boolean updated = userDAO.updateProfile(userId, trimmedName, trimmedPhone);
            if (!updated) {
                return ValidationResult.failure("Database error while updating profile.");
            }
            return ValidationResult.success();
        }

        // Update offline store and persist to disk
        User offlineUser = findOfflineUserById(userId);
        if (offlineUser != null) {
            offlineUser.setFullName(trimmedName);
            offlineUser.setPhone(trimmedPhone);
            for (ExamResult r : store().results()) {
                if (r.getUserId() == userId) {
                    r.setStudentName(trimmedName);
                }
            }
            store().save();
        }

        return ValidationResult.success();
    }

    /**
     * Changes user's password after verifying existing password and confirmation.
     */
    public ValidationResult updatePassword(int userId, String oldPassword, String newPassword, String confirmPassword) {
        if (oldPassword == null || oldPassword.isEmpty()) {
            return ValidationResult.failure("Current password is required.");
        }
        if (newPassword == null || !InputValidator.isValidPassword(newPassword)) {
            return ValidationResult.failure("New password must be at least 6 characters long.");
        }
        if (!newPassword.equals(confirmPassword)) {
            return ValidationResult.failure("New password and confirmation do not match.");
        }

        User current = SessionManager.getCurrentUser();
        User offlineUser = findOfflineUserById(userId);
        String userEmail = (current != null && current.getUserId() == userId)
                ? current.getEmail()
                : (offlineUser != null ? offlineUser.getEmail() : null);

        // Verify old password
        if (DBConnection.isDatabaseConnected() && userEmail != null) {
            User verified = userDAO.authenticate(userEmail, oldPassword);
            if (verified == null) {
                return ValidationResult.failure("Current password is incorrect.");
            }
            boolean changed = userDAO.updatePassword(userId, newPassword);
            if (!changed) {
                return ValidationResult.failure("Database error while updating password.");
            }
            if (current != null && current.getUserId() == userId) {
                current.setPasswordHash(PasswordUtil.hash(newPassword));
            }
            return ValidationResult.success();
        }

        // Offline Fallback Verification & Persistent Save
        if (userEmail != null) {
            String normalizedEmail = userEmail.trim().toLowerCase();
            String storedHash = store().passwordHashes().get(normalizedEmail);
            if ((storedHash == null || storedHash.isEmpty()) && offlineUser != null) {
                storedHash = offlineUser.getPasswordHash();
            }
            if (storedHash == null || !PasswordUtil.verify(oldPassword, storedHash)) {
                return ValidationResult.failure("Current password is incorrect.");
            }

            String newHash = PasswordUtil.hash(newPassword);
            store().passwordHashes().put(normalizedEmail, newHash);
            if (offlineUser != null) {
                offlineUser.setPasswordHash(newHash);
            }
            if (current != null && current.getUserId() == userId) {
                current.setPasswordHash(newHash);
            }
            store().save();
            return ValidationResult.success();
        }

        return ValidationResult.failure("Active session not found.");
    }

    /**
     * Retrieves all registered student accounts sorted alphabetically by name.
     */
    public List<User> getAllStudents() {
        if (DBConnection.isDatabaseConnected()) {
            List<User> dbStudents = userDAO.getAllStudents();
            if (!dbStudents.isEmpty()) {
                return dbStudents;
            }
        }
        List<User> students = new ArrayList<>();
        for (User u : store().users().values()) {
            if (u.getRole() == Role.STUDENT) {
                students.add(u);
            }
        }
        students.sort(Comparator.comparing(
                u -> u.getFullName() != null ? u.getFullName().toLowerCase() : ""
        ));
        return students;
    }

    public void logout() {
        SessionManager.logout();
    }
}
