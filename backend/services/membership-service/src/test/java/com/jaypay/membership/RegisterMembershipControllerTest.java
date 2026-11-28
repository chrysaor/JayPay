package com.jaypay.membership;

import com.jaypay.membership.domain.AccountRefusedException;
import com.jaypay.membership.domain.AccountsNotAvailableException;
import com.jaypay.membership.application.port.out.CustomerAccountPort;
import com.jaypay.membership.application.port.out.NewCustomerAccount;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class RegisterMembershipControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbc;

    @MockitoBean
    private CustomerAccountPort customerAccountPort;

    @Test
    void registersMembershipAndReturnsItWithPlainEmail() throws Exception {
        register("address", "a-password")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.membershipId").isNotEmpty())
                .andExpect(jsonPath("$.name").value("name"))
                .andExpect(jsonPath("$.email").value("kim@example.com"))
                .andExpect(jsonPath("$.address").value("address"))
                .andExpect(jsonPath("$.valid").value(true))
                .andExpect(jsonPath("$.corp").value(false))
                .andExpect(jsonPath("$.password").doesNotExist())
                .andExpect(jsonPath("$.refreshToken").doesNotExist());
    }

    @Test
    void createsTheAccountOfTheNewMemberWithItsId() throws Exception {
        String address = "address-" + UUID.randomUUID();

        register(address, "a-password").andExpect(status().isOk());

        ArgumentCaptor<NewCustomerAccount> account = ArgumentCaptor.forClass(NewCustomerAccount.class);
        verify(customerAccountPort).createAccount(account.capture());
        assertThat(account.getValue().membershipId()).isEqualTo(String.valueOf(memberAt(address)));
        assertThat(account.getValue().email()).isEqualTo("kim@example.com");
        assertThat(account.getValue().name()).isEqualTo("name");
        assertThat(account.getValue().password()).isEqualTo("a-password");
    }

    @Test
    void refusesABlankAddressWith400() throws Exception {
        register(" ", "a-password")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("ADDRESS_REQUIRED"));
    }

    @Test
    void refusesASignUpWithoutAPasswordAndCreatesNothing() throws Exception {
        String address = "address-" + UUID.randomUUID();

        mockMvc.perform(post("/memberships")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name": "name", "email": "kim@example.com", "address": "%s", "corp": false}
                                """.formatted(address)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("PASSWORD_REQUIRED"));

        verify(customerAccountPort, never()).createAccount(any());
        assertThat(membersAt(address)).isZero();
    }

    @Test
    void anAddressThatHasAnAccountAnswers409AndLeavesNoMember() throws Exception {
        String address = "address-" + UUID.randomUUID();
        doThrow(new AccountRefusedException("EMAIL_TAKEN", "An account with this email address exists. Sign in with it."))
                .when(customerAccountPort).createAccount(any());

        register(address, "a-password")
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error").value("EMAIL_TAKEN"));

        assertThat(membersAt(address)).isZero();
    }

    @Test
    void aRefusedPasswordAnswers400WithTheRuleAndLeavesNoMember() throws Exception {
        String address = "address-" + UUID.randomUUID();
        doThrow(new AccountRefusedException("PASSWORD_REFUSED", "Invalid password: minimum length 12."))
                .when(customerAccountPort).createAccount(any());

        register(address, "short")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("PASSWORD_REFUSED"))
                .andExpect(jsonPath("$.message").value("Invalid password: minimum length 12."));

        assertThat(membersAt(address)).isZero();
    }

    @Test
    void anOutageOfTheSignInServiceAnswers503AndLeavesNoMember() throws Exception {
        String address = "address-" + UUID.randomUUID();
        doThrow(new AccountsNotAvailableException("no answer")).when(customerAccountPort).createAccount(any());

        register(address, "a-password")
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.error").value("ACCOUNTS_NOT_AVAILABLE"));

        assertThat(membersAt(address)).isZero();
    }

    private ResultActions register(String address, String password) throws Exception {
        return mockMvc.perform(post("/memberships")
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"name": "name", "email": "kim@example.com", "password": "%s", "address": "%s", "corp": false}
                        """.formatted(password, address)));
    }

    private int membersAt(String address) {
        return jdbc.queryForObject("select count(*) from membership where address = ?", Integer.class, address);
    }

    private long memberAt(String address) {
        return jdbc.queryForObject("select membership_id from membership where address = ?", Long.class, address);
    }
}
