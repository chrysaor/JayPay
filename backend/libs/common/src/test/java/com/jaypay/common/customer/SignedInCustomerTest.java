package com.jaypay.common.customer;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class SignedInCustomerTest {

    @Test
    void aSignedInCustomerActsForItsOwnMember() {
        assertThatCode(() -> SignedInCustomer.mayActFor("7", "7")).doesNotThrowAnyException();
        assertThatCode(() -> SignedInCustomer.mayActFor("7", List.of("7", "7"))).doesNotThrowAnyException();
    }

    @Test
    void aSignedInCustomerDoesNotActForAnotherMember() {
        assertThatThrownBy(() -> SignedInCustomer.mayActFor("7", "8")).isInstanceOf(NotYourMembershipException.class);
        assertThatThrownBy(() -> SignedInCustomer.mayActFor("7", "70")).isInstanceOf(NotYourMembershipException.class);
        assertThatThrownBy(() -> SignedInCustomer.mayActFor("7", List.of("7", "8"))).isInstanceOf(NotYourMembershipException.class);
    }

    @Test
    void aSignedInCustomerDoesNotActForNoMember() {
        assertThatThrownBy(() -> SignedInCustomer.mayActFor("7", (String) null)).isInstanceOf(NotYourMembershipException.class);
        assertThatThrownBy(() -> SignedInCustomer.mayActFor("7", List.of())).isInstanceOf(NotYourMembershipException.class);
    }

    @Test
    void aCallWithoutASignedInCustomerIsACallBetweenServices() {
        assertThatCode(() -> SignedInCustomer.mayActFor(null, "8")).doesNotThrowAnyException();
        assertThatCode(() -> SignedInCustomer.mayActFor(null, List.of("7", "8"))).doesNotThrowAnyException();
    }
}
