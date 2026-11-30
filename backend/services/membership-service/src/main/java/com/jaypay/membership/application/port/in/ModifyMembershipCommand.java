package com.jaypay.membership.application.port.in;

import lombok.Builder;

@Builder
public record ModifyMembershipCommand(String membershipId, String name, String email, String address, boolean isValid, boolean isCorp) {
    public ModifyMembershipCommand {
        if (membershipId == null || membershipId.isBlank()) {
            throw new MembershipRequestRejected("MEMBERSHIP_ID_REQUIRED", "Send the id of the membership to change.");
        }
        if (name == null || name.isBlank()) {
            throw new MembershipRequestRejected("NAME_REQUIRED", "Send a name that is not blank.");
        }
        MembershipFields.requireFits(name, "NAME_TOO_LONG", "a name");
        if (email == null || email.isBlank()) {
            throw new MembershipRequestRejected("EMAIL_REQUIRED", "Send an email address that is not blank.");
        }
        MembershipFields.requireEmailForm(email);
        if (address == null || address.isBlank()) {
            throw new MembershipRequestRejected("ADDRESS_REQUIRED", "Send an address that is not blank.");
        }
        MembershipFields.requireFits(address, "ADDRESS_TOO_LONG", "an address");
        if (!isValid) {
            throw new MembershipRequestRejected("MEMBERSHIP_MUST_STAY_VALID", "A membership cannot be made invalid, so nothing changed.");
        }
    }
}
