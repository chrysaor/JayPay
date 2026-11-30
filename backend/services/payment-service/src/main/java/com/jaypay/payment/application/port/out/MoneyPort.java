package com.jaypay.payment.application.port.out;

import com.jaypay.payment.domain.Payment;
import com.jaypay.payment.domain.Reconciliation;

import java.util.Optional;

public interface MoneyPort {

    Debit decreaseMoney(Payment payment);

    boolean recordPayout(Payment payment);

    boolean confirmPayout(Payment payment);

    Optional<Reconciliation> reconcile();

    enum Debit {
        SUCCEEDED,
        FAILED,
        UNCONFIRMED
    }
}
