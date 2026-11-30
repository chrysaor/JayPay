package com.jaypay.payment.domain;

public record Merchant(String merchantId, FeeRate feeRate, MerchantStatus merchantStatus) {

    public boolean switchedOn() {
        return merchantStatus == MerchantStatus.ACTIVE;
    }
}
