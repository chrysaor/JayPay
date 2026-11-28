package com.jaypay.common.customer;

import java.util.Collection;
import java.util.List;

public final class SignedInCustomer {

    public static final String HEADER = "X-JayPay-Member-Id";

    private SignedInCustomer() {
    }

    public static void mayActFor(String signedInMembershipId, String membershipId) {
        mayActFor(signedInMembershipId, membershipId == null ? List.of() : List.of(membershipId));
    }

    public static void mayActFor(String signedInMembershipId, Collection<String> membershipIds) {
        if (signedInMembershipId == null) {
            return;
        }
        if (membershipIds == null || membershipIds.isEmpty() || !membershipIds.stream().allMatch(signedInMembershipId::equals)) {
            throw new NotYourMembershipException();
        }
    }
}
