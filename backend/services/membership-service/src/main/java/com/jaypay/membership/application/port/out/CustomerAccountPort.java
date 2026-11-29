package com.jaypay.membership.application.port.out;

public interface CustomerAccountPort {

    void createAccount(NewCustomerAccount account);

    boolean hasAccount(String membershipId);

    void changeAccount(String membershipId, String email, String name);
}
