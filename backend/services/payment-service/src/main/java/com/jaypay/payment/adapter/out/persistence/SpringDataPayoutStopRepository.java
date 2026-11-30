package com.jaypay.payment.adapter.out.persistence;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;

import java.util.Optional;

interface SpringDataPayoutStopRepository extends JpaRepository<PayoutStopJpaEntity, Long> {

    Optional<PayoutStopJpaEntity> findFirstByOrderByStopIdDesc();

    @Transactional
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query(nativeQuery = true, value = """
            INSERT INTO payout_stop (reason, stopped_at) VALUES (:reason, now())
            ON CONFLICT DO NOTHING""")
    int stop(@Param("reason") String reason);

    @Transactional
    @Query(nativeQuery = true, value = """
            UPDATE payout_stop SET lifted_by = :liftedBy, lift_reason = :reason, lifted_at = now()
            WHERE lifted_at IS NULL
            RETURNING *""")
    Optional<PayoutStopJpaEntity> lift(@Param("liftedBy") String liftedBy, @Param("reason") String reason);
}
