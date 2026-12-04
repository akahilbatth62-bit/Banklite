package ca.banklite.unit;

import ca.banklite.domain.*;
import ca.banklite.exception.BusinessRuleException;
import ca.banklite.exception.ResourceNotFoundException;
import ca.banklite.repository.*;
import ca.banklite.service.AdminService;
import ca.banklite.service.AuditService;
import ca.banklite.service.PayeeService;
import ca.banklite.support.TestData;
import ca.banklite.web.dto.PayeeDtos.PayeeRequest;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;

import java.time.Duration;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@Tag("unit")
@ExtendWith(MockitoExtension.class)
class AdminAndPayeeServiceTest {

    @Mock UserRepository userRepository;
    @Mock AccountRepository accountRepository;
    @Mock PayeeRepository payeeRepository;
    @Mock BillPaymentRepository billPaymentRepository;
    @Mock AuditService auditService;

    User ana;
    Account chequing;

    @BeforeEach
    void setUp() {
        ana = TestData.customer(1, "Ana");
        chequing = TestData.account(10, ana, AccountType.CHEQUING, "100.00");
    }

    @Nested
    class Admin {
        AdminService admin;

        @BeforeEach
        void setUp() {
            admin = new AdminService(userRepository, accountRepository, auditService, TestData.fixedClock());
            lenient().when(accountRepository.findByIdForUpdate(10L)).thenReturn(Optional.of(chequing));
        }

        @Test
        void freezeAndUnfreezeAreAudited() {
            assertThat(admin.freeze("admin@banklite.ca", 10L, "Suspected fraud").status()).isEqualTo(AccountStatus.FROZEN);
            verify(auditService).record(eq("admin@banklite.ca"), eq(AuditAction.ACCOUNT_FROZEN), contains("Suspected fraud"));
            assertThat(admin.unfreeze("admin@banklite.ca", 10L).status()).isEqualTo(AccountStatus.ACTIVE);
            verify(auditService).record(eq("admin@banklite.ca"), eq(AuditAction.ACCOUNT_UNFROZEN), anyString());
        }

        @Test
        void freezingTwiceOrUnfreezingAnActiveAccountIsRejected() {
            assertThatThrownBy(() -> admin.unfreeze("a", 10L)).isInstanceOf(BusinessRuleException.class);
            admin.freeze("a", 10L, null);
            assertThatThrownBy(() -> admin.freeze("a", 10L, null)).isInstanceOf(BusinessRuleException.class);
        }

        @Test
        void unknownAccountIsNotFound() {
            when(accountRepository.findByIdForUpdate(99L)).thenReturn(Optional.empty());
            assertThatThrownBy(() -> admin.freeze("a", 99L, null)).isInstanceOf(ResourceNotFoundException.class);
        }

        @Test
        void customersListShowsAccountsAndLockState() {
            ana.registerFailedLogin(1, TestData.NOW.plus(Duration.ofMinutes(5)));
            when(accountRepository.findAll()).thenReturn(List.of(chequing));
            when(userRepository.findByRoleOrderByLastNameAsc(Role.CUSTOMER)).thenReturn(List.of(ana));
            var customers = admin.customers();
            assertThat(customers).hasSize(1);
            assertThat(customers.get(0).locked()).isTrue();
            assertThat(customers.get(0).accounts()).extracting("id").containsExactly(10L);
        }

        @Test
        void unlockClearsLockout() {
            ana.registerFailedLogin(1, TestData.NOW.plus(Duration.ofMinutes(5)));
            when(userRepository.findById(1L)).thenReturn(Optional.of(ana));
            admin.unlockUser("admin@banklite.ca", 1L);
            assertThat(ana.isLocked(TestData.NOW)).isFalse();
        }

        @Test
        void auditLogPageSizeIsCapped() {
            when(auditService.search(any(), any())).thenAnswer(inv -> new PageImpl<AuditLog>(List.of(), inv.getArgument(1, Pageable.class), 0));
            assertThat(admin.auditLogs(null, -1, 5000).size()).isEqualTo(100);
            assertThat(admin.auditLogs("LOGIN_FAILED", 0, 0).size()).isEqualTo(1);
        }
    }

    @Nested
    class Payees {
        PayeeService payees;

        @BeforeEach
        void setUp() {
            payees = new PayeeService(payeeRepository, billPaymentRepository, userRepository, auditService, TestData.fixedClock());
        }

        @Test
        void addsPayee() {
            when(userRepository.findById(1L)).thenReturn(Optional.of(ana));
            when(payeeRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));
            var payee = payees.add(1L, new PayeeRequest(" Rogers ", "Telecom", "123456789"));
            assertThat(payee.name()).isEqualTo("Rogers");
            verify(auditService).record("ana@test.ca", AuditAction.PAYEE_ADDED, "Rogers");
        }

        @Test
        void duplicatePayeeIsRejected() {
            when(payeeRepository.existsByOwnerIdAndNameIgnoreCaseAndPayeeAccountNumber(1L, "Rogers", "123456789")).thenReturn(true);
            assertThatThrownBy(() -> payees.add(1L, new PayeeRequest("Rogers", "Telecom", "123456789")))
                    .isInstanceOf(BusinessRuleException.class);
        }

        @Test
        void payeeWithScheduledPaymentsCannotBeDeleted() {
            Payee p = new Payee(ana, "Rogers", "Telecom", "123456789", TestData.NOW);
            when(payeeRepository.findByIdAndOwnerId(3L, 1L)).thenReturn(Optional.of(p));
            when(billPaymentRepository.existsByPayeeIdAndStatus(3L, BillPaymentStatus.SCHEDULED)).thenReturn(true);
            assertThatThrownBy(() -> payees.delete(1L, 3L)).isInstanceOf(BusinessRuleException.class);
            verify(payeeRepository, never()).delete(any());
        }

        @Test
        void unusedPayeeCanBeDeleted() {
            Payee p = new Payee(ana, "Rogers", "Telecom", "123456789", TestData.NOW);
            when(payeeRepository.findByIdAndOwnerId(3L, 1L)).thenReturn(Optional.of(p));
            payees.delete(1L, 3L);
            verify(payeeRepository).delete(p);
        }

        @Test
        void suggestedBillersIncludeCommonCanadianCompanies() {
            assertThat(PayeeService.BILLERS).extracting("name").contains("Hydro One", "Rogers", "Enbridge Gas");
        }
    }
}
