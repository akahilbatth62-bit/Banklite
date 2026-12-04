package ca.banklite.repository;

import ca.banklite.domain.Account;
import ca.banklite.domain.AccountType;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface AccountRepository extends JpaRepository<Account, Long> {

    List<Account> findByOwnerIdOrderByTypeAscIdAsc(Long ownerId);

    Optional<Account> findFirstByOwnerIdAndTypeOrderByIdAsc(Long ownerId, AccountType type);

    /** Returns ids only, so no Account entity is loaded before we lock it (see TransactionService). */
    @Query("select a.id from Account a where a.owner.id = :ownerId and a.type = :type order by a.id")
    List<Long> findIdsByOwnerAndType(@Param("ownerId") Long ownerId, @Param("type") AccountType type);

    boolean existsByAccountNumber(String accountNumber);

    /**
     * SELECT ... FOR UPDATE: locks the row until our DB transaction ends, so two concurrent
     * withdrawals can't both read "balance = 100" and both succeed.
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select a from Account a where a.id = :id")
    Optional<Account> findByIdForUpdate(@Param("id") Long id);
}
