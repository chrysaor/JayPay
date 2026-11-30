package com.jaypay.money.adapter.in.web;

import com.jaypay.common.WebAdapter;
import com.jaypay.money.application.port.in.LedgerUseCase;
import com.jaypay.money.application.port.in.RecordPayoutCommand;
import com.jaypay.money.domain.LedgerReconciliation;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

@WebAdapter
@RestController
@RequiredArgsConstructor
public class LedgerController {

    private final MoneyChangingCommands moneyChangingCommands;
    private final LedgerUseCase ledgerUseCase;

    @PostMapping(path = "/ledger/payouts")
    PayoutDetail recordPayout(@RequestBody PayoutRequestBody request) {
        RecordPayoutCommand command = moneyChangingCommands.parse(request);
        ledgerUseCase.recordPayout(command);
        return new PayoutDetail(command.paymentId(), command.merchantId(), command.amount().value());
    }

    @PostMapping(path = "/ledger/payouts/confirm")
    PayoutConfirmation confirmPayout(@RequestBody PayoutConfirmation request) {
        ledgerUseCase.confirmPayout(MoneyChangingCommands.paymentId(request.paymentId()));
        return request;
    }

    @PostMapping(path = "/ledger/transfers/confirm")
    TransferConfirmation confirmTransfer(@RequestBody TransferConfirmation request) {
        ledgerUseCase.confirmTransfer(MoneyChangingCommands.requestId(request.requestId()));
        return request;
    }

    @GetMapping(path = "/ledger/reconciliation")
    LedgerReconciliation reconcile() {
        return ledgerUseCase.reconcile();
    }

    record PayoutDetail(String paymentId, String merchantId, long amount) {
    }

    record PayoutConfirmation(String paymentId) {
    }

    record TransferConfirmation(String requestId) {
    }
}
