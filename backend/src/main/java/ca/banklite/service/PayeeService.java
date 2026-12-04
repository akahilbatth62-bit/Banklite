package ca.banklite.service;

import ca.banklite.domain.AuditAction;
import ca.banklite.domain.BillPaymentStatus;
import ca.banklite.domain.Payee;
import ca.banklite.domain.User;
import ca.banklite.exception.BusinessRuleException;
import ca.banklite.exception.ResourceNotFoundException;
import ca.banklite.repository.BillPaymentRepository;
import ca.banklite.repository.PayeeRepository;
import ca.banklite.repository.UserRepository;
import ca.banklite.web.dto.PayeeDtos.BillerSuggestion;
import ca.banklite.web.dto.PayeeDtos.PayeeRequest;
import ca.banklite.web.dto.PayeeDtos.PayeeResponse;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.util.List;

@Service
public class PayeeService {

    /** Common Canadian billers offered as suggestions in the UI. */
    public static final List<BillerSuggestion> BILLERS = List.of(
            new BillerSuggestion("Hydro One", "Utilities"),
            new BillerSuggestion("Toronto Hydro", "Utilities"),
            new BillerSuggestion("Enbridge Gas", "Utilities"),
            new BillerSuggestion("Rogers", "Telecom"),
            new BillerSuggestion("Bell Canada", "Telecom"),
            new BillerSuggestion("TELUS", "Telecom"),
            new BillerSuggestion("City of Toronto - Property Tax", "Government"),
            new BillerSuggestion("Canada Revenue Agency", "Government"),
            new BillerSuggestion("BankLite Visa", "Credit Card"));

    private final PayeeRepository payeeRepository;
    private final BillPaymentRepository billPaymentRepository;
    private final UserRepository userRepository;
    private final AuditService auditService;
    private final Clock clock;

    public PayeeService(PayeeRepository payeeRepository, BillPaymentRepository billPaymentRepository,
                        UserRepository userRepository, AuditService auditService, Clock clock) {
        this.payeeRepository = payeeRepository;
        this.billPaymentRepository = billPaymentRepository;
        this.userRepository = userRepository;
        this.auditService = auditService;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public List<PayeeResponse> list(Long userId) {
        return payeeRepository.findByOwnerIdOrderByNameAsc(userId).stream().map(PayeeResponse::from).toList();
    }

    @Transactional
    public PayeeResponse add(Long userId, PayeeRequest request) {
        String name = request.name().trim();
        if (payeeRepository.existsByOwnerIdAndNameIgnoreCaseAndPayeeAccountNumber(userId, name, request.payeeAccountNumber())) {
            throw new BusinessRuleException("You already have this payee");
        }
        User owner = userRepository.findById(userId).orElseThrow(() -> new ResourceNotFoundException("User"));
        Payee payee = payeeRepository.save(new Payee(owner, name, request.category().trim(),
                request.payeeAccountNumber(), clock.instant()));
        auditService.record(owner.getEmail(), AuditAction.PAYEE_ADDED, name);
        return PayeeResponse.from(payee);
    }

    @Transactional
    public void delete(Long userId, Long payeeId) {
        Payee payee = payeeRepository.findByIdAndOwnerId(payeeId, userId)
                .orElseThrow(() -> new ResourceNotFoundException("Payee"));
        if (billPaymentRepository.existsByPayeeIdAndStatus(payeeId, BillPaymentStatus.SCHEDULED)) {
            throw new BusinessRuleException("Cancel scheduled payments to this payee before removing it");
        }
        if (billPaymentRepository.existsByPayeeIdAndStatus(payeeId, BillPaymentStatus.PAID)
                || billPaymentRepository.existsByPayeeIdAndStatus(payeeId, BillPaymentStatus.FAILED)
                || billPaymentRepository.existsByPayeeIdAndStatus(payeeId, BillPaymentStatus.CANCELLED)) {
            throw new BusinessRuleException("Payees with payment history cannot be removed");
        }
        payeeRepository.delete(payee);
        auditService.record(payee.getOwner().getEmail(), AuditAction.PAYEE_REMOVED, payee.getName());
    }
}
