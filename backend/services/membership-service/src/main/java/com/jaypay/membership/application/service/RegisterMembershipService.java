package com.jaypay.membership.application.service;

import com.jaypay.common.UseCase;
import com.jaypay.membership.application.port.in.RegisterMembershipCommand;
import com.jaypay.membership.application.port.in.RegisterMembershipUseCase;
import com.jaypay.membership.application.port.out.CustomerAccountPort;
import com.jaypay.membership.application.port.out.EncryptionPort;
import com.jaypay.membership.application.port.out.NewCustomerAccount;
import com.jaypay.membership.application.port.out.RegisterMembershipPort;
import com.jaypay.membership.domain.AccountOutcomeUnknownException;
import com.jaypay.membership.domain.AccountsNotAvailableException;
import com.jaypay.membership.domain.Membership;
import lombok.RequiredArgsConstructor;

@UseCase
@RequiredArgsConstructor
public class RegisterMembershipService implements RegisterMembershipUseCase {

    private final RegisterMembershipPort registerMembershipPort;
    private final EncryptionPort encryptionPort;
    private final CustomerAccountPort customerAccountPort;

    @Override
    public Membership registerMembership(RegisterMembershipCommand command) {
        Membership.MembershipName name = new Membership.MembershipName(command.name());
        Membership.MembershipAddress address = new Membership.MembershipAddress(command.address());
        Membership.MembershipIsValid isValid = new Membership.MembershipIsValid(command.isValid());
        Membership.MembershipIsCorp isCorp = new Membership.MembershipIsCorp(command.isCorp());

        Membership.MembershipId membershipId = registerMembershipPort.createMembership(
                name, new Membership.MembershipEmail(encryptionPort.encrypt(command.email())), address, isValid, isCorp
        );
        try {
            customerAccountPort.createAccount(
                    new NewCustomerAccount(membershipId.getMembershipId(), command.email(), command.name(), command.password()));
        } catch (AccountOutcomeUnknownException unknown) {
            if (!accountWasCreated(membershipId, unknown)) {
                registerMembershipPort.removeMembership(membershipId);
                throw new AccountsNotAvailableException("no answer, and no account names the member");
            }
        } catch (RuntimeException noAccount) {
            registerMembershipPort.removeMembership(membershipId);
            throw noAccount;
        }

        return Membership.generateMember(
                membershipId, name, new Membership.MembershipEmail(command.email()), address, isValid, isCorp,
                new Membership.MembershipRefreshToken("")
        );
    }

    private boolean accountWasCreated(Membership.MembershipId membershipId, AccountOutcomeUnknownException unknown) {
        try {
            return customerAccountPort.hasAccount(membershipId.getMembershipId());
        } catch (RuntimeException lookupFailed) {
            unknown.addSuppressed(lookupFailed);
            throw unknown;
        }
    }

}
