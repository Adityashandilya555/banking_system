package com.bank.web;

import com.bank.domain.Enums.*;
import com.bank.dto.Dtos.*;
import com.bank.service.*;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;
import java.time.Year;
import java.time.YearMonth;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/admin")
public class AdminController {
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

    /** Manually trigger the interest job, e.g. ?period=2026-10 (defaults to last month). */
    @PostMapping("/interest/run")
    public InterestRunResult runInterest(@RequestParam(required = false) String period) {
        YearMonth ym = period == null ? YearMonth.now().minusMonths(1) : YearMonth.parse(period);
        return interest.runFor(ym);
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
