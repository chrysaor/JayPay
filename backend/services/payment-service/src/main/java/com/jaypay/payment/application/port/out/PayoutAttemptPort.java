package com.jaypay.payment.application.port.out;

import com.jaypay.payment.domain.BankAccount;
import com.jaypay.payment.domain.Payment;
import com.jaypay.payment.domain.PayoutAttempt;
import com.jaypay.payment.domain.PayoutStatus;

public interface PayoutAttemptPort {

    PayoutAttempt current(Payment payment, BankAccount account);

    PayoutAttempt next(PayoutAttempt refused, Payment payment, BankAccount account);

    void answered(PayoutAttempt attempt, PayoutStatus answer);
}
