package com.jaypay.money.application.port.in;

import com.jaypay.money.domain.MoneyAmount;

import java.util.Objects;

public record RecordPayoutCommand(String paymentId, String merchantId, MoneyAmount amount) {

    public RecordPayoutCommand {
        Objects.requireNonNull(paymentId, "paymentId");
        Objects.requireNonNull(merchantId, "merchantId");
        Objects.requireNonNull(amount, "amount");
    }
}
