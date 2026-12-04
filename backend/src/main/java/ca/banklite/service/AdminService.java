package ca.banklite.service;

import ca.banklite.domain.*;
import ca.banklite.exception.BusinessRuleException;
import ca.banklite.exception.ResourceNotFoundException;
import ca.banklite.repository.AccountRepository;
import ca.banklite.repository.UserRepository;
import ca.banklite.web.dto.AccountDtos.AccountResponse;
import ca.banklite.web.dto.AccountDtos.PageResponse;
import ca.banklite.web.dto.AdminDtos.AuditLogResponse;
import ca.banklite.web.dto.AdminDtos.CustomerResponse;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/** Back-office operations. Only reachable by ROLE_ADMIN (enforced in SecurityConfig). */
@Service
public class AdminService {

    private final UserRepository userRepository;
    private final AccountRepository accountRepository;
    private final AuditService auditService;
    private final Clock clock;

    public AdminService(UserRepository userRepository, AccountRepository accountRepository,
                        AuditService auditService, Clock clock) {
        this.userRepository = userRepository;
        this.accountRepository = accountRepository;
        this.auditService = auditService;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public List<CustomerResponse> customers() {
        // One query for all accounts, grouped in memory: avoids the "N+1 queries" problem.
        Map<Long, List<AccountResponse>> accountsByOwner = accountRepository.findAll().stream()
                .collect(Collectors.groupingBy(a -> a.getOwner().getId(),
                        Collectors.mapping(AccountResponse::from, Collectors.toList())));
        return userRepository.findByRoleOrderByLastNameAsc(Role.CUSTOMER).stream()
                .map(u -> new CustomerResponse(u.getId(), u.getEmail(), u.getFirstName(), u.getLastName(),
                        u.isLocked(clock.instant()), u.getCreatedAt(),
                        accountsByOwner.getOrDefault(u.getId(), List.of())))
                .toList();
    }

    @Transactional
    public AccountResponse freeze(String adminEmail, Long accountId, String reason) {
        Account account = accountRepository.findByIdForUpdate(accountId)
                .orElseThrow(() -> new ResourceNotFoundException("Account"));
        if (account.getStatus() == AccountStatus.FROZEN) {
            throw new BusinessRuleException("Account is already frozen");
        }
        account.setStatus(AccountStatus.FROZEN);
        auditService.record(adminEmail, AuditAction.ACCOUNT_FROZEN, account.getAccountNumber()
                + " (" + account.getOwner().getEmail() + ")" + (reason == null || reason.isBlank() ? "" : ": " + reason));
        return AccountResponse.from(account);
    }

    @Transactional
    public AccountResponse unfreeze(String adminEmail, Long accountId) {
        Account account = accountRepository.findByIdForUpdate(accountId)
                .orElseThrow(() -> new ResourceNotFoundException("Account"));
        if (account.getStatus() == AccountStatus.ACTIVE) {
            throw new BusinessRuleException("Account is not frozen");
        }
        account.setStatus(AccountStatus.ACTIVE);
        auditService.record(adminEmail, AuditAction.ACCOUNT_UNFROZEN,
                account.getAccountNumber() + " (" + account.getOwner().getEmail() + ")");
        return AccountResponse.from(account);
    }

    @Transactional
    public void unlockUser(String adminEmail, Long userId) {
        User user = userRepository.findById(userId).orElseThrow(() -> new ResourceNotFoundException("User"));
        user.resetFailedLogins();
        auditService.record(adminEmail, AuditAction.USER_UNLOCKED, user.getEmail());
    }

    @Transactional(readOnly = true)
    public PageResponse<AuditLogResponse> auditLogs(String action, int page, int size) {
        int safeSize = Math.min(Math.max(size, 1), 100);
        return PageResponse.from(auditService.search(action, PageRequest.of(Math.max(page, 0), safeSize)),
                AuditLogResponse::from);
    }
}
