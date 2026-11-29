package com.jaypay.money.domain;

import com.jaypay.money.domain.MoneyChangingRequest.MoneyChangingStatus;

import java.time.Instant;

public record TopUp(String requestId, long amount, MoneyChangingStatus status, Instant requestedAt) {
}
