package com.jaypay.payment.adapter.out.persistence;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;

interface SpringDataMerchantRepository extends JpaRepository<MerchantJpaEntity, Long> {

    @Transactional
    @Modifying(clearAutomatically = true)
    @Query(nativeQuery = true, value = """
            INSERT INTO merchant (merchant_id, fee_rate_basis_points, merchant_status)
            VALUES (:merchantId, :feeRateBasisPoints, 'ACTIVE')
            ON CONFLICT (merchant_id) DO NOTHING""")
    int enroll(@Param("merchantId") long merchantId, @Param("feeRateBasisPoints") int feeRateBasisPoints);

    @Transactional
    @Modifying(clearAutomatically = true)
    @Query(nativeQuery = true, value = """
            INSERT INTO merchant (merchant_id, fee_rate_basis_points, merchant_status)
            VALUES (:merchantId, :feeRateBasisPoints, :merchantStatus)
            ON CONFLICT (merchant_id) DO UPDATE
            SET fee_rate_basis_points = excluded.fee_rate_basis_points, merchant_status = excluded.merchant_status""")
    int save(@Param("merchantId") long merchantId, @Param("feeRateBasisPoints") int feeRateBasisPoints,
             @Param("merchantStatus") String merchantStatus);
}
