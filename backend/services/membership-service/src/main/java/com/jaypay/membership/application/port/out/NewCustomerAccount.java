package com.jaypay.membership.application.port.out;

public record NewCustomerAccount(String membershipId, String email, String name, String password) {

    @Override
    public String toString() {
        return "NewCustomerAccount[membershipId=" + membershipId + "]";
    }
}
