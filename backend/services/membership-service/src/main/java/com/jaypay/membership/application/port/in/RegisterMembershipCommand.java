package com.jaypay.membership.application.port.in;

import lombok.Builder;

import java.util.regex.Pattern;

@Builder
public record RegisterMembershipCommand(String name, String email, String password, String address, boolean isValid, boolean isCorp) {
    private static final Pattern EMAIL = Pattern.compile("[^@\\s]+@[^@\\s.]+(\\.[^@\\s.]+)+");

    public RegisterMembershipCommand {
        if (name == null || name.isBlank()) {
            throw new MembershipRequestRejected("NAME_REQUIRED", "Send a name that is not blank.");
        }
        MembershipFields.requireFits(name, "NAME_TOO_LONG", "a name");
        if (email == null || email.isBlank()) {
            throw new MembershipRequestRejected("EMAIL_REQUIRED", "Send an email address that is not blank.");
        }
        if (!EMAIL.matcher(email).matches()) {
            throw new MembershipRequestRejected("EMAIL_MALFORMED", "Send an email address of the form name@example.com.");
        }
        if (password == null || password.isBlank()) {
            throw new MembershipRequestRejected("PASSWORD_REQUIRED", "Send a password.");
        }
        if (address == null || address.isBlank()) {
            throw new MembershipRequestRejected("ADDRESS_REQUIRED", "Send an address that is not blank.");
        }
        MembershipFields.requireFits(address, "ADDRESS_TOO_LONG", "an address");
        if (!isValid) {
            throw new IllegalArgumentException("a new membership must be valid");
        }
    }

    @Override
    public String toString() {
        return "RegisterMembershipCommand[name=" + name + ", address=" + address + ", isCorp=" + isCorp + "]";
    }
}
