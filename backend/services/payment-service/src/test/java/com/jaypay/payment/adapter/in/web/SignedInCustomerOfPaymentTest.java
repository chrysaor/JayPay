package com.jaypay.payment.adapter.in.web;

import com.jaypay.common.customer.SignedInCustomer;
import com.jaypay.common.customer.SignedInCustomerErrors;
import com.jaypay.payment.application.port.in.FinishSettlementUseCase;
import com.jaypay.payment.application.port.in.RequestPaymentUseCase;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class SignedInCustomerOfPaymentTest {

    private final RequestPaymentUseCase requestPayment = mock(RequestPaymentUseCase.class);
    private final MockMvc mockMvc = MockMvcBuilders.standaloneSetup(new RequestPaymentController(
            mock(PaymentCommands.class), requestPayment, mock(FinishSettlementUseCase.class)))
            .setControllerAdvice(new SignedInCustomerErrors())
            .build();

    @Test
    void aCustomerDoesNotPayAsAnotherMember() throws Exception {
        mockMvc.perform(post("/payment/request")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"requestId": "r-1", "requestMembershipId": "8", "franchiseId": "f-1", "requestPrice": 1000}
                                """)
                        .header(SignedInCustomer.SITE_HEADER, "true")
                        .header(SignedInCustomer.MEMBER_HEADER, "7"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.error").value("NOT_YOUR_MEMBERSHIP"));

        verifyNoInteractions(requestPayment);
    }
}
