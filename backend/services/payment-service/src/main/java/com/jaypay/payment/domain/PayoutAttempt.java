package com.jaypay.payment.domain;

public record PayoutAttempt(long paymentId, int attempt, BankAccount account) {

    public String requestId() {
        return attempt == 1 ? "settlement-" + paymentId : "settlement-" + paymentId + "-" + attempt;
    }
}
