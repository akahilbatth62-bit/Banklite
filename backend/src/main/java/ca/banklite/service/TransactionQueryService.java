package ca.banklite.service;

import ca.banklite.config.BankliteProperties;
import ca.banklite.domain.Account;
import ca.banklite.domain.Transaction;
import ca.banklite.exception.BadRequestException;
import ca.banklite.repository.TransactionRepository;
import ca.banklite.web.dto.AccountDtos.PageResponse;
import ca.banklite.web.dto.AccountDtos.TransactionFilter;
import ca.banklite.web.dto.AccountDtos.TransactionResponse;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.format.DateTimeFormatter;
import java.util.List;

/** Read side: transaction history with filters + pagination, and CSV export. */
@Service
public class TransactionQueryService {

    public static final int MAX_PAGE_SIZE = 100;
    static final int MAX_EXPORT_ROWS = 10_000;
    private static final Sort NEWEST_FIRST = Sort.by(Sort.Order.desc("createdAt"), Sort.Order.desc("id"));

    private final TransactionRepository transactionRepository;
    private final AccountService accountService;
    private final BankliteProperties properties;

    public TransactionQueryService(TransactionRepository transactionRepository, AccountService accountService,
                                   BankliteProperties properties) {
        this.transactionRepository = transactionRepository;
        this.accountService = accountService;
        this.properties = properties;
    }

    @Transactional(readOnly = true)
    public PageResponse<TransactionResponse> history(Long userId, Long accountId, TransactionFilter filter,
                                                     int page, int size) {
        if (page < 0 || size < 1 || size > MAX_PAGE_SIZE) {
            throw new BadRequestException("page must be >= 0 and size between 1 and " + MAX_PAGE_SIZE);
        }
        Account account = accountService.requireOwned(userId, accountId);
        Pageable pageable = PageRequest.of(page, size, NEWEST_FIRST);
        return PageResponse.from(transactionRepository.findAll(buildSpec(account.getId(), filter), pageable),
                TransactionResponse::from);
    }

    @Transactional(readOnly = true)
    public String exportCsv(Long userId, Long accountId, TransactionFilter filter) {
        Account account = accountService.requireOwned(userId, accountId);
        List<Transaction> rows = transactionRepository
                .findAll(buildSpec(account.getId(), filter), PageRequest.of(0, MAX_EXPORT_ROWS, NEWEST_FIRST))
                .getContent();
        DateTimeFormatter fmt = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm").withZone(properties.zone());
        StringBuilder csv = new StringBuilder("Date,Type,Description,Counterparty,Amount,Balance After,Reference\r\n");
        for (Transaction t : rows) {
            // Signed amount (-50.00 for money out) so the file sums correctly in Excel.
            BigDecimal signed = t.getType().isDebit() ? t.getAmount().negate() : t.getAmount();
            csv.append(String.join(",",
                    fmt.format(t.getCreatedAt()),
                    t.getType().name(),
                    CsvUtils.textCell(t.getDescription()),
                    CsvUtils.textCell(t.getCounterparty()),
                    signed.toPlainString(),
                    t.getBalanceAfter().toPlainString(),
                    t.getReferenceId())).append("\r\n");
        }
        return csv.toString();
    }

    /**
     * Builds the WHERE clause piece by piece; null filters are simply skipped. Specifications are
     * type-safe, so there's no string-concatenated SQL and therefore no SQL injection.
     */
    Specification<Transaction> buildSpec(Long accountId, TransactionFilter f) {
        validate(f);
        var zone = properties.zone();
        Specification<Transaction> spec = (root, q, cb) -> cb.equal(root.get("account").get("id"), accountId);
        if (f.from() != null) {
            var start = f.from().atStartOfDay(zone).toInstant();
            spec = spec.and((root, q, cb) -> cb.greaterThanOrEqualTo(root.get("createdAt"), start));
        }
        if (f.to() != null) {
            // "to" is inclusive for the user, so compare with the start of the NEXT day.
            var end = f.to().plusDays(1).atStartOfDay(zone).toInstant();
            spec = spec.and((root, q, cb) -> cb.lessThan(root.get("createdAt"), end));
        }
        if (f.type() != null) {
            spec = spec.and((root, q, cb) -> cb.equal(root.get("type"), f.type()));
        }
        if (f.minAmount() != null) {
            spec = spec.and((root, q, cb) -> cb.greaterThanOrEqualTo(root.get("amount"), f.minAmount()));
        }
        if (f.maxAmount() != null) {
            spec = spec.and((root, q, cb) -> cb.lessThanOrEqualTo(root.get("amount"), f.maxAmount()));
        }
        return spec;
    }

    /** Visible for unit tests: validates the filter and builds the specification. */
    public Specification<Transaction> buildSpecForTest(TransactionFilter filter) {
        return buildSpec(0L, filter);
    }

    private static void validate(TransactionFilter f) {
        if (f.from() != null && f.to() != null && f.from().isAfter(f.to())) {
            throw new BadRequestException("'from' date must be on or before 'to' date");
        }
        if (f.minAmount() != null && f.minAmount().signum() < 0 || f.maxAmount() != null && f.maxAmount().signum() < 0) {
            throw new BadRequestException("Amount filters cannot be negative");
        }
        if (f.minAmount() != null && f.maxAmount() != null && f.minAmount().compareTo(f.maxAmount()) > 0) {
            throw new BadRequestException("minAmount must be less than or equal to maxAmount");
        }
    }
}
