package com.bank.web;

import com.bank.domain.Enums.*;
import com.bank.dto.Dtos.*;
import com.bank.service.*;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import com.bank.security.BankPrincipal;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import java.time.format.DateTimeParseException;
import java.time.Year;
import java.time.YearMonth;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/admin")
public class AdminController {
    private static final Logger log = LoggerFactory.getLogger(AdminController.class);
    private final CustomerService customers;
    private final AccountService accounts;
    private final InterestService interest;
    private final ReportService reports;
    private final TransactionService txns;

    public AdminController(CustomerService customers, AccountService accounts, InterestService interest, ReportService reports,
                           TransactionService txns) {
        this.customers = customers; this.accounts = accounts; this.interest = interest; this.reports = reports; this.txns = txns;
    }

    @GetMapping("/customers")
    public List<CustomerDto> customers() { return customers.all().stream().map(CustomerDto::of).toList(); }

    @PostMapping("/customers")
    @ResponseStatus(HttpStatus.CREATED)
    public CustomerDto onboard(@Valid @RequestBody RegisterRequest r) {
        return CustomerDto.of(customers.register(r).getCustomer());
    }

    @GetMapping("/customers/{id}/accounts")
    public List<AccountDto> customerAccounts(@PathVariable Long id) {
        return accounts.forCustomer(id).stream().map(AccountDto::of).toList();
    }

    @PostMapping("/customers/{id}/accounts")
    @ResponseStatus(HttpStatus.CREATED)
    public AccountDto openFor(@PathVariable Long id, @Valid @RequestBody OpenAccountRequest r) {
        return AccountDto.of(accounts.open(id, r.type()));
    }

    @GetMapping("/accounts")
    public List<AccountDto> accounts() { return accounts.all().stream().map(AccountDto::of).toList(); }

    @PatchMapping("/accounts/{id}/freeze")
    public AccountDto freeze(@PathVariable Long id) { return AccountDto.of(accounts.changeStatus(id, AccountStatus.FROZEN)); }

    @PatchMapping("/accounts/{id}/unfreeze")
    public AccountDto unfreeze(@PathVariable Long id) { return AccountDto.of(accounts.changeStatus(id, AccountStatus.ACTIVE)); }

    @PatchMapping("/accounts/{id}/close")
    public AccountDto close(@PathVariable Long id) { return AccountDto.of(accounts.changeStatus(id, AccountStatus.CLOSED)); }

    /** Cash paid in at a branch. Staff only: customers can't credit their own accounts. */
    @PostMapping("/deposits")
    @ResponseStatus(HttpStatus.CREATED)
    public TransactionDto deposit(@Valid @RequestBody AmountRequest r) {
        return TransactionDto.of(txns.deposit(r.accountId(), r.amount(), r.description()));
    }

    /** Manually trigger the interest job, e.g. ?period=2026-10 (defaults to last month; future months are refused). */
    @PostMapping("/interest/run")
    public InterestRunResult runInterest(@AuthenticationPrincipal BankPrincipal p, @RequestParam(required = false) String period) {
        YearMonth ym;
        try { ym = period == null ? YearMonth.now().minusMonths(1) : YearMonth.parse(period); }
        catch (DateTimeParseException e) { throw BusinessException.badRequest("period must look like 2026-10"); }
        InterestRunResult r = interest.runFor(ym);
        log.info("Interest run for {} by admin '{}': {} accounts, total {}", ym, p.username(), r.accountsCredited(), r.totalInterest());
        return r;
    }

    @GetMapping("/reports/running-balance/{accountId}")
    public List<Map<String, Object>> runningBalance(@PathVariable Long accountId) {
        accounts.get(accountId);
        return reports.runningBalance(accountId);
    }

    @GetMapping("/reports/monthly-interest")
    public List<Map<String, Object>> monthlyInterest(@RequestParam(required = false) Integer year) {
        return reports.monthlyInterest(year == null ? Year.now().getValue() : year);
    }

    @GetMapping("/reports/overview")
    public Map<String, Object> overview(@RequestParam(defaultValue = "30") int days) {
        return reports.overview(Math.min(Math.max(days, 1), 365));
    }

    @GetMapping("/reports/top-accounts")
    public List<Map<String, Object>> topAccounts(@RequestParam(defaultValue = "5") int n,
                                                 @RequestParam(defaultValue = "30") int days) {
        return reports.topAccounts(Math.min(Math.max(n, 1), 100), Math.min(Math.max(days, 1), 3650));
    }
}
