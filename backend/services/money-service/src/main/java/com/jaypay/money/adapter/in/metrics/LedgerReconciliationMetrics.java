package com.jaypay.money.adapter.in.metrics;

import com.jaypay.money.application.port.in.LedgerUseCase;
import com.jaypay.money.domain.LedgerAccount;
import com.jaypay.money.domain.LedgerReconciliation;
import com.jaypay.money.domain.LedgerReconciliation.Clearing;
import io.micrometer.core.instrument.Gauge;
import io.micrometer.core.instrument.MeterRegistry;
import lombok.RequiredArgsConstructor;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Function;
import java.util.function.ToDoubleFunction;

@Component
@RequiredArgsConstructor
class LedgerReconciliationMetrics {

    private static final Map<LedgerAccount.Type, Function<LedgerReconciliation, Clearing>> CLEARING_ACCOUNTS = Map.of(
            LedgerAccount.Type.DIRECT_TOP_UP_CLEARING, LedgerReconciliation::directTopUpClearing,
            LedgerAccount.Type.BANK_TRANSFER_CLEARING, LedgerReconciliation::bankTransferClearing);

    private final LedgerUseCase ledgerUseCase;
    private final MeterRegistry registry;
    private final AtomicReference<Reconciled> latest = new AtomicReference<>();

    @Scheduled(fixedDelayString = "${money.ledger.reconcile.every}")
    void reconcile() {
        if (latest.getAndSet(new Reconciled(ledgerUseCase.reconcile(), Instant.now())) == null) {
            register();
        }
    }

    private void register() {
        gauge("jaypay.ledger.difference", "The bank and the clearing accounts less the wallets, the payables and the fee revenue, in won, 0 when the ledger reconciles",
                LedgerReconciliation::difference);
        gauge("jaypay.ledger.unbalanced.entries", "Entries of the ledger whose lines do not add up to 0",
                LedgerReconciliation::unbalancedEntries);
        gauge("jaypay.ledger.mismatched.wallets", "Wallets whose balance differs from their account in the ledger",
                LedgerReconciliation::mismatchedWalletCount);
        CLEARING_ACCOUNTS.forEach((account, clearing) -> Gauge.builder("jaypay.ledger.clearing.oldest.item.age", latest,
                        reconciled -> oldestItemAgeSeconds(clearing.apply(reconciled.get().reconciliation())))
                .description("Age of the oldest open item of the clearing account at the last reconciliation, 0 when none is open")
                .baseUnit("seconds")
                .tag("account", account.name())
                .register(registry));
        Gauge.builder("jaypay.ledger.reconciled.timestamp", latest, reconciled -> reconciled.get().at().toEpochMilli() / 1000.0)
                .description("Time of the last reconciliation of the ledger that succeeded")
                .baseUnit("seconds")
                .register(registry);
    }

    private void gauge(String name, String description, ToDoubleFunction<LedgerReconciliation> value) {
        Gauge.builder(name, latest, reconciled -> value.applyAsDouble(reconciled.get().reconciliation()))
                .description(description)
                .register(registry);
    }

    private static double oldestItemAgeSeconds(Clearing clearing) {
        return clearing.oldestItemAgeSeconds() == null ? 0 : clearing.oldestItemAgeSeconds();
    }

    private record Reconciled(LedgerReconciliation reconciliation, Instant at) {
    }
}
