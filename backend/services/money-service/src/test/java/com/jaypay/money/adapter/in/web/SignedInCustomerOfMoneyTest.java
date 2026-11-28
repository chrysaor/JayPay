package com.jaypay.money.adapter.in.web;

import com.jaypay.common.customer.SignedInCustomer;
import com.jaypay.common.customer.SignedInCustomerErrors;
import com.jaypay.money.application.port.in.ChangeMoneyUseCase;
import com.jaypay.money.application.port.in.CreateMemberMoneyUseCase;
import com.jaypay.money.application.port.in.FindMemberMoneyQueryUseCase;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class SignedInCustomerOfMoneyTest {

    private final ChangeMoneyUseCase changeMoney = mock(ChangeMoneyUseCase.class);
    private final FindMemberMoneyQueryUseCase findMoney = mock(FindMemberMoneyQueryUseCase.class);
    private final MockMvc mockMvc = MockMvcBuilders.standaloneSetup(new RequestMoneyChangingController(
            mock(MoneyChangingCommands.class), changeMoney, mock(CreateMemberMoneyUseCase.class), findMoney))
            .setControllerAdvice(new SignedInCustomerErrors())
            .build();

    @Test
    void aCustomerDoesNotTopUpAnotherMember() throws Exception {
        mockMvc.perform(post("/money/increase")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"requestId": "r-1", "targetMembershipId": "8", "amount": 1000}
                                """)
                        .header(SignedInCustomer.SITE_HEADER, "true")
                        .header(SignedInCustomer.MEMBER_HEADER, "7"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.error").value("NOT_YOUR_MEMBERSHIP"));

        verifyNoInteractions(changeMoney);
    }

    @Test
    void aCustomerDoesNotReadTheBalanceOfAnotherMember() throws Exception {
        mockMvc.perform(post("/money/member-money")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"targetMembershipIds": ["7", "8"]}
                                """)
                        .header(SignedInCustomer.SITE_HEADER, "true")
                        .header(SignedInCustomer.MEMBER_HEADER, "7"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.error").value("NOT_YOUR_MEMBERSHIP"));

        verifyNoInteractions(findMoney);
    }
}
