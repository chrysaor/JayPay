package com.jaypay.money.domain;

public record LedgerAccount(Type type, String owner) {

    public static final LedgerAccount BANK = new LedgerAccount(Type.BANK, "");
    public static final LedgerAccount FEE_REVENUE = new LedgerAccount(Type.FEE_REVENUE, "");

    public LedgerAccount {
        if (type == null || owner == null || owner.isBlank() == type.owned) {
            throw new IllegalArgumentException("A wallet, the payables of a merchant and a clearing item name their owner, the bank and the fee revenue name nobody");
        }
    }

    public static LedgerAccount wallet(String membershipId) {
        return new LedgerAccount(Type.WALLET, membershipId);
    }

    public static LedgerAccount merchantPayables(String merchantId) {
        return new LedgerAccount(Type.MERCHANT_PAYABLES, merchantId);
    }

    public static LedgerAccount directTopUpClearing(String entryKey) {
        return new LedgerAccount(Type.DIRECT_TOP_UP_CLEARING, entryKey);
    }

    public static LedgerAccount bankTransferClearing(String entryKey) {
        return new LedgerAccount(Type.BANK_TRANSFER_CLEARING, entryKey);
    }

    public enum Type {
        WALLET(true),
        MERCHANT_PAYABLES(true),
        FEE_REVENUE(false),
        BANK(false),
        DIRECT_TOP_UP_CLEARING(true),
        BANK_TRANSFER_CLEARING(true);

        private final boolean owned;

        Type(boolean owned) {
            this.owned = owned;
        }
    }
}
