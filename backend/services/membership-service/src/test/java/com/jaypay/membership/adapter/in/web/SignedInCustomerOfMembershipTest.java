package com.jaypay.membership.adapter.in.web;

import com.jaypay.common.customer.SignedInCustomer;
import com.jaypay.common.customer.SignedInCustomerErrors;
import com.jaypay.membership.application.port.in.FindMembershipUseCase;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class SignedInCustomerOfMembershipTest {

    private final FindMembershipUseCase findMembership = mock(FindMembershipUseCase.class);
    private final MockMvc mockMvc = MockMvcBuilders.standaloneSetup(new FindMembershipController(findMembership))
            .setControllerAdvice(new SignedInCustomerErrors())
            .build();

    @Test
    void aCustomerDoesNotReadAnotherMember() throws Exception {
        mockMvc.perform(get("/memberships/8")
                        .header(SignedInCustomer.SITE_HEADER, "true")
                        .header(SignedInCustomer.MEMBER_HEADER, "7"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.error").value("NOT_YOUR_MEMBERSHIP"));

        verifyNoInteractions(findMembership);
    }

    @Test
    void aCustomerWhoseTokenNamesNoMemberReadsNoMember() throws Exception {
        mockMvc.perform(get("/memberships/8")
                        .header(SignedInCustomer.SITE_HEADER, "true"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.error").value("NOT_YOUR_MEMBERSHIP"));

        verifyNoInteractions(findMembership);
    }
}
