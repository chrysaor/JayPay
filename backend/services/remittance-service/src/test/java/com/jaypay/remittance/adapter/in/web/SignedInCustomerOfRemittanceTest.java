package com.jaypay.remittance.adapter.in.web;

import com.jaypay.common.customer.SignedInCustomer;
import com.jaypay.common.customer.SignedInCustomerErrors;
import com.jaypay.remittance.application.port.in.FindRemittanceUseCase;
import com.jaypay.remittance.application.port.in.RequestRemittanceUseCase;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class SignedInCustomerOfRemittanceTest {

    private final RequestRemittanceUseCase requestRemittance = mock(RequestRemittanceUseCase.class);
    private final MockMvc mockMvc = MockMvcBuilders.standaloneSetup(new RemittanceController(
            mock(RemittanceCommands.class), requestRemittance, mock(FindRemittanceUseCase.class)))
            .setControllerAdvice(new SignedInCustomerErrors())
            .build();

    @Test
    void aCustomerDoesNotSendTheMoneyOfAnotherMember() throws Exception {
        mockMvc.perform(post("/remittance/request")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"requestId": "r-1", "fromMembershipId": "8", "remittanceType": 0, "toMembershipId": "7", "amount": 1000}
                                """)
                        .header(SignedInCustomer.SITE_HEADER, "true")
                        .header(SignedInCustomer.MEMBER_HEADER, "7"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.error").value("NOT_YOUR_MEMBERSHIP"));

        verifyNoInteractions(requestRemittance);
    }
}
