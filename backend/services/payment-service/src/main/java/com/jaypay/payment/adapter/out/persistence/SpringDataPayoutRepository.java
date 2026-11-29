package com.jaypay.payment.adapter.out.persistence;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;

interface SpringDataPayoutRepository extends JpaRepository<PayoutJpaEntity, Long> {

    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query(nativeQuery = true, value = """
            WITH claimed AS (
                INSERT INTO payout (request_id, merchant_id, amount, bank_name, bank_account_number, payout_status, requested_at)
                VALUES (:requestId, :merchantId, :amount, :bankName, :bankAccountNumber, 'UNCONFIRMED', now())
                ON CONFLICT (request_id) DO NOTHING
                RETURNING payout_id)
            INSERT INTO payout_payment (payout_id, payment_id, attempt)
            SELECT payout_id, :paymentId, :attempt FROM claimed""")
    int claim(@Param("paymentId") long paymentId,
              @Param("attempt") int attempt,
              @Param("requestId") String requestId,
              @Param("merchantId") long merchantId,
              @Param("amount") long amount,
              @Param("bankName") String bankName,
              @Param("bankAccountNumber") String bankAccountNumber);

    @Query(nativeQuery = true, value = """
            SELECT payout_payment.payment_id AS "paymentId", payout_payment.attempt AS "attempt",
                   payout.bank_name AS "bankName", payout.bank_account_number AS "bankAccountNumber"
            FROM payout_payment JOIN payout ON payout.payout_id = payout_payment.payout_id
            WHERE payout_payment.payment_id = :paymentId
            ORDER BY payout_payment.attempt DESC
            LIMIT 1""")
    Optional<StoredAttempt> findCurrent(@Param("paymentId") long paymentId);

    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query(nativeQuery = true, value = """
            UPDATE payout SET payout_status = :answer, answered_at = now()
            WHERE request_id = :requestId AND payout_status = 'UNCONFIRMED'""")
    int answer(@Param("requestId") String requestId, @Param("answer") String answer);

    interface StoredAttempt {

        long getPaymentId();

        int getAttempt();

        String getBankName();

        String getBankAccountNumber();
    }
}
