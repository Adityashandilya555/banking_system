package com.bank.service;

import com.bank.domain.*;
import com.bank.domain.Enums.*;
import com.bank.repo.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.math.BigDecimal;
import java.security.SecureRandom;
import java.util.List;

@Service
public class AccountService {
    public static final BigDecimal SAVINGS_RATE = new BigDecimal("4.00"); // % per annum
    private static final SecureRandom RNG = new SecureRandom();

    private final AccountRepository accounts;
    private final CustomerService customers;

    public AccountService(AccountRepository accounts, CustomerService customers) {
        this.accounts = accounts; this.customers = customers;
    }

    @Transactional
    public Account open(Long customerId, AccountType type) {
        Customer c = customers.get(customerId);
        BigDecimal rate = type == AccountType.SAVINGS ? SAVINGS_RATE : BigDecimal.ZERO;
        return accounts.save(new Account(newAccountNumber(type), c, type, rate));
    }

    @Transactional(readOnly = true)
    public Account get(Long id) {
        return accounts.findById(id).orElseThrow(() -> BusinessException.notFound("Account not found"));
    }

    @Transactional(readOnly = true)
    public List<Account> forCustomer(Long customerId) { return accounts.findByCustomerIdOrderByIdAsc(customerId); }

    @Transactional(readOnly = true)
    public List<Account> all() { return accounts.findAllWithCustomer(); }

    @Transactional
    public Account changeStatus(Long id, AccountStatus target) {
        Account a = accounts.lockById(id).orElseThrow(() -> BusinessException.notFound("Account not found"));
        if (a.getStatus() == AccountStatus.CLOSED)
            throw BusinessException.badRequest("Account is already closed");
        if (target == AccountStatus.CLOSED && a.getBalance().signum() != 0)
            throw BusinessException.badRequest("Balance must be zero before closing (current: " + a.getBalance() + ")");
        a.setStatus(target);
        return a;
    }

    private String newAccountNumber(AccountType type) {
        String prefix = type == AccountType.SAVINGS ? "SB" : "CA";
        String n;
        do { n = prefix + String.format("%010d", Math.abs(RNG.nextLong()) % 10_000_000_000L); }
        while (accounts.findByAccountNumber(n).isPresent());
        return n;
    }
}
