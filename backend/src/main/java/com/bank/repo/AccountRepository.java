package com.bank.repo;

import com.bank.domain.Account;
import com.bank.domain.Enums;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.*;
import org.springframework.data.repository.query.Param;
import java.util.List;
import java.util.Optional;

public interface AccountRepository extends JpaRepository<Account, Long> {
    List<Account> findByCustomerIdOrderByIdAsc(Long customerId);
    Optional<Account> findByAccountNumber(String accountNumber);
    List<Account> findByTypeAndStatus(Enums.AccountType type, Enums.AccountStatus status);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select a from Account a where a.id = :id")
    Optional<Account> lockById(@Param("id") Long id);

    @Query("select a from Account a join fetch a.customer order by a.id")
    List<Account> findAllWithCustomer();
}
