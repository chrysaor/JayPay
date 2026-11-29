package com.jaypay.membership.application.port.in;

final class MembershipFields {

    private static final int LONGEST_TEXT = 255;

    private MembershipFields() {
    }

    static void requireFits(String value, String error, String field) {
        if (value.length() > LONGEST_TEXT) {
            throw new MembershipRequestRejected(error, "Send " + field + " of at most " + LONGEST_TEXT + " characters.");
        }
    }
}
