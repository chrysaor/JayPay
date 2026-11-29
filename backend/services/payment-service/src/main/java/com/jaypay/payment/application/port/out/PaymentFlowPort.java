package com.jaypay.payment.application.port.out;

import com.jaypay.payment.domain.Payment;
import com.jaypay.payment.domain.PaymentRejectedException.Reason;
import com.jaypay.payment.domain.RequestId;

public interface PaymentFlowPort {

    void refused(RequestId requestId, String payer, long price, Reason reason);

    void requested(Payment payment);

    void concluded(Payment payment);
}
