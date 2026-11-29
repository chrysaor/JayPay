package com.jaypay.money.application.port.in;

import com.jaypay.money.domain.LedgerReconciliation;
import com.jaypay.money.domain.RequestId;

public interface LedgerUseCase {

    void recordPayout(RecordPayoutCommand command);

    void confirmPayout(String paymentId);

    void confirmTransfer(RequestId debitRequestId);

    LedgerReconciliation reconcile();
}
