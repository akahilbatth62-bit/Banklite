package ca.banklite.web.dto;

import ca.banklite.domain.AuditLog;
import ca.banklite.web.dto.AccountDtos.AccountResponse;

import java.time.Instant;
import java.util.List;

public final class AdminDtos {
    private AdminDtos() {
    }

    public record CustomerResponse(Long id, String email, String firstName, String lastName, boolean locked,
                                   Instant createdAt, List<AccountResponse> accounts) {
    }

    public record AuditLogResponse(Long id, String actorEmail, String action, String details, Instant createdAt) {
        public static AuditLogResponse from(AuditLog a) {
            return new AuditLogResponse(a.getId(), a.getActorEmail(), a.getAction(), a.getDetails(), a.getCreatedAt());
        }
    }
}
