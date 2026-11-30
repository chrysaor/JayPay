package com.jaypay.payment.application.service;

import com.jaypay.common.UseCase;
import com.jaypay.payment.application.port.in.MerchantUseCase;
import com.jaypay.payment.application.port.out.GetMembershipPort;
import com.jaypay.payment.application.port.out.MerchantPort;
import com.jaypay.payment.domain.Merchant;
import com.jaypay.payment.domain.PaymentRejectedException;
import com.jaypay.payment.domain.PaymentRejectedException.Reason;
import lombok.RequiredArgsConstructor;

@UseCase
@RequiredArgsConstructor
public class MerchantService implements MerchantUseCase {

    private final MerchantPort merchantPort;
    private final GetMembershipPort getMembershipPort;

    @Override
    public Merchant findMerchant(String merchantId) {
        return merchantPort.find(merchantId).orElseThrow(() -> new PaymentRejectedException(Reason.MERCHANT_NOT_FOUND));
    }

    @Override
    public Merchant changeMerchant(Merchant merchant) {
        if (!getMembershipPort.getMembership(merchant.merchantId()).corp()) {
            throw new PaymentRejectedException(Reason.MERCHANT_NOT_FOUND);
        }
        return merchantPort.save(merchant);
    }
}
