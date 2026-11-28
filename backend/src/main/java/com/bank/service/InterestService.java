package com.bank.service;

import com.bank.domain.Account;
import com.bank.domain.Enums.*;
import com.bank.dto.Dtos.InterestRunResult;
import com.bank.repo.*;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.YearMonth;

/**
 * Simple monthly interest for SAVINGS accounts:
 *     interest = balance * (annualRate / 100) / 12, rounded HALF_EVEN to paise.
 * Idempotent per (account, month) via the reference "INT-yyyyMM-<accountId>", which a unique index on
 * (reference, txn_type) enforces, so even two runs at once never double-credit.
 * Only months up to the current one, and only from the month each account was opened.
 * Each account is credited in its own transaction, so one failure doesn't roll back the rest.
 */
@Service
public class InterestService {
    private static final Logger log = LoggerFactory.getLogger(InterestService.class);
    private static final BigDecimal TWELVE_HUNDRED = new BigDecimal("1200");

    private final AccountRepository accounts;
    private final TransactionRepository txns;
    private final TransactionService txnService;

    public InterestService(AccountRepository accounts, TransactionRepository txns, TransactionService txnService) {
        this.accounts = accounts; this.txns = txns; this.txnService = txnService;
    }

    public static BigDecimal monthlyInterest(BigDecimal balance, BigDecimal annualRatePct) {
        return balance.multiply(annualRatePct).divide(TWELVE_HUNDRED, 2, RoundingMode.HALF_EVEN);
    }

    @Scheduled(cron = "${app.interest.cron}")
    public void scheduledRun() {
        // credit interest for the month that just ended
        InterestRunResult r = runFor(YearMonth.now().minusMonths(1));
        log.info("Monthly interest run {}: {} accounts, total {}", r.period(), r.accountsCredited(), r.totalInterest());
    }

    public InterestRunResult runFor(YearMonth period) {
        if (period.isAfter(YearMonth.now()))
            throw BusinessException.badRequest("Interest can't be paid for a future month (" + period + ").");
        String tag = String.format("%d%02d", period.getYear(), period.getMonthValue());
        int count = 0;
        BigDecimal total = BigDecimal.ZERO;
        for (Account a : accounts.findByTypeAndStatus(AccountType.SAVINGS, AccountStatus.ACTIVE)) {
            String reference = "INT-" + tag + "-" + a.getId();
            if (period.isBefore(YearMonth.from(a.getOpenedAt()))) continue; // the account didn't exist yet
            if (txns.existsByReference(reference)) continue;
            BigDecimal interest = monthlyInterest(a.getBalance(), a.getInterestRate());
            if (interest.signum() <= 0) continue;
            try {
                txnService.creditInterest(a.getId(), interest, reference,
                        "Interest @" + a.getInterestRate() + "% p.a. for " + period);
                count++;
                total = total.add(interest);
            } catch (DataIntegrityViolationException e) {
                log.info("Interest for account {} in {} was credited by a concurrent run", a.getId(), period);
            } catch (RuntimeException e) {
                log.error("Interest credit failed for account {}", a.getId(), e);
            }
        }
        return new InterestRunResult(period.toString(), count, total);
    }
}
