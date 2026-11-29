package com.jaypay.payment.adapter.out.persistence;

import com.jaypay.common.PersistenceAdapter;
import com.jaypay.payment.application.port.out.MerchantPort;
import com.jaypay.payment.domain.FeeRate;
import com.jaypay.payment.domain.Merchant;
import lombok.RequiredArgsConstructor;

import java.util.Optional;

@PersistenceAdapter
@RequiredArgsConstructor
public class MerchantPersistenceAdapter implements MerchantPort {

    private final SpringDataMerchantRepository merchantRepository;

    @Override
    public Merchant enroll(String merchantId, FeeRate feeRate) {
        merchantRepository.enroll(Long.parseLong(merchantId), feeRate.basisPoints());
        return find(merchantId).orElseThrow();
    }

    @Override
    public Merchant save(Merchant merchant) {
        merchantRepository.save(Long.parseLong(merchant.merchantId()), merchant.feeRate().basisPoints(), merchant.merchantStatus().name());
        return find(merchant.merchantId()).orElseThrow();
    }

    @Override
    public Optional<Merchant> find(String merchantId) {
        return merchantRepository.findById(Long.parseLong(merchantId))
                .map(entity -> new Merchant(entity.getMerchantId().toString(), new FeeRate(entity.getFeeRateBasisPoints()),
                        entity.getMerchantStatus()));
    }
}
