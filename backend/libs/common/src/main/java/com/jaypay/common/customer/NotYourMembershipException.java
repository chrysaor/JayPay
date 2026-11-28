package com.jaypay.common.customer;

public class NotYourMembershipException extends RuntimeException {

    public NotYourMembershipException() {
        super("The request names a member other than the one that is signed in.");
    }
}
