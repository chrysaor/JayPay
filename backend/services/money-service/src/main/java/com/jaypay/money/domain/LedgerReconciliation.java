package com.jaypay.money.domain;

import java.util.List;
import java.util.Map;

public record LedgerReconciliation(
        long bank,
        long wallets,
        long merchantPayables,
        long feeRevenue,
        Clearing directTopUpClearing,
        Clearing bankTransferClearing,
        long walletBalances,
        long difference,
        long unbalancedEntries,
        long mismatchedWalletCount,
        List<WalletMismatch> mismatchedWallets
) {

    private static final OpenItems NONE = new OpenItems(0, null);

    public static LedgerReconciliation of(Map<LedgerAccount.Type, Long> debits, Map<LedgerAccount.Type, OpenItems> openItems, long walletBalances,
                                          long unbalancedEntries, long mismatchedWalletCount, List<WalletMismatch> mismatchedWallets) {
        long bank = debits.getOrDefault(LedgerAccount.Type.BANK, 0L);
        long wallets = -debits.getOrDefault(LedgerAccount.Type.WALLET, 0L);
        long merchantPayables = -debits.getOrDefault(LedgerAccount.Type.MERCHANT_PAYABLES, 0L);
        long feeRevenue = -debits.getOrDefault(LedgerAccount.Type.FEE_REVENUE, 0L);
        Clearing directTopUps = new Clearing(debits.getOrDefault(LedgerAccount.Type.DIRECT_TOP_UP_CLEARING, 0L),
                openItems.getOrDefault(LedgerAccount.Type.DIRECT_TOP_UP_CLEARING, NONE));
        Clearing bankTransfers = new Clearing(-debits.getOrDefault(LedgerAccount.Type.BANK_TRANSFER_CLEARING, 0L),
                openItems.getOrDefault(LedgerAccount.Type.BANK_TRANSFER_CLEARING, NONE));
        return new LedgerReconciliation(bank, wallets, merchantPayables, feeRevenue, directTopUps, bankTransfers, walletBalances,
                bank + directTopUps.balance() - bankTransfers.balance() - walletBalances - merchantPayables - feeRevenue,
                unbalancedEntries, mismatchedWalletCount, List.copyOf(mismatchedWallets));
    }

    public record Clearing(long balance, long items, Long oldestItemAgeSeconds) {

        Clearing(long balance, OpenItems open) {
            this(balance, open.count(), open.oldestAgeSeconds());
        }
    }

    public record OpenItems(long count, Long oldestAgeSeconds) {
    }

    public record WalletMismatch(String membershipId, long walletBalance, long ledgerBalance) {
    }
}
