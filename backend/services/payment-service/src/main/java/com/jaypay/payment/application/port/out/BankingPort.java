package com.jaypay.payment.application.port.out;

import com.jaypay.payment.domain.BankAccount;
import com.jaypay.payment.domain.PayoutStatus;

import java.util.Optional;

public interface BankingPort {

    Optional<BankAccount> getRegisteredBankAccount(String membershipId);

    PayoutStatus pay(String requestId, BankAccount to, long amount);
}
