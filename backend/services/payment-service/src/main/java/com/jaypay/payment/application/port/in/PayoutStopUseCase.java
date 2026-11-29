package com.jaypay.payment.application.port.in;

import com.jaypay.payment.domain.PayoutStop;

import java.util.Optional;

public interface PayoutStopUseCase {

    Optional<PayoutStop> latestPayoutStop();

    PayoutStop liftPayoutStop(String liftedBy, String reason);
}
