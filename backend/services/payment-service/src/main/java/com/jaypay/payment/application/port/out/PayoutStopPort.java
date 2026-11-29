package com.jaypay.payment.application.port.out;

import com.jaypay.payment.domain.PayoutStop;

import java.util.Optional;

public interface PayoutStopPort {

    Optional<PayoutStop> latest();

    void stop(String reason);

    Optional<PayoutStop> lift(String liftedBy, String reason);
}
