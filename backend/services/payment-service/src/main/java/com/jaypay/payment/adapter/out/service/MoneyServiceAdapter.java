package com.jaypay.payment.adapter.out.service;

import com.jaypay.common.CommonHttpClient;
import com.jaypay.payment.application.port.out.MoneyPort;
import com.jaypay.payment.domain.Payment;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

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

    record MoneyChangingRequest(String requestId, String targetMembershipId, long amount, String merchantId, long fee) {
    }

    record MoneyChangingResult(String moneyChangingRequestId, int moneyChangingResultStatus) {
    }

    record PayoutRecord(String paymentId, String debitRequestId, String merchantId, long amount) {
    }
}
