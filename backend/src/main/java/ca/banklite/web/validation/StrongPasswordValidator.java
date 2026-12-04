package ca.banklite.web.validation;

import jakarta.validation.ConstraintValidator;
import jakarta.validation.ConstraintValidatorContext;

import java.util.Optional;

/**
 * Password rules: 8-64 characters, at least one uppercase, one lowercase, one digit and one
 * special character. Returns the FIRST broken rule so the user gets a specific message.
 */
public class StrongPasswordValidator implements ConstraintValidator<StrongPassword, String> {

    public static final int MIN_LENGTH = 8;
    public static final int MAX_LENGTH = 64;

    @Override
    public boolean isValid(String value, ConstraintValidatorContext context) {
        Optional<String> problem = firstViolation(value);
        problem.ifPresent(message -> {
            context.disableDefaultConstraintViolation();
            context.buildConstraintViolationWithTemplate(message).addConstraintViolation();
        });
        return problem.isEmpty();
    }

    public static Optional<String> firstViolation(String password) {
        if (password == null || password.length() < MIN_LENGTH) {
            return Optional.of("Password must be at least " + MIN_LENGTH + " characters");
        }
        if (password.length() > MAX_LENGTH) {
            return Optional.of("Password must be at most " + MAX_LENGTH + " characters");
        }
        if (password.chars().noneMatch(Character::isUpperCase)) {
            return Optional.of("Password must contain an uppercase letter");
        }
        if (password.chars().noneMatch(Character::isLowerCase)) {
            return Optional.of("Password must contain a lowercase letter");
        }
        if (password.chars().noneMatch(Character::isDigit)) {
            return Optional.of("Password must contain a digit");
        }
        if (password.chars().allMatch(Character::isLetterOrDigit)) {
            return Optional.of("Password must contain a special character");
        }
        return Optional.empty();
    }
}
