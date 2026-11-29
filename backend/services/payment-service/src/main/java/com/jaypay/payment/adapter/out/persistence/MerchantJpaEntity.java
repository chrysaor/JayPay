package com.jaypay.payment.adapter.out.persistence;

import com.jaypay.payment.domain.MerchantStatus;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Entity
@Table(name = "merchant")
@Getter
@NoArgsConstructor
public class MerchantJpaEntity {

    @Id
    private Long merchantId;

    @Column(nullable = false)
    private int feeRateBasisPoints;

    @Column(nullable = false)
    @Enumerated(EnumType.STRING)
    private MerchantStatus merchantStatus;
}
