package ca.banklite.unit;

import ca.banklite.domain.Account;
import ca.banklite.domain.AccountStatus;
import ca.banklite.domain.AccountType;
import ca.banklite.exception.AccountFrozenException;
import ca.banklite.exception.InsufficientFundsException;
import ca.banklite.support.TestData;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@Tag("unit")
class AccountTest {

    private Account account;

    @BeforeEach
    void setUp() {
        account = TestData.account(1, TestData.customer(1, "Ana"), AccountType.CHEQUING, "100.00");
    }

    @Test
    void debitOfExactBalanceLeavesZero() {
        account.debit(new BigDecimal("100.00"));
        assertThat(account.getBalance()).isEqualByComparingTo("0.00");
    }

    @Test
    void debitOneCentMoreThanBalanceIsRejected() {
        assertThatThrownBy(() -> account.debit(new BigDecimal("100.01")))
                .isInstanceOf(InsufficientFundsException.class)
                .hasMessageContaining("0001"); // last 4 digits only, never the full number
        assertThat(account.getBalance()).isEqualByComparingTo("100.00");
    }

    @Test
    void frozenAccountCannotBeDebitedOrCredited() {
        account.setStatus(AccountStatus.FROZEN);
        assertThatThrownBy(() -> account.debit(BigDecimal.ONE)).isInstanceOf(AccountFrozenException.class);
        assertThatThrownBy(() -> account.credit(BigDecimal.ONE)).isInstanceOf(AccountFrozenException.class);
    }

    @Test
    void creditAddsExactly() {
        account.credit(new BigDecimal("0.10"));
        account.credit(new BigDecimal("0.20"));
        assertThat(account.getBalance()).isEqualByComparingTo("100.30");
    }

    @Test
    void masksAccountNumberAndHasFriendlyName() {
        assertThat(account.getMaskedNumber()).isEqualTo("****0001");
        assertThat(account.getDisplayName()).isEqualTo("Chequing");
        account.setNickname("Bills");
        assertThat(account.getDisplayName()).isEqualTo("Bills");
    }
}
