package com.jaypay.payment.adapter.out.persistence;

import com.jaypay.payment.domain.PayoutStatus;
import jakarta.persistence.CheckConstraint;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.time.Instant;

@Entity
@Table(name = "payout", check = @CheckConstraint(name = "payout_amount_not_negative", constraint = "amount >= 0"))
@Getter
@NoArgsConstructor
public class PayoutJpaEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long payoutId;

    @Column(nullable = false, unique = true, length = 64)
    private String requestId;

    @Column(nullable = false)
    private Long merchantId;

    @Column(nullable = false)
    private long amount;

    @Column(nullable = false)
    private String bankName;

    @Column(nullable = false)
    private String bankAccountNumber;

    @Column(nullable = false)
    @Enumerated(EnumType.STRING)
    private PayoutStatus payoutStatus;

    @Column(nullable = false)
    private Instant requestedAt;

    private Instant answeredAt;
}
