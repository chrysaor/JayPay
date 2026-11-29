package com.jaypay.money.adapter.out.persistence;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

public interface SpringDataLedgerRepository extends JpaRepository<LedgerLineJpaEntity, Long> {

    @Transactional
    @Modifying
    @Query(nativeQuery = true, value = """
            INSERT INTO ledger_entry (entry_key, recorded_at) VALUES (:entryKey, now())
            ON CONFLICT (entry_key) DO NOTHING""")
    int claim(@Param("entryKey") String entryKey);

    List<LedgerLineJpaEntity> findByEntryKeyOrderByLineId(String entryKey);

    @Query(nativeQuery = true, value = "SELECT account_type, sum(amount) FROM ledger_line GROUP BY account_type")
    List<Object[]> debitsByAccountType();

    @Query(nativeQuery = true, value = """
            SELECT account_type, count(*), floor(extract(epoch FROM now() - min(opened_at)))::bigint FROM (
                SELECT line.account_type, line.account_owner, min(entry.recorded_at) AS opened_at
                FROM ledger_line line JOIN ledger_entry entry ON entry.entry_key = line.entry_key
                WHERE line.account_type IN ('DIRECT_TOP_UP_CLEARING', 'BANK_TRANSFER_CLEARING')
                GROUP BY line.account_type, line.account_owner HAVING sum(line.amount) <> 0
            ) open_items GROUP BY account_type""")
    List<Object[]> openClearingItemsByAccountType();

    @Query(nativeQuery = true, value = "SELECT coalesce(sum(balance), 0) FROM wallet")
    long walletBalances();

    @Query(nativeQuery = true, value = """
            SELECT count(*) FROM (SELECT entry_key FROM ledger_line GROUP BY entry_key HAVING sum(amount) <> 0) unbalanced""")
    long unbalancedEntries();

    @Query(nativeQuery = true, value = """
            WITH ledger AS (
                SELECT account_owner AS membership_id, -sum(amount) AS balance FROM ledger_line
                WHERE account_type = 'WALLET' GROUP BY account_owner
            ), wallets AS (
                SELECT membership_id::text AS membership_id, balance FROM wallet
            )
            SELECT coalesce(w.membership_id, l.membership_id), coalesce(w.balance, 0), coalesce(l.balance, 0), count(*) OVER ()
            FROM wallets w FULL JOIN ledger l ON l.membership_id = w.membership_id
            WHERE coalesce(w.balance, 0) <> coalesce(l.balance, 0)
            ORDER BY 1
            LIMIT :shown""")
    List<Object[]> mismatchedWallets(@Param("shown") int shown);
}
