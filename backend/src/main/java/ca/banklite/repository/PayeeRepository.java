package ca.banklite.repository;

import ca.banklite.domain.Payee;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface PayeeRepository extends JpaRepository<Payee, Long> {
    List<Payee> findByOwnerIdOrderByNameAsc(Long ownerId);

    Optional<Payee> findByIdAndOwnerId(Long id, Long ownerId);

    boolean existsByOwnerIdAndNameIgnoreCaseAndPayeeAccountNumber(Long ownerId, String name, String payeeAccountNumber);
}
