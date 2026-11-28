package com.jaypay.membership.application.service;

import com.jaypay.common.UseCase;
import com.jaypay.membership.application.port.in.FindMembershipCommand;
import com.jaypay.membership.application.port.in.FindMembershipListByAddressCommand;
import com.jaypay.membership.application.port.in.FindMembershipUseCase;
import com.jaypay.membership.application.port.out.EncryptionPort;
import com.jaypay.membership.application.port.out.FindMembershipPort;
import com.jaypay.membership.application.port.in.MembershipNotFoundException;
import com.jaypay.membership.domain.Membership;
import com.jaypay.membership.domain.PublicMembership;
import lombok.RequiredArgsConstructor;

import jakarta.transaction.Transactional;
import java.util.List;
import java.util.Optional;

@RequiredArgsConstructor
@UseCase
@Transactional
public class FindMembershipService implements FindMembershipUseCase {

    private final FindMembershipPort findMembershipPort;
    private final EncryptionPort encryptionPort;

    @Override
    public Optional<Membership> findMembership(FindMembershipCommand command) {
        return findMembershipPort.findMembership(new Membership.MembershipId(command.membershipId()))
                .map(stored -> stored.withEmail(encryptionPort.decrypt(stored.getEmail())));
    }

    @Override
    public boolean isValidMembership(FindMembershipCommand command) {
        return findMembershipPort.isValidMembership(new Membership.MembershipId(command.membershipId()));
    }

    @Override
    public List<Membership> findMembershipListByAddress(FindMembershipListByAddressCommand command) {
        return findMembershipPort.findMembershipListByAddress(new Membership.MembershipAddress(command.addressName())).stream()
                .map(stored -> stored.withEmail(encryptionPort.decrypt(stored.getEmail())))
                .toList();
    }

    @Override
    public PublicMembership findPublicMembership(FindMembershipCommand command) {
        return findMembershipPort.findMembership(new Membership.MembershipId(command.membershipId()))
                .filter(Membership::isValid)
                .map(Membership::toPublic)
                .orElseThrow(() -> new MembershipNotFoundException(command.membershipId()));
    }

    @Override
    public List<PublicMembership> findMerchants() {
        return findMembershipPort.findMerchants().stream().map(Membership::toPublic).toList();
    }
}
