package com.jaypay.money.adapter.in.web;

import com.jaypay.money.application.port.in.ChangeMoneyCommand;
import com.jaypay.money.application.port.in.RecordPayoutCommand;
import com.jaypay.money.application.port.in.RefundMoneyCommand;
import com.jaypay.money.domain.MoneyAmount;
import com.jaypay.money.domain.Payee;
import com.jaypay.money.domain.RequestId;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.util.Optional;

@Component
class MoneyChangingCommands {

    private final BigDecimal maxAmount;

    MoneyChangingCommands(@Value("${money.amount.max}") long maxAmount) {
        this.maxAmount = BigDecimal.valueOf(maxAmount);
    }

    ChangeMoneyCommand parse(MoneyChangingRequestBody body) {
        return new ChangeMoneyCommand(requestId(body.requestId()), memberNumber(body.targetMembershipId(), "targetMembershipId"), amount(body.amount()));
    }

    Optional<Payee> payee(MoneyChangingRequestBody body, ChangeMoneyCommand command) {
        if (body.merchantId() == null) {
            return Optional.empty();
        }
        String merchantId = memberNumber(body.merchantId(), "merchantId");
        BigDecimal fee = body.fee();
        if (fee == null || fee.signum() < 0 || fee.stripTrailingZeros().scale() > 0 || fee.compareTo(BigDecimal.valueOf(command.amount().value())) > 0) {
            throw new MoneyRequestRejected("INVALID_FEE", "Send a fee that is a whole number from 0 to the amount.");
        }
        return Optional.of(new Payee(merchantId, fee.longValueExact()));
    }

    RecordPayoutCommand parse(PayoutRequestBody body) {
        return new RecordPayoutCommand(paymentId(body.paymentId()), requestId(body.debitRequestId()), memberNumber(body.merchantId(), "merchantId"), amount(body.amount()));
    }

    RefundMoneyCommand parse(RefundRequestBody body) {
        return new RefundMoneyCommand(requestId(body.requestId()), requestId(body.refundedRequestId()));
    }

    static String paymentId(String value) {
        if (value == null || !value.matches("[0-9]{1,18}")) {
            throw new MoneyRequestRejected("INVALID_PAYMENT_ID", "Send the paymentId as a payment number.");
        }
        return value;
    }

    static RequestId requestId(String value) {
        try {
            return new RequestId(value);
        } catch (IllegalArgumentException e) {
            throw new MoneyRequestRejected("INVALID_REQUEST_ID", "Send a requestId of 1 to 64 letters, digits, '-' or '_'.");
        }
    }

    String membershipId(String value) {
        return memberNumber(value, "membershipId");
    }

    private static String memberNumber(String value, String field) {
        if (value == null || !value.matches("[0-9]{1,18}")) {
            throw new MoneyRequestRejected("INVALID_MEMBERSHIP_ID", "Send the " + field + " as a member number.");
        }
        return value;
    }

    private MoneyAmount amount(BigDecimal value) {
        if (value == null || value.signum() <= 0 || value.stripTrailingZeros().scale() > 0 || value.compareTo(maxAmount) > 0) {
            throw new MoneyRequestRejected("INVALID_AMOUNT", "Send an amount that is a whole number from 1 to " + maxAmount.toPlainString() + ".");
        }
        return new MoneyAmount(value.longValueExact());
    }
}
