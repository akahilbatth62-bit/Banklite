package ca.banklite.unit;

import ca.banklite.domain.*;
import ca.banklite.exception.AccountLockedException;
import ca.banklite.exception.EmailAlreadyUsedException;
import ca.banklite.exception.InvalidCredentialsException;
import ca.banklite.repository.RevokedTokenRepository;
import ca.banklite.repository.UserRepository;
import ca.banklite.security.JwtService;
import ca.banklite.service.AccountService;
import ca.banklite.service.AuditService;
import ca.banklite.service.AuthService;
import ca.banklite.support.TestData;
import ca.banklite.web.dto.AuthDtos.LoginRequest;
import ca.banklite.web.dto.AuthDtos.RegisterRequest;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.time.Clock;
import java.time.Duration;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@Tag("unit")
@ExtendWith(MockitoExtension.class)
class AuthServiceTest {

    @Mock UserRepository userRepository;
    @Mock AccountService accountService;
    @Mock PasswordEncoder passwordEncoder;
    @Mock RevokedTokenRepository revokedTokens;
    @Mock AuditService auditService;

    User ana;

    private AuthService serviceAt(Clock clock) {
        JwtService jwt = new JwtService(TestData.properties(), clock);
        var attempts = new ca.banklite.service.LoginAttemptService(userRepository, TestData.properties());
        return new AuthService(userRepository, accountService, passwordEncoder, jwt, revokedTokens, auditService,
                attempts, TestData.properties(), clock);
    }

    @BeforeEach
    void setUp() {
        ana = TestData.customer(1, "Ana");
        // AuthService hashes a dummy password in its constructor (used for timing-safe unknown-email checks)
        lenient().when(passwordEncoder.encode(anyString())).thenReturn("$2a$10$dummy");
        lenient().when(userRepository.findByEmailIgnoreCase("ana@test.ca")).thenReturn(Optional.of(ana));
        lenient().when(userRepository.findByIdForUpdate(1L)).thenReturn(Optional.of(ana));
        lenient().when(passwordEncoder.matches("Right1!pw", ana.getPasswordHash())).thenReturn(true);
        lenient().when(passwordEncoder.matches("Wrong1!pw", ana.getPasswordHash())).thenReturn(false);
    }

    @Test
    void successfulLoginReturnsBearerToken() {
        var response = serviceAt(TestData.fixedClock()).login(new LoginRequest("  ANA@test.ca ", "Right1!pw"));
        assertThat(response.tokenType()).isEqualTo("Bearer");
        assertThat(response.token()).isNotBlank();
        assertThat(response.user().email()).isEqualTo("ana@test.ca");
        verify(auditService).recordIndependently("ana@test.ca", AuditAction.LOGIN_SUCCESS, null);
    }

    @Test
    void wrongPasswordIncrementsTheCounterAndPersistsIt() {
        AuthService service = serviceAt(TestData.fixedClock());
        assertThatThrownBy(() -> service.login(new LoginRequest("ana@test.ca", "Wrong1!pw")))
                .isInstanceOf(InvalidCredentialsException.class);
        assertThat(ana.getFailedLoginAttempts()).isEqualTo(1);
        verify(userRepository).findByIdForUpdate(1L); // counted under a row lock (see BUG-004)
        verify(auditService).recordIndependently("ana@test.ca", AuditAction.LOGIN_FAILED, "Wrong password");
    }

    @Test
    void fifthWrongPasswordLocksTheUserFor15Minutes() {
        AuthService service = serviceAt(TestData.fixedClock());
        for (int i = 1; i <= 4; i++) {
            assertThatThrownBy(() -> service.login(new LoginRequest("ana@test.ca", "Wrong1!pw")))
                    .isInstanceOf(InvalidCredentialsException.class);
        }
        assertThatThrownBy(() -> service.login(new LoginRequest("ana@test.ca", "Wrong1!pw")))
                .isInstanceOf(AccountLockedException.class);

        assertThat(ana.getLockedUntil()).isEqualTo(TestData.NOW.plus(Duration.ofMinutes(15)));
        verify(auditService, times(1)).recordIndependently(eq("ana@test.ca"), eq(AuditAction.ACCOUNT_LOCKED), anyString());
    }

    @Test
    void attemptsWhileLockedAreNotCountedAndNotReAudited() {
        AuthService service = serviceAt(TestData.fixedClock());
        ana.registerFailedLogin(1, TestData.NOW.plus(Duration.ofMinutes(15)));
        // the pre-check sees "not locked" (stale read), but the locked re-read inside LoginAttemptService does
        User staleCopy = TestData.customer(1, "Ana");
        when(userRepository.findByEmailIgnoreCase("ana@test.ca")).thenReturn(Optional.of(staleCopy));
        when(passwordEncoder.matches("Wrong1!pw", staleCopy.getPasswordHash())).thenReturn(false);

        assertThatThrownBy(() -> service.login(new LoginRequest("ana@test.ca", "Wrong1!pw")))
                .isInstanceOf(AccountLockedException.class);
        assertThat(ana.getFailedLoginAttempts()).isZero();
        verify(auditService, never()).recordIndependently(eq("ana@test.ca"), eq(AuditAction.ACCOUNT_LOCKED), anyString());
    }

    @Test
    void correctPasswordIsRefusedIfAParallelAttemptJustLockedTheUser() {
        User staleCopy = TestData.customer(1, "Ana");
        when(userRepository.findByEmailIgnoreCase("ana@test.ca")).thenReturn(Optional.of(staleCopy));
        when(passwordEncoder.matches("Right1!pw", staleCopy.getPasswordHash())).thenReturn(true);
        ana.registerFailedLogin(1, TestData.NOW.plus(Duration.ofMinutes(15)));

        assertThatThrownBy(() -> serviceAt(TestData.fixedClock()).login(new LoginRequest("ana@test.ca", "Right1!pw")))
                .isInstanceOf(AccountLockedException.class);
    }

    @Test
    void lockedUserIsRejectedEvenWithTheCorrectPassword() {
        ana.registerFailedLogin(1, TestData.NOW.plus(Duration.ofMinutes(15)));
        assertThatThrownBy(() -> serviceAt(TestData.fixedClock()).login(new LoginRequest("ana@test.ca", "Right1!pw")))
                .isInstanceOf(AccountLockedException.class);
        verify(passwordEncoder, never()).matches(eq("Right1!pw"), anyString());
    }

    @Test
    void lockExpiresAfter15MinutesAndSuccessResetsTheCounter() {
        ana.registerFailedLogin(1, TestData.NOW.plus(Duration.ofMinutes(15)));
        Clock sixteenMinutesLater = Clock.offset(TestData.fixedClock(), Duration.ofMinutes(16));

        var response = serviceAt(sixteenMinutesLater).login(new LoginRequest("ana@test.ca", "Right1!pw"));

        assertThat(response.token()).isNotBlank();
        assertThat(ana.getLockedUntil()).isNull();
        assertThat(ana.getFailedLoginAttempts()).isZero();
    }

    @Test
    void unknownEmailGivesTheSameErrorAsAWrongPassword() {
        when(userRepository.findByEmailIgnoreCase("nobody@test.ca")).thenReturn(Optional.empty());
        assertThatThrownBy(() -> serviceAt(TestData.fixedClock()).login(new LoginRequest("nobody@test.ca", "Whatever1!")))
                .isInstanceOf(InvalidCredentialsException.class)
                .hasMessage("Invalid email or password");
        // still runs a BCrypt comparison so timing doesn't reveal the email is unknown
        verify(passwordEncoder).matches(eq("Whatever1!"), anyString());
    }

    @Test
    void registerCreatesCustomerWithChequingAndSavings() {
        when(userRepository.existsByEmailIgnoreCase("new@test.ca")).thenReturn(false);
        when(userRepository.save(any(User.class))).thenAnswer(inv -> inv.getArgument(0));

        var user = serviceAt(TestData.fixedClock()).register(new RegisterRequest("New@Test.ca", "Strong1!pw", " Nia ", "Ray"));

        assertThat(user.email()).isEqualTo("new@test.ca");
        assertThat(user.firstName()).isEqualTo("Nia");
        assertThat(user.role()).isEqualTo(Role.CUSTOMER);
        verify(accountService).openAccount(any(User.class), eq(AccountType.CHEQUING));
        verify(accountService).openAccount(any(User.class), eq(AccountType.SAVINGS));
    }

    @Test
    void duplicateEmailIsRejected() {
        when(userRepository.existsByEmailIgnoreCase("ana@test.ca")).thenReturn(true);
        assertThatThrownBy(() -> serviceAt(TestData.fixedClock()).register(new RegisterRequest("ana@test.ca", "Strong1!pw", "A", "B")))
                .isInstanceOf(EmailAlreadyUsedException.class);
        verify(userRepository, never()).save(any());
    }

    @Test
    void logoutRevokesTheTokenId() {
        AuthService service = serviceAt(TestData.fixedClock());
        String token = service.login(new LoginRequest("ana@test.ca", "Right1!pw")).token();
        service.logout(token);
        verify(revokedTokens).save(argThat(t -> t.getExpiresAt().equals(TestData.NOW.plus(Duration.ofMinutes(60)))));
    }

    @Test
    void logoutWithGarbageTokenDoesNothing() {
        serviceAt(TestData.fixedClock()).logout("not-a-jwt");
        verifyNoInteractions(revokedTokens);
    }
}
