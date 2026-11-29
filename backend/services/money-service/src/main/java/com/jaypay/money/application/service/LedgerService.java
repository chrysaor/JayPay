package com.jaypay.money.application.service;

import com.jaypay.common.UseCase;
import com.jaypay.money.application.port.in.LedgerUseCase;
import com.jaypay.money.application.port.in.RecordPayoutCommand;
import com.jaypay.money.application.port.out.LedgerPort;
import com.jaypay.money.domain.LedgerAccount;
import com.jaypay.money.domain.LedgerEntry;
import com.jaypay.money.domain.LedgerReconciliation;
import com.jaypay.money.domain.PayoutRecordedOtherwiseException;
import lombok.RequiredArgsConstructor;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

@UseCase
@RequiredArgsConstructor
@Transactional
public class LedgerService implements LedgerUseCase {

    private static final int MISMATCHES_SHOWN = 50;

    private final LedgerPort ledgerPort;

    @Override
    public void recordPayout(RecordPayoutCommand command) {
        LedgerAccount payables = LedgerAccount.merchantPayables(command.merchantId());
        if (ledgerPort.find(command.debitRequestId().value()).filter(debit -> debit.credits(payables)).isEmpty()) {
            ledgerPort.record(LedgerEntry.payablesOpening(command.paymentId(), command.merchantId(), command.amount()));
        }
        LedgerEntry payout = LedgerEntry.payout(command.paymentId(), command.merchantId(), command.amount());
        if (!ledgerPort.record(payout) && !ledgerPort.find(payout.key()).orElseThrow().equals(payout)) {
            throw new PayoutRecordedOtherwiseException(command.paymentId());
        }
    }

    @Override
    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public LedgerReconciliation reconcile() {
        return ledgerPort.reconcile(MISMATCHES_SHOWN);
    }
}
