package ca.banklite.service;

import ca.banklite.config.BankliteProperties;
import ca.banklite.domain.User;
import ca.banklite.exception.ResourceNotFoundException;
import ca.banklite.repository.UserRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.Instant;

/**
 * Counts failed logins safely under concurrency (BUG-004).
 *
 * <p>The first version did "read user -> counter + 1 -> save" without a lock. 20 password guesses
 * fired in parallel all read counter = 0 and all wrote 1, so the lock never triggered. Now each
 * update locks the user row (SELECT ... FOR UPDATE) in its own short transaction, so concurrent
 * attempts queue up and every one is counted. REQUIRES_NEW commits the count even though the login
 * request itself then fails.
 */
@Service
public class LoginAttemptService {

    private final UserRepository userRepository;
    private final BankliteProperties properties;

    public LoginAttemptService(UserRepository userRepository, BankliteProperties properties) {
        this.userRepository = userRepository;
        this.properties = properties;
    }

    public enum FailureOutcome { COUNTED, LOCKED_NOW, ALREADY_LOCKED }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public FailureOutcome recordFailure(Long userId, Instant now) {
        User user = lockUser(userId);
        if (user.isLocked(now)) {
            return FailureOutcome.ALREADY_LOCKED; // locked by a concurrent attempt - don't count, just refuse
        }
        var security = properties.security();
        boolean locked = user.registerFailedLogin(security.maxFailedLogins(),
                now.plus(Duration.ofMinutes(security.lockoutMinutes())));
        return locked ? FailureOutcome.LOCKED_NOW : FailureOutcome.COUNTED;
    }

    /** @return false if the user got locked by a concurrent attempt in the meantime. */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public boolean recordSuccess(Long userId, Instant now) {
        User user = lockUser(userId);
        if (user.isLocked(now)) {
            return false;
        }
        if (user.getFailedLoginAttempts() > 0 || user.getLockedUntil() != null) {
            user.resetFailedLogins();
        }
        return true;
    }

    private User lockUser(Long userId) {
        return userRepository.findByIdForUpdate(userId).orElseThrow(() -> new ResourceNotFoundException("User"));
    }
}
