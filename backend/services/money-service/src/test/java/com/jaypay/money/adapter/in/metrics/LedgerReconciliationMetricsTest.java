package com.jaypay.money.adapter.in.metrics;

import com.jaypay.money.application.port.in.LedgerUseCase;
import com.jaypay.money.domain.LedgerReconciliation;
import com.jaypay.money.domain.LedgerReconciliation.Clearing;
import com.jaypay.money.domain.LedgerReconciliation.WalletMismatch;
import io.micrometer.core.instrument.Gauge;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class LedgerReconciliationMetricsTest {

    private static final Clearing NOTHING_OPEN = new Clearing(0, 0, null);

    private final LedgerUseCase ledger = mock(LedgerUseCase.class);
    private final MeterRegistry registry = new SimpleMeterRegistry();
    private final LedgerReconciliationMetrics metrics = new LedgerReconciliationMetrics(ledger, registry);

    @Test
    void aWalletChangedPastTheLedgerShowsAsTheDifferenceAndAMismatchedWallet() {
        when(ledger.reconcile()).thenReturn(reconciliation(-500, 0, List.of(new WalletMismatch("7", 4500, 4000)), NOTHING_OPEN, NOTHING_OPEN));

        metrics.reconcile();

        assertThat(gauge("jaypay.ledger.difference")).isEqualTo(-500);
        assertThat(gauge("jaypay.ledger.mismatched.wallets")).isEqualTo(1);
        assertThat(gauge("jaypay.ledger.unbalanced.entries")).isZero();
    }

    @Test
    void anEntryThatDoesNotBalanceShowsInItsGauge() {
        when(ledger.reconcile()).thenReturn(reconciliation(0, 2, List.of(), NOTHING_OPEN, NOTHING_OPEN));

        metrics.reconcile();

        assertThat(gauge("jaypay.ledger.unbalanced.entries")).isEqualTo(2);
        assertThat(gauge("jaypay.ledger.difference")).isZero();
        assertThat(gauge("jaypay.ledger.mismatched.wallets")).isZero();
    }

    @Test
    void eachClearingAccountReportsTheAgeOfItsOldestItemAnd0WhenNoneIsOpen() {
        when(ledger.reconcile()).thenReturn(reconciliation(0, 0, List.of(), NOTHING_OPEN, new Clearing(2910, 1, 7200L)));

        metrics.reconcile();

        assertThat(clearingAge("DIRECT_TOP_UP_CLEARING")).isZero();
        assertThat(clearingAge("BANK_TRANSFER_CLEARING")).isEqualTo(7200);
    }

    @Test
    void theGaugesFollowTheNewestReconciliation() {
        when(ledger.reconcile())
                .thenReturn(reconciliation(-500, 1, List.of(new WalletMismatch("7", 4500, 4000)), NOTHING_OPEN, new Clearing(10, 1, 60L)))
                .thenReturn(reconciliation(0, 0, List.of(), NOTHING_OPEN, NOTHING_OPEN));

        metrics.reconcile();
        metrics.reconcile();

        assertThat(gauge("jaypay.ledger.difference")).isZero();
        assertThat(gauge("jaypay.ledger.unbalanced.entries")).isZero();
        assertThat(gauge("jaypay.ledger.mismatched.wallets")).isZero();
        assertThat(clearingAge("BANK_TRANSFER_CLEARING")).isZero();
    }

    @Test
    void eachRunMovesTheTimeOfTheLastReconciliation() {
        when(ledger.reconcile()).thenReturn(reconciliation(0, 0, List.of(), NOTHING_OPEN, NOTHING_OPEN));
        double before = Instant.now().toEpochMilli() / 1000.0;

        metrics.reconcile();

        assertThat(gauge("jaypay.ledger.reconciled.timestamp")).isBetween(before, Instant.now().toEpochMilli() / 1000.0);
    }

    @Test
    void noGaugeExistsUntilAReconciliationSucceeds() {
        when(ledger.reconcile()).thenThrow(new IllegalStateException("the database does not answer"))
                .thenReturn(reconciliation(0, 0, List.of(), NOTHING_OPEN, NOTHING_OPEN));

        assertThatThrownBy(metrics::reconcile).isInstanceOf(IllegalStateException.class);
        assertThat(registry.find("jaypay.ledger.reconciled.timestamp").gauge()).isNull();
        assertThat(registry.find("jaypay.ledger.difference").gauge()).isNull();

        metrics.reconcile();
        assertThat(registry.find("jaypay.ledger.reconciled.timestamp").gauge()).isNotNull();
    }

    @Test
    void aFailedRunKeepsTheTimeAndTheNumbersOfTheLastSuccess() {
        when(ledger.reconcile()).thenReturn(reconciliation(-500, 0, List.of(new WalletMismatch("7", 4500, 4000)), NOTHING_OPEN, NOTHING_OPEN))
                .thenThrow(new IllegalStateException("the database does not answer"));
        metrics.reconcile();
        double reconciledAt = gauge("jaypay.ledger.reconciled.timestamp");

        assertThatThrownBy(metrics::reconcile).isInstanceOf(IllegalStateException.class);

        assertThat(gauge("jaypay.ledger.reconciled.timestamp")).isEqualTo(reconciledAt);
        assertThat(gauge("jaypay.ledger.difference")).isEqualTo(-500);
    }

    private double gauge(String name) {
        Gauge gauge = registry.get(name).gauge();
        return gauge.value();
    }

    private double clearingAge(String account) {
        return registry.get("jaypay.ledger.clearing.oldest.item.age").tag("account", account).gauge().value();
    }

    private static LedgerReconciliation reconciliation(long difference, long unbalancedEntries, List<WalletMismatch> mismatches,
                                                       Clearing directTopUps, Clearing bankTransfers) {
        return new LedgerReconciliation(100000, 90000, 9000, 1000, directTopUps, bankTransfers, 90000 - difference, difference,
                unbalancedEntries, mismatches.size(), mismatches);
    }
}
