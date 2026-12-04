package ca.banklite.unit;

import ca.banklite.domain.*;
import ca.banklite.exception.BadRequestException;
import ca.banklite.repository.TransactionRepository;
import ca.banklite.service.AccountService;
import ca.banklite.service.TransactionQueryService;
import ca.banklite.support.TestData;
import ca.banklite.web.dto.AccountDtos.TransactionFilter;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@Tag("unit")
@ExtendWith(MockitoExtension.class)
class TransactionQueryServiceTest {

    private static final TransactionFilter NO_FILTER = new TransactionFilter(null, null, null, null, null);

    @Mock TransactionRepository transactionRepository;
    @Mock AccountService accountService;
    TransactionQueryService service;
    Account chequing;

    @BeforeEach
    void setUp() {
        service = new TransactionQueryService(transactionRepository, accountService, TestData.properties());
        chequing = TestData.account(10, TestData.customer(1, "Ana"), AccountType.CHEQUING, "100.00");
        lenient().when(accountService.requireOwned(1L, 10L)).thenReturn(chequing);
    }

    @SuppressWarnings("unchecked")
    private void repositoryReturns(List<Transaction> rows) {
        when(transactionRepository.findAll(any(Specification.class), any(Pageable.class)))
                .thenAnswer(inv -> new PageImpl<>(rows, inv.getArgument(1, Pageable.class), rows.size()));
    }

    @Test
    void historyMapsPageMetadata() {
        repositoryReturns(List.of(new Transaction(chequing, TransactionType.DEPOSIT, new BigDecimal("5.00"),
                new BigDecimal("105.00"), "Deposit", null, "ref", false, TestData.NOW)));
        var page = service.history(1L, 10L, NO_FILTER, 0, 20);
        assertThat(page.totalElements()).isEqualTo(1);
        assertThat(page.content().get(0).amount()).isEqualByComparingTo("5.00");
        assertThat(page.size()).isEqualTo(20);
    }

    @Test
    void invalidPagingIsRejected() {
        assertThatThrownBy(() -> service.history(1L, 10L, NO_FILTER, -1, 20)).isInstanceOf(BadRequestException.class);
        assertThatThrownBy(() -> service.history(1L, 10L, NO_FILTER, 0, 0)).isInstanceOf(BadRequestException.class);
        assertThatThrownBy(() -> service.history(1L, 10L, NO_FILTER, 0, 101)).isInstanceOf(BadRequestException.class);
    }

    @Test
    void invertedDateRangeIsRejected() {
        var filter = new TransactionFilter(LocalDate.of(2026, 3, 10), LocalDate.of(2026, 3, 1), null, null, null);
        assertThatThrownBy(() -> service.history(1L, 10L, filter, 0, 20)).isInstanceOf(BadRequestException.class);
    }

    @Test
    void invertedOrNegativeAmountRangeIsRejected() {
        assertThatThrownBy(() -> service.buildSpecForTest(new TransactionFilter(null, null, null, new BigDecimal("50"), new BigDecimal("10"))))
                .isInstanceOf(BadRequestException.class);
        assertThatThrownBy(() -> service.buildSpecForTest(new TransactionFilter(null, null, null, new BigDecimal("-1"), null)))
                .isInstanceOf(BadRequestException.class);
    }

    @Test
    void csvHasHeaderSignedAmountsLocalTimeAndEscapedText() {
        repositoryReturns(List.of(
                new Transaction(chequing, TransactionType.WITHDRAWAL, new BigDecimal("40.00"), new BigDecimal("60.00"),
                        "=HYPERLINK(\"http://evil\")", "ATM, Queen St", "ref-1", false, TestData.NOW),
                new Transaction(chequing, TransactionType.DEPOSIT, new BigDecimal("12.50"), new BigDecimal("100.00"),
                        "Payroll", null, "ref-2", false, TestData.NOW)));

        String[] lines = service.exportCsv(1L, 10L, NO_FILTER).split("\r\n");

        assertThat(lines[0]).isEqualTo("Date,Type,Description,Counterparty,Amount,Balance After,Reference");
        assertThat(lines[1]).isEqualTo("2026-03-12 14:00,WITHDRAWAL,\"'=HYPERLINK(\"\"http://evil\"\")\",\"ATM, Queen St\",-40.00,60.00,ref-1");
        assertThat(lines[2]).isEqualTo("2026-03-12 14:00,DEPOSIT,Payroll,,12.50,100.00,ref-2");
    }
}
