package com.jaypay.payment.adapter.in.schedule;

import com.jaypay.payment.application.port.in.SettlementUseCase;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
@ConditionalOnProperty(name = "payment.settlement.enabled", matchIfMissing = true)
@RequiredArgsConstructor
class SettlementScheduler {

    private final SettlementUseCase settlementUseCase;

    @Scheduled(fixedDelayString = "${payment.settlement.every}")
    void settle() {
        settlementUseCase.settlePaidPayments();
    }
}
