package com.bank.repo;

import com.bank.domain.Transaction;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import java.time.LocalDateTime;
import java.util.List;

public interface TransactionRepository extends JpaRepository<Transaction, Long> {
    List<Transaction> findByAccountIdOrderByCreatedAtDescIdDesc(Long accountId, Pageable page);
    List<Transaction> findByAccountIdAndCreatedAtBetweenOrderByCreatedAtAscIdAsc(Long accountId, LocalDateTime from, LocalDateTime to);
    boolean existsByReference(String reference);
}
