package com.jaypay.banking.adapter.in.web;

import com.jaypay.common.customer.SignedInCustomer;
import com.jaypay.common.customer.SignedInCustomerErrors;
import com.jaypay.banking.application.port.in.GetRegisteredBankAccountUseCase;
import com.jaypay.banking.application.port.in.RegisterBankAccountUseCase;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class SignedInCustomerOfBankingTest {

    private final GetRegisteredBankAccountUseCase getAccount = mock(GetRegisteredBankAccountUseCase.class);
    private final RegisterBankAccountUseCase registerAccount = mock(RegisterBankAccountUseCase.class);
    private final MockMvc mockMvc = MockMvcBuilders.standaloneSetup(new GetRegisteredBankAccountController(getAccount), new RegisterBankAccountController(registerAccount))
            .setControllerAdvice(new SignedInCustomerErrors())
            .build();

    @Test
    void aCustomerDoesNotReadTheAccountOfAnotherMember() throws Exception {
        mockMvc.perform(get("/banking/account/8")
                        .header(SignedInCustomer.SITE_HEADER, "true")
                        .header(SignedInCustomer.MEMBER_HEADER, "7"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.error").value("NOT_YOUR_MEMBERSHIP"));

        verifyNoInteractions(getAccount);
    }

    @Test
    void aCustomerDoesNotRegisterAnAccountForAnotherMember() throws Exception {
        mockMvc.perform(post("/banking/account/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"membershipId": "8", "bankName": "bank", "bankAccountNumber": "000-0000", "valid": true}
                                """)
                        .header(SignedInCustomer.SITE_HEADER, "true")
                        .header(SignedInCustomer.MEMBER_HEADER, "7"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.error").value("NOT_YOUR_MEMBERSHIP"));

        verifyNoInteractions(registerAccount);
    }
}
