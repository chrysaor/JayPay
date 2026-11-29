package com.jaypay.payment.domain;

import java.time.Instant;

public record Payment(
        long paymentId,
        RequestId requestId,
        String requestMembershipId,
        String franchiseId,
        long requestPrice,
        FeeRate feeRate,
        Charge charge,
        PaymentStatus paymentStatus,
        Instant requestedAt,
        Instant approvedAt
) {

    public boolean sameRequestAs(String otherPayer, String otherMerchant, long otherPrice) {
        return requestMembershipId.equals(otherPayer)
                && franchiseId.equals(otherMerchant)
                && requestPrice == otherPrice;
    }

    public String debitRequestId() {
        return "payment-" + paymentId + "-decrease";
    }
}
