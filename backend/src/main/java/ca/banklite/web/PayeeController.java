package ca.banklite.web;

import ca.banklite.security.AuthenticatedUser;
import ca.banklite.service.BillPaymentService;
import ca.banklite.service.PayeeService;
import ca.banklite.web.dto.PayeeDtos.*;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api")
@Tag(name = "Bill payments")
public class PayeeController {

    private final PayeeService payeeService;
    private final BillPaymentService billPaymentService;

    public PayeeController(PayeeService payeeService, BillPaymentService billPaymentService) {
        this.payeeService = payeeService;
        this.billPaymentService = billPaymentService;
    }

    @GetMapping("/payees")
    public List<PayeeResponse> payees(@AuthenticationPrincipal AuthenticatedUser me) {
        return payeeService.list(me.id());
    }

    @GetMapping("/payees/billers")
    @Operation(summary = "Suggested Canadian billers")
    public List<BillerSuggestion> billers() {
        return PayeeService.BILLERS;
    }

    @PostMapping("/payees")
    @ResponseStatus(HttpStatus.CREATED)
    public PayeeResponse addPayee(@AuthenticationPrincipal AuthenticatedUser me, @Valid @RequestBody PayeeRequest request) {
        return payeeService.add(me.id(), request);
    }

    @DeleteMapping("/payees/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deletePayee(@AuthenticationPrincipal AuthenticatedUser me, @PathVariable Long id) {
        payeeService.delete(me.id(), id);
    }

    @GetMapping("/bill-payments")
    public List<BillPaymentResponse> billPayments(@AuthenticationPrincipal AuthenticatedUser me) {
        return billPaymentService.list(me.id());
    }

    @PostMapping("/bill-payments")
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Schedule a one-time bill payment (today = paid immediately)")
    public BillPaymentResponse schedule(@AuthenticationPrincipal AuthenticatedUser me,
                                        @Valid @RequestBody BillPaymentRequest request) {
        return billPaymentService.schedule(me.id(), request);
    }

    @PostMapping("/bill-payments/{id}/cancel")
    public BillPaymentResponse cancel(@AuthenticationPrincipal AuthenticatedUser me, @PathVariable Long id) {
        return billPaymentService.cancel(me.id(), id);
    }
}
