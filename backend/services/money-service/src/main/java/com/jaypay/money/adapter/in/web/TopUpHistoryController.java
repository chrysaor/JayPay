package com.jaypay.money.adapter.in.web;

import com.jaypay.common.WebAdapter;
import com.jaypay.common.customer.SignedInCustomer;
import com.jaypay.money.application.port.in.FindTopUpsUseCase;
import com.jaypay.money.domain.TopUp;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@WebAdapter
@RestController
@RequiredArgsConstructor
public class TopUpHistoryController {

    private final MoneyChangingCommands moneyChangingCommands;
    private final FindTopUpsUseCase findTopUpsUseCase;

    @GetMapping(path = "/money/top-ups/{membershipId}")
    List<TopUp> findTopUps(@PathVariable String membershipId,
                           @RequestHeader(name = SignedInCustomer.HEADER, required = false) String signedInMembershipId) {
        SignedInCustomer.mayActFor(signedInMembershipId, membershipId);
        return findTopUpsUseCase.findTopUps(moneyChangingCommands.membershipId(membershipId));
    }
}
