package com.jaypay.common.customer;

import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestControllerAdvice;

@RestControllerAdvice
@Order(Ordered.HIGHEST_PRECEDENCE)
public class SignedInCustomerErrors {

    public record Error(String error, String message) {
    }

    @ExceptionHandler
    @ResponseStatus(HttpStatus.FORBIDDEN)
    Error notYours(NotYourMembershipException notYours) {
        return new Error("NOT_YOUR_MEMBERSHIP", "You are signed in as another member.");
    }
}
