package com.jaypay.money.domain;

public record LedgerAccount(Type type, String owner) {

    public static final LedgerAccount BANK = new LedgerAccount(Type.BANK, "");
    public static final LedgerAccount FEE_REVENUE = new LedgerAccount(Type.FEE_REVENUE, "");

    public LedgerAccount {
        if (type == null || owner == null || owner.isBlank() == type.owned) {
            throw new IllegalArgumentException("A wallet and the payables of a merchant name their member, the bank and the fee revenue name nobody");
        }
    }

    public static LedgerAccount wallet(String membershipId) {
        return new LedgerAccount(Type.WALLET, membershipId);
    }

    public static LedgerAccount merchantPayables(String merchantId) {
        return new LedgerAccount(Type.MERCHANT_PAYABLES, merchantId);
    }

    public enum Type {
        WALLET(true),
        MERCHANT_PAYABLES(true),
        FEE_REVENUE(false),
        BANK(false);

        private final boolean owned;

        Type(boolean owned) {
            this.owned = owned;
        }
    }
}
