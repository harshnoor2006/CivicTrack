package com.civictrack.service;

import java.util.regex.Pattern;

/** Shared validation constants and helpers used across service and view layers. */
public final class ValidationUtils {

    /** RFC-5322-inspired email pattern used for all user-facing email validation. */
    public static final Pattern EMAIL = Pattern.compile("^[^@\\s]+@[^@\\s]+\\.[^@\\s]+$");

    /** Minimum password length. */
    public static final int MIN_PASSWORD_LENGTH = 8;

    private ValidationUtils() {
    }

    /**
     * Validates password complexity beyond minimum length.
     * Requires at least one uppercase letter, one lowercase letter,
     * one digit, one special character, and no whitespace.
     *
     * @return a user-facing error message, or null if valid.
     */
    public static String validatePasswordStrength(String password) {
        if (password == null || password.length() < MIN_PASSWORD_LENGTH) {
            return "Password must be at least " + MIN_PASSWORD_LENGTH + " characters.";
        }
        if (password.chars().anyMatch(Character::isWhitespace)) {
            return "Password cannot contain spaces.";
        }
        if (!password.chars().anyMatch(Character::isUpperCase)) {
            return "Password must contain at least one uppercase letter.";
        }
        if (!password.chars().anyMatch(Character::isLowerCase)) {
            return "Password must contain at least one lowercase letter.";
        }
        if (!password.chars().anyMatch(Character::isDigit)) {
            return "Password must contain at least one digit.";
        }
        if (password.chars().allMatch(Character::isLetterOrDigit)) {
            return "Password must contain at least one special character (e.g. @, #, $, !).";
        }
        return null;
    }
}
