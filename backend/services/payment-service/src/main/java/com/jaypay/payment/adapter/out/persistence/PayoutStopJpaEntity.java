package com.jaypay.payment.adapter.out.persistence;

import jakarta.persistence.CheckConstraint;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.time.Instant;

@Entity
@Table(name = "payout_stop", check = @CheckConstraint(name = "payout_stop_lifted_by_someone_with_a_reason", constraint = """
        (lifted_at is null and lifted_by is null and lift_reason is null)
        or (lifted_at is not null and length(btrim(lifted_by)) > 0 and length(btrim(lift_reason)) > 0)"""))
@Getter
@NoArgsConstructor
public class PayoutStopJpaEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long stopId;

    @Column(nullable = false, length = 1000)
    private String reason;

    @Column(nullable = false)
    private Instant stoppedAt;

    private String liftedBy;

    @Column(length = 1000)
    private String liftReason;

    private Instant liftedAt;
}
