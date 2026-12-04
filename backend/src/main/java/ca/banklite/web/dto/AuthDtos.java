package ca.banklite.web.dto;

import ca.banklite.domain.Role;
import ca.banklite.domain.User;
import ca.banklite.web.validation.StrongPassword;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.time.Instant;

/**
 * DTOs ("data transfer objects") are the JSON shapes of the API. Java records give us immutable
 * classes with constructor/getters/equals for free - roughly a TypeScript interface + a constructor.
 * We never expose entities directly (that would leak password hashes and lazy-loading errors).
 */
public final class AuthDtos {
    private AuthDtos() {
    }

    public record RegisterRequest(
            @NotBlank @Email @Size(max = 255) String email,
            @StrongPassword String password,
            @NotBlank @Size(max = 100) String firstName,
            @NotBlank @Size(max = 100) String lastName) {
    }

    public record LoginRequest(@NotBlank @Email String email, @NotBlank String password) {
    }

    public record UserResponse(Long id, String email, String firstName, String lastName, Role role) {
        public static UserResponse from(User user) {
            return new UserResponse(user.getId(), user.getEmail(), user.getFirstName(), user.getLastName(), user.getRole());
        }
    }

    public record LoginResponse(String token, String tokenType, Instant expiresAt, UserResponse user) {
    }
}
