package com.jaypay.money.domain;

public class PayoutRecordedOtherwiseException extends RuntimeException {

    public PayoutRecordedOtherwiseException(String paymentId) {
        super("The payout of payment " + paymentId + " was already recorded for another merchant or amount");
    }
}
