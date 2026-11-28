package com.jaypay.membership.application.port.in;

import lombok.Builder;

import java.util.Objects;

@Builder
public record RegisterMembershipCommand(String name, String email, String password, String address, boolean isValid, boolean isCorp) {
    public RegisterMembershipCommand {
        Objects.requireNonNull(name, "name");
        Objects.requireNonNull(email, "email");
        if (password == null || password.isBlank()) {
            throw new MembershipRequestRejected("PASSWORD_REQUIRED", "Send a password.");
        }
        if (address == null || address.isBlank()) {
            throw new MembershipRequestRejected("ADDRESS_REQUIRED", "Send an address that is not blank.");
        }
        if (!isValid) {
            throw new IllegalArgumentException("a new membership must be valid");
        }
    }

    @Override
    public String toString() {
        return "RegisterMembershipCommand[name=" + name + ", address=" + address + ", isCorp=" + isCorp + "]";
    }
}
