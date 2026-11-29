package com.jaypay.payment.application.port.in;

import com.jaypay.payment.domain.Merchant;

public interface MerchantUseCase {

    Merchant findMerchant(String merchantId);

    Merchant changeMerchant(Merchant merchant);
}
