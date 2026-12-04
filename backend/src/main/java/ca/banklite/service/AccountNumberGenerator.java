package ca.banklite.service;

import ca.banklite.repository.AccountRepository;
import org.springframework.stereotype.Component;

import java.security.SecureRandom;

/** Canadian-style "transit-account" numbers, e.g. 00412-7351902. Transit 00412 = BankLite main branch. */
@Component
public class AccountNumberGenerator {

    static final String TRANSIT = "00412";
    private final SecureRandom random = new SecureRandom();
    private final AccountRepository accountRepository;

    public AccountNumberGenerator(AccountRepository accountRepository) {
        this.accountRepository = accountRepository;
    }

    public String next() {
        for (int attempt = 0; attempt < 20; attempt++) {
            String candidate = TRANSIT + "-" + String.format("%07d", random.nextInt(10_000_000));
            if (!accountRepository.existsByAccountNumber(candidate)) {
                return candidate;
            }
        }
        throw new IllegalStateException("Could not generate a unique account number");
    }
}
