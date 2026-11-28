package com.jaypay.membership.adapter.out.persistence;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;

public interface SpringDataMembershipRepository extends JpaRepository<MembershipJpaEntity, Long> {

    @Query("SELECT e FROM MembershipJpaEntity e where e.address = :address")
    List<MembershipJpaEntity> findByAddress(@Param("address") String address);

    @Query("SELECT e FROM MembershipJpaEntity e WHERE e.isCorp = true AND e.isValid = true ORDER BY e.name, e.membershipId")
    List<MembershipJpaEntity> findMerchants();

}
