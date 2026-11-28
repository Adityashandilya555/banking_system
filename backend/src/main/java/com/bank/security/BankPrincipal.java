package com.bank.security;

public record BankPrincipal(Long userId, String username, String role, Long customerId) {
    public boolean isAdmin() { return "ADMIN".equals(role); }
}
