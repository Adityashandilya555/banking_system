package com.bank.service;

import com.bank.domain.*;
import com.bank.domain.Enums.*;
import com.bank.dto.Dtos.*;
import com.bank.repo.*;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

/**
 * All money movement goes through here. Each operation:
 *  1. takes a row lock (SELECT ... FOR UPDATE) on every account it touches,
 *     in ascending id order so concurrent transfers can't deadlock,
 *  2. validates status + funds (no overdraft),
 *  3. updates balances and writes ledger rows in the same DB transaction.
 * The DB CHECK (balance >= 0) is the last line of defence.
 */
@Service
public class TransactionService {
    private final AccountRepository accounts;
    private final TransactionRepository txns;

    public TransactionService(AccountRepository accounts, TransactionRepository txns) {
        this.accounts = accounts; this.txns = txns;
    }

    @Transactional
    public Transaction deposit(Long accountId, BigDecimal amount, String description) {
        requirePositive(amount);
        Account a = lock(accountId);
        requireActive(a);
        a.credit(amount);
        return txns.save(new Transaction(a, TxnType.DEPOSIT, amount, ref("DEP"), null, orDefault(description, "Cash deposit")));
    }

    @Transactional
    public Transaction withdraw(Long accountId, BigDecimal amount, String description) {
        requirePositive(amount);
        Account a = lock(accountId);
        requireActive(a);
        requireFunds(a, amount);
        a.debit(amount);
        return txns.save(new Transaction(a, TxnType.WITHDRAWAL, amount, ref("WDL"), null, orDefault(description, "Cash withdrawal")));
    }

    /** One answer for a missing, frozen or closed recipient: other customers' account status isn't the caller's to learn. */
    static final String RECIPIENT_PROBLEM = "This transfer can't be completed. Check the recipient's account number.";

    @Transactional
    public Transaction transfer(Long fromId, String toAccountNumber, BigDecimal amount, String description) {
        requirePositive(amount);
        Account toLookup = accounts.findByAccountNumber(toAccountNumber).orElse(null);
        if (toLookup != null && toLookup.getId().equals(fromId)) throw BusinessException.badRequest("Cannot transfer to the same account");

        // lock in a stable order to avoid deadlocks
        Account from, to = null;
        if (toLookup == null) from = lock(fromId);
        else if (fromId < toLookup.getId()) { from = lock(fromId); to = lock(toLookup.getId()); }
        else { to = lock(toLookup.getId()); from = lock(fromId); }

        // the sender's own checks come first, so a short balance can't be used to probe whether a recipient exists
        requireActive(from);
        requireFunds(from, amount);
        if (to == null || to.getStatus() != AccountStatus.ACTIVE) throw BusinessException.badRequest(RECIPIENT_PROBLEM);

        String reference = ref("TRF");
        String desc = orDefault(description, "Fund transfer");
        from.debit(amount);
        Transaction out = txns.save(new Transaction(from, TxnType.TRANSFER_OUT, amount, reference, to.getAccountNumber(), desc));
        to.credit(amount);
        txns.save(new Transaction(to, TxnType.TRANSFER_IN, amount, reference, from.getAccountNumber(), desc));
        return out;
    }

    /** Credits interest to a single account; used by the monthly job. */
    @Transactional
    public Transaction creditInterest(Long accountId, BigDecimal amount, String reference, String description) {
        Account a = lock(accountId);
        a.credit(amount);
        return txns.save(new Transaction(a, TxnType.INTEREST, amount, reference, null, description));
    }

    @Transactional(readOnly = true)
    public List<Transaction> miniStatement(Long accountId, int limit) {
        return txns.findByAccountIdOrderByCreatedAtDescIdDesc(accountId, PageRequest.of(0, Math.min(Math.max(limit, 1), 100)));
    }

    @Transactional(readOnly = true)
    public StatementDto statement(Account account, LocalDate from, LocalDate to) {
        LocalDateTime start = from.atStartOfDay();
        LocalDateTime end = to.plusDays(1).atStartOfDay().minusNanos(1);
        List<Transaction> list = txns.findByAccountIdAndCreatedAtBetweenOrderByCreatedAtAscIdAsc(account.getId(), start, end);
        BigDecimal opening, closing;
        if (list.isEmpty()) {
            opening = closing = balanceAsOf(account, start);
        } else {
            Transaction first = list.get(0);
            opening = signed(first).negate().add(first.getBalanceAfter());
            closing = list.get(list.size() - 1).getBalanceAfter();
        }
        return new StatementDto(AccountDto.of(account), opening, closing, list.stream().map(TransactionDto::of).toList());
    }

    private BigDecimal balanceAsOf(Account account, LocalDateTime instant) {
        List<Transaction> before = txns.findByAccountIdAndCreatedAtBetweenOrderByCreatedAtAscIdAsc(
                account.getId(), LocalDateTime.of(1970, 1, 1, 0, 0), instant);
        return before.isEmpty() ? BigDecimal.ZERO : before.get(before.size() - 1).getBalanceAfter();
    }

    public static BigDecimal signed(Transaction t) {
        return switch (t.getType()) {
            case WITHDRAWAL, TRANSFER_OUT -> t.getAmount().negate();
            default -> t.getAmount();
        };
    }

    private Account lock(Long id) {
        return accounts.lockById(id).orElseThrow(() -> BusinessException.notFound("Account not found: " + id));
    }
    private static void requireActive(Account a) {
        if (a.getStatus() != AccountStatus.ACTIVE)
            throw BusinessException.badRequest("Account " + a.getAccountNumber() + " is " + a.getStatus());
    }
    private static void requireFunds(Account a, BigDecimal amount) {
        if (a.getBalance().compareTo(amount) < 0)
            throw BusinessException.badRequest("Insufficient funds: available " + a.getBalance() + ", requested " + amount);
    }
    private static void requirePositive(BigDecimal amount) {
        if (amount == null || amount.signum() <= 0) throw BusinessException.badRequest("Amount must be positive");
        if (amount.scale() > 2) throw BusinessException.badRequest("Amount can have at most 2 decimal places");
    }
    private static String orDefault(String s, String d) { return s == null || s.isBlank() ? d : s.trim(); }
    private static String ref(String prefix) {
        return prefix + "-" + UUID.randomUUID().toString().replace("-", "").substring(0, 12).toUpperCase();
    }
}
