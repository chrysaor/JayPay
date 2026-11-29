package com.jaypay.payment.application.port.in;

import com.jaypay.payment.domain.Payment;

import java.util.List;

public interface FindPaymentHistoryUseCase {

    List<Payment> findPaymentHistory(String membershipId);
}
