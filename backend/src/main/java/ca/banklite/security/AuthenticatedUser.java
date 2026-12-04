package ca.banklite.security;

import ca.banklite.domain.Role;

/**
 * Who is calling - extracted from the verified JWT and available in controllers via
 * {@code @AuthenticationPrincipal AuthenticatedUser me}.
 */
public record AuthenticatedUser(Long id, String email, Role role, String tokenId) {
}
