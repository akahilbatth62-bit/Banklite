package ca.banklite.unit;

import ca.banklite.domain.*;
import ca.banklite.exception.*;
import ca.banklite.repository.*;
import ca.banklite.service.AuditService;
import ca.banklite.service.BillPaymentService;
import ca.banklite.support.TestData;
import ca.banklite.web.dto.PayeeDtos.BillPaymentRequest;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionStatus;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@Tag("unit")
@ExtendWith(MockitoExtension.class)
class BillPaymentServiceTest {

    static final LocalDate TODAY = LocalDate.of(2026, 3, 12);

    @Mock BillPaymentRepository billPaymentRepository;
    @Mock PayeeRepository payeeRepository;
    @Mock AccountRepository accountRepository;
    @Mock TransactionRepository transactionRepository;
    @Mock AuditService auditService;
    @Mock PlatformTransactionManager transactionManager;

    BillPaymentService service;
    User ana;
    Account chequing;
    Payee hydro;

    @BeforeEach
    void setUp() {
        lenient().when(transactionManager.getTransaction(any())).thenReturn(mock(TransactionStatus.class));
        service = new BillPaymentService(billPaymentRepository, payeeRepository, accountRepository, transactionRepository,
                auditService, TestData.properties(), TestData.fixedClock(), transactionManager);
        ana = TestData.customer(1, "Ana");
        chequing = TestData.account(10, ana, AccountType.CHEQUING, "200.00");
        hydro = new Payee(ana, "Hydro One", "Utilities", "1234567890", TestData.NOW);
        hydro.setId(5L);
        lenient().when(payeeRepository.findByIdAndOwnerId(5L, 1L)).thenReturn(Optional.of(hydro));
        lenient().when(accountRepository.findByIdForUpdate(10L)).thenReturn(Optional.of(chequing));
        lenient().when(billPaymentRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));
    }

    private BillPaymentRequest request(String amount, LocalDate date) {
        return new BillPaymentRequest(5L, 10L, new BigDecimal(amount), date);
    }

    @Test
    void paymentDatedTodayIsPaidImmediately() {
        var response = service.schedule(1L, request("80.00", TODAY));
        assertThat(response.status()).isEqualTo(BillPaymentStatus.PAID);
        assertThat(chequing.getBalance()).isEqualByComparingTo("120.00");
        verify(transactionRepository).save(any(Transaction.class));
    }

    @Test
    void futurePaymentIsOnlyScheduled() {
        var response = service.schedule(1L, request("80.00", TODAY.plusDays(3)));
        assertThat(response.status()).isEqualTo(BillPaymentStatus.SCHEDULED);
        assertThat(chequing.getBalance()).isEqualByComparingTo("200.00");
        verify(transactionRepository, never()).save(any());
    }

    @Test
    void pastDateIsRejected() {
        assertThatThrownBy(() -> service.schedule(1L, request("80.00", TODAY.minusDays(1))))
                .isInstanceOf(BusinessRuleException.class).hasMessageContaining("past");
    }

    @Test
    void moreThanOneYearAheadIsRejected() {
        service.schedule(1L, request("1.00", TODAY.plusDays(365))); // boundary: allowed
        assertThatThrownBy(() -> service.schedule(1L, request("1.00", TODAY.plusDays(366))))
                .isInstanceOf(BusinessRuleException.class);
    }

    @Test
    void immediatePaymentWithInsufficientFundsFails() {
        assertThatThrownBy(() -> service.schedule(1L, request("200.01", TODAY)))
                .isInstanceOf(InsufficientFundsException.class);
    }

    @Test
    void cannotPayFromAFrozenAccount() {
        chequing.setStatus(AccountStatus.FROZEN);
        assertThatThrownBy(() -> service.schedule(1L, request("10.00", TODAY.plusDays(2))))
                .isInstanceOf(AccountFrozenException.class);
    }

    @Test
    void amountAboveSingleTransactionMaximumIsRejected() {
        assertThatThrownBy(() -> service.schedule(1L, request("10000.01", TODAY.plusDays(2))))
                .isInstanceOf(InvalidAmountException.class);
    }

    @Test
    void someoneElsesPayeeIsNotFound() {
        when(payeeRepository.findByIdAndOwnerId(5L, 2L)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> service.schedule(2L, request("10.00", TODAY)))
                .isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    void onlyScheduledPaymentsCanBeCancelled() {
        BillPayment scheduled = new BillPayment(ana, hydro, chequing, BigDecimal.TEN, TODAY.plusDays(2), TestData.NOW);
        when(billPaymentRepository.findByIdAndOwnerId(1L, 1L)).thenReturn(Optional.of(scheduled));
        assertThat(service.cancel(1L, 1L).status()).isEqualTo(BillPaymentStatus.CANCELLED);
        assertThatThrownBy(() -> service.cancel(1L, 1L)).isInstanceOf(BusinessRuleException.class);
    }

    @Test
    void nightlyJobPaysDuePaymentsAndMarksUnfundedOnesFailed() {
        BillPayment affordable = new BillPayment(ana, hydro, chequing, new BigDecimal("150.00"), TODAY, TestData.NOW);
        affordable.setId(1L);
        BillPayment tooBig = new BillPayment(ana, hydro, chequing, new BigDecimal("150.00"), TODAY, TestData.NOW);
        tooBig.setId(2L);
        when(billPaymentRepository.findByStatusAndScheduledDateLessThanEqualOrderByIdAsc(BillPaymentStatus.SCHEDULED, TODAY))
                .thenReturn(List.of(affordable, tooBig));
        when(billPaymentRepository.findById(1L)).thenReturn(Optional.of(affordable));
        when(billPaymentRepository.findById(2L)).thenReturn(Optional.of(tooBig));

        int processed = service.processDuePayments();

        assertThat(processed).isEqualTo(2);
        assertThat(affordable.getStatus()).isEqualTo(BillPaymentStatus.PAID);
        assertThat(tooBig.getStatus()).isEqualTo(BillPaymentStatus.FAILED);
        assertThat(tooBig.getFailureReason()).contains("Insufficient funds");
        assertThat(chequing.getBalance()).isEqualByComparingTo("50.00");
    }
}
