package com.jaypay.payment.application.port.out;

import com.jaypay.payment.domain.Payment;
import com.jaypay.payment.domain.PayoutStatus;

public interface SettlementFlowPort {

    void waitingForAccount(Payment payment);

    void started(Payment payment);

    void paidOut(Payment payment, PayoutStatus payout);

    void settled(Payment payment);
}
