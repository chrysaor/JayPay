package com.jaypay.payment.adapter.out.persistence;

import com.jaypay.common.PersistenceAdapter;
import com.jaypay.payment.application.port.out.PayoutAttemptPort;
import com.jaypay.payment.domain.BankAccount;
import com.jaypay.payment.domain.Payment;
import com.jaypay.payment.domain.PayoutAttempt;
import com.jaypay.payment.domain.PayoutStatus;
import lombok.RequiredArgsConstructor;
import org.springframework.transaction.annotation.Transactional;

@PersistenceAdapter
@RequiredArgsConstructor
public class PayoutPersistenceAdapter implements PayoutAttemptPort {

    private final SpringDataPayoutRepository repository;

    @Override
    @Transactional
    public PayoutAttempt current(Payment payment, BankAccount account) {
        return claim(new PayoutAttempt(payment.paymentId(), 1, account), payment);
    }

    @Override
    @Transactional
    public PayoutAttempt next(PayoutAttempt refused, Payment payment, BankAccount account) {
        return claim(new PayoutAttempt(payment.paymentId(), refused.attempt() + 1, account), payment);
    }

    @Override
    @Transactional
    public void answered(PayoutAttempt attempt, PayoutStatus answer) {
        repository.answer(attempt.requestId(), answer.name());
    }

    private PayoutAttempt claim(PayoutAttempt attempt, Payment payment) {
        repository.claim(payment.paymentId(), attempt.attempt(), attempt.requestId(), Long.parseLong(payment.franchiseId()),
                payment.charge().payout(), attempt.account().bankName(), attempt.account().bankAccountNumber());
        SpringDataPayoutRepository.StoredAttempt stored = repository.findCurrent(payment.paymentId()).orElseThrow();
        return new PayoutAttempt(stored.getPaymentId(), stored.getAttempt(),
                new BankAccount(stored.getBankName(), stored.getBankAccountNumber()));
    }
}
