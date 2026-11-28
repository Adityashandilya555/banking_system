package com.bank.dto;

import com.bank.domain.*;
import jakarta.validation.constraints.*;
import java.math.BigDecimal;
import java.time.LocalDateTime;

public final class Dtos {
    private Dtos() {}

    // ---- auth ----
    public record LoginRequest(@NotBlank String username, @NotBlank String password) {}
    public record RegisterRequest(
            @NotBlank @Size(max = 120) String fullName,
            @NotBlank @Email String email,
            @Pattern(regexp = "^([0-9+\\- ]{7,20})?$", message = "invalid phone") String phone,
            @NotBlank @Size(min = 3, max = 60) String username,
            @NotBlank @Size(min = 12, max = 100, message = "must be at least 12 characters") String password) {}
    public record AuthResponse(String token, String username, String role, Long customerId) {}

    // ---- accounts ----
    public record OpenAccountRequest(@NotNull Enums.AccountType type) {}
    public record AccountDto(Long id, String accountNumber, String type, BigDecimal balance,
                             BigDecimal interestRate, String status, LocalDateTime openedAt,
                             Long customerId, String customerName) {
        public static AccountDto of(Account a) {
            return new AccountDto(a.getId(), a.getAccountNumber(), a.getType().name(), a.getBalance(),
                    a.getInterestRate(), a.getStatus().name(), a.getOpenedAt(),
                    a.getCustomer().getId(), a.getCustomer().getFullName());
        }
    }
    public record CustomerDto(Long id, String fullName, String email, String phone, LocalDateTime createdAt) {
        public static CustomerDto of(Customer c) {
            return new CustomerDto(c.getId(), c.getFullName(), c.getEmail(), c.getPhone(), c.getCreatedAt());
        }
    }

    // ---- transactions ----
    public record AmountRequest(@NotNull Long accountId,
                                @NotNull @DecimalMin(value = "0.01") @Digits(integer = 15, fraction = 2) BigDecimal amount,
                                @Size(max = 200) String description) {}
    public record TransferRequest(@NotNull Long fromAccountId,
                                  @NotBlank String toAccountNumber,
                                  @NotNull @DecimalMin(value = "0.01") @Digits(integer = 15, fraction = 2) BigDecimal amount,
                                  @Size(max = 200) String description) {}
    public record TransactionDto(Long id, String type, BigDecimal amount, BigDecimal balanceAfter,
                                 String reference, String counterpartyAccount, String description,
                                 LocalDateTime createdAt) {
        public static TransactionDto of(Transaction t) {
            return new TransactionDto(t.getId(), t.getType().name(), t.getAmount(), t.getBalanceAfter(),
                    t.getReference(), t.getCounterpartyAccount(), t.getDescription(), t.getCreatedAt());
        }
    }
    public record StatementDto(AccountDto account, BigDecimal openingBalance, BigDecimal closingBalance,
                               java.util.List<TransactionDto> transactions) {}

    public record InterestRunResult(String period, int accountsCredited, BigDecimal totalInterest) {}
}
