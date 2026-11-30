package com.jaypay.payment.domain;

import java.time.Instant;

public record PayoutStop(String reason, Instant stoppedAt, Lift lift) {

    public boolean active() {
        return lift == null;
    }

    public record Lift(String liftedBy, String reason, Instant liftedAt) {
    }
}
