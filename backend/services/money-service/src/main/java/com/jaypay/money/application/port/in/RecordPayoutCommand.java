package com.jaypay.money.application.port.in;

import com.jaypay.money.domain.MoneyAmount;
import com.jaypay.money.domain.RequestId;

import java.util.Objects;

public record RecordPayoutCommand(String paymentId, RequestId debitRequestId, String merchantId, MoneyAmount amount) {

    public RecordPayoutCommand {
        Objects.requireNonNull(paymentId, "paymentId");
        Objects.requireNonNull(debitRequestId, "debitRequestId");
        Objects.requireNonNull(merchantId, "merchantId");
        Objects.requireNonNull(amount, "amount");
    }
}
