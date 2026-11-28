package com.jaypay.membership;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import java.util.LinkedHashMap;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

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

    @Test
    void refusesToMakeAMembershipInvalidWith400() throws Exception {
        mockMvc.perform(put("/memberships/1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"membershipId": "1", "name": "name", "email": "email", "address": "address", "valid": false, "corp": false}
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
                                {"membershipId": "1", "name": "name", "email": "email", "address": " ", "valid": true, "corp": false}
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("ADDRESS_REQUIRED"));
    }

    @ParameterizedTest(name = "{0} [{1}] answers {2}")
    @CsvSource(delimiter = '|', nullValues = "absent", value = {
            "membershipId | absent | MEMBERSHIP_ID_REQUIRED",
            "membershipId | '   '  | MEMBERSHIP_ID_REQUIRED",
            "name         | absent | NAME_REQUIRED",
            "name         | '   '  | NAME_REQUIRED",
            "email        | absent | EMAIL_REQUIRED",
            "email        | '   '  | EMAIL_REQUIRED"
    })
    void anEditWithAFieldMissingOrBlankAnswers400(String field, String value, String error) throws Exception {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("membershipId", "1");
        body.put("name", "name");
        body.put("email", "kim@example.com");
        body.put("address", "address");
        body.put("valid", true);
        body.put("corp", false);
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
    }
}
