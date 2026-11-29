package com.jaypay.membership;

import com.jaypay.membership.domain.AccountOutcomeUnknownException;
import com.jaypay.membership.domain.AccountRefusedException;
import com.jaypay.membership.domain.AccountsNotAvailableException;
import com.jaypay.membership.domain.AccountsRefuseTheServiceException;
import com.jaypay.membership.application.port.out.CustomerAccountPort;
import com.jaypay.membership.application.port.out.NewCustomerAccount;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.zaxxer.hikari.HikariDataSource;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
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

import javax.sql.DataSource;
import java.io.IOException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class RegisterMembershipControllerTest {

    private static final ObjectMapper JSON = new ObjectMapper();

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private DataSource dataSource;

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
    void theMemberIsStoredBeforeItsAccountIsCreated() throws Exception {
        String address = "address-" + UUID.randomUUID();
        List<Integer> membersWhenTheAccountWasCreated = new ArrayList<>();
        doAnswer(call -> membersWhenTheAccountWasCreated.add(membersAt(address))).when(customerAccountPort).createAccount(any());

        register(address, "a-password").andExpect(status().isOk());

        assertThat(membersWhenTheAccountWasCreated).containsExactly(1);
    }

    @Test
    void noDatabaseConnectionIsHeldWhileTheAccountIsCreated() throws Exception {
        HikariDataSource pool = dataSource.unwrap(HikariDataSource.class);
        List<Integer> connectionsInUse = new ArrayList<>();
        doAnswer(call -> connectionsInUse.add(pool.getHikariPoolMXBean().getActiveConnections())).when(customerAccountPort).createAccount(any());

        register("address-" + UUID.randomUUID(), "a-password").andExpect(status().isOk());

        assertThat(connectionsInUse).containsExactly(0);
    }

    @Test
    void anEmailWhoseEncryptedFormIsLongerThan255CharactersIsStored() throws Exception {
        Map<String, Object> body = signUpBody();
        String email = "k".repeat(200) + "@example.com";
        body.put("email", email);

        mockMvc.perform(post("/memberships")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(JSON.writeValueAsString(body)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.email").value(email));
    }

    @ParameterizedTest(name = "{0} of 256 characters answers {1}")
    @CsvSource({"name, NAME_TOO_LONG", "address, ADDRESS_TOO_LONG"})
    void aSignUpWithAFieldLongerThan255CharactersAnswers400AndCreatesNothing(String field, String error) throws Exception {
        Map<String, Object> body = signUpBody();
        body.put(field, "x".repeat(256));
        int membersBefore = members();

        mockMvc.perform(post("/memberships")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(JSON.writeValueAsString(body)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value(error))
                .andExpect(jsonPath("$.message").isNotEmpty());

        verify(customerAccountPort, never()).createAccount(any());
        assertThat(members()).isEqualTo(membersBefore);
    }

    @ParameterizedTest(name = "{0} [{1}] answers {2}")
    @CsvSource(delimiter = '|', nullValues = "absent", value = {
            "name     | absent              | NAME_REQUIRED",
            "name     | ''                  | NAME_REQUIRED",
            "name     | '   '               | NAME_REQUIRED",
            "email    | absent              | EMAIL_REQUIRED",
            "email    | ''                  | EMAIL_REQUIRED",
            "email    | '   '               | EMAIL_REQUIRED",
            "email    | kim                 | EMAIL_MALFORMED",
            "email    | kim@                | EMAIL_MALFORMED",
            "email    | @example.com        | EMAIL_MALFORMED",
            "email    | kim@example         | EMAIL_MALFORMED",
            "email    | kim@example.        | EMAIL_MALFORMED",
            "email    | kim@@example.com    | EMAIL_MALFORMED",
            "email    | 'kim @example.com'  | EMAIL_MALFORMED",
            "email    | ' kim@example.com'  | EMAIL_MALFORMED",
            "password | absent              | PASSWORD_REQUIRED",
            "password | '   '               | PASSWORD_REQUIRED",
            "address  | absent              | ADDRESS_REQUIRED",
            "address  | '   '               | ADDRESS_REQUIRED"
    })
    void aSignUpWithAFieldMissingBlankOrMalformedAnswers400AndCreatesNothing(String field, String value, String error) throws Exception {
        Map<String, Object> body = signUpBody();
        if (value == null) {
            body.remove(field);
        } else {
            body.put(field, value);
        }
        int membersBefore = members();

        String answer = mockMvc.perform(post("/memberships")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(JSON.writeValueAsString(body)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value(error))
                .andExpect(jsonPath("$.message").isNotEmpty())
                .andReturn().getResponse().getContentAsString();

        assertThat(JSON.readValue(answer, Map.class).keySet()).containsExactlyInAnyOrder("error", "message");
        verify(customerAccountPort, never()).createAccount(any());
        assertThat(members()).isEqualTo(membersBefore);
    }

    @ParameterizedTest
    @ValueSource(strings = {"kim@example.com", "first.last+tag@mail.example.co.kr", "o'brien@example.com"})
    void aSignUpWithAWellFormedEmailGoesThrough(String email) throws Exception {
        Map<String, Object> body = signUpBody();
        body.put("email", email);

        mockMvc.perform(post("/memberships")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(JSON.writeValueAsString(body)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.email").value(email));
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

    @Test
    void aSignUpWhoseAccountRequestWasNotAnsweredButCreatedTheAccountGoesThrough() throws Exception {
        String address = "address-" + UUID.randomUUID();
        doThrow(new AccountOutcomeUnknownException(new IOException("timed out"))).when(customerAccountPort).createAccount(any());
        when(customerAccountPort.hasAccount(any())).thenReturn(true);

        register(address, "a-password")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.membershipId").value(String.valueOf(memberAt(address))));

        verify(customerAccountPort).hasAccount(String.valueOf(memberAt(address)));
    }

    @Test
    void aSignUpWhoseAccountRequestWasNotAnsweredAndMadeNoAccountAnswers503AndLeavesNoMember() throws Exception {
        String address = "address-" + UUID.randomUUID();
        doThrow(new AccountOutcomeUnknownException(new IOException("timed out"))).when(customerAccountPort).createAccount(any());
        when(customerAccountPort.hasAccount(any())).thenReturn(false);

        register(address, "a-password")
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.error").value("ACCOUNTS_NOT_AVAILABLE"));

        assertThat(membersAt(address)).isZero();
    }

    @Test
    void aSignUpWhoseAccountCannotBeFoundOrRuledOutAnswers503NotConfirmedAndKeepsTheMemberTheAccountMayName() throws Exception {
        String address = "address-" + UUID.randomUUID();
        doThrow(new AccountOutcomeUnknownException(new IOException("timed out"))).when(customerAccountPort).createAccount(any());
        when(customerAccountPort.hasAccount(any())).thenThrow(new AccountsNotAvailableException("no answer"));

        register(address, "a-password")
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.error").value("ACCOUNT_NOT_CONFIRMED"))
                .andExpect(jsonPath("$.message").value(not(containsString("nobody"))));

        assertThat(membersAt(address)).isOne();
    }

    @Test
    void aSignInServiceThatRefusesMembershipServiceAnswers500WithoutAdvisingARetryAndLeavesNoMember() throws Exception {
        String address = "address-" + UUID.randomUUID();
        doThrow(new AccountsRefuseTheServiceException("HTTP 403")).when(customerAccountPort).createAccount(any());

        register(address, "a-password")
                .andExpect(status().isInternalServerError())
                .andExpect(jsonPath("$.error").value("ACCOUNTS_REFUSE_THE_SERVICE"))
                .andExpect(jsonPath("$.message").value(not(containsString("again"))));

        assertThat(membersAt(address)).isZero();
    }

    private ResultActions register(String address, String password) throws Exception {
        return mockMvc.perform(post("/memberships")
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"name": "name", "email": "kim@example.com", "password": "%s", "address": "%s", "corp": false}
                        """.formatted(password, address)));
    }

    private static Map<String, Object> signUpBody() {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("name", "name");
        body.put("email", "kim@example.com");
        body.put("password", "generated-" + UUID.randomUUID());
        body.put("address", "address-" + UUID.randomUUID());
        body.put("corp", false);
        return body;
    }

    private int members() {
        return jdbc.queryForObject("select count(*) from membership", Integer.class);
    }

    private int membersAt(String address) {
        return jdbc.queryForObject("select count(*) from membership where address = ?", Integer.class, address);
    }

    private long memberAt(String address) {
        return jdbc.queryForObject("select membership_id from membership where address = ?", Long.class, address);
    }
}
