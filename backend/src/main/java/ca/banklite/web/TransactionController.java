package ca.banklite.web;

import ca.banklite.security.AuthenticatedUser;
import ca.banklite.service.IdempotencyService;
import ca.banklite.service.TransactionService;
import ca.banklite.web.dto.AccountDtos.TransactionResponse;
import ca.banklite.web.dto.MoneyDtos.CashRequest;
import ca.banklite.web.dto.MoneyDtos.TransferRequest;
import ca.banklite.web.dto.MoneyDtos.TransferResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/transactions")
@Tag(name = "Money movement")
public class TransactionController {

    public static final String IDEMPOTENCY_HEADER = "Idempotency-Key";
    public static final String REPLAYED_HEADER = "Idempotent-Replayed";

    private final TransactionService transactionService;
    private final IdempotencyService idempotencyService;

    public TransactionController(TransactionService transactionService, IdempotencyService idempotencyService) {
        this.transactionService = transactionService;
        this.idempotencyService = idempotencyService;
    }

    @PostMapping("/deposit")
    @Operation(summary = "Deposit simulated money (Idempotency-Key optional)")
    public ResponseEntity<TransactionResponse> deposit(@AuthenticationPrincipal AuthenticatedUser me,
                                                       @RequestHeader(value = IDEMPOTENCY_HEADER, required = false) String key,
                                                       @Valid @RequestBody CashRequest request) {
        return respond(idempotencyService.execute(me.id(), key, TransactionService.OP_DEPOSIT, request, TransactionResponse.class,
                () -> transactionService.deposit(me.id(), request, key)));
    }

    @PostMapping("/withdraw")
    @Operation(summary = "Withdraw (Idempotency-Key optional)")
    public ResponseEntity<TransactionResponse> withdraw(@AuthenticationPrincipal AuthenticatedUser me,
                                                        @RequestHeader(value = IDEMPOTENCY_HEADER, required = false) String key,
                                                        @Valid @RequestBody CashRequest request) {
        return respond(idempotencyService.execute(me.id(), key, TransactionService.OP_WITHDRAW, request, TransactionResponse.class,
                () -> transactionService.withdraw(me.id(), request, key)));
    }

    @PostMapping("/transfer")
    @Operation(summary = "Transfer to my own account (toAccountId) or another customer (toEmail). Idempotency-Key REQUIRED.")
    public ResponseEntity<TransferResponse> transfer(@AuthenticationPrincipal AuthenticatedUser me,
                                                     @RequestHeader(IDEMPOTENCY_HEADER) String key,
                                                     @Valid @RequestBody TransferRequest request) {
        return respond(idempotencyService.execute(me.id(), key, TransactionService.OP_TRANSFER, request, TransferResponse.class,
                () -> transactionService.transfer(me.id(), request, key)));
    }

    /** A replay returns the same status and body as the original, plus a header saying so. */
    private static <T> ResponseEntity<T> respond(IdempotencyService.Result<T> result) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .header(REPLAYED_HEADER, String.valueOf(result.replayed()))
                .body(result.body());
    }
}
