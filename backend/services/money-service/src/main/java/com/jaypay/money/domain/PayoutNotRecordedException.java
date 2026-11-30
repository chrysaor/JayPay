package com.jaypay.money.domain;

public class PayoutNotRecordedException extends RuntimeException {

    public PayoutNotRecordedException(String paymentId) {
        super("The payout of payment " + paymentId + " was not recorded, so the bank cannot have confirmed it");
    }
}
