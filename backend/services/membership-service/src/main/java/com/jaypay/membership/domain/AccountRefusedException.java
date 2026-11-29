package com.jaypay.membership.domain;

public class AccountRefusedException extends RuntimeException {

    private final String error;

    public AccountRefusedException(String error, String message) {
        super(message);
        this.error = error;
    }

    public String error() {
        return error;
    }
}
