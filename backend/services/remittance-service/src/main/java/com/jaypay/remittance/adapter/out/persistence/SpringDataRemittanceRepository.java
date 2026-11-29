package com.jaypay.remittance.adapter.out.persistence;

import org.springframework.data.domain.Limit;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface SpringDataRemittanceRepository extends JpaRepository<RemittanceJpaEntity, UUID> {

    Optional<RemittanceJpaEntity> findByRequestId(String requestId);

    @Query("""
            SELECT r FROM RemittanceJpaEntity r
            WHERE r.fromMembershipId = :membershipId
               OR (r.toMembershipId = :membershipId AND r.remittanceStatus = com.jaypay.remittance.domain.RemittanceStatus.COMPLETED)
            ORDER BY r.requestedAt DESC, r.remittanceId""")
    List<RemittanceJpaEntity> findSentOrReceived(@Param("membershipId") long membershipId, Limit limit);

    @Transactional
    @Modifying(clearAutomatically = true)
    @Query(nativeQuery = true, value = """
            INSERT INTO remittance (remittance_id, request_id, from_membership_id, remittance_type, to_membership_id, to_bank_name,
                                    to_bank_account_number, amount, remittance_status, requested_at, updated_at)
            VALUES (:remittanceId, :requestId, :fromMembershipId, :remittanceType, CAST(:toMembershipId AS bigint),
                    CAST(:toBankName AS varchar), CAST(:toBankAccountNumber AS varchar), :amount, 'REQUESTED', now(), now())
            ON CONFLICT (request_id) DO NOTHING""")
    int claim(@Param("remittanceId") UUID remittanceId, @Param("requestId") String requestId,
              @Param("fromMembershipId") long fromMembershipId, @Param("remittanceType") String remittanceType,
              @Param("toMembershipId") Long toMembershipId, @Param("toBankName") String toBankName,
              @Param("toBankAccountNumber") String toBankAccountNumber, @Param("amount") long amount);

    @Transactional
    @Modifying(clearAutomatically = true)
    @Query(nativeQuery = true, value = """
            UPDATE remittance SET remittance_status = :next, updated_at = now()
            WHERE remittance_id = :remittanceId AND remittance_status = :current""")
    int advance(@Param("remittanceId") UUID remittanceId, @Param("current") String current, @Param("next") String next);

    @Transactional
    @Query(nativeQuery = true, value = """
            UPDATE remittance SET sweep_attempts = sweep_attempts + 1
            WHERE remittance_id IN (SELECT remittance_id FROM remittance
                                    WHERE remittance_status IN (:unfinished) AND sweep_attempts < :attempts
                                      AND requested_at < now() - make_interval(secs => :retryAfterSeconds * (sweep_attempts + 1))
                                    FOR UPDATE SKIP LOCKED)
            RETURNING *""")
    List<RemittanceJpaEntity> sweep(@Param("unfinished") List<String> unfinished, @Param("retryAfterSeconds") double retryAfterSeconds,
                                    @Param("attempts") int attempts);
}
