package com.jaypay.money.domain;

import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public record RequestId(String value) {

    private static final Pattern FORMAT = Pattern.compile("[A-Za-z0-9_-]{1,64}");
    private static final Pattern CREDIT_OF_A_REMITTANCE = Pattern.compile("remittance-(.+)-increase");

    public RequestId {
        if (value == null || !FORMAT.matcher(value).matches()) {
            throw new IllegalArgumentException("A request id is 1 to 64 letters, digits, '-' or '_'");
        }
    }

    public Optional<RequestId> debitOfTheRemittance() {
        Matcher credit = CREDIT_OF_A_REMITTANCE.matcher(value);
        return credit.matches() ? Optional.of(new RequestId("remittance-" + credit.group(1) + "-decrease")) : Optional.empty();
    }
}
