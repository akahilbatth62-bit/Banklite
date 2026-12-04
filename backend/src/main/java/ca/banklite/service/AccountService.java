package ca.banklite.service;

import ca.banklite.domain.Account;
import ca.banklite.domain.AccountType;
import ca.banklite.domain.User;
import ca.banklite.exception.ResourceNotFoundException;
import ca.banklite.repository.AccountRepository;
import ca.banklite.web.dto.AccountDtos.AccountResponse;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.util.List;

/**
 * A @Service holds business logic. Controllers stay thin (HTTP in/out), repositories only talk to
 * the database, and services sit in between - the same split as routes / services / models in Express.
 */
@Service
public class AccountService {

    private final AccountRepository accountRepository;
    private final AccountNumberGenerator numberGenerator;
    private final Clock clock;

    // Constructor injection: Spring sees the parameters and passes in the matching beans.
    public AccountService(AccountRepository accountRepository, AccountNumberGenerator numberGenerator, Clock clock) {
        this.accountRepository = accountRepository;
        this.numberGenerator = numberGenerator;
        this.clock = clock;
    }

    @Transactional
    public Account openAccount(User owner, AccountType type) {
        return accountRepository.save(new Account(numberGenerator.next(), type, owner, clock.instant()));
    }

    @Transactional(readOnly = true)
    public List<AccountResponse> listForUser(Long userId) {
        return accountRepository.findByOwnerIdOrderByTypeAscIdAsc(userId).stream()
                .map(AccountResponse::from)
                .toList();
    }

    @Transactional(readOnly = true)
    public AccountResponse getForUser(Long userId, Long accountId) {
        return AccountResponse.from(requireOwned(userId, accountId));
    }

    /**
     * Returns 404 (not 403) for someone else's account: we don't even confirm that it exists.
     * This prevents "IDOR" attacks where a user walks through /api/accounts/1, /2, /3...
     */
    @Transactional(readOnly = true)
    public Account requireOwned(Long userId, Long accountId) {
        return accountRepository.findById(accountId)
                .filter(a -> a.isOwnedBy(userId))
                .orElseThrow(() -> new ResourceNotFoundException("Account"));
    }
}
