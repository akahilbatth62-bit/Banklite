package ca.banklite.repository;

import ca.banklite.domain.BillPayment;
import ca.banklite.domain.BillPaymentStatus;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

public interface BillPaymentRepository extends JpaRepository<BillPayment, Long> {
    List<BillPayment> findByOwnerIdOrderByScheduledDateDescIdDesc(Long ownerId);

    Optional<BillPayment> findByIdAndOwnerId(Long id, Long ownerId);

    List<BillPayment> findByStatusAndScheduledDateLessThanEqualOrderByIdAsc(BillPaymentStatus status, LocalDate date);

    boolean existsByPayeeIdAndStatus(Long payeeId, BillPaymentStatus status);
}
