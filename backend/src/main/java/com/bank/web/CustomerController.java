package com.bank.web;

import com.bank.dto.Dtos.*;
import com.bank.security.BankPrincipal;
import com.bank.service.*;
import jakarta.validation.Valid;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import java.time.LocalDate;
import java.util.List;

@RestController
@RequestMapping("/api")
public class CustomerController {
    private final CustomerService customers;
    private final AccountService accounts;
    private final TransactionService txns;

    public CustomerController(CustomerService customers, AccountService accounts, TransactionService txns) {
        this.customers = customers; this.accounts = accounts; this.txns = txns;
    }

    @GetMapping("/me")
    public CustomerDto me(@AuthenticationPrincipal BankPrincipal p) {
        return CustomerDto.of(customers.get(AccessGuard.requireCustomer(p)));
    }

    @GetMapping("/accounts")
    public List<AccountDto> myAccounts(@AuthenticationPrincipal BankPrincipal p) {
        return accounts.forCustomer(AccessGuard.requireCustomer(p)).stream().map(AccountDto::of).toList();
    }

    @PostMapping("/accounts")
    @ResponseStatus(HttpStatus.CREATED)
    public AccountDto open(@AuthenticationPrincipal BankPrincipal p, @Valid @RequestBody OpenAccountRequest r) {
        return AccountDto.of(accounts.open(AccessGuard.requireCustomer(p), r.type()));
    }

    @GetMapping("/accounts/{id}")
    public AccountDto get(@AuthenticationPrincipal BankPrincipal p, @PathVariable Long id) {
        var a = accounts.get(id);
        AccessGuard.requireOwner(p, a);
        return AccountDto.of(a);
    }

    @GetMapping("/accounts/{id}/mini-statement")
    public List<TransactionDto> mini(@AuthenticationPrincipal BankPrincipal p, @PathVariable Long id,
                                     @RequestParam(defaultValue = "10") int limit) {
        AccessGuard.requireOwner(p, accounts.get(id));
        return txns.miniStatement(id, limit).stream().map(TransactionDto::of).toList();
    }

    @GetMapping("/accounts/{id}/statement")
    public StatementDto statement(@AuthenticationPrincipal BankPrincipal p, @PathVariable Long id,
                                  @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
                                  @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {
        if (to.isBefore(from)) throw BusinessException.badRequest("'to' must be on or after 'from'");
        var a = accounts.get(id);
        AccessGuard.requireOwner(p, a);
        return txns.statement(a, from, to);
    }
}
