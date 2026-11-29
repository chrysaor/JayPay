package com.jaypay.payment.domain;

public record Reconciliation(long difference, long unbalancedEntries, long mismatchedWalletCount) {

    public static final String UNREAD = "money-service did not answer the reconciliation of the ledger";

    public boolean balanced() {
        return difference == 0 && unbalancedEntries == 0 && mismatchedWalletCount == 0;
    }

    public String problem() {
        return "the ledger does not reconcile: difference %d, unbalancedEntries %d, mismatchedWalletCount %d"
                .formatted(difference, unbalancedEntries, mismatchedWalletCount);
    }
}
