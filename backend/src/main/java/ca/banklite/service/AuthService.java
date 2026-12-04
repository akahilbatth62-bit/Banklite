package ca.banklite.service;

import ca.banklite.config.BankliteProperties;
import ca.banklite.domain.*;
import ca.banklite.exception.AccountLockedException;
import ca.banklite.exception.EmailAlreadyUsedException;
import ca.banklite.exception.InvalidCredentialsException;
import ca.banklite.exception.ResourceNotFoundException;
import ca.banklite.repository.RevokedTokenRepository;
import ca.banklite.repository.UserRepository;
import ca.banklite.security.JwtService;
import ca.banklite.web.dto.AuthDtos.LoginRequest;
import ca.banklite.web.dto.AuthDtos.LoginResponse;
import ca.banklite.web.dto.AuthDtos.RegisterRequest;
import ca.banklite.web.dto.AuthDtos.UserResponse;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.util.Locale;

@Service
public class AuthService {

    private final UserRepository userRepository;
    private final AccountService accountService;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;
    private final RevokedTokenRepository revokedTokens;
    private final AuditService auditService;
    private final LoginAttemptService loginAttempts;
    private final BankliteProperties properties;
    private final Clock clock;
    /** Hash of a random string, compared against when the email doesn't exist (see login()). */
    private final String dummyHash;

    public AuthService(UserRepository userRepository, AccountService accountService, PasswordEncoder passwordEncoder,
                       JwtService jwtService, RevokedTokenRepository revokedTokens, AuditService auditService,
                       LoginAttemptService loginAttempts, BankliteProperties properties, Clock clock) {
        this.userRepository = userRepository;
        this.accountService = accountService;
        this.passwordEncoder = passwordEncoder;
        this.jwtService = jwtService;
        this.revokedTokens = revokedTokens;
        this.auditService = auditService;
        this.loginAttempts = loginAttempts;
        this.properties = properties;
        this.clock = clock;
        this.dummyHash = passwordEncoder.encode("not-a-real-password-" + System.nanoTime());
    }

    /** New customers get a chequing and a savings account, both starting at $0.00. */
    @Transactional
    public UserResponse register(RegisterRequest request) {
        String email = normalizeEmail(request.email());
        if (userRepository.existsByEmailIgnoreCase(email)) {
            throw new EmailAlreadyUsedException();
        }
        User user = userRepository.save(new User(email, passwordEncoder.encode(request.password()),
                request.firstName().trim(), request.lastName().trim(), Role.CUSTOMER, clock.instant()));
        accountService.openAccount(user, AccountType.CHEQUING);
        accountService.openAccount(user, AccountType.SAVINGS);
        auditService.record(email, AuditAction.REGISTER, "New customer registered");
        return UserResponse.from(user);
    }

    /**
     * Deliberately NOT @Transactional as a whole: a failed login must still SAVE the incremented
     * failure counter before we throw. If this method ran in one transaction, throwing the
     * exception would roll the counter back and the lockout would never trigger. The counter
     * itself is updated under a row lock by {@link LoginAttemptService} (see BUG-004).
     */
    public LoginResponse login(LoginRequest request) {
        String email = normalizeEmail(request.email());
        Instant now = clock.instant();
        User user = userRepository.findByEmailIgnoreCase(email).orElse(null);

        if (user == null) {
            // Spend the same BCrypt time as a real check so response timing doesn't reveal
            // which emails are registered (user-enumeration defence). Same message, too.
            passwordEncoder.matches(request.password(), dummyHash);
            auditService.recordIndependently(email, AuditAction.LOGIN_FAILED, "Unknown email");
            throw new InvalidCredentialsException();
        }
        if (user.isLocked(now)) {
            auditService.recordIndependently(email, AuditAction.LOGIN_BLOCKED, "Login attempt while locked");
            throw new AccountLockedException();
        }
        if (!passwordEncoder.matches(request.password(), user.getPasswordHash())) {
            var outcome = loginAttempts.recordFailure(user.getId(), now);
            auditService.recordIndependently(email, AuditAction.LOGIN_FAILED, "Wrong password");
            switch (outcome) {
                case COUNTED -> throw new InvalidCredentialsException();
                case LOCKED_NOW -> {
                    auditService.recordIndependently(email, AuditAction.ACCOUNT_LOCKED,
                            "Locked after " + properties.security().maxFailedLogins() + " failed attempts");
                    throw new AccountLockedException();
                }
                default -> throw new AccountLockedException();
            }
        }

        if (!loginAttempts.recordSuccess(user.getId(), now)) {
            throw new AccountLockedException();
        }
        JwtService.IssuedToken token = jwtService.issue(user);
        auditService.recordIndependently(email, AuditAction.LOGIN_SUCCESS, null);
        return new LoginResponse(token.token(), "Bearer", token.expiresAt(), UserResponse.from(user));
    }

    @Transactional
    public void logout(String rawToken) {
        jwtService.parse(rawToken).ifPresent(parsed -> {
            revokedTokens.save(new RevokedToken(parsed.user().tokenId(), parsed.expiresAt()));
            auditService.record(parsed.user().email(), AuditAction.LOGOUT, null);
        });
    }

    @Transactional(readOnly = true)
    public UserResponse me(Long userId) {
        return userRepository.findById(userId).map(UserResponse::from)
                .orElseThrow(() -> new ResourceNotFoundException("User"));
    }

    static String normalizeEmail(String email) {
        return email == null ? null : email.trim().toLowerCase(Locale.ROOT);
    }
}
