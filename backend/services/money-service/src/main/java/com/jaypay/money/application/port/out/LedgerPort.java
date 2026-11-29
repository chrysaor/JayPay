package com.jaypay.money.application.port.out;

import com.jaypay.money.domain.LedgerEntry;
import com.jaypay.money.domain.LedgerReconciliation;

import java.util.Optional;

public interface LedgerPort {

    boolean record(LedgerEntry entry);

    Optional<LedgerEntry> find(String key);

    LedgerReconciliation reconcile(int mismatchesShown);
}
