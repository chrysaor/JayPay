package com.jaypay.payment.application.service;

import com.jaypay.common.UseCase;
import com.jaypay.payment.application.port.in.FinishSettlementUseCase;
import com.jaypay.payment.application.port.in.PayoutStopUseCase;
import com.jaypay.payment.application.port.in.SettlementOutcome;
import com.jaypay.payment.application.port.in.SettlementUseCase;
import com.jaypay.payment.application.port.out.BankingPort;
import com.jaypay.payment.application.port.out.MoneyPort;
import com.jaypay.payment.application.port.out.PaymentPort;
import com.jaypay.payment.application.port.out.PayoutAttemptPort;
import com.jaypay.payment.application.port.out.PayoutStopPort;
import com.jaypay.payment.application.port.out.SettlementFlowPort;
import com.jaypay.payment.domain.BankAccount;
import com.jaypay.payment.domain.Payment;
import com.jaypay.payment.domain.PaymentRejectedException;
import com.jaypay.payment.domain.PaymentRejectedException.Reason;
import com.jaypay.payment.domain.PaymentStatus;
import com.jaypay.payment.domain.PayoutAttempt;
import com.jaypay.payment.domain.PayoutStatus;
import com.jaypay.payment.domain.PayoutStop;
import com.jaypay.payment.domain.Reconciliation;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

@UseCase
@RequiredArgsConstructor
@Slf4j
public class SettlementService implements SettlementUseCase, FinishSettlementUseCase, PayoutStopUseCase {

    private final PaymentPort paymentPort;
    private final MoneyPort moneyPort;
    private final BankingPort bankingPort;
    private final PayoutAttemptPort payoutAttemptPort;
    private final SettlementFlowPort settlementFlowPort;
    private final PayoutStopPort payoutStopPort;

    @Override
    public Optional<PayoutStop> latestPayoutStop() {
        return payoutStopPort.latest();
    }

    @Override
    public PayoutStop liftPayoutStop(String liftedBy, String reason) {
        PayoutStop lifted = payoutStopPort.lift(liftedBy, reason).orElseThrow(() -> new PaymentRejectedException(Reason.PAYOUTS_NOT_STOPPED));
        log.info("{} lifted the payout stop of {}, so the next settlement run pays out", liftedBy, lifted.stoppedAt());
        return lifted;
    }

    @Override
    public void settlePaidPayments() {
        if (payoutStopPort.latest().filter(PayoutStop::active).isPresent()) {
            return;
        }
        List<Payment> payable = paymentPort.findPayable();
        if (payable.isEmpty()) {
            return;
        }
        Optional<Reconciliation> reconciliation = moneyPort.reconcile();
        if (reconciliation.isEmpty()) {
            log.warn("Settlement pays nothing out in this run, because {}", Reconciliation.UNREAD);
            return;
        }
        if (!reconciliation.get().balanced()) {
            String reason = reconciliation.get().problem();
            log.error("Settlement pays nothing out until an admin lifts the payout stop, because {}", reason);
            payoutStopPort.stop(reason);
            return;
        }
        Map<String, Optional<BankAccount>> accounts = new HashMap<>();
        for (Payment payment : payable) {
            Optional<BankAccount> account = accounts.computeIfAbsent(payment.franchiseId(), bankingPort::getRegisteredBankAccount);
            if (account.isEmpty()) {
                log.error("Merchant {} has no bank account, so payment {} stays paid", payment.franchiseId(), payment.paymentId());
                settlementFlowPort.waitingForAccount(payment);
            } else {
                settle(payment, account.get());
            }
        }
    }

    private void settle(Payment payment, BankAccount account) {
        if (!moneyPort.recordPayout(payment)) {
            log.warn("The ledger did not record the payout of payment {} as sent, so nothing is sent and the next run asks again",
                    payment.paymentId());
            return;
        }
        settlementFlowPort.started(payment);
        PayoutAttempt attempt = payoutAttemptPort.current(payment, account);
        PayoutStatus payout = pay(attempt, payment);
        if (payout == PayoutStatus.REFUSED && !attempt.account().equals(account)) {
            attempt = payoutAttemptPort.next(attempt, payment, account);
            payout = pay(attempt, payment);
        }
        settlementFlowPort.paidOut(payment, payout);
        switch (payout) {
            case PAID -> {
                if (moneyPort.confirmPayout(payment) && paymentPort.settle(payment.paymentId())) {
                    settlementFlowPort.settled(payment);
                }
            }
            case REFUSED -> log.error("The bank refused the payout of payment {} to merchant {}, so it stays paid until the merchant registers another account",
                    payment.paymentId(), payment.franchiseId());
            case UNCONFIRMED -> log.warn("The bank did not confirm the payout of payment {}, so the next run asks again",
                    payment.paymentId());
        }
    }

    private PayoutStatus pay(PayoutAttempt attempt, Payment payment) {
        PayoutStatus answer = bankingPort.pay(attempt.requestId(), attempt.account(), payment.charge().payout());
        if (answer != PayoutStatus.UNCONFIRMED) {
            payoutAttemptPort.answered(attempt, answer);
        }
        return answer;
    }

    @Override
    public List<Payment> getPaidPayments() {
        return paymentPort.findPayable();
    }

    @Override
    public SettlementOutcome finishSettlement(long paymentId) {
        Payment paid = paymentPort.find(paymentId).orElseThrow(() -> new PaymentRejectedException(Reason.PAYMENT_NOT_FOUND));
        if (paid.paymentStatus() == PaymentStatus.PAID && !(moneyPort.recordPayout(paid) && moneyPort.confirmPayout(paid))) {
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
