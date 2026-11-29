package com.jaypay.payment.application.port.out;

import com.jaypay.payment.domain.FeeRate;
import com.jaypay.payment.domain.Merchant;

import java.util.Optional;

public interface MerchantPort {

    Merchant enroll(String merchantId, FeeRate feeRate);

    Merchant save(Merchant merchant);

    Optional<Merchant> find(String merchantId);
}
