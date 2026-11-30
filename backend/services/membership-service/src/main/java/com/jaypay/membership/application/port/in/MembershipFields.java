package com.jaypay.membership.application.port.in;

import java.util.regex.Pattern;

final class MembershipFields {

    private static final int LONGEST_TEXT = 255;
    private static final Pattern EMAIL = Pattern.compile("[^@\\s]+@[^@\\s.]+(\\.[^@\\s.]+)+");

    private MembershipFields() {
    }

    static void requireFits(String value, String error, String field) {
        if (value.length() > LONGEST_TEXT) {
            throw new MembershipRequestRejected(error, "Send " + field + " of at most " + LONGEST_TEXT + " characters.");
        }
    }

    static void requireEmailForm(String email) {
        if (!EMAIL.matcher(email).matches()) {
            throw new MembershipRequestRejected("EMAIL_MALFORMED", "Send an email address of the form name@example.com.");
        }
    }
}
