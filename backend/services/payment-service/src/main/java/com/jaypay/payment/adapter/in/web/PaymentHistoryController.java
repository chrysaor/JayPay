package com.jaypay.payment.adapter.in.web;

import com.jaypay.common.WebAdapter;
import com.jaypay.common.customer.SignedInCustomer;
import com.jaypay.payment.application.port.in.FindPaymentHistoryUseCase;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@WebAdapter
@RestController
@RequiredArgsConstructor
public class PaymentHistoryController {

    private final PaymentCommands paymentCommands;
    private final FindPaymentHistoryUseCase findPaymentHistoryUseCase;

    @GetMapping(path = "/payment/history/{membershipId}")
    List<PaymentDetail> findPaymentHistory(@PathVariable String membershipId,
                                           @RequestHeader(name = SignedInCustomer.HEADER, required = false) String signedInMembershipId) {
        SignedInCustomer.mayActFor(signedInMembershipId, membershipId);
        return findPaymentHistoryUseCase.findPaymentHistory(paymentCommands.membershipId(membershipId)).stream()
                .map(PaymentDetail::of)
                .toList();
    }
}
