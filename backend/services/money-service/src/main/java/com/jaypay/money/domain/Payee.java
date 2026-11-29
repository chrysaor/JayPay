package com.jaypay.money.domain;

public record Payee(String merchantId, long fee) {

    public Payee {
        if (merchantId == null || merchantId.isBlank() || fee < 0) {
            throw new IllegalArgumentException("A payee names its merchant and a fee of 0 or more");
        }
    }
}
