package com.jaypay.money;

import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.SingleConnectionDataSource;

import java.util.Map;
import java.util.stream.Collectors;

import static org.assertj.core.api.Assertions.assertThat;

class PayablesOfEarlierPaymentsMigrationTest {

    private SingleConnectionDataSource dataSource;
    private JdbcTemplate database;

    @BeforeEach
    void ledgerOfTheFirstVersion() {
        dataSource = new SingleConnectionDataSource("jdbc:tc:postgresql:19.0-alpine:///payables", "test", "test", true);
        database = new JdbcTemplate(dataSource);
        Flyway.configure().dataSource(dataSource).target("2").load().migrate();
    }

    @AfterEach
    void close() {
        dataSource.destroy();
    }

    @Test
    void aPaymentPaidOutWithoutItsPayablesInTheLedgerGetsThemFromTheBank() {
        entry("payout:1", "MERCHANT_PAYABLES", "71", 2910, "BANK", "", -2910);
        entry("payment-2-decrease", "WALLET", "81", 3000, "MERCHANT_PAYABLES", "72", -2910, "FEE_REVENUE", "", -90);
        entry("payout:2", "MERCHANT_PAYABLES", "72", 2910, "BANK", "", -2910);
        entry("payment-3-decrease", "WALLET", "82", 3000, "BANK", "", -3000);
        entry("payout:3", "MERCHANT_PAYABLES", "73", 2910, "BANK", "", -2910);
        long bankBefore = balanceOf("BANK");

        Flyway.configure().dataSource(dataSource).load().migrate();

        assertThat(payables()).isEqualTo(Map.of("71", 0L, "72", 0L, "73", 0L));
        assertThat(balanceOf("BANK")).isEqualTo(bankBefore + 2 * 2910);
        assertThat(database.queryForObject("SELECT count(*) FROM (SELECT entry_key FROM ledger_line GROUP BY entry_key HAVING sum(amount) <> 0) unbalanced",
                Long.class)).isZero();
    }

    private void entry(String key, Object... lines) {
        database.update("INSERT INTO ledger_entry (entry_key, recorded_at) VALUES (?, now())", key);
        for (int i = 0; i < lines.length; i += 3) {
            database.update("INSERT INTO ledger_line (entry_key, account_type, account_owner, amount) VALUES (?, ?, ?, ?)",
                    key, lines[i], lines[i + 1], ((Number) lines[i + 2]).longValue());
        }
    }

    private long balanceOf(String accountType) {
        return database.queryForObject("SELECT coalesce(sum(amount), 0) FROM ledger_line WHERE account_type = ?", Long.class, accountType);
    }

    private Map<String, Long> payables() {
        return database.queryForList("SELECT account_owner, -sum(amount) AS balance FROM ledger_line WHERE account_type = 'MERCHANT_PAYABLES' GROUP BY account_owner")
                .stream()
                .collect(Collectors.toMap(row -> (String) row.get("account_owner"), row -> ((Number) row.get("balance")).longValue()));
    }
}
