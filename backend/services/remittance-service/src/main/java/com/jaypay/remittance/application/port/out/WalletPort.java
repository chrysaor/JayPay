package com.jaypay.remittance.application.port.out;

public interface WalletPort {

    Outcome decrease(String requestId, String membershipId, long amount, boolean toBankAccount);

    Outcome increase(String requestId, String membershipId, long amount);

    Outcome refund(String requestId, String refundedRequestId);

    boolean confirmTransfer(String debitRequestId);
}
