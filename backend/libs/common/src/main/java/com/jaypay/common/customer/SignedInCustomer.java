package com.jaypay.common.customer;

import org.springframework.http.HttpHeaders;

import java.util.Collection;
import java.util.List;

public final class SignedInCustomer {

    public static final String SITE_HEADER = "X-JayPay-Customer-Site";
    public static final String MEMBER_HEADER = "X-JayPay-Member-Id";

    private SignedInCustomer() {
    }

    public static void mayActFor(HttpHeaders headers, String membershipId) {
        mayActFor(headers, membershipId == null ? List.of() : List.of(membershipId));
    }

    public static void refuseTheCustomerSite(HttpHeaders headers) {
        if (headers.containsHeader(SITE_HEADER)) {
            throw new NotYourMembershipException();
        }
    }

    public static void mayActFor(HttpHeaders headers, Collection<String> membershipIds) {
        if (!headers.containsHeader(SITE_HEADER)) {
            return;
        }
        List<String> signedIn = headers.getOrEmpty(MEMBER_HEADER);
        if (signedIn.size() != 1 || membershipIds == null || membershipIds.isEmpty()
                || !membershipIds.stream().allMatch(signedIn.getFirst()::equals)) {
            throw new NotYourMembershipException();
        }
    }
}
