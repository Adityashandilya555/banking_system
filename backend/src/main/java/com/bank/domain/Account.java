package com.bank.domain;

import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.LocalDateTime;

@Entity
@Table(name = "accounts")
public class Account {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Column(name = "account_number", nullable = false, unique = true)
    private String accountNumber;
    @ManyToOne(fetch = FetchType.EAGER, optional = false) @JoinColumn(name = "customer_id")
    private Customer customer;
    @Enumerated(EnumType.STRING) @Column(name = "account_type", nullable = false)
    private Enums.AccountType type;
    @Column(nullable = false, precision = 19, scale = 2)
    private BigDecimal balance = BigDecimal.ZERO;
    @Column(name = "interest_rate", nullable = false, precision = 5, scale = 2)
    private BigDecimal interestRate = BigDecimal.ZERO;
    @Enumerated(EnumType.STRING) @Column(nullable = false)
    private Enums.AccountStatus status = Enums.AccountStatus.ACTIVE;
    @Column(name = "opened_at", nullable = false)
    private LocalDateTime openedAt = LocalDateTime.now();
    @Version
    private Long version;

    protected Account() {}
    public Account(String accountNumber, Customer customer, Enums.AccountType type, BigDecimal interestRate) {
        this.accountNumber = accountNumber; this.customer = customer; this.type = type; this.interestRate = interestRate;
    }

    public void credit(BigDecimal amount) { balance = balance.add(amount); }
    public void debit(BigDecimal amount) { balance = balance.subtract(amount); }

    public Long getId() { return id; }
    public String getAccountNumber() { return accountNumber; }
    public Customer getCustomer() { return customer; }
    public Enums.AccountType getType() { return type; }
    public BigDecimal getBalance() { return balance; }
    public BigDecimal getInterestRate() { return interestRate; }
    public Enums.AccountStatus getStatus() { return status; }
    public void setStatus(Enums.AccountStatus status) { this.status = status; }
    public LocalDateTime getOpenedAt() { return openedAt; }
}
