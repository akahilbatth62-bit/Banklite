package ca.banklite.service;

import ca.banklite.domain.AuditAction;
import ca.banklite.domain.AuditLog;
import ca.banklite.repository.AuditLogRepository;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;

@Service
public class AuditService {

    private final AuditLogRepository repository;
    private final Clock clock;

    public AuditService(AuditLogRepository repository, Clock clock) {
        this.repository = repository;
        this.clock = clock;
    }

    /**
     * Joins the caller's DB transaction: if a transfer rolls back, its audit entry rolls back too,
     * so the log never claims something happened that didn't.
     */
    @Transactional(propagation = Propagation.REQUIRED)
    public void record(String actorEmail, AuditAction action, String details) {
        repository.save(new AuditLog(actorEmail, action.name(), truncate(details), clock.instant()));
    }

    /**
     * Commits in its OWN transaction (REQUIRES_NEW), even if the caller then throws and rolls back.
     * Used for failed logins: the request fails, but the security event must still be recorded.
     */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void recordIndependently(String actorEmail, AuditAction action, String details) {
        record(actorEmail, action, details);
    }

    @Transactional(readOnly = true)
    public Page<AuditLog> search(String action, Pageable pageable) {
        if (action == null || action.isBlank()) {
            return repository.findAllByOrderByCreatedAtDescIdDesc(pageable);
        }
        return repository.findByActionOrderByCreatedAtDescIdDesc(action.trim().toUpperCase(), pageable);
    }

    private static String truncate(String details) {
        return details == null || details.length() <= 500 ? details : details.substring(0, 497) + "...";
    }
}
