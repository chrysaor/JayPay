package com.jaypay.money.adapter.in.web;

import java.math.BigDecimal;

public record PayoutRequestBody(String paymentId, String debitRequestId, String merchantId, BigDecimal amount) {
}
