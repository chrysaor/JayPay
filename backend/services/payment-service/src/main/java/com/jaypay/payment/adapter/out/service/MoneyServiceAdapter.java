package com.jaypay.payment.adapter.out.service;

import com.jaypay.common.CommonHttpClient;
import com.jaypay.common.HttpReply;
import com.jaypay.payment.application.port.out.MoneyPort;
import com.jaypay.payment.domain.Payment;
import com.jaypay.payment.domain.Reconciliation;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.util.Optional;

@Component
@Slf4j
public class MoneyServiceAdapter implements MoneyPort {

    private static final int SUCCEEDED = 1;
    private static final int FAILED = 2;

    private final CommonHttpClient commonHttpClient;
    private final String moneyServiceUrl;

    public MoneyServiceAdapter(CommonHttpClient commonHttpClient,
                               @Value("${service.money.url}") String moneyServiceUrl) {
        this.commonHttpClient = commonHttpClient;
        this.moneyServiceUrl = moneyServiceUrl;
    }

    @Override
    public Debit decreaseMoney(Payment payment) {
        String requestId = payment.debitRequestId();
        try {
            MoneyChangingResult result = commonHttpClient.post(
                    String.join("/", moneyServiceUrl, "money", "decrease"),
                    new MoneyChangingRequest(requestId, payment.requestMembershipId(), payment.requestPrice(), payment.franchiseId(), payment.charge().fee()),
                    MoneyChangingResult.class).body();
            if (result != null && requestId.equals(result.moneyChangingRequestId())) {
                if (result.moneyChangingResultStatus() == SUCCEEDED) {
                    return Debit.SUCCEEDED;
                }
                if (result.moneyChangingResultStatus() == FAILED) {
                    return Debit.FAILED;
                }
            }
            log.warn("money-service did not confirm the debit {}: {}", requestId, result);
        } catch (RuntimeException e) {
            log.warn("money-service did not answer the debit {}", requestId, e);
        }
        return Debit.UNCONFIRMED;
    }

    @Override
    public boolean recordPayout(Payment payment) {
        String paymentId = String.valueOf(payment.paymentId());
        try {
            PayoutRecord recorded = commonHttpClient.post(
                    String.join("/", moneyServiceUrl, "ledger", "payouts"),
                    new PayoutRecord(paymentId, payment.debitRequestId(), payment.franchiseId(), payment.charge().payout()),
                    PayoutRecord.class).body();
            if (recorded != null && paymentId.equals(recorded.paymentId())) {
                return true;
            }
            log.warn("money-service did not record the payout of payment {}: {}", paymentId, recorded);
        } catch (RuntimeException e) {
            log.warn("money-service did not answer the payout of payment {}", paymentId, e);
        }
        return false;
    }

    @Override
    public boolean confirmPayout(Payment payment) {
        String paymentId = String.valueOf(payment.paymentId());
        try {
            PayoutConfirmation confirmed = commonHttpClient.post(
                    String.join("/", moneyServiceUrl, "ledger", "payouts", "confirm"),
                    new PayoutConfirmation(paymentId),
                    PayoutConfirmation.class).body();
            if (confirmed != null && paymentId.equals(confirmed.paymentId())) {
                return true;
            }
            log.warn("money-service did not confirm the payout of payment {} in the ledger: {}", paymentId, confirmed);
        } catch (RuntimeException e) {
            log.warn("money-service did not answer the confirmation of the payout of payment {}", paymentId, e);
        }
        return false;
    }

    @Override
    public Optional<Reconciliation> reconcile() {
        String url = String.join("/", moneyServiceUrl, "ledger", "reconciliation");
        try {
            HttpReply<LedgerReconciliation> reply = commonHttpClient.get(url, LedgerReconciliation.class);
            LedgerReconciliation read = reply.body();
            if (reply.isSuccessful() && read != null && read.difference() != null && read.unbalancedEntries() != null
                    && read.mismatchedWalletCount() != null) {
                return Optional.of(new Reconciliation(read.difference(), read.unbalancedEntries(), read.mismatchedWalletCount()));
            }
            log.warn("money-service did not answer the reconciliation of the ledger at {}: status {}", url, reply.status());
        } catch (RuntimeException e) {
            log.warn("money-service did not answer the reconciliation of the ledger at {}", url, e);
        }
        return Optional.empty();
    }

    record LedgerReconciliation(Long difference, Long unbalancedEntries, Long mismatchedWalletCount) {
    }

    record MoneyChangingRequest(String requestId, String targetMembershipId, long amount, String merchantId, long fee) {
    }

    record MoneyChangingResult(String moneyChangingRequestId, int moneyChangingResultStatus) {
    }

    record PayoutRecord(String paymentId, String debitRequestId, String merchantId, long amount) {
    }

    record PayoutConfirmation(String paymentId) {
    }
}
