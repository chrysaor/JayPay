package com.jaypay.money.application.service;

import com.jaypay.common.UseCase;
import com.jaypay.money.application.port.in.FindMemberMoneyListByMembershipIdsQuery;
import com.jaypay.money.application.port.in.FindMemberMoneyQueryUseCase;
import com.jaypay.money.application.port.in.FindTopUpsUseCase;
import com.jaypay.money.application.port.out.FindTopUpsPort;
import com.jaypay.money.application.port.out.GetMemberMoneyListPort;
import com.jaypay.money.domain.MemberMoney;
import com.jaypay.money.domain.TopUp;
import lombok.RequiredArgsConstructor;

import jakarta.transaction.Transactional;
import java.util.List;


@UseCase
@RequiredArgsConstructor
@Transactional
public class FindMemberMoneyQueryService implements FindMemberMoneyQueryUseCase, FindTopUpsUseCase {

    private static final int HISTORY_SIZE = 50;

    private final GetMemberMoneyListPort getMemberMoneyListPort;
    private final FindTopUpsPort findTopUpsPort;

    @Override
    public List<MemberMoney> findMemberMoneyListByMembershipIds(FindMemberMoneyListByMembershipIdsQuery query) {
        return getMemberMoneyListPort.getMemberMoneys(query.membershipIds());
    }

    @Override
    public List<TopUp> findTopUps(String membershipId) {
        return findTopUpsPort.findTopUps(membershipId, HISTORY_SIZE);
    }

}
