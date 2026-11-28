package com.jaypay.common.customer;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class SignedInCustomerTest {

    @Test
    void aSignedInCustomerActsForItsOwnMember() {
        assertThatCode(() -> SignedInCustomer.mayActFor(signedIn("7"), "7")).doesNotThrowAnyException();
        assertThatCode(() -> SignedInCustomer.mayActFor(signedIn("7"), List.of("7", "7"))).doesNotThrowAnyException();
    }

    @Test
    void aSignedInCustomerDoesNotActForAnotherMember() {
        assertThatThrownBy(() -> SignedInCustomer.mayActFor(signedIn("7"), "8")).isInstanceOf(NotYourMembershipException.class);
        assertThatThrownBy(() -> SignedInCustomer.mayActFor(signedIn("7"), "70")).isInstanceOf(NotYourMembershipException.class);
        assertThatThrownBy(() -> SignedInCustomer.mayActFor(signedIn("7"), List.of("7", "8"))).isInstanceOf(NotYourMembershipException.class);
    }

    @Test
    void aSignedInCustomerDoesNotActForNoMember() {
        assertThatThrownBy(() -> SignedInCustomer.mayActFor(signedIn("7"), (String) null)).isInstanceOf(NotYourMembershipException.class);
        assertThatThrownBy(() -> SignedInCustomer.mayActFor(signedIn("7"), List.of())).isInstanceOf(NotYourMembershipException.class);
    }

    @Test
    void aCustomerWhoseTokenNamesNoMemberActsForNobody() {
        assertThatThrownBy(() -> SignedInCustomer.mayActFor(signedIn(), "8")).isInstanceOf(NotYourMembershipException.class);
        assertThatThrownBy(() -> SignedInCustomer.mayActFor(signedIn(), List.of("7", "8"))).isInstanceOf(NotYourMembershipException.class);
    }

    @Test
    void aCustomerWithTwoMembersActsForNeither() {
        assertThatThrownBy(() -> SignedInCustomer.mayActFor(signedIn("7", "8"), "7")).isInstanceOf(NotYourMembershipException.class);
        assertThatThrownBy(() -> SignedInCustomer.mayActFor(signedIn("8", "7"), "7")).isInstanceOf(NotYourMembershipException.class);
    }

    @Test
    void aCallThatDidNotComeThroughTheCustomerSiteIsACallBetweenServices() {
        HttpHeaders betweenServices = new HttpHeaders();
        assertThatCode(() -> SignedInCustomer.mayActFor(betweenServices, "8")).doesNotThrowAnyException();
        assertThatCode(() -> SignedInCustomer.mayActFor(betweenServices, List.of("7", "8"))).doesNotThrowAnyException();
    }

    @Test
    void aRequestForStaffAndServicesOnlyRefusesTheCustomerSite() {
        assertThatThrownBy(() -> SignedInCustomer.refuseTheCustomerSite(signedIn("7"))).isInstanceOf(NotYourMembershipException.class);
        assertThatThrownBy(() -> SignedInCustomer.refuseTheCustomerSite(signedIn())).isInstanceOf(NotYourMembershipException.class);
        assertThatCode(() -> SignedInCustomer.refuseTheCustomerSite(new HttpHeaders())).doesNotThrowAnyException();
    }

    private static HttpHeaders signedIn(String... membershipIds) {
        HttpHeaders headers = new HttpHeaders();
        headers.set(SignedInCustomer.SITE_HEADER, "true");
        for (String membershipId : membershipIds) {
            headers.add(SignedInCustomer.MEMBER_HEADER, membershipId);
        }
        return headers;
    }
}
