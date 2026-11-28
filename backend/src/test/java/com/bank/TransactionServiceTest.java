package com.bank;

import com.bank.domain.*;
import com.bank.domain.Enums.*;
import com.bank.dto.Dtos.RegisterRequest;
import com.bank.repo.*;
import com.bank.service.*;
import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.UUID;
import java.util.concurrent.*;
import static org.assertj.core.api.Assertions.*;

@SpringBootTest
class TransactionServiceTest {
    @Autowired CustomerService customers;
    @Autowired AccountService accounts;
    @Autowired TransactionService txns;
    @Autowired InterestService interest;
    @Autowired ReportService reports;
    @Autowired AccountRepository accountRepo;
    @Autowired JdbcTemplate jdbc;

    Account savings, current;

    @BeforeEach
    void setUp() {
        String u = UUID.randomUUID().toString().substring(0, 8);
        AppUser user = customers.register(new RegisterRequest("Test " + u, u + "@x.com", "9999999999", "user" + u, "secret1"));
        savings = accounts.open(user.getCustomer().getId(), AccountType.SAVINGS);
        current = accounts.open(user.getCustomer().getId(), AccountType.CURRENT);
    }

    private BigDecimal bal(Account a) { return accountRepo.findById(a.getId()).orElseThrow().getBalance(); }
    private static BigDecimal d(String s) { return new BigDecimal(s); }

    @Test
    void depositIncreasesBalanceAndRecordsBalanceAfter() {
        Transaction t = txns.deposit(savings.getId(), d("1000.50"), null);
        assertThat(bal(savings)).isEqualByComparingTo("1000.50");
        assertThat(t.getBalanceAfter()).isEqualByComparingTo("1000.50");
        assertThat(t.getType()).isEqualTo(TxnType.DEPOSIT);
    }

    @Test
    void withdrawBeyondBalanceIsRejected() {
        txns.deposit(savings.getId(), d("100"), null);
        assertThatThrownBy(() -> txns.withdraw(savings.getId(), d("100.01"), null))
                .isInstanceOf(BusinessException.class).hasMessageContaining("Insufficient funds");
        assertThat(bal(savings)).isEqualByComparingTo("100");
    }

    @Test
    void withdrawExactBalanceLeavesZero() {
        txns.deposit(savings.getId(), d("250"), null);
        txns.withdraw(savings.getId(), d("250"), null);
        assertThat(bal(savings)).isEqualByComparingTo("0");
    }

    @Test
    void transferMovesMoneyAndWritesBothLegs() {
        txns.deposit(savings.getId(), d("500"), null);
        Transaction out = txns.transfer(savings.getId(), current.getAccountNumber(), d("200"), "rent");
        assertThat(bal(savings)).isEqualByComparingTo("300");
        assertThat(bal(current)).isEqualByComparingTo("200");
        Integer legs = jdbc.queryForObject("select count(*) from transactions where reference = ?", Integer.class, out.getReference());
        assertThat(legs).isEqualTo(2);
    }

    @Test
    void transferWithInsufficientFundsChangesNothing() {
        txns.deposit(savings.getId(), d("50"), null);
        assertThatThrownBy(() -> txns.transfer(savings.getId(), current.getAccountNumber(), d("60"), null))
                .isInstanceOf(BusinessException.class);
        assertThat(bal(savings)).isEqualByComparingTo("50");
        assertThat(bal(current)).isEqualByComparingTo("0");
    }

    @Test
    void transferToSameAccountIsRejected() {
        txns.deposit(savings.getId(), d("50"), null);
        assertThatThrownBy(() -> txns.transfer(savings.getId(), savings.getAccountNumber(), d("10"), null))
                .hasMessageContaining("same account");
    }

    @Test
    void frozenAccountCannotTransact() {
        txns.deposit(savings.getId(), d("100"), null);
        accounts.changeStatus(savings.getId(), AccountStatus.FROZEN);
        assertThatThrownBy(() -> txns.withdraw(savings.getId(), d("10"), null)).hasMessageContaining("FROZEN");
        assertThatThrownBy(() -> txns.transfer(current.getId(), savings.getAccountNumber(), d("1"), null))
                .isInstanceOf(BusinessException.class);
    }

    @Test
    void closeRequiresZeroBalance() {
        txns.deposit(savings.getId(), d("10"), null);
        assertThatThrownBy(() -> accounts.changeStatus(savings.getId(), AccountStatus.CLOSED))
                .hasMessageContaining("zero");
        txns.withdraw(savings.getId(), d("10"), null);
        assertThat(accounts.changeStatus(savings.getId(), AccountStatus.CLOSED).getStatus()).isEqualTo(AccountStatus.CLOSED);
    }

    @Test
    void negativeOrFractionalPaiseAmountsRejected() {
        assertThatThrownBy(() -> txns.deposit(savings.getId(), d("-5"), null)).isInstanceOf(BusinessException.class);
        assertThatThrownBy(() -> txns.deposit(savings.getId(), d("1.001"), null)).isInstanceOf(BusinessException.class);
    }

    @Test
    void databaseRejectsNegativeBalanceDirectly() {
        assertThatThrownBy(() -> jdbc.update("update accounts set balance = -1 where id = ?", savings.getId()))
                .isInstanceOf(org.springframework.dao.DataIntegrityViolationException.class);
    }

    @Test
    void monthlyInterestFormula() {
        // 12000 * 4% / 12 = 40.00
        assertThat(InterestService.monthlyInterest(d("12000"), d("4.00"))).isEqualByComparingTo("40.00");
        // 1000.55 * 4 / 1200 = 3.335166.. -> 3.34
        assertThat(InterestService.monthlyInterest(d("1000.55"), d("4.00"))).isEqualByComparingTo("3.34");
    }

    @Test
    void interestJobCreditsSavingsOnlyAndIsIdempotent() {
        txns.deposit(savings.getId(), d("12000"), null);
        txns.deposit(current.getId(), d("12000"), null);
        YearMonth period = YearMonth.of(2001, 1); // unique period for this test
        jdbc.update("update accounts set opened_at = '2000-01-01' where id in (?, ?)", savings.getId(), current.getId());
        interest.runFor(period);
        interest.runFor(period); // second run must not double-credit
        assertThat(bal(savings)).isEqualByComparingTo("12040.00");
        assertThat(bal(current)).isEqualByComparingTo("12000");
    }

    @Test
    void runningBalanceWindowFunctionMatchesLedger() {
        txns.deposit(savings.getId(), d("100"), null);
        txns.withdraw(savings.getId(), d("30"), null);
        txns.transfer(savings.getId(), current.getAccountNumber(), d("20"), null);
        var rows = reports.runningBalance(savings.getId());
        assertThat(rows).hasSize(3);
        rows.forEach(r -> assertThat((BigDecimal) r.get("running_balance"))
                .isEqualByComparingTo((BigDecimal) r.get("balance_after")));
        assertThat(reports.topAccounts(5, 30)).isNotEmpty();
    }

    @Test
    void statementHasOpeningAndClosingBalance() {
        txns.deposit(savings.getId(), d("100"), null);
        txns.withdraw(savings.getId(), d("40"), null);
        var st = txns.statement(accountRepo.findById(savings.getId()).orElseThrow(), LocalDate.now(), LocalDate.now());
        assertThat(st.openingBalance()).isEqualByComparingTo("0");
        assertThat(st.closingBalance()).isEqualByComparingTo("60");
        assertThat(st.transactions()).hasSize(2);
    }

    @Test
    void concurrentWithdrawalsNeverOverdraw() throws Exception {
        txns.deposit(savings.getId(), d("100"), null);
        ExecutorService pool = Executors.newFixedThreadPool(8);
        var futures = new java.util.ArrayList<Future<Boolean>>();
        for (int i = 0; i < 20; i++) {
            futures.add(pool.submit(() -> {
                try { txns.withdraw(savings.getId(), d("10"), null); return true; }
                catch (Exception e) { return false; }
            }));
        }
        int ok = 0;
        for (var f : futures) if (f.get()) ok++;
        pool.shutdown();
        assertThat(ok).isEqualTo(10);
        assertThat(bal(savings)).isEqualByComparingTo("0");
    }

    @Test
    void interestIsNeverPaidForFutureMonthsOrBeforeAnAccountExisted() {   // issue #7
        txns.deposit(savings.getId(), d("12000"), null);
        assertThatThrownBy(() -> interest.runFor(YearMonth.now().plusMonths(1)))
                .isInstanceOf(BusinessException.class).hasMessageContaining("future");
        interest.runFor(YearMonth.of(2001, 2));      // savings was opened today, long after that month
        assertThat(bal(savings)).isEqualByComparingTo("12000");
    }

    @Test
    void theDatabaseRefusesASecondCreditForTheSameMonth() {   // issue #7: concurrent runs
        txns.deposit(savings.getId(), d("1200"), null);
        String ref = "INT-209901-" + savings.getId();
        txns.creditInterest(savings.getId(), d("4"), ref, "first run");
        assertThatThrownBy(() -> txns.creditInterest(savings.getId(), d("4"), ref, "second run"))
                .isInstanceOf(org.springframework.dao.DataIntegrityViolationException.class);
        assertThat(bal(savings)).isEqualByComparingTo("1204");
    }

    @Test
    void missingAndFrozenRecipientsGetTheSameAnswer() {   // issue #4
        txns.deposit(savings.getId(), d("100"), null);
        String missing = catchThrowable(() -> txns.transfer(savings.getId(), "SB0000000000", d("1"), null)).getMessage();
        accounts.changeStatus(current.getId(), AccountStatus.FROZEN);
        String frozen = catchThrowable(() -> txns.transfer(savings.getId(), current.getAccountNumber(), d("1"), null)).getMessage();
        assertThat(missing).isEqualTo(frozen).doesNotContain("FROZEN").doesNotContain(current.getAccountNumber());
        // with too little money the sender's own error comes first, so it can't be used to probe recipients
        assertThatThrownBy(() -> txns.transfer(savings.getId(), "SB0000000000", d("1000"), null)).hasMessageContaining("Insufficient");
    }
}
