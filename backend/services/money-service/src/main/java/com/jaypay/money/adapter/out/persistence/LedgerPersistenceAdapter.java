package com.jaypay.money.adapter.out.persistence;

import com.jaypay.common.PersistenceAdapter;
import com.jaypay.money.application.port.out.LedgerPort;
import com.jaypay.money.domain.LedgerAccount;
import com.jaypay.money.domain.LedgerEntry;
import com.jaypay.money.domain.LedgerLine;
import com.jaypay.money.domain.LedgerReconciliation;
import com.jaypay.money.domain.LedgerReconciliation.OpenItems;
import com.jaypay.money.domain.LedgerReconciliation.WalletMismatch;
import lombok.RequiredArgsConstructor;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

@PersistenceAdapter
@RequiredArgsConstructor
public class LedgerPersistenceAdapter implements LedgerPort {

    private final SpringDataLedgerRepository ledgerRepository;

    @Override
    public boolean record(LedgerEntry entry) {
        if (ledgerRepository.claim(entry.key()) == 0) {
            return false;
        }
        ledgerRepository.saveAll(entry.lines().stream()
                .map(line -> new LedgerLineJpaEntity(null, entry.key(), line.account().type(), line.account().owner(), line.amount()))
                .toList());
        return true;
    }

    @Override
    public Optional<LedgerEntry> find(String key) {
        List<LedgerLine> lines = ledgerRepository.findByEntryKeyOrderByLineId(key).stream()
                .map(line -> new LedgerLine(new LedgerAccount(line.getAccountType(), line.getAccountOwner()), line.getAmount()))
                .toList();
        return lines.isEmpty() ? Optional.empty() : Optional.of(new LedgerEntry(key, lines));
    }

    @Override
    public LedgerReconciliation reconcile(int mismatchesShown) {
        Map<LedgerAccount.Type, Long> debits = new EnumMap<>(LedgerAccount.Type.class);
        for (Object[] row : ledgerRepository.debitsByAccountType()) {
            debits.put(LedgerAccount.Type.valueOf((String) row[0]), ((Number) row[1]).longValue());
        }
        Map<LedgerAccount.Type, OpenItems> openItems = new EnumMap<>(LedgerAccount.Type.class);
        for (Object[] row : ledgerRepository.openClearingItemsByAccountType()) {
            openItems.put(LedgerAccount.Type.valueOf((String) row[0]), new OpenItems(((Number) row[1]).longValue(), ((Number) row[2]).longValue()));
        }
        List<Object[]> mismatches = ledgerRepository.mismatchedWallets(mismatchesShown);
        return LedgerReconciliation.of(debits, openItems, ledgerRepository.walletBalances(), ledgerRepository.unbalancedEntries(),
                mismatches.isEmpty() ? 0 : ((Number) mismatches.getFirst()[3]).longValue(),
                mismatches.stream()
                        .map(row -> new WalletMismatch((String) row[0], ((Number) row[1]).longValue(), ((Number) row[2]).longValue()))
                        .toList());
    }
}
