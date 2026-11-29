package com.jaypay.money.domain;

import java.util.Objects;

public record LedgerLine(LedgerAccount account, long amount) {

    public LedgerLine {
        Objects.requireNonNull(account, "account");
        if (amount == 0) {
            throw new IllegalArgumentException("A ledger line debits a positive amount or credits a negative one");
        }
    }

    LedgerLine reversed() {
        return new LedgerLine(account, Math.negateExact(amount));
    }
}
