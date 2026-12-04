package ca.banklite.repository;

import ca.banklite.domain.Role;
import ca.banklite.domain.User;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

/**
 * Spring Data generates the implementation of this interface at runtime. The method NAME is the
 * query: findByEmailIgnoreCase becomes "select ... where lower(email) = lower(?)".
 */
public interface UserRepository extends JpaRepository<User, Long> {
    Optional<User> findByEmailIgnoreCase(String email);

    boolean existsByEmailIgnoreCase(String email);

    /** Serialises a customer's external transfers so two parallel requests can't both pass the daily-limit check. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select u from User u where u.id = :id")
    Optional<User> findByIdForUpdate(@Param("id") Long id);

    List<User> findByRoleOrderByLastNameAsc(Role role);
}
