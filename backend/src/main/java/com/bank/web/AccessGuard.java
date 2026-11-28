package com.bank.web;

import com.bank.domain.Account;
import com.bank.security.BankPrincipal;
import com.bank.service.BusinessException;

final class AccessGuard {
    private AccessGuard() {}
    /** Customers may only touch their own accounts; admins may touch any. */
    static void requireOwner(BankPrincipal p, Account a) {
        if (p.isAdmin()) return;
        if (p.customerId() == null || !p.customerId().equals(a.getCustomer().getId()))
            throw BusinessException.forbidden("Not your account");
    }
    static Long requireCustomer(BankPrincipal p) {
        if (p.customerId() == null) throw BusinessException.badRequest("This endpoint is for customer logins");
        return p.customerId();
    }
}
