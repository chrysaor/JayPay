package com.jaypay.money.domain;

import java.util.List;
import java.util.Map;

public record LedgerReconciliation(
        long bank,
        long wallets,
        long merchantPayables,
        long feeRevenue,
        long walletBalances,
        long difference,
        long unbalancedEntries,
        long mismatchedWalletCount,
        List<WalletMismatch> mismatchedWallets
) {

    public static LedgerReconciliation of(Map<LedgerAccount.Type, Long> debits, long walletBalances, long unbalancedEntries,
                                          long mismatchedWalletCount, List<WalletMismatch> mismatchedWallets) {
        long bank = debits.getOrDefault(LedgerAccount.Type.BANK, 0L);
        long wallets = -debits.getOrDefault(LedgerAccount.Type.WALLET, 0L);
        long merchantPayables = -debits.getOrDefault(LedgerAccount.Type.MERCHANT_PAYABLES, 0L);
        long feeRevenue = -debits.getOrDefault(LedgerAccount.Type.FEE_REVENUE, 0L);
        return new LedgerReconciliation(bank, wallets, merchantPayables, feeRevenue, walletBalances,
                bank - walletBalances - merchantPayables - feeRevenue, unbalancedEntries, mismatchedWalletCount, List.copyOf(mismatchedWallets));
    }

    public record WalletMismatch(String membershipId, long walletBalance, long ledgerBalance) {
    }
}
