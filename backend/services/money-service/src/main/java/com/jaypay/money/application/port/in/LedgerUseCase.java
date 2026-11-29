package com.jaypay.money.application.port.in;

import com.jaypay.money.domain.LedgerReconciliation;

public interface LedgerUseCase {

    void recordPayout(RecordPayoutCommand command);

    LedgerReconciliation reconcile();
}
