package com.jaypay.money.domain;

import java.util.Arrays;
import java.util.List;
import java.util.Objects;

public record LedgerEntry(String key, List<LedgerLine> lines) {

    public LedgerEntry {
        lines = List.copyOf(lines);
        if (key == null || key.isBlank() || lines.size() < 2 || lines.stream().mapToLong(LedgerLine::amount).reduce(0, Math::addExact) != 0) {
            throw new IllegalArgumentException("A ledger entry has a key and at least two lines whose debits equal its credits");
        }
    }

    public static LedgerEntry bankToWallet(RequestId requestId, String membershipId, MoneyAmount amount) {
        return of(requestId.value(), debit(LedgerAccount.BANK, amount.value()), credit(LedgerAccount.wallet(membershipId), amount.value()));
    }

    public static LedgerEntry walletToBank(RequestId requestId, String membershipId, MoneyAmount amount) {
        return of(requestId.value(), debit(LedgerAccount.wallet(membershipId), amount.value()), credit(LedgerAccount.BANK, amount.value()));
    }

    public static LedgerEntry payment(RequestId requestId, String payerId, MoneyAmount price, Payee payee) {
        if (payee.fee() > price.value()) {
            throw new IllegalArgumentException("A fee is at most the price");
        }
        return of(requestId.value(),
                debit(LedgerAccount.wallet(payerId), price.value()),
                credit(LedgerAccount.merchantPayables(payee.merchantId()), price.value() - payee.fee()),
                credit(LedgerAccount.FEE_REVENUE, payee.fee()));
    }

    public static LedgerEntry payout(String paymentId, String merchantId, MoneyAmount amount) {
        return of("payout:" + paymentId, debit(LedgerAccount.merchantPayables(merchantId), amount.value()), credit(LedgerAccount.BANK, amount.value()));
    }

    public static LedgerEntry payablesOpening(String paymentId, String merchantId, MoneyAmount amount) {
        return of("opening:payment:" + paymentId, debit(LedgerAccount.BANK, amount.value()), credit(LedgerAccount.merchantPayables(merchantId), amount.value()));
    }

    public boolean credits(LedgerAccount account) {
        return lines.stream().anyMatch(line -> line.account().equals(account) && line.amount() < 0);
    }

    public LedgerEntry reversedAs(RequestId requestId) {
        return new LedgerEntry(requestId.value(), lines.stream().map(LedgerLine::reversed).toList());
    }

    private static LedgerEntry of(String key, LedgerLine... lines) {
        return new LedgerEntry(key, Arrays.stream(lines).filter(Objects::nonNull).toList());
    }

    private static LedgerLine debit(LedgerAccount account, long amount) {
        return amount == 0 ? null : new LedgerLine(account, amount);
    }

    private static LedgerLine credit(LedgerAccount account, long amount) {
        return amount == 0 ? null : new LedgerLine(account, Math.negateExact(amount));
    }
}
