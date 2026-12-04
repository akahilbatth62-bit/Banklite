package ca.banklite.integration;

import ca.banklite.exception.BankingException;
import ca.banklite.exception.InsufficientFundsException;
import ca.banklite.repository.AccountRepository;
import ca.banklite.repository.TransactionRepository;
import ca.banklite.service.IdempotencyService;
import ca.banklite.service.TransactionService;
import ca.banklite.web.dto.MoneyDtos.CashRequest;
import ca.banklite.web.dto.MoneyDtos.TransferRequest;
import ca.banklite.web.dto.MoneyDtos.TransferResponse;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Import;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.stream.Collectors;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The scariest bugs in banking only appear under concurrency. These tests fire many requests at
 * the same instant against real PostgreSQL and check the money still adds up.
 */
@Import(IntegrationFixtures.class)
class TransferConcurrencyIT extends PostgresIntegrationTestBase {

    @Autowired TransactionService transactionService;
    @Autowired IdempotencyService idempotencyService;
    @Autowired AccountRepository accountRepository;
    @Autowired TransactionRepository transactionRepository;
    @Autowired IntegrationFixtures fixtures;

    /** Runs all tasks at (nearly) the same moment using a starting gate. */
    private static <T> List<Future<T>> runConcurrently(int threads, Callable<T> task) throws InterruptedException {
        ExecutorService pool = Executors.newFixedThreadPool(threads);
        CountDownLatch gate = new CountDownLatch(1);
        List<Future<T>> futures = new ArrayList<>();
        for (int i = 0; i < threads; i++) {
            futures.add(pool.submit(() -> {
                gate.await();
                return task.call();
            }));
        }
        gate.countDown();
        pool.shutdown();
        assertThat(pool.awaitTermination(60, TimeUnit.SECONDS)).isTrue();
        return futures;
    }

    @Test
    @DisplayName("TC-INT-01 20 parallel $10 withdrawals from a $100 account: exactly 10 succeed, never negative")
    void parallelWithdrawalsNeverOverdraw() throws Exception {
        var c = fixtures.customer("100.00", "0.00");
        AtomicInteger insufficient = new AtomicInteger();

        List<Future<Boolean>> results = runConcurrently(20, () -> {
            try {
                transactionService.withdraw(c.user().getId(), new CashRequest(c.chequing().getId(), new BigDecimal("10.00"), null), null);
                return true;
            } catch (InsufficientFundsException e) {
                insufficient.incrementAndGet();
                return false;
            }
        });

        long succeeded = results.stream().filter(f -> {
            try { return f.get(); } catch (Exception e) { throw new IllegalStateException(e); }
        }).count();
        assertThat(succeeded).isEqualTo(10);
        assertThat(insufficient).hasValue(10);
        assertThat(accountRepository.findById(c.chequing().getId()).orElseThrow().getBalance()).isEqualByComparingTo("0.00");
        assertThat(transactionRepository.countByAccountId(c.chequing().getId())).isEqualTo(10);
    }

    @Test
    @DisplayName("TC-INT-02 Opposite-direction transfers in parallel don't deadlock and conserve money")
    void opposingTransfersDoNotDeadlock() throws Exception {
        var c = fixtures.customer("1000.00", "1000.00");
        AtomicInteger counter = new AtomicInteger();

        List<Future<TransferResponse>> results = runConcurrently(20, () -> {
            boolean even = counter.getAndIncrement() % 2 == 0;
            var req = even
                    ? new TransferRequest(c.chequing().getId(), c.savings().getId(), null, new BigDecimal("7.00"), null)
                    : new TransferRequest(c.savings().getId(), c.chequing().getId(), null, new BigDecimal("3.00"), null);
            return transactionService.transfer(c.user().getId(), req, null);
        });
        for (Future<TransferResponse> f : results) {
            assertThat(f.get().status()).isEqualTo("COMPLETED"); // a deadlock would surface as an exception here
        }

        BigDecimal chequing = accountRepository.findById(c.chequing().getId()).orElseThrow().getBalance();
        BigDecimal savings = accountRepository.findById(c.savings().getId()).orElseThrow().getBalance();
        assertThat(chequing.add(savings)).isEqualByComparingTo("2000.00"); // money is conserved
        assertThat(chequing).isEqualByComparingTo("960.00");               // 1000 - 10*7 + 10*3
    }

    @Test
    @DisplayName("TC-INT-03 10 identical double-submits with one Idempotency-Key move money exactly once")
    void concurrentDuplicateSubmitsMoveMoneyOnce() throws Exception {
        var c = fixtures.customer("500.00", "0.00");
        var request = new TransferRequest(c.chequing().getId(), c.savings().getId(), null, new BigDecimal("100.00"), null);
        String key = "double-click-" + c.user().getId();

        List<Future<IdempotencyService.Result<TransferResponse>>> results = runConcurrently(10, () ->
                idempotencyService.execute(c.user().getId(), key, TransactionService.OP_TRANSFER, request, TransferResponse.class,
                        () -> transactionService.transfer(c.user().getId(), request, key)));

        Set<String> references = results.stream().map(f -> {
            try { return f.get().body().referenceId(); } catch (Exception e) { throw new IllegalStateException(e); }
        }).collect(Collectors.toSet());
        long originals = results.stream().filter(f -> {
            try { return !f.get().replayed(); } catch (Exception e) { throw new IllegalStateException(e); }
        }).count();

        assertThat(references).hasSize(1);   // everybody got the same answer
        assertThat(originals).isEqualTo(1);  // ...but only one request really executed
        assertThat(accountRepository.findById(c.chequing().getId()).orElseThrow().getBalance()).isEqualByComparingTo("400.00");
        assertThat(accountRepository.findById(c.savings().getId()).orElseThrow().getBalance()).isEqualByComparingTo("100.00");
    }

    @Test
    @DisplayName("TC-INT-04 A failing transfer rolls back completely (atomicity)")
    void failedTransferRollsBack() {
        var c = fixtures.customer("100.00", "0.00");
        try {
            // destination frozen: the debit happens first in memory, then the credit throws
            var savings = accountRepository.findById(c.savings().getId()).orElseThrow();
            savings.setStatus(ca.banklite.domain.AccountStatus.FROZEN);
            accountRepository.save(savings);
            transactionService.transfer(c.user().getId(),
                    new TransferRequest(c.chequing().getId(), c.savings().getId(), null, new BigDecimal("40.00"), null), null);
        } catch (BankingException expected) {
            assertThat(expected.getCode()).isEqualTo("ACCOUNT_FROZEN");
        }
        assertThat(accountRepository.findById(c.chequing().getId()).orElseThrow().getBalance()).isEqualByComparingTo("100.00");
        assertThat(transactionRepository.countByAccountId(c.chequing().getId())).isZero();
    }
}
