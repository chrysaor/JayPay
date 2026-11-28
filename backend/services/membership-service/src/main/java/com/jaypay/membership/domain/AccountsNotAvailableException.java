package com.jaypay.membership.domain;

public class AccountsNotAvailableException extends RuntimeException {

    public AccountsNotAvailableException(String answer) {
        super("the sign-in service did not create the account: " + answer);
    }
}
