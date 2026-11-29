package com.jaypay.payment.application.port.out;

import com.jaypay.payment.domain.Payment;

public interface MoneyPort {

    Debit decreaseMoney(Payment payment);

    boolean recordPayout(Payment payment);

    enum Debit {
        SUCCEEDED,
        FAILED,
        UNCONFIRMED
    }
}
