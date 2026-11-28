package com.bank.web;

import com.bank.dto.Dtos.*;
import com.bank.security.BankPrincipal;
import com.bank.service.*;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/transactions")
public class TransactionController {
    private final AccountService accounts;
    private final TransactionService txns;

    public TransactionController(AccountService accounts, TransactionService txns) {
        this.accounts = accounts; this.txns = txns;
    }

    @PostMapping("/deposit")
    @ResponseStatus(HttpStatus.CREATED)
    public TransactionDto deposit(@AuthenticationPrincipal BankPrincipal p, @Valid @RequestBody AmountRequest r) {
        AccessGuard.requireOwner(p, accounts.get(r.accountId()));
        return TransactionDto.of(txns.deposit(r.accountId(), r.amount(), r.description()));
    }

    @PostMapping("/withdraw")
    @ResponseStatus(HttpStatus.CREATED)
    public TransactionDto withdraw(@AuthenticationPrincipal BankPrincipal p, @Valid @RequestBody AmountRequest r) {
        AccessGuard.requireOwner(p, accounts.get(r.accountId()));
        return TransactionDto.of(txns.withdraw(r.accountId(), r.amount(), r.description()));
    }

    @PostMapping("/transfer")
    @ResponseStatus(HttpStatus.CREATED)
    public TransactionDto transfer(@AuthenticationPrincipal BankPrincipal p, @Valid @RequestBody TransferRequest r) {
        AccessGuard.requireOwner(p, accounts.get(r.fromAccountId()));
        return TransactionDto.of(txns.transfer(r.fromAccountId(), r.toAccountNumber().trim(), r.amount(), r.description()));
    }
}
