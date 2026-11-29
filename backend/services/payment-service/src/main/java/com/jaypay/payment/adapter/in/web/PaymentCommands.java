package com.jaypay.payment.adapter.in.web;

import com.jaypay.payment.application.port.in.RequestPaymentCommand;
import com.jaypay.payment.domain.FeeRate;
import com.jaypay.payment.domain.Merchant;
import com.jaypay.payment.domain.MerchantStatus;
import com.jaypay.payment.domain.RequestId;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.util.Arrays;

@Component
class PaymentCommands {

    private static final String MEMBER_NUMBER = "[0-9]{1,18}";
    private static final BigDecimal MAX_FEE_RATE = BigDecimal.valueOf(10_000);

    private final BigDecimal maxAmount;

    PaymentCommands(@Value("${payment.amount.max}") long maxAmount) {
        this.maxAmount = BigDecimal.valueOf(maxAmount);
    }

    RequestPaymentCommand parse(PaymentRequest body) {
        return new RequestPaymentCommand(
                requestId(body.requestId()),
                memberNumber(body.requestMembershipId(), "INVALID_PAYER", "Send the requestMembershipId as a member number."),
                memberNumber(body.franchiseId(), "INVALID_MERCHANT", "Send the franchiseId as the member number of a corporate member."),
                amount(body.requestPrice()));
    }

    String membershipId(String value) {
        return memberNumber(value, "INVALID_MEMBERSHIP_ID", "Send the membershipId as a member number.");
    }

    String merchantId(String value) {
        return memberNumber(value, "INVALID_MERCHANT_ID", "Send the merchantId as the member number of a corporate member.");
    }

    Merchant merchant(String merchantId, MerchantController.MerchantRequest body) {
        return new Merchant(merchantId(merchantId), feeRate(body.feeRateBasisPoints()), merchantStatus(body.merchantStatus()));
    }

    private static FeeRate feeRate(BigDecimal value) {
        if (value == null || value.signum() < 0 || value.stripTrailingZeros().scale() > 0 || value.compareTo(MAX_FEE_RATE) > 0) {
            throw new PaymentRequestRejected("INVALID_FEE_RATE", "Send a feeRateBasisPoints that is a whole number from 0 to 10000.");
        }
        return new FeeRate(value.intValueExact());
    }

    private static MerchantStatus merchantStatus(String value) {
        return Arrays.stream(MerchantStatus.values())
                .filter(status -> status.name().equals(value))
                .findFirst()
                .orElseThrow(() -> new PaymentRequestRejected("INVALID_MERCHANT_STATUS", "Send a merchantStatus of ACTIVE or SUSPENDED."));
    }

    long paymentId(FinishSettlementRequest body) {
        if (body.paymentId() == null || !body.paymentId().matches(MEMBER_NUMBER)) {
            throw new PaymentRequestRejected("INVALID_PAYMENT_ID", "Send the paymentId as a number.");
        }
        return Long.parseLong(body.paymentId());
    }

    private static RequestId requestId(String value) {
        try {
            return new RequestId(value);
        } catch (IllegalArgumentException e) {
            throw new PaymentRequestRejected("INVALID_REQUEST_ID", "Send a requestId of 1 to 64 letters, digits, '-' or '_'.");
        }
    }

    private static String memberNumber(String value, String error, String message) {
        if (value == null || !value.matches(MEMBER_NUMBER)) {
            throw new PaymentRequestRejected(error, message);
        }
        return value;
    }

    private long amount(BigDecimal value) {
        if (value == null || value.signum() <= 0 || value.stripTrailingZeros().scale() > 0 || value.compareTo(maxAmount) > 0) {
            throw new PaymentRequestRejected("INVALID_AMOUNT", "Send a requestPrice that is a whole number from 1 to " + maxAmount.toPlainString() + ".");
        }
        return value.longValueExact();
    }
}
