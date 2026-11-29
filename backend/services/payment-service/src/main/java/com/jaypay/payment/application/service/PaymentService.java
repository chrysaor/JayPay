package com.jaypay.payment.application.service;

import com.jaypay.common.UseCase;
import com.jaypay.payment.application.port.in.FindPaymentHistoryUseCase;
import com.jaypay.payment.application.port.in.FinishSettlementUseCase;
import com.jaypay.payment.application.port.in.RequestPaymentCommand;
import com.jaypay.payment.application.port.in.RequestPaymentUseCase;
import com.jaypay.payment.application.port.in.ResumeUnconfirmedPaymentsUseCase;
import com.jaypay.payment.application.port.in.SettlementOutcome;
import com.jaypay.payment.application.port.out.GetMembershipPort;
import com.jaypay.payment.application.port.out.MembershipStatus;
import com.jaypay.payment.application.port.out.MerchantPort;
import com.jaypay.payment.application.port.out.MoneyPort;
import com.jaypay.payment.application.port.out.PaymentFlowPort;
import com.jaypay.payment.application.port.out.PaymentPort;
import com.jaypay.payment.application.port.out.PaymentPort.SweptPayment;
import com.jaypay.payment.domain.FeeRate;
import com.jaypay.payment.domain.Merchant;
import com.jaypay.payment.domain.NewPayment;
import com.jaypay.payment.domain.Payment;
import com.jaypay.payment.domain.PaymentRejectedException;
import com.jaypay.payment.domain.PaymentRejectedException.Reason;
import com.jaypay.payment.domain.PaymentStatus;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;

import java.time.Duration;
import java.util.List;
import java.util.Optional;

@UseCase
@Slf4j
public class PaymentService implements RequestPaymentUseCase, FinishSettlementUseCase, ResumeUnconfirmedPaymentsUseCase, FindPaymentHistoryUseCase {

    private static final int HISTORY_SIZE = 50;

    private final PaymentPort paymentPort;
    private final GetMembershipPort getMembershipPort;
    private final MerchantPort merchantPort;
    private final MoneyPort moneyPort;
    private final PaymentFlowPort paymentFlowPort;
    private final FeeRate feeRate;
    private final Duration sweepRetryAfter;
    private final int sweepAttempts;

    public PaymentService(PaymentPort paymentPort,
                          GetMembershipPort getMembershipPort,
                          MerchantPort merchantPort,
                          MoneyPort moneyPort,
                          PaymentFlowPort paymentFlowPort,
                          @Value("${payment.fee-rate-basis-points}") int feeRateBasisPoints,
                          @Value("${payment.sweep.retry-after}") Duration sweepRetryAfter,
                          @Value("${payment.sweep.attempts}") int sweepAttempts) {
        this.paymentPort = paymentPort;
        this.getMembershipPort = getMembershipPort;
        this.merchantPort = merchantPort;
        this.moneyPort = moneyPort;
        this.paymentFlowPort = paymentFlowPort;
        this.feeRate = new FeeRate(feeRateBasisPoints);
        this.sweepRetryAfter = sweepRetryAfter;
        this.sweepAttempts = sweepAttempts;
    }

    @Override
    public List<Payment> findPaymentHistory(String membershipId) {
        return paymentPort.findPaidBy(membershipId, HISTORY_SIZE);
    }

    @Override
    public Payment requestPayment(RequestPaymentCommand command) {
        Payment payment = paymentPort.findByRequestId(command.requestId()).orElseGet(() -> claim(command));
        if (!payment.sameRequestAs(command.requestMembershipId(), command.franchiseId(), command.requestPrice())) {
            throw new PaymentRejectedException(Reason.REQUEST_ID_REUSED);
        }
        if (payment.paymentStatus() != PaymentStatus.REQUESTED) {
            return payment;
        }
        return resume(payment).orElseThrow(() -> new PaymentRejectedException(Reason.PAYMENT_NOT_CONFIRMED));
    }

    @Override
    public void resumeUnconfirmedPayments() {
        for (SweptPayment swept : paymentPort.sweep(sweepRetryAfter, sweepAttempts)) {
            Payment payment = swept.payment();
            resume(payment).ifPresentOrElse(
                    concluded -> log.info("The sweep finished payment {} as {}", concluded.paymentId(), concluded.paymentStatus()),
                    () -> {
                        if (swept.attempt() >= sweepAttempts) {
                            log.error("Payment {} stays REQUESTED: money-service did not confirm the debit {} after {} sweeps",
                                    payment.paymentId(), payment.debitRequestId(), swept.attempt());
                        }
                    });
        }
    }

    private Optional<Payment> resume(Payment payment) {
        Optional<PaymentStatus> outcome = switch (moneyPort.decreaseMoney(payment)) {
            case SUCCEEDED -> Optional.of(PaymentStatus.PAID);
            case FAILED -> Optional.of(PaymentStatus.FAILED);
            case UNCONFIRMED -> Optional.empty();
        };
        return outcome.map(status -> {
            Payment concluded = paymentPort.conclude(payment.paymentId(), status);
            paymentFlowPort.concluded(concluded);
            return concluded;
        });
    }

    private Payment claim(RequestPaymentCommand command) {
        Merchant merchant = payee(command);
        Payment claimed = paymentPort.claim(NewPayment.of(command.requestId(), command.requestMembershipId(), command.franchiseId(),
                command.requestPrice(), merchant.feeRate()));
        if (claimed.sameRequestAs(command.requestMembershipId(), command.franchiseId(), command.requestPrice())) {
            paymentFlowPort.requested(claimed);
        }
        return claimed;
    }

    private Merchant payee(RequestPaymentCommand command) {
        if (!getMembershipPort.getMembership(command.requestMembershipId()).valid()) {
            throw refused(command, Reason.INVALID_PAYER);
        }
        MembershipStatus member = getMembershipPort.getMembership(command.franchiseId());
        if (!member.valid() || !member.corp()) {
            throw refused(command, Reason.INVALID_MERCHANT);
        }
        Merchant merchant = merchantPort.enroll(command.franchiseId(), feeRate);
        if (!merchant.switchedOn()) {
            throw refused(command, Reason.MERCHANT_SUSPENDED);
        }
        return merchant;
    }

    private PaymentRejectedException refused(RequestPaymentCommand command, Reason reason) {
        paymentFlowPort.refused(command.requestId(), command.requestMembershipId(), command.requestPrice(), reason);
        return new PaymentRejectedException(reason);
    }

    @Override
    public List<Payment> getPaidPayments() {
        return paymentPort.findPayable();
    }

    @Override
    public SettlementOutcome finishSettlement(long paymentId) {
        Payment paid = paymentPort.find(paymentId).orElseThrow(() -> new PaymentRejectedException(Reason.PAYMENT_NOT_FOUND));
        if (paid.paymentStatus() == PaymentStatus.PAID && !moneyPort.recordPayout(paid)) {
            throw new PaymentRejectedException(Reason.PAYOUT_NOT_RECORDED);
        }
        boolean settledNow = paymentPort.settle(paymentId);
        Payment payment = paymentPort.find(paymentId).orElseThrow(() -> new PaymentRejectedException(Reason.PAYMENT_NOT_FOUND));
        if (payment.paymentStatus() != PaymentStatus.SETTLED) {
            throw new PaymentRejectedException(Reason.PAYMENT_NOT_PAID);
        }
        return new SettlementOutcome(payment, !settledNow);
    }
}
