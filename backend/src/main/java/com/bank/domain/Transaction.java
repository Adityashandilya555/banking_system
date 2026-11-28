package com.bank.domain;

import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.LocalDateTime;

@Entity
@Table(name = "transactions")
public class Transaction {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @ManyToOne(fetch = FetchType.LAZY, optional = false) @JoinColumn(name = "account_id")
    private Account account;
    @Enumerated(EnumType.STRING) @Column(name = "txn_type", nullable = false)
    private Enums.TxnType type;
    @Column(nullable = false, precision = 19, scale = 2)
    private BigDecimal amount;
    @Column(name = "balance_after", nullable = false, precision = 19, scale = 2)
    private BigDecimal balanceAfter;
    @Column(nullable = false)
    private String reference;
    @Column(name = "counterparty_acc")
    private String counterpartyAccount;
    private String description;
    @Column(name = "created_at", nullable = false)
    private LocalDateTime createdAt = LocalDateTime.now();

    protected Transaction() {}
    public Transaction(Account account, Enums.TxnType type, BigDecimal amount, String reference,
                       String counterpartyAccount, String description) {
        this.account = account; this.type = type; this.amount = amount;
        this.balanceAfter = account.getBalance(); this.reference = reference;
        this.counterpartyAccount = counterpartyAccount; this.description = description;
    }
    public Long getId() { return id; }
    public Account getAccount() { return account; }
    public Enums.TxnType getType() { return type; }
    public BigDecimal getAmount() { return amount; }
    public BigDecimal getBalanceAfter() { return balanceAfter; }
    public String getReference() { return reference; }
    public String getCounterpartyAccount() { return counterpartyAccount; }
    public String getDescription() { return description; }
    public LocalDateTime getCreatedAt() { return createdAt; }
}
