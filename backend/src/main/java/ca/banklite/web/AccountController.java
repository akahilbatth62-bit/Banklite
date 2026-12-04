package ca.banklite.web;

import ca.banklite.domain.TransactionType;
import ca.banklite.security.AuthenticatedUser;
import ca.banklite.service.AccountService;
import ca.banklite.service.TransactionQueryService;
import ca.banklite.service.TransactionService;
import ca.banklite.web.dto.AccountDtos.*;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/accounts")
@Tag(name = "Accounts")
public class AccountController {

    private final AccountService accountService;
    private final TransactionQueryService queryService;
    private final TransactionService transactionService;

    public AccountController(AccountService accountService, TransactionQueryService queryService,
                            TransactionService transactionService) {
        this.accountService = accountService;
        this.queryService = queryService;
        this.transactionService = transactionService;
    }

    @GetMapping
    @Operation(summary = "List my accounts")
    public List<AccountResponse> list(@AuthenticationPrincipal AuthenticatedUser me) {
        return accountService.listForUser(me.id());
    }

    @GetMapping("/limits")
    @Operation(summary = "Remaining daily limit for transfers to other customers")
    public Map<String, BigDecimal> limits(@AuthenticationPrincipal AuthenticatedUser me) {
        return Map.of("remainingDailyExternalTransfer", transactionService.remainingDailyLimit(me.id()));
    }

    @GetMapping("/{id}")
    @Operation(summary = "Account details")
    public AccountResponse get(@AuthenticationPrincipal AuthenticatedUser me, @PathVariable Long id) {
        return accountService.getForUser(me.id(), id);
    }

    @GetMapping("/{id}/transactions")
    @Operation(summary = "Transaction history with optional filters, newest first")
    public PageResponse<TransactionResponse> history(
            @AuthenticationPrincipal AuthenticatedUser me, @PathVariable Long id,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            @RequestParam(required = false) TransactionType type,
            @RequestParam(required = false) BigDecimal minAmount,
            @RequestParam(required = false) BigDecimal maxAmount,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return queryService.history(me.id(), id, new TransactionFilter(from, to, type, minAmount, maxAmount), page, size);
    }

    @GetMapping(value = "/{id}/transactions/export", produces = "text/csv")
    @Operation(summary = "Export filtered history as CSV")
    public ResponseEntity<byte[]> export(
            @AuthenticationPrincipal AuthenticatedUser me, @PathVariable Long id,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            @RequestParam(required = false) TransactionType type,
            @RequestParam(required = false) BigDecimal minAmount,
            @RequestParam(required = false) BigDecimal maxAmount) {
        String csv = queryService.exportCsv(me.id(), id, new TransactionFilter(from, to, type, minAmount, maxAmount));
        String filename = "banklite-transactions-" + id + "-" + LocalDate.now() + ".csv";
        return ResponseEntity.ok()
                .contentType(new MediaType("text", "csv", StandardCharsets.UTF_8))
                .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.attachment().filename(filename).build().toString())
                .body(csv.getBytes(StandardCharsets.UTF_8));
    }
}
