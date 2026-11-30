package com.jaypay.membership.domain;

public class AccountsRefuseTheServiceException extends RuntimeException {

    public AccountsRefuseTheServiceException(String answer) {
        super("the sign-in service refused membership-service: " + answer);
    }
}
