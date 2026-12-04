package ca.banklite.unit;

import ca.banklite.domain.*;
import ca.banklite.exception.*;
import ca.banklite.repository.AccountRepository;
import ca.banklite.repository.TransactionRepository;
import ca.banklite.repository.UserRepository;
import ca.banklite.service.AuditService;
import ca.banklite.service.IdempotencyService;
import ca.banklite.service.TransactionService;
import ca.banklite.support.TestData;
import ca.banklite.web.dto.MoneyDtos.CashRequest;
import ca.banklite.web.dto.MoneyDtos.TransferRequest;
import ca.banklite.web.dto.MoneyDtos.TransferResponse;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

/**
 * Unit tests: the service is tested ALONE. Repositories are Mockito mocks ("fake objects we
 * program"), so no database or Spring is started and each test runs in milliseconds.
 */
@Tag("unit")
@ExtendWith(MockitoExtension.class)
class TransactionServiceTest {

    @Mock AccountRepository accountRepository;
    @Mock TransactionRepository transactionRepository;
    @Mock UserRepository userRepository;
    @Mock IdempotencyService idempotencyService;
    @Mock AuditService auditService;

    TransactionService service;
    User ana;
    User ben;
    Account anaChequing;
    Account anaSavings;
    Account benChequing;

    @BeforeEach
    void setUp() {
        service = new TransactionService(accountRepository, transactionRepository, userRepository,
                idempotencyService, auditService, TestData.properties(), TestData.fixedClock());
        ana = TestData.customer(1, "Ana");
        ben = TestData.customer(2, "Ben");
        anaChequing = TestData.account(10, ana, AccountType.CHEQUING, "1000.00");
        anaSavings = TestData.account(11, ana, AccountType.SAVINGS, "500.00");
        benChequing = TestData.account(20, ben, AccountType.CHEQUING, "50.00");
        lenient().when(accountRepository.findByIdForUpdate(10L)).thenReturn(Optional.of(anaChequing));
        lenient().when(accountRepository.findByIdForUpdate(11L)).thenReturn(Optional.of(anaSavings));
        lenient().when(accountRepository.findByIdForUpdate(20L)).thenReturn(Optional.of(benChequing));
        lenient().when(transactionRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));
    }

    private TransferRequest ownTransfer(String amount) {
        return new TransferRequest(10L, 11L, null, new BigDecimal(amount), null);
    }

    private TransferRequest transferToBen(String amount) {
        return new TransferRequest(10L, null, "ben@test.ca", new BigDecimal(amount), "Lunch");
    }

    private void benIsARecipient() {
        when(userRepository.findByEmailIgnoreCase("ben@test.ca")).thenReturn(Optional.of(ben));
        when(accountRepository.findIdsByOwnerAndType(2L, AccountType.CHEQUING)).thenReturn(List.of(20L));
    }

    @Nested
    @DisplayName("deposit / withdraw")
    class Cash {
        @Test
        void depositIncreasesBalanceAndRecordsLedgerLine() {
            var response = service.deposit(1L, new CashRequest(10L, new BigDecimal("250.25"), null), "key-12345");

            assertThat(anaChequing.getBalance()).isEqualByComparingTo("1250.25");
            assertThat(response.type()).isEqualTo(TransactionType.DEPOSIT);
            assertThat(response.balanceAfter()).isEqualByComparingTo("1250.25");
            assertThat(response.description()).isEqualTo("Deposit");
            verify(idempotencyService).remember(eq(1L), eq("key-12345"), eq("deposit"), any(), eq(response));
        }

        @Test
        void withdrawMoreThanBalanceIsBlockedAndNothingSaved() {
            assertThatThrownBy(() -> service.withdraw(1L, new CashRequest(10L, new BigDecimal("1000.01"), null), null))
                    .isInstanceOf(InsufficientFundsException.class);
            assertThat(anaChequing.getBalance()).isEqualByComparingTo("1000.00");
            verify(transactionRepository, never()).save(any());
        }

        @Test
        void withdrawEntireBalanceIsAllowed() {
            var response = service.withdraw(1L, new CashRequest(10L, new BigDecimal("1000.00"), "Rent"), null);
            assertThat(response.balanceAfter()).isEqualByComparingTo("0.00");
            assertThat(response.description()).isEqualTo("Rent");
        }

        @Test
        void cannotDepositIntoSomeoneElsesAccount() {
            assertThatThrownBy(() -> service.deposit(1L, new CashRequest(20L, BigDecimal.TEN, null), null))
                    .isInstanceOf(ResourceNotFoundException.class);
            assertThat(benChequing.getBalance()).isEqualByComparingTo("50.00");
        }

        @Test
        void unknownAccountIsNotFound() {
            when(accountRepository.findByIdForUpdate(99L)).thenReturn(Optional.empty());
            assertThatThrownBy(() -> service.deposit(1L, new CashRequest(99L, BigDecimal.TEN, null), null))
                    .isInstanceOf(ResourceNotFoundException.class);
        }

        @ParameterizedTest(name = "amount {0} is rejected")
        @CsvSource({"0", "-5", "10.001", "10000.01"})
        void invalidAmountsAreRejectedBeforeTouchingTheAccount(String amount) {
            assertThatThrownBy(() -> service.deposit(1L, new CashRequest(10L, new BigDecimal(amount), null), null))
                    .isInstanceOf(InvalidAmountException.class);
            verifyNoInteractions(accountRepository);
        }

        @Test
        void maximumSingleTransactionIsInclusive() {
            service.deposit(1L, new CashRequest(10L, new BigDecimal("10000.00"), null), null);
            assertThat(anaChequing.getBalance()).isEqualByComparingTo("11000.00");
        }

        @Test
        void frozenAccountRejectsDeposit() {
            anaChequing.setStatus(AccountStatus.FROZEN);
            assertThatThrownBy(() -> service.deposit(1L, new CashRequest(10L, BigDecimal.ONE, null), null))
                    .isInstanceOf(AccountFrozenException.class);
        }
    }

    @Nested
    @DisplayName("transfers between own accounts")
    class OwnTransfers {
        @Test
        void movesMoneyAndWritesTwoLinkedLedgerLines() {
            TransferResponse response = service.transfer(1L, ownTransfer("200.00"), "key-12345");

            assertThat(anaChequing.getBalance()).isEqualByComparingTo("800.00");
            assertThat(anaSavings.getBalance()).isEqualByComparingTo("700.00");
            assertThat(response.external()).isFalse();
            assertThat(response.fromBalanceAfter()).isEqualByComparingTo("800.00");

            ArgumentCaptor<Transaction> captor = ArgumentCaptor.forClass(Transaction.class);
            verify(transactionRepository, times(2)).save(captor.capture());
            List<Transaction> lines = captor.getAllValues();
            assertThat(lines).extracting(Transaction::getType)
                    .containsExactly(TransactionType.TRANSFER_OUT, TransactionType.TRANSFER_IN);
            assertThat(lines.get(0).getReferenceId()).isEqualTo(lines.get(1).getReferenceId());
            verify(idempotencyService).remember(1L, "key-12345", "transfer", ownTransfer("200.00"), response);
        }

        @Test
        void ownTransfersDoNotCountTowardTheDailyLimit() {
            service.transfer(1L, ownTransfer("999.99"), "key-12345");
            verify(transactionRepository, never()).sumExternalTransfersSince(any(), any());
        }

        @Test
        void sameAccountIsRejected() {
            assertThatThrownBy(() -> service.transfer(1L, new TransferRequest(10L, 10L, null, BigDecimal.ONE, null), "key-12345"))
                    .isInstanceOf(BusinessRuleException.class).hasMessageContaining("same account");
        }

        @Test
        void locksAccountsInAscendingIdOrderToAvoidDeadlocks() {
            // Transfer from 11 -> 10 must still lock 10 first.
            service.transfer(1L, new TransferRequest(11L, 10L, null, BigDecimal.ONE, null), "key-12345");
            InOrder order = inOrder(accountRepository);
            order.verify(accountRepository).findByIdForUpdate(10L);
            order.verify(accountRepository).findByIdForUpdate(11L);
        }

        @Test
        void cannotTransferFromAnAccountYouDoNotOwn() {
            assertThatThrownBy(() -> service.transfer(1L, new TransferRequest(20L, 10L, null, BigDecimal.ONE, null), "key-12345"))
                    .isInstanceOf(ResourceNotFoundException.class);
            assertThat(benChequing.getBalance()).isEqualByComparingTo("50.00");
        }

        @Test
        void insufficientFundsLeavesBothBalancesUntouched() {
            assertThatThrownBy(() -> service.transfer(1L, ownTransfer("1000.01"), "key-12345"))
                    .isInstanceOf(InsufficientFundsException.class);
            assertThat(anaChequing.getBalance()).isEqualByComparingTo("1000.00");
            assertThat(anaSavings.getBalance()).isEqualByComparingTo("500.00");
        }
    }

    @Nested
    @DisplayName("transfers to another customer")
    class ExternalTransfers {
        @Test
        void sendsToRecipientsChequingAccount() {
            benIsARecipient();
            when(transactionRepository.sumExternalTransfersSince(eq(1L), any())).thenReturn(BigDecimal.ZERO);

            TransferResponse response = service.transfer(1L, transferToBen("75.00"), "key-12345");

            assertThat(benChequing.getBalance()).isEqualByComparingTo("125.00");
            assertThat(response.external()).isTrue();
            assertThat(response.recipientName()).isEqualTo("Ben Tester");
            assertThat(response.toAccount()).isEqualTo("****0020");
            verify(userRepository).findByIdForUpdate(1L); // serialises concurrent limit checks
        }

        @Test
        void exactlyReachingTheDailyLimitIsAllowed() {
            benIsARecipient();
            anaChequing.setBalance(new BigDecimal("5000.00"));
            when(transactionRepository.sumExternalTransfersSince(eq(1L), any())).thenReturn(new BigDecimal("2000.00"));

            service.transfer(1L, transferToBen("1000.00"), "key-12345");

            assertThat(benChequing.getBalance()).isEqualByComparingTo("1050.00");
        }

        @Test
        void oneCentOverTheDailyLimitIsBlocked() {
            benIsARecipient();
            anaChequing.setBalance(new BigDecimal("5000.00"));
            when(transactionRepository.sumExternalTransfersSince(eq(1L), any())).thenReturn(new BigDecimal("2000.00"));

            assertThatThrownBy(() -> service.transfer(1L, transferToBen("1000.01"), "key-12345"))
                    .isInstanceOf(DailyLimitExceededException.class)
                    .hasMessageContaining("Remaining today: $1000.00");
            assertThat(anaChequing.getBalance()).isEqualByComparingTo("5000.00");
        }

        @Test
        void dailyLimitWindowStartsAtMidnightTorontoTime() {
            benIsARecipient();
            when(transactionRepository.sumExternalTransfersSince(eq(1L), any())).thenReturn(BigDecimal.ZERO);
            service.transfer(1L, transferToBen("1.00"), "key-12345");

            ArgumentCaptor<Instant> since = ArgumentCaptor.forClass(Instant.class);
            verify(transactionRepository).sumExternalTransfersSince(eq(1L), since.capture());
            assertThat(since.getValue()).isEqualTo(LocalDate.of(2026, 3, 12).atStartOfDay(TestData.ZONE).toInstant());
        }

        @Test
        void unknownRecipientIsNotFound() {
            when(userRepository.findByEmailIgnoreCase("ben@test.ca")).thenReturn(Optional.empty());
            assertThatThrownBy(() -> service.transfer(1L, transferToBen("10.00"), "key-12345"))
                    .isInstanceOf(ResourceNotFoundException.class).hasMessageContaining("Recipient");
        }

        @Test
        void adminsCannotReceiveCustomerTransfers() {
            User admin = new User("ben@test.ca", "x", "Ad", "Min", Role.ADMIN, TestData.NOW);
            admin.setId(3L);
            when(userRepository.findByEmailIgnoreCase("ben@test.ca")).thenReturn(Optional.of(admin));
            assertThatThrownBy(() -> service.transfer(1L, transferToBen("10.00"), "key-12345"))
                    .isInstanceOf(ResourceNotFoundException.class);
        }

        @Test
        void sendingToYourOwnEmailIsRejected() {
            when(userRepository.findByEmailIgnoreCase("ben@test.ca")).thenReturn(Optional.of(ana));
            assertThatThrownBy(() -> service.transfer(1L, transferToBen("10.00"), "key-12345"))
                    .isInstanceOf(BusinessRuleException.class);
        }

        @Test
        void frozenRecipientAccountRollsBackTheDebitToo() {
            benIsARecipient();
            when(transactionRepository.sumExternalTransfersSince(eq(1L), any())).thenReturn(BigDecimal.ZERO);
            benChequing.setStatus(AccountStatus.FROZEN);

            assertThatThrownBy(() -> service.transfer(1L, transferToBen("10.00"), "key-12345"))
                    .isInstanceOf(AccountFrozenException.class);
            // In production @Transactional rolls the debit back; here we just check nothing was recorded.
            verify(transactionRepository, never()).save(any());
            verify(idempotencyService, never()).remember(any(), any(), any(), any(), any());
        }

        @Test
        void remainingDailyLimitNeverGoesNegative() {
            when(transactionRepository.sumExternalTransfersSince(eq(1L), any())).thenReturn(new BigDecimal("3500.00"));
            assertThat(service.remainingDailyLimit(1L)).isEqualByComparingTo("0.00");
            when(transactionRepository.sumExternalTransfersSince(eq(1L), any())).thenReturn(new BigDecimal("120.50"));
            assertThat(service.remainingDailyLimit(1L)).isEqualByComparingTo("2879.50");
        }
    }
}
