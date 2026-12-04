package ca.banklite.repository;

import ca.banklite.domain.Transaction;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

/** JpaSpecificationExecutor lets us build dynamic WHERE clauses for the history filters. */
public interface TransactionRepository extends JpaRepository<Transaction, Long>, JpaSpecificationExecutor<Transaction> {

    /** Total sent to other customers since a moment (start of today, bank time). */
    @Query("""
            select coalesce(sum(t.amount), 0) from Transaction t
            where t.account.owner.id = :ownerId
              and t.type = ca.banklite.domain.TransactionType.TRANSFER_OUT
              and t.externalTransfer = true
              and t.createdAt >= :since
            """)
    BigDecimal sumExternalTransfersSince(@Param("ownerId") Long ownerId, @Param("since") Instant since);

    List<Transaction> findByReferenceId(String referenceId);

    long countByAccountId(Long accountId);
}
