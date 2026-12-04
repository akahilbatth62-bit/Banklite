package ca.banklite.integration;

import ca.banklite.domain.*;
import ca.banklite.repository.AccountRepository;
import ca.banklite.repository.UserRepository;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

/** Creates committed test data in its own transaction (so concurrent threads can see it). */
@Component
public class IntegrationFixtures {

    private final UserRepository users;
    private final AccountRepository accounts;

    public IntegrationFixtures(UserRepository users, AccountRepository accounts) {
        this.users = users;
        this.accounts = accounts;
    }

    public record Customer(User user, Account chequing, Account savings) {}

    @Transactional
    public Customer customer(String chequingBalance, String savingsBalance) {
        String unique = UUID.randomUUID().toString().substring(0, 8);
        User user = users.save(new User("it-" + unique + "@test.ca", "x", "It", unique, Role.CUSTOMER, Instant.now()));
        Account chequing = new Account("00412-" + unique.hashCode() % 1000 + unique.substring(0, 4), AccountType.CHEQUING, user, Instant.now());
        chequing.setBalance(new BigDecimal(chequingBalance));
        Account savings = new Account("00412-S" + unique.substring(0, 7), AccountType.SAVINGS, user, Instant.now());
        savings.setBalance(new BigDecimal(savingsBalance));
        return new Customer(user, accounts.save(chequing), accounts.save(savings));
    }
}
