package com.jaypay.payment.adapter.in.web;

import com.jaypay.common.WebAdapter;
import com.jaypay.payment.application.port.in.MerchantUseCase;
import com.jaypay.payment.domain.Merchant;
import com.jaypay.payment.domain.MerchantStatus;
import lombok.RequiredArgsConstructor;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

import java.math.BigDecimal;

@WebAdapter
@RestController
@RequiredArgsConstructor
public class MerchantController {

    private final PaymentCommands paymentCommands;
    private final MerchantUseCase merchantUseCase;

    @GetMapping(path = "/merchants/{merchantId}")
    MerchantDetail findMerchant(@PathVariable String merchantId) {
        return MerchantDetail.of(merchantUseCase.findMerchant(paymentCommands.merchantId(merchantId)));
    }

    @PutMapping(path = "/merchants/{merchantId}", consumes = MediaType.APPLICATION_JSON_VALUE)
    MerchantDetail changeMerchant(@PathVariable String merchantId, @RequestBody MerchantRequest request) {
        return MerchantDetail.of(merchantUseCase.changeMerchant(paymentCommands.merchant(merchantId, request)));
    }

    public record MerchantRequest(BigDecimal feeRateBasisPoints, String merchantStatus) {
    }

    public record MerchantDetail(String merchantId, int feeRateBasisPoints, MerchantStatus merchantStatus) {

        static MerchantDetail of(Merchant merchant) {
            return new MerchantDetail(merchant.merchantId(), merchant.feeRate().basisPoints(), merchant.merchantStatus());
        }
    }
}
