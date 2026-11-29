package com.jaypay.remittance.adapter.out.service;

import com.jaypay.common.CommonHttpClient;
import com.jaypay.common.ExternalSystemAdapter;
import com.jaypay.remittance.application.port.out.Outcome;
import com.jaypay.remittance.application.port.out.WalletPort;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;

@ExternalSystemAdapter
@Slf4j
public class MoneyServiceAdapter implements WalletPort {

    private static final int SUCCEEDED = 1;
    private static final int FAILED = 2;

    private final CommonHttpClient commonHttpClient;
    private final String moneyServiceUrl;

    public MoneyServiceAdapter(CommonHttpClient commonHttpClient, @Value("${service.money.url}") String moneyServiceUrl) {
        this.commonHttpClient = commonHttpClient;
        this.moneyServiceUrl = moneyServiceUrl;
    }

    @Override
    public Outcome decrease(String requestId, String membershipId, long amount, boolean toBankAccount) {
        return change("decrease", requestId, new MoneyChangingRequest(requestId, membershipId, amount, toBankAccount));
    }

    @Override
    public Outcome increase(String requestId, String membershipId, long amount) {
        return change("increase", requestId, new MoneyChangingRequest(requestId, membershipId, amount, false));
    }

    @Override
    public Outcome refund(String requestId, String refundedRequestId) {
        return change("refund", requestId, new RefundRequest(requestId, refundedRequestId));
    }

    @Override
    public boolean confirmTransfer(String debitRequestId) {
        try {
            TransferConfirmation confirmed = commonHttpClient.post(
                    String.join("/", moneyServiceUrl, "ledger", "transfers", "confirm"),
                    new TransferConfirmation(debitRequestId),
                    TransferConfirmation.class).body();
            if (confirmed != null && debitRequestId.equals(confirmed.requestId())) {
                return true;
            }
            log.warn("money-service did not confirm the transfer of {} in the ledger: {}", debitRequestId, confirmed);
        } catch (RuntimeException e) {
            log.warn("money-service did not answer the confirmation of the transfer of {}", debitRequestId, e);
        }
        return false;
    }

    private Outcome change(String direction, String requestId, Object request) {
        try {
            MoneyChangingResult result = commonHttpClient.post(
                    String.join("/", moneyServiceUrl, "money", direction),
                    request,
                    MoneyChangingResult.class).body();
            if (result != null && requestId.equals(result.moneyChangingRequestId())) {
                if (result.moneyChangingResultStatus() == SUCCEEDED) {
                    return Outcome.SUCCEEDED;
                }
                if (result.moneyChangingResultStatus() == FAILED) {
                    return Outcome.FAILED;
                }
            }
            log.warn("money-service did not confirm the change {}: {}", requestId, result);
        } catch (RuntimeException e) {
            log.warn("money-service did not answer the change {}", requestId, e);
        }
        return Outcome.UNCONFIRMED;
    }

    record MoneyChangingRequest(String requestId, String targetMembershipId, long amount, boolean bankTransfer) {
    }

    record TransferConfirmation(String requestId) {
    }

    record RefundRequest(String requestId, String refundedRequestId) {
    }

    record MoneyChangingResult(String moneyChangingRequestId, int moneyChangingResultStatus) {
    }
}
