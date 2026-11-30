package com.jaypay.membership.domain;

public class AccountOutcomeUnknownException extends RuntimeException {

    public AccountOutcomeUnknownException(Throwable noAnswer) {
        super("the sign-in service did not answer, so it is not known whether it took the request", noAnswer);
    }
}
