package com.jaypay.membership.adapter.in.web;

import com.jaypay.common.customer.SignedInCustomer;
import org.springframework.http.HttpHeaders;
import org.springframework.web.bind.annotation.RequestHeader;
import com.jaypay.common.WebAdapter;
import com.jaypay.common.membership.MembershipResponse;
import com.jaypay.membership.application.port.in.FindMembershipCommand;
import com.jaypay.membership.application.port.in.FindMembershipListByAddressCommand;
import com.jaypay.membership.application.port.in.FindMembershipUseCase;
import com.jaypay.membership.application.port.in.FindMembershipsCommand;
import com.jaypay.membership.domain.Membership;
import com.jaypay.membership.domain.MembershipPage;
import com.jaypay.membership.domain.PublicMembership;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@WebAdapter
@RestController
@RequiredArgsConstructor
public class FindMembershipController {

    private final FindMembershipUseCase findMembershipUseCase;

    @GetMapping(path = "/memberships")
    MemberList findMemberships(@RequestParam(defaultValue = "") String search,
                               @RequestParam(defaultValue = "0") int page,
                               @RequestParam(defaultValue = "20") int size,
                               @RequestHeader HttpHeaders headers) {
        SignedInCustomer.refuseTheCustomerSite(headers);
        MembershipPage found = findMembershipUseCase.findMemberships(new FindMembershipsCommand(search, page, size));
        return new MemberList(found.members().stream().map(MemberRow::of).toList(), found.page(), found.size(), found.total());
    }

    record MemberList(List<MemberRow> members, int page, int size, long total) {
    }

    record MemberRow(String membershipId, String name, boolean corp, boolean valid) {
        static MemberRow of(Membership membership) {
            return new MemberRow(membership.getMembershipId(), membership.getName(), membership.isCorp(), membership.isValid());
        }
    }

    @GetMapping(path = "/memberships/{membershipId}")
    ResponseEntity<MembershipResponse> findMembershipByMemberId(@PathVariable String membershipId,
                                                                @RequestHeader HttpHeaders headers) {
        SignedInCustomer.mayActFor(headers, membershipId);

        FindMembershipCommand command = FindMembershipCommand.builder()
                .membershipId(membershipId)
                .build();

        return findMembershipUseCase.findMembership(command)
                .map(MembershipResponseMapper::toResponse)
                .map(ResponseEntity::ok)
                .orElseGet(() -> ResponseEntity.notFound().build());
    }

    @GetMapping(path = "/memberships/{membershipId}/name")
    PublicMembership findPublicMembership(@PathVariable String membershipId) {
        return findMembershipUseCase.findPublicMembership(FindMembershipCommand.builder().membershipId(membershipId).build());
    }

    @GetMapping(path = "/memberships/merchants")
    List<PublicMembership> findMerchants() {
        return findMembershipUseCase.findMerchants();
    }

    @GetMapping(path = "/memberships/address/{addressName}")
    ResponseEntity<List<MembershipResponse>> findMembershipListByAddress(@PathVariable String addressName) {

        FindMembershipListByAddressCommand command = FindMembershipListByAddressCommand.builder()
                .addressName(addressName)
                .build();

        return ResponseEntity.ok(findMembershipUseCase.findMembershipListByAddress(command).stream()
                .map(MembershipResponseMapper::toResponse)
                .toList());
    }

}
