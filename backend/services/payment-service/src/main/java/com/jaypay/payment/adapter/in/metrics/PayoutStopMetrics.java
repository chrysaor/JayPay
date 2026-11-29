package com.jaypay.payment.adapter.in.metrics;

import com.jaypay.payment.application.port.in.PayoutStopUseCase;
import com.jaypay.payment.domain.PayoutStop;
import io.micrometer.core.instrument.Gauge;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.binder.MeterBinder;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
class PayoutStopMetrics implements MeterBinder {

    private final PayoutStopUseCase payoutStopUseCase;

    @Override
    public void bindTo(MeterRegistry registry) {
        Gauge.builder("jaypay.settlement.payouts.stopped", payoutStopUseCase,
                        payoutStops -> payoutStops.latestPayoutStop().filter(PayoutStop::active).isPresent() ? 1 : 0)
                .description("1 while settlement pays nothing out until an admin lifts the payout stop, 0 while it pays out")
                .register(registry);
    }
}
