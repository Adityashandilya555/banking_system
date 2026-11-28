package com.bank.domain;

public final class Enums {
    private Enums() {}
    public enum Role { CUSTOMER, ADMIN }
    public enum AccountType { SAVINGS, CURRENT }
    public enum AccountStatus { ACTIVE, FROZEN, CLOSED }
    public enum TxnType { DEPOSIT, WITHDRAWAL, TRANSFER_IN, TRANSFER_OUT, INTEREST }
}
