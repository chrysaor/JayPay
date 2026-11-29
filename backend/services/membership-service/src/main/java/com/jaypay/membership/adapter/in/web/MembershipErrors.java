package com.jaypay.membership.adapter.in.web;

import com.jaypay.membership.domain.AccountOutcomeUnknownException;
import com.jaypay.membership.domain.AccountRefusedException;
import com.jaypay.membership.domain.AccountsNotAvailableException;
import com.jaypay.membership.domain.AccountsRefuseTheServiceException;
import com.jaypay.membership.application.port.in.MembershipNotFoundException;
import com.jaypay.membership.application.port.in.MembershipRequestRejected;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestControllerAdvice;

@RestControllerAdvice
class MembershipErrors {

    record Error(String error, String message) {
    }

    @ExceptionHandler
    @ResponseStatus(HttpStatus.BAD_REQUEST)
    Error rejected(MembershipRequestRejected rejected) {
        return new Error(rejected.error(), rejected.getMessage());
    }

    @ExceptionHandler
    ResponseEntity<Error> refused(AccountRefusedException refused) {
        HttpStatus status = refused.error().equals("EMAIL_TAKEN") ? HttpStatus.CONFLICT : HttpStatus.BAD_REQUEST;
        return ResponseEntity.status(status).body(new Error(refused.error(), refused.getMessage()));
    }

    @ExceptionHandler
    @ResponseStatus(HttpStatus.SERVICE_UNAVAILABLE)
    Error notAvailable(AccountsNotAvailableException notAvailable) {
        return new Error("ACCOUNTS_NOT_AVAILABLE", "The sign-in service could not be reached, so nothing changed. Send the same request again.");
    }

    @ExceptionHandler
    @ResponseStatus(HttpStatus.SERVICE_UNAVAILABLE)
    Error notConfirmed(AccountOutcomeUnknownException unknown) {
        return new Error("ACCOUNT_NOT_CONFIRMED",
                "The sign-in service did not answer in time, so it is not known whether it took the request. Send the same request again.");
    }

    @ExceptionHandler
    @ResponseStatus(HttpStatus.INTERNAL_SERVER_ERROR)
    Error serviceRefused(AccountsRefuseTheServiceException refused) {
        return new Error("ACCOUNTS_REFUSE_THE_SERVICE",
                "The sign-in service refused membership-service, so nothing changed. An operator has to fix the client of membership-service in Keycloak first.");
    }

    @ExceptionHandler
    @ResponseStatus(HttpStatus.NOT_FOUND)
    Error notFound(MembershipNotFoundException notFound) {
        return new Error("MEMBERSHIP_NOT_FOUND", notFound.getMessage());
    }
}
