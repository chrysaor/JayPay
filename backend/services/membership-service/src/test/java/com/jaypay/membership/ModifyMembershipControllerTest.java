package com.jaypay.membership;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.jaypay.membership.adapter.out.persistence.MembershipJpaEntity;
import com.jaypay.membership.adapter.out.persistence.SpringDataMembershipRepository;
import com.jaypay.membership.application.port.out.CustomerAccountPort;
import com.jaypay.membership.application.port.out.EncryptionPort;
import com.jaypay.membership.domain.AccountOutcomeUnknownException;
import com.jaypay.membership.domain.AccountRefusedException;
import com.jaypay.membership.domain.AccountsNotAvailableException;
import com.zaxxer.hikari.HikariDataSource;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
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

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class ModifyMembershipControllerTest {

    private static final ObjectMapper JSON = new ObjectMapper();

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private SpringDataMembershipRepository members;

    @Autowired
    private EncryptionPort encryption;

    @Autowired
    private DataSource dataSource;

    @MockitoBean
    private CustomerAccountPort customerAccountPort;

    @Test
    void anEditChangesTheEmailAndTheNameOfTheAccountOfTheMember() throws Exception {
        String id = storedMember();

        edit(id, "Lee", "lee@example.com")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Lee"))
                .andExpect(jsonPath("$.email").value("lee@example.com"));

        verify(customerAccountPort).changeAccount(id, "lee@example.com", "Lee");
        assertThat(nameOf(id)).isEqualTo("Lee");
        assertThat(emailOf(id)).isEqualTo("lee@example.com");
    }

    @Test
    void anEmailThatAnotherAccountHasAnswers409AndChangesNoMember() throws Exception {
        String id = storedMember();
        doThrow(new AccountRefusedException("EMAIL_TAKEN", "Another account has this email address, so nothing changed."))
                .when(customerAccountPort).changeAccount(anyString(), anyString(), anyString());

        edit(id, "Lee", "lee@example.com")
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error").value("EMAIL_TAKEN"));

        assertThat(nameOf(id)).isEqualTo("Kim");
        assertThat(emailOf(id)).isEqualTo("kim@example.com");
    }

    @Test
    void anEditWhileTheSignInServiceIsUnreachableAnswers503AndChangesNoMember() throws Exception {
        String id = storedMember();
        doThrow(new AccountsNotAvailableException("no connection"))
                .when(customerAccountPort).changeAccount(anyString(), anyString(), anyString());

        edit(id, "Lee", "lee@example.com")
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.error").value("ACCOUNTS_NOT_AVAILABLE"));

        assertThat(nameOf(id)).isEqualTo("Kim");
    }

    @Test
    void anEditWhoseAccountChangeWasNotAnsweredAnswers503AndChangesNoMember() throws Exception {
        String id = storedMember();
        doThrow(new AccountOutcomeUnknownException(new IOException("timed out")))
                .when(customerAccountPort).changeAccount(anyString(), anyString(), anyString());

        edit(id, "Lee", "lee@example.com")
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.error").value("ACCOUNT_NOT_CONFIRMED"));

        assertThat(nameOf(id)).isEqualTo("Kim");
    }

    @Test
    void noDatabaseConnectionIsHeldWhileTheAccountIsChanged() throws Exception {
        String id = storedMember();
        HikariDataSource pool = dataSource.unwrap(HikariDataSource.class);
        List<Integer> connectionsInUse = new ArrayList<>();
        doAnswer(call -> connectionsInUse.add(pool.getHikariPoolMXBean().getActiveConnections()))
                .when(customerAccountPort).changeAccount(anyString(), anyString(), anyString());

        edit(id, "Lee", "lee@example.com").andExpect(status().isOk());

        assertThat(connectionsInUse).containsExactly(0);
    }

    @Test
    void refusesToMakeAMembershipInvalidWith400() throws Exception {
        mockMvc.perform(put("/memberships/1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"membershipId": "1", "name": "name", "email": "kim@example.com", "address": "address", "valid": false, "corp": false}
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("MEMBERSHIP_MUST_STAY_VALID"))
                .andExpect(jsonPath("$.message").isNotEmpty());
    }

    @Test
    void refusesABlankAddressWith400() throws Exception {
        mockMvc.perform(put("/memberships/1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"membershipId": "1", "name": "name", "email": "kim@example.com", "address": " ", "valid": true, "corp": false}
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("ADDRESS_REQUIRED"));
    }

    @ParameterizedTest(name = "{0} [{1}] answers {2}")
    @CsvSource(delimiter = '|', nullValues = "absent", value = {
            "membershipId | absent             | MEMBERSHIP_ID_REQUIRED",
            "membershipId | '   '              | MEMBERSHIP_ID_REQUIRED",
            "name         | absent             | NAME_REQUIRED",
            "name         | '   '              | NAME_REQUIRED",
            "email        | absent             | EMAIL_REQUIRED",
            "email        | '   '              | EMAIL_REQUIRED",
            "email        | kim                | EMAIL_MALFORMED",
            "email        | kim@example        | EMAIL_MALFORMED",
            "email        | 'kim @example.com' | EMAIL_MALFORMED"
    })
    void anEditWithAFieldMissingBlankOrMalformedAnswers400AndChangesNoAccount(String field, String value, String error) throws Exception {
        Map<String, Object> body = editBody();
        if (value == null) {
            body.remove(field);
        } else {
            body.put(field, value);
        }

        String answer = mockMvc.perform(put("/memberships/1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(JSON.writeValueAsString(body)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value(error))
                .andExpect(jsonPath("$.message").isNotEmpty())
                .andReturn().getResponse().getContentAsString();

        assertThat(JSON.readValue(answer, Map.class).keySet()).containsExactlyInAnyOrder("error", "message");
        verify(customerAccountPort, never()).changeAccount(any(), any(), any());
    }

    @ParameterizedTest(name = "{0} of 256 characters answers {1}")
    @CsvSource({"name, NAME_TOO_LONG", "address, ADDRESS_TOO_LONG"})
    void anEditWithAFieldLongerThan255CharactersAnswers400AndChangesNoAccount(String field, String error) throws Exception {
        Map<String, Object> body = editBody();
        body.put(field, "x".repeat(256));

        mockMvc.perform(put("/memberships/1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(JSON.writeValueAsString(body)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value(error));

        verify(customerAccountPort, never()).changeAccount(any(), any(), any());
    }

    private String storedMember() {
        return members.save(new MembershipJpaEntity("Kim", encryption.encrypt("kim@example.com"), "Seoul", true, false, ""))
                .getMembershipId().toString();
    }

    private ResultActions edit(String id, String name, String email) throws Exception {
        Map<String, Object> body = editBody();
        body.put("membershipId", id);
        body.put("name", name);
        body.put("email", email);
        return mockMvc.perform(put("/memberships/" + id)
                .contentType(MediaType.APPLICATION_JSON)
                .content(JSON.writeValueAsString(body)));
    }

    private static Map<String, Object> editBody() {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("membershipId", "1");
        body.put("name", "name");
        body.put("email", "kim@example.com");
        body.put("address", "address");
        body.put("valid", true);
        body.put("corp", false);
        return body;
    }

    private String nameOf(String id) {
        return members.findById(Long.parseLong(id)).orElseThrow().getName();
    }

    private String emailOf(String id) {
        return encryption.decrypt(members.findById(Long.parseLong(id)).orElseThrow().getEmail());
    }
}
